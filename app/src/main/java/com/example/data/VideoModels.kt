package com.example.data

import com.example.remote.EclipseRemoteConfig
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class UpscaleEngine(
    val id: String,
    val label: String,
    val shortLabel: String,
    val description: String,
    val featureFlagKey: String
) {
    REAL_ESRGAN_ONNX(
        id = "realesrgan_onnx",
        label = "Real-ESRGAN AI (ONNX)",
        shortLabel = "Real-ESRGAN",
        description = "High-detail neural video restoration",
        featureFlagKey = EclipseRemoteConfig.FLAG_REALESRGAN_VIDEO_AI
    ),
    GPU_FAST_AI(
        id = "gpu_fast_ai",
        label = "GPU Fast-AI",
        shortLabel = "GPU Fast",
        description = "Low-latency mobile shader enhancement",
        featureFlagKey = EclipseRemoteConfig.FLAG_GPU_FAST_UPSCALE
    ),
    CLOUD_WORKER(
        id = "cloud_worker",
        label = "Cloud Worker",
        shortLabel = "Cloud",
        description = "Offload heavy 4x jobs to your worker endpoint",
        featureFlagKey = EclipseRemoteConfig.FLAG_CLOUD_WORKER
    );

    companion object {
        fun fromId(id: String?): UpscaleEngine =
            entries.firstOrNull { it.id == id } ?: REAL_ESRGAN_ONNX
    }
}

enum class ScaleFactor(val multiplier: Int, val label: String) {
    X2(2, "2x"),
    X4(4, "4x");

    companion object {
        fun fromMultiplier(m: Int): ScaleFactor = if (m >= 4) X4 else X2
    }
}

enum class BitrateQuality(val id: String, val label: String) {
    HIGH("high", "High"),
    ULTRA("ultra", "Ultra");

    companion object {
        fun fromId(id: String?): BitrateQuality =
            entries.firstOrNull { it.id == id } ?: ULTRA
    }
}

enum class ContentProfile(val id: String, val label: String) {
    LIVE_ACTION("live_action", "Live Action"),
    ANIME("anime", "Anime"),
    LOW_LIGHT_DENOISE("low_light_denoise", "Low-Light");

    companion object {
        fun fromId(id: String?): ContentProfile =
            entries.firstOrNull { it.id == id } ?: LIVE_ACTION
    }
}

enum class OutputCodec(val id: String, val label: String) {
    H264("h264", "H.264"),
    H265("h265", "H.265");

    companion object {
        fun fromId(id: String?): OutputCodec =
            entries.firstOrNull { it.id == id } ?: H265
    }
}

enum class JobStatus(val id: String, val label: String) {
    PENDING("pending", "Queued"),
    PROCESSING("processing", "Processing"),
    PAUSED("paused", "Paused"),
    FAILED("failed", "Failed"),
    CANCELLED("cancelled", "Cancelled");

    companion object {
        fun fromId(id: String?): JobStatus =
            entries.firstOrNull { it.id == id } ?: PENDING
    }
}

