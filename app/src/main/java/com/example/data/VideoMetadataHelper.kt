package com.example.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Extracts metadata from user-selected video URIs returned by `OpenDocument`
 * without requiring broad storage permissions.
 */
object VideoMetadataHelper {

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
        } catch (_: Throwable) {
            // Keep partial metadata if device codec cannot probe container header
        } finally {
            runCatching { retriever.release() }
        }

        SelectedVideoInfo(
            uriString = uri.toString(),
            displayName = displayName,
            width = width,
            height = height,
            durationMs = durationMs,
            sizeBytes = sizeBytes,
            mimeType = mimeType.ifBlank { "video/*" },
            rotationDegrees = rotation
        )
    }
}
