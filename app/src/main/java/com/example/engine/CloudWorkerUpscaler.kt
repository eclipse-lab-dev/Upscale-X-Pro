package com.example.engine

import android.content.Context
import android.net.Uri
import com.example.data.AppPreferences
import com.example.data.UpscaleJob
import com.example.remote.EclipseRemoteConfig
import com.example.remote.EclipseRemoteManager
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/**
 * Engine 3 — Optional Cloud AI Worker client.
 * Reads endpoint URL from user Settings override or Eclipse Core `cloud_upscale_api_url`
 * and optional bearer/API token from AppPreferences (zero hardcoded keys).
 *
 * Flow: Multipart POST upload -> GET status polling -> streaming MP4 download,
 * with exponential backoff retry for HTTP 429 and 503.
 */
object CloudWorkerUpscaler {

    private const val USER_AGENT = "UpscaleXPro-Android"
    private const val MAX_RETRIES = 4
    private const val POLL_INTERVAL_MS = 2500L

    data class CloudResult(
        val success: Boolean,
        val outputFile: File? = null,
        val errorMessage: String? = null
    )

    suspend fun runJob(
        context: Context,
        prefs: AppPreferences,
        job: UpscaleJob,
        outputFile: File,
        isCancelled: () -> Boolean,
        onProgress: (stage: String, fraction: Float) -> Unit
    ): CloudResult {
        val endpoint = prefs.cloudWorkerUrl.value.trim().ifBlank {
            EclipseRemoteManager.getVar(EclipseRemoteConfig.VAR_CLOUD_API_URL, "").trim()
        }
        val token = prefs.cloudWorkerToken.value.trim()

        if (endpoint.isBlank() || !endpoint.startsWith("https://")) {
            return CloudResult(
                success = false,
                errorMessage = "Cloud Worker URL not configured. Set an HTTPS endpoint in Settings → Cloud Worker or Eclipse Core, or switch to Real-ESRGAN AI / GPU Fast-AI."
            )
        }

        val uri = Uri.parse(job.uriString)
        val tempPart = File(outputFile.parentFile, "${outputFile.name}.part")

        return try {
            // 1. Multipart upload with retry on 429/503
            onProgress("Uploading video to Cloud Worker...", 0.05f)
            val uploadJson = executeWithBackoff(isCancelled) {
                uploadMultipart(context, endpoint, token, uri, job, isCancelled) { sent, total ->
                    val frac = if (total > 0L) 0.05f + (sent.toFloat() / total.toFloat()) * 0.30f else 0.15f
                    onProgress("Uploading video...", frac.coerceIn(0.05f, 0.35f))
                }
            }

            if (isCancelled()) return CloudResult(false, errorMessage = "Cancelled")

            val jobObj = JSONObject(uploadJson)
            val remoteJobId = jobObj.optString("jobId", jobObj.optString("job_id", jobObj.optString("id", "")))
            var statusUrl = jobObj.optString("statusUrl", jobObj.optString("status_url", ""))
            var downloadUrl = jobObj.optString("downloadUrl", jobObj.optString("download_url", ""))

            if (statusUrl.isBlank() && remoteJobId.isNotBlank()) {
                statusUrl = endpoint.trimEnd('/') + "/jobs/" + remoteJobId
            }

            // 2. Poll job status if not immediately completed
            if (downloadUrl.isBlank() && statusUrl.isNotBlank()) {
                var attempts = 0
                while (!isCancelled()) {
                    attempts++
                    val pollBody = executeWithBackoff(isCancelled) {
                        httpGetText(statusUrl, token)
                    }
                    val pollObj = JSONObject(pollBody)
                    val status = pollObj.optString("status", "").lowercase()
                    val remoteProgress = pollObj.optDouble("progress", -1.0)
                    val mapped = if (remoteProgress in 0.0..1.0) {
                        0.35f + remoteProgress.toFloat() * 0.45f
                    } else if (remoteProgress in 1.0..100.0) {
                        0.35f + (remoteProgress.toFloat() / 100f) * 0.45f
                    } else {
                        (0.35f + attempts * 0.02f).coerceAtMost(0.78f)
                    }

                    when (status) {
                        "completed", "done", "succeeded", "success" -> {
                            downloadUrl = pollObj.optString("downloadUrl", pollObj.optString("download_url", ""))
                            if (downloadUrl.isBlank() && remoteJobId.isNotBlank()) {
                                downloadUrl = endpoint.trimEnd('/') + "/jobs/" + remoteJobId + "/download"
                            }
                            break
                        }
                        "failed", "error" -> {
                            val err = pollObj.optString("error", "Cloud Worker reported failure")
                            return CloudResult(false, errorMessage = err)
                        }
                        else -> {
                            onProgress("Cloud AI upscaling (${status.ifBlank { "processing" }})...", mapped)
                            delay(POLL_INTERVAL_MS)
                        }
                    }
                }
            }

            if (isCancelled()) return CloudResult(false, errorMessage = "Cancelled")
            if (downloadUrl.isBlank() || !downloadUrl.startsWith("https://")) {
                return CloudResult(
                    success = false,
                    errorMessage = "Cloud Worker did not return a valid HTTPS download URL."
                )
            }

            // 3. Stream upscaled MP4 output
            onProgress("Downloading upscaled video...", 0.82f)
            downloadStream(downloadUrl, token, tempPart, isCancelled) { received, total ->
                val frac = if (total > 0L) 0.82f + (received.toFloat() / total.toFloat()) * 0.17f else 0.90f
                onProgress("Downloading output...", frac.coerceIn(0.82f, 0.99f))
            }

            if (isCancelled()) {
                tempPart.delete()
                return CloudResult(false, errorMessage = "Cancelled")
            }

            if (outputFile.exists()) outputFile.delete()
            if (!tempPart.renameTo(outputFile)) {
                tempPart.copyTo(outputFile, overwrite = true)
                tempPart.delete()
            }

            onProgress("Completed", 1f)
            CloudResult(success = true, outputFile = outputFile)
        } catch (t: Throwable) {
            tempPart.delete()
            if (isCancelled()) {
                CloudResult(false, errorMessage = "Cancelled")
            } else {
                CloudResult(false, errorMessage = t.localizedMessage ?: "Cloud Worker request failed")
            }
        }
    }