data class SelectedVideoInfo(
    val uriString: String,
    val displayName: String,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val sizeBytes: Long,
    val mimeType: String,
    val rotationDegrees: Int = 0,
    val frameRate: Float = 30f,
    val hasAudio: Boolean = false,
    val audioMimeType: String = "",
    val maxAvcWidth: Int = 4096,
    val maxAvcHeight: Int = 4096,
    val maxHevcWidth: Int = 7680,
    val maxHevcHeight: Int = 4320
) {
    val effectiveWidth: Int
        get() = if (rotationDegrees == 90 || rotationDegrees == 270) height else width

    val effectiveHeight: Int
        get() = if (rotationDegrees == 90 || rotationDegrees == 270) width else height

    fun resolutionLabel(): String {
        return if (effectiveWidth > 0 && effectiveHeight > 0) {
            "${effectiveWidth}×${effectiveHeight}"
        } else {
            "Unknown res"
        }
    }

    fun fpsLabel(): String {
        return if (frameRate > 0f) {
            if (frameRate % 1f < 0.05f) "${frameRate.toInt()} fps"
            else String.format(Locale.US, "%.1f fps", frameRate)
        } else {
            "30 fps"
        }
    }

    fun maxEncoderResolution(codec: OutputCodec): Pair<Int, Int> {
        return if (codec == OutputCodec.H265) Pair(maxHevcWidth, maxHevcHeight)
        else Pair(maxAvcWidth, maxAvcHeight)
    }

    data class TargetResolutionResult(
        val width: Int,
        val height: Int,
        val rawWidth: Int,
        val rawHeight: Int,
        val isEncoderCapped: Boolean
    )

    fun calculateTargetResolutionDetails(
        scale: ScaleFactor,
        maxOutputHeight: Int,
        codec: OutputCodec = OutputCodec.H265
    ): TargetResolutionResult {
        val srcW = effectiveWidth
        val srcH = effectiveHeight
        if (srcW <= 0 || srcH <= 0) {
            return TargetResolutionResult(0, 0, 0, 0, false)
        }

        val rawW = srcW * scale.multiplier
        val rawH = srcH * scale.multiplier

        val (rawEncMaxW, rawEncMaxH) = maxEncoderResolution(codec)
        // If AVC reports a 1080p cap while HEVC supports >1080p (4K/8K), use the HEVC bounds
        // so 2x/4x upscales target true high-res output (pipeline falls back to HEVC automatically).
        val (encMaxW, encMaxH) = if (
            codec == OutputCodec.H264 &&
            maxOf(rawEncMaxW, rawEncMaxH) <= 1920 &&
            maxOf(maxHevcWidth, maxHevcHeight) > 1920
        ) {
            Pair(maxHevcWidth, maxHevcHeight)
        } else {
            Pair(rawEncMaxW, rawEncMaxH)
        }
        val encLongMax = maxOf(encMaxW, encMaxH).coerceAtLeast(360)
        val encShortMax = minOf(encMaxW, encMaxH).coerceAtLeast(360)
        // Guard against legacy <4320 landscape height caps (including cached remote configs)
        // so portrait 2x/4x targets (e.g. 1440x2560, 2144x3840, 2176x3840) are never clamped to 1072x1920.
        val remoteLongMax = if (maxOutputHeight < 4320) maxOf(encLongMax, 4320) else maxOutputHeight

        // Compare longer edge vs maxOf(encMaxW, encMaxH) and shorter edge vs minOf(encMaxW, encMaxH)
        // so portrait videos are never clamped against a landscape height cap.
        val capLong = minOf(encLongMax, remoteLongMax)
        val capShort = encShortMax

        val rawLong = maxOf(rawW, rawH)
        val rawShort = minOf(rawW, rawH)

        val scaleByLong = if (rawLong > capLong) capLong.toDouble() / rawLong.toDouble() else 1.0
        val scaleByShort = if (rawShort > capShort) capShort.toDouble() / rawShort.toDouble() else 1.0
        val fitRatio = minOf(scaleByLong, scaleByShort)

        val isCapped = fitRatio < 0.9999
        val targetW: Int
        val targetH: Int
        if (isCapped) {
            targetW = floorTo16((rawW * fitRatio).toInt()).coerceAtLeast(16)
            targetH = floorTo16((rawH * fitRatio).toInt()).coerceAtLeast(16)
        } else {
            targetW = alignTo16(rawW).coerceAtLeast(16)
            targetH = alignTo16(rawH).coerceAtLeast(16)
        }

        return TargetResolutionResult(
            width = targetW,
            height = targetH,
            rawWidth = rawW,
            rawHeight = rawH,
            isEncoderCapped = isCapped
        )
    }

    fun calculateTargetResolution(
        scale: ScaleFactor,
        maxOutputHeight: Int,
        codec: OutputCodec = OutputCodec.H265
    ): Pair<Int, Int> {
        val result = calculateTargetResolutionDetails(scale, maxOutputHeight, codec)
        return Pair(result.width, result.height)
    }

    fun formattedTargetLabel(
        scale: ScaleFactor,
        maxOutputHeight: Int,
        codec: OutputCodec = OutputCodec.H265
    ): String {
        val (tw, th) = calculateTargetResolution(scale, maxOutputHeight, codec)
        return if (tw > 0 && th > 0) "${tw}×${th}" else "${scale.label} output"
    }

    companion object {
        fun alignTo16(value: Int): Int = ((value + 8) / 16) * 16
        fun floorTo16(value: Int): Int = (value / 16) * 16
    }
}

