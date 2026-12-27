package com.example.engine

import android.content.Context
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.SelectedVideoInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Hardware-aware video metadata & encoder capability inspector.
 * Uses MediaMetadataRetriever, MediaExtractor, and MediaCodecList with zero storage permissions
 * and zero video duration limits.
 */
object VideoMetadataExtractor {

    data class EncoderCaps(
        val maxAvcWidth: Int,
        val maxAvcHeight: Int,
        val maxHevcWidth: Int,
        val maxHevcHeight: Int
    )

    suspend fun extract(context: Context, uri: Uri): SelectedVideoInfo? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val mimeType = resolver.getType(uri).orEmpty()

        // Enforce video-only selection defensively
        if (mimeType.isNotBlank() && !mimeType.startsWith("video/", ignoreCase = true)) {
            return@withContext null
        }

        var displayName = "Selected Video"
        var sizeBytes = 0L

        runCatching {
            resolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx != -1 && !cursor.isNull(nameIdx)) {
                        displayName = cursor.getString(nameIdx).orEmpty().ifBlank { displayName }
                    }
                    if (sizeIdx != -1 && !cursor.isNull(sizeIdx)) {
                        sizeBytes = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                    }
                }
            }
        }

        var width = 0
        var height = 0
        var durationMs = 0L
        var rotation = 0
        var frameRate = 0f
        var hasAudio = false
        var audioMimeType = ""

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            frameRate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)
                ?.toFloatOrNull() ?: 0f
            val hasAudioMeta = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
            if (hasAudioMeta.equals("yes", ignoreCase = true)) {
                hasAudio = true
            }
        } catch (_: Throwable) {
            // Continue with MediaExtractor fallback
        } finally {
            runCatching { retriever.release() }
        }

        // Probe exact track formats via MediaExtractor
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val trackMime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (trackMime.startsWith("video/", ignoreCase = true)) {
                    if (width <= 0 && format.containsKey(MediaFormat.KEY_WIDTH)) {
                        width = format.getInteger(MediaFormat.KEY_WIDTH)
                    }
                    if (height <= 0 && format.containsKey(MediaFormat.KEY_HEIGHT)) {
                        height = format.getInteger(MediaFormat.KEY_HEIGHT)
                    }
                    if (durationMs <= 0L && format.containsKey(MediaFormat.KEY_DURATION)) {
                        durationMs = format.getLong(MediaFormat.KEY_DURATION) / 1000L
                    }
                    if (format.containsKey(MediaFormat.KEY_ROTATION)) {
                        rotation = format.getInteger(MediaFormat.KEY_ROTATION)
                    }
                    if (frameRate <= 0f && format.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                        frameRate = runCatching {
                            format.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat()
                        }.getOrElse {
                            runCatching { format.getFloat(MediaFormat.KEY_FRAME_RATE) }.getOrDefault(0f)
                        }
                    }
                } else if (trackMime.startsWith("audio/", ignoreCase = true)) {
                    hasAudio = true
                    if (audioMimeType.isEmpty()) audioMimeType = trackMime
                }
            }
        } catch (_: Throwable) {
            // Keep retriever metadata if extractor fails on unusual container
        } finally {
            runCatching { extractor.release() }
        }

        val caps = queryEncoderCapabilities()

        SelectedVideoInfo(
            uriString = uri.toString(),
            displayName = displayName,
            width = width,
            height = height,
            durationMs = durationMs,
            sizeBytes = sizeBytes,
            mimeType = mimeType.ifBlank { "video/*" },
            rotationDegrees = rotation,
            frameRate = if (frameRate > 0f) frameRate.coerceIn(1f, 240f) else 30f,
            hasAudio = hasAudio,
            audioMimeType = audioMimeType,
            maxAvcWidth = caps.maxAvcWidth,
            maxAvcHeight = caps.maxAvcHeight,
            maxHevcWidth = caps.maxHevcWidth,
            maxHevcHeight = caps.maxHevcHeight
        )
    }

    /**
     * Queries true maximum hardware/system video encoder capabilities for H.264 and H.265
     * without prematurely clamping height against a landscape ceiling.
     */
    fun queryEncoderCapabilities(): EncoderCaps {
        val avc = findMaxEncoderSize("video/avc", fallbackW = 4096, fallbackH = 4096)
        val hevc = findMaxEncoderSize("video/hevc", fallbackW = 7680, fallbackH = 4320)
        return EncoderCaps(
            maxAvcWidth = avc.first,
            maxAvcHeight = avc.second,
            maxHevcWidth = hevc.first,
            maxHevcHeight = hevc.second
        )
    }

    private fun findMaxEncoderSize(mime: String, fallbackW: Int, fallbackH: Int): Pair<Int, Int> {
        var bestHwW = 0
        var bestHwH = 0
        var bestAnyW = 0
        var bestAnyH = 0

        runCatching {
            val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            for (info in codecList.codecInfos) {
                if (!info.isEncoder) continue
                if (!info.supportedTypes.any { it.equals(mime, ignoreCase = true) }) continue
                val caps = runCatching { info.getCapabilitiesForType(mime) }.getOrNull() ?: continue
                val videoCaps = caps.videoCapabilities ?: continue
                val maxW = videoCaps.supportedWidths.upper
                val maxH = videoCaps.supportedHeights.upper
                if (maxW <= 0 || maxH <= 0) continue

                val area = maxW.toLong() * maxH.toLong()
                if (area > bestAnyW.toLong() * bestAnyH.toLong()) {
                    bestAnyW = maxW
                    bestAnyH = maxH
                }

                val isHardware = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    info.isHardwareAccelerated
                } else {
                    val lowerName = info.name.lowercase()
                    !lowerName.startsWith("omx.google.") && !lowerName.startsWith("c2.android.")
                }
                if (isHardware && area > bestHwW.toLong() * bestHwH.toLong()) {
                    bestHwW = maxW
                    bestHwH = maxH
                }
            }
        }

        val chosenW = when {
            bestHwW > 0 && bestHwH > 0 -> bestHwW
            bestAnyW > 0 && bestAnyH > 0 -> bestAnyW
            else -> fallbackW
        }
        val chosenH = when {
            bestHwW > 0 && bestHwH > 0 -> bestHwH
            bestAnyW > 0 && bestAnyH > 0 -> bestAnyH
            else -> fallbackH
        }

        val alignedW = floorTo16(chosenW).coerceAtLeast(16)
        val alignedH = floorTo16(chosenH).coerceAtLeast(16)
        return Pair(alignedW, alignedH)
    }

    fun alignTo16(value: Int): Int = ((value + 8) / 16) * 16
    fun floorTo16(value: Int): Int = (value / 16) * 16
}