    private suspend fun <T> executeWithBackoff(
        isCancelled: () -> Boolean,
        block: () -> T
    ): T {
        var attempt = 0
        var backoffMs = 1000L
        while (true) {
            if (isCancelled()) throw InterruptedException("Cancelled")
            try {
                return block()
            } catch (e: RetryableHttpException) {
                attempt++
                if (attempt >= MAX_RETRIES) throw e
                delay(backoffMs)
                backoffMs = (backoffMs * 2L).coerceAtMost(12000L)
            }
        }
    }

    private class RetryableHttpException(val code: Int, message: String) : RuntimeException(message)

    private fun uploadMultipart(
        context: Context,
        endpoint: String,
        token: String,
        videoUri: Uri,
        job: UpscaleJob,
        isCancelled: () -> Boolean,
        onUploadProgress: (sent: Long, total: Long) -> Unit
    ): String {
        val boundary = "----UpscaleXPro${UUID.randomUUID()}"
        val crlf = "\r\n"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            doInput = true
            useCaches = false
            connectTimeout = 15000
            readTimeout = 60000
            setChunkedStreamingMode(64 * 1024)
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            if (token.isNotBlank()) {
                setRequestProperty("Authorization", "Bearer $token")
            }
        }

        try {
            DataOutputStream(conn.outputStream).use { out ->
                fun writeField(name: String, value: String) {
                    out.writeBytes("--$boundary$crlf")
                    out.writeBytes("Content-Disposition: form-data; name=\"$name\"$crlf$crlf")
                    out.writeBytes("$value$crlf")
                }

                writeField("scale", job.scale.multiplier.toString())
                writeField("profile", job.profile.id)
                writeField("codec", job.codec.id)
                writeField("quality", job.quality.id)
                writeField("targetWidth", job.targetWidth.toString())
                writeField("targetHeight", job.targetHeight.toString())

                out.writeBytes("--$boundary$crlf")
                out.writeBytes(
                    "Content-Disposition: form-data; name=\"video\"; filename=\"${job.displayName.replace("\"", "")}\"$crlf"
                )
                out.writeBytes("Content-Type: video/mp4$crlf$crlf")

                val totalBytes = job.sourceSizeBytes.coerceAtLeast(0L)
                var sent = 0L
                context.contentResolver.openInputStream(videoUri)?.use { input ->
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        if (isCancelled()) throw InterruptedException("Upload cancelled")
                        val read = input.read(buf)
                        if (read == -1) break
                        out.write(buf, 0, read)
                        sent += read
                        onUploadProgress(sent, totalBytes)
                    }
                } ?: throw IllegalStateException("Cannot open selected video for Cloud upload")

                out.writeBytes("$crlf--$boundary--$crlf")
                out.flush()
            }

            val code = conn.responseCode
            if (code == 429 || code == 503) {
                throw RetryableHttpException(code, "Cloud Worker busy (HTTP $code)")
            }
            if (code !in 200..299) {
                val errBody = runCatching {
                    conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                }.getOrNull().orEmpty().take(180)
                throw IllegalStateException("Upload failed (HTTP $code)${if (errBody.isNotBlank()) ": $errBody" else ""}")
            }
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun httpGetText(url: String, token: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 20000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", USER_AGENT)
            if (token.isNotBlank()) {
                setRequestProperty("Authorization", "Bearer $token")
            }
        }
        try {
            val code = conn.responseCode
            if (code == 429 || code == 503) {
                throw RetryableHttpException(code, "Cloud Worker busy (HTTP $code)")
            }
            if (code !in 200..299) {
                throw IllegalStateException("Status poll failed (HTTP $code)")
            }
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun downloadStream(
        url: String,
        token: String,
        dest: File,
        isCancelled: () -> Boolean,
        onProgress: (received: Long, total: Long) -> Unit
    ) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12000
            readTimeout = 60000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", USER_AGENT)
            if (token.isNotBlank()) {
                setRequestProperty("Authorization", "Bearer $token")
            }
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("Cloud output download failed (HTTP $code)")
            }
            val total = conn.contentLengthLong.coerceAtLeast(0L)
            var received = 0L
            BufferedInputStream(conn.inputStream).use { input ->
                FileOutputStream(dest).use { output ->
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        if (isCancelled()) throw InterruptedException("Download cancelled")
                        val read = input.read(buf)
                        if (read == -1) break
                        output.write(buf, 0, read)
                        received += read
                        onProgress(received, total)
                    }
                    output.flush()
                }
            }
        } finally {
            conn.disconnect()
        }
    }
}