data class UpscaleJob(
    val id: String,
    val uriString: String,
    val displayName: String,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val targetWidth: Int,
    val targetHeight: Int,
    val durationMs: Long,
    val sourceSizeBytes: Long,
    val engine: UpscaleEngine,
    val scale: ScaleFactor,
    val profile: ContentProfile,
    val codec: OutputCodec,
    val quality: BitrateQuality,
    val status: JobStatus = JobStatus.PENDING,
    val progress: Float = 0f,
    val etaLabel: String = "Engine pending",
    val createdAtMs: Long = System.currentTimeMillis()
) {
    fun resolutionBadge(): String {
        val tier = ResolutionUtils.tierLabel(targetWidth, targetHeight)
        return tier.ifBlank { scale.label }
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("uriString", uriString)
        put("displayName", displayName)
        put("sourceWidth", sourceWidth)
        put("sourceHeight", sourceHeight)
        put("targetWidth", targetWidth)
        put("targetHeight", targetHeight)
        put("durationMs", durationMs)
        put("sourceSizeBytes", sourceSizeBytes)
        put("engine", engine.id)
        put("scale", scale.multiplier)
        put("profile", profile.id)
        put("codec", codec.id)
        put("quality", quality.id)
        put("status", status.id)
        put("progress", progress.toDouble())
        put("etaLabel", etaLabel)
        put("createdAtMs", createdAtMs)
    }

    companion object {
        fun fromJson(obj: JSONObject): UpscaleJob = UpscaleJob(
            id = obj.optString("id"),
            uriString = obj.optString("uriString"),
            displayName = obj.optString("displayName", "video.mp4"),
            sourceWidth = obj.optInt("sourceWidth", 0),
            sourceHeight = obj.optInt("sourceHeight", 0),
            targetWidth = obj.optInt("targetWidth", 0),
            targetHeight = obj.optInt("targetHeight", 0),
            durationMs = obj.optLong("durationMs", 0L),
            sourceSizeBytes = obj.optLong("sourceSizeBytes", 0L),
            engine = UpscaleEngine.fromId(obj.optString("engine")),
            scale = ScaleFactor.fromMultiplier(obj.optInt("scale", 2)),
            profile = ContentProfile.fromId(obj.optString("profile")),
            codec = OutputCodec.fromId(obj.optString("codec")),
            quality = BitrateQuality.fromId(obj.optString("quality")),
            status = JobStatus.fromId(obj.optString("status")),
            progress = obj.optDouble("progress", 0.0).toFloat().coerceIn(0f, 1f),
            etaLabel = obj.optString("etaLabel", "Ready"),
            createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis())
        )

        fun listToJson(jobs: List<UpscaleJob>): String =
            JSONArray().apply { jobs.forEach { put(it.toJson()) } }.toString()

        fun listFromJson(raw: String?): List<UpscaleJob> {
            if (raw.isNullOrBlank()) return emptyList()
            return try {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.let { add(fromJson(it)) }
                    }
                }
            } catch (_: Throwable) {
                emptyList()
            }
        }
    }
}

data class CompletedVideo(
    val id: String,
    val outputUriString: String,
    val displayName: String,
    val width: Int,
    val height: Int,
    val scaleLabel: String,
    val engineLabel: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val completedAtMs: Long = System.currentTimeMillis()
) {
    fun resolutionBadge(): String {
        val tier = ResolutionUtils.tierLabel(width, height)
        return tier.ifBlank { scaleLabel }
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("outputUriString", outputUriString)
        put("displayName", displayName)
        put("width", width)
        put("height", height)
        put("scaleLabel", scaleLabel)
        put("engineLabel", engineLabel)
        put("sizeBytes", sizeBytes)
        put("durationMs", durationMs)
        put("completedAtMs", completedAtMs)
    }

    companion object {
        fun fromJson(obj: JSONObject): CompletedVideo = CompletedVideo(
            id = obj.optString("id"),
            outputUriString = obj.optString("outputUriString"),
            displayName = obj.optString("displayName", "upscaled_video.mp4"),
            width = obj.optInt("width", 0),
            height = obj.optInt("height", 0),
            scaleLabel = obj.optString("scaleLabel", "2x"),
            engineLabel = obj.optString("engineLabel", "AI"),
            sizeBytes = obj.optLong("sizeBytes", 0L),
            durationMs = obj.optLong("durationMs", 0L),
            completedAtMs = obj.optLong("completedAtMs", System.currentTimeMillis())
        )

        fun listToJson(items: List<CompletedVideo>): String =
            JSONArray().apply { items.forEach { put(it.toJson()) } }.toString()

        fun listFromJson(raw: String?): List<CompletedVideo> {
            if (raw.isNullOrBlank()) return emptyList()
            return try {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.let { add(fromJson(it)) }
                    }
                }
            } catch (_: Throwable) {
                emptyList()
            }
        }
    }
}

object ResolutionUtils {
    /**
     * Standard video tier label computed from the short edge `minOf(width, height)`
     * so portrait and landscape videos share accurate naming (e.g. 1088x1920 -> 1080p, 2176x3840 -> 4K).
     */
    fun tierLabel(width: Int, height: Int): String {
        if (width <= 0 || height <= 0) return ""
        val shortEdge = minOf(width, height)
        return when {
            shortEdge >= 4320 -> "8K"
            shortEdge >= 2160 -> "4K"
            shortEdge >= 1440 -> "1440p"
            shortEdge >= 1080 -> "1080p"
            shortEdge >= 720 -> "720p"
            shortEdge >= 540 -> "576p"
            shortEdge >= 480 -> "480p"
            else -> "${shortEdge}p"
        }
    }

    fun tierLabelFromString(res: String): String {
        val parts = res.trim().split('×', 'x', 'X')
        if (parts.size != 2) return ""
        val w = parts[0].trim().toIntOrNull() ?: return ""
        val h = parts[1].trim().toIntOrNull() ?: return ""
        return tierLabel(w, h)
    }
}

object FormatUtils {
    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "Unknown size"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun formatDuration(durationMs: Long): String {
        if (durationMs <= 0L) return "0:00"
        val totalSeconds = durationMs / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }
}
