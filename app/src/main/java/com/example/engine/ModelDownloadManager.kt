package com.example.engine

import android.content.Context
import com.example.data.ContentProfile
import com.example.data.ScaleFactor
import com.example.remote.EclipseRemoteConfig
import com.example.remote.EclipseRemoteManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class EsrganModelSpec(
    val id: String,
    val displayName: String,
    val fileName: String,
    val remoteVarKey: String,
    val defaultUrl: String,
    val scaleMultiplier: Int,
    val description: String
) {
    ESRGAN_X2(
        id = "esrgan_x2",
        displayName = "Real-ESRGAN x2",
        fileName = "realesrgan_x2.onnx",
        remoteVarKey = EclipseRemoteConfig.VAR_ESRGAN_X2_URL,
        defaultUrl = "https://huggingface.co/fernandotonon/QtMeshEditor-realesrgan-onnx/resolve/main/RealESRGAN_x2plus.onnx",
        scaleMultiplier = 2,
        description = "Balanced 2x detail restoration for live-action video (~67 MB)"
    ),
    ESRGAN_X4(
        id = "esrgan_x4",
        displayName = "Real-ESRGAN x4",
        fileName = "realesrgan_x4.onnx",
        remoteVarKey = EclipseRemoteConfig.VAR_ESRGAN_X4_URL,
        defaultUrl = "https://huggingface.co/fernandotonon/QtMeshEditor-realesrgan-onnx/resolve/main/RealESRGAN_x4plus.onnx",
        scaleMultiplier = 4,
        description = "Maximum 4x neural super-resolution model (~67 MB)"
    ),
    ESRGAN_ANIME_X4(
        id = "esrgan_anime_x4",
        displayName = "Real-ESRGAN Fast x4 (Default)",
        fileName = "realesrgan_anime_x4.onnx",
        remoteVarKey = EclipseRemoteConfig.VAR_ESRGAN_ANIME_URL,
        defaultUrl = "https://huggingface.co/vlad-grig/realesr-general-x4v3-onnx/resolve/main/onnx/model.onnx",
        scaleMultiplier = 4,
        description = "Fast compact mobile model (realesr-general-x4v3, ~4.9 MB)"
    );

    fun resolveUrl(): String =
        EclipseRemoteManager.getVar(remoteVarKey, "").trim().ifBlank { defaultUrl }

    companion object {
        fun fromId(id: String?): EsrganModelSpec? =
            entries.firstOrNull { it.id == id }

        fun forSelection(
            scale: ScaleFactor,
            profile: ContentProfile,
            preferredModelId: String? = null
        ): EsrganModelSpec {
            // Respect explicit model selection if chosen by the user, otherwise default to fast 4.9 MB model
            fromId(preferredModelId)?.let { return it }
            return ESRGAN_ANIME_X4
        }
    }
}

sealed interface ModelDownloadState {
    data object NotDownloaded : ModelDownloadState
    data class Downloading(
        val progress: Float,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : ModelDownloadState
    data class Downloaded(
        val filePath: String,
        val sizeBytes: Long
    ) : ModelDownloadState
    data class Error(val message: String) : ModelDownloadState
}

/**
 * Online Real-ESRGAN ONNX model manager storing validated `.onnx` weights in `filesDir/models/`.
 */
object ModelDownloadManager {

    private const val MODELS_DIR_NAME = "models"
    private const val MIN_MODEL_BYTES = 500L * 1024L // 500 KB integrity floor
    private const val MAX_REDIRECTS = 8
    private const val USER_AGENT = "UpscaleXPro-Android"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val _states = MutableStateFlow<Map<EsrganModelSpec, ModelDownloadState>>(
        EsrganModelSpec.entries.associateWith { ModelDownloadState.NotDownloaded }
    )
    val states: StateFlow<Map<EsrganModelSpec, ModelDownloadState>> = _states.asStateFlow()

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) {
            refreshLocalStatus(context)
            return
        }
        initialized = true
        refreshLocalStatus(context)
    }

    fun getModelsDir(context: Context): File {
        return File(context.applicationContext.filesDir, MODELS_DIR_NAME).apply { mkdirs() }
    }

    fun getModelFile(context: Context, spec: EsrganModelSpec): File {
        return File(getModelsDir(context), spec.fileName)
    }

    fun getDownloadedModelFile(context: Context, spec: EsrganModelSpec): File? {
        val file = getModelFile(context, spec)
        return if (file.exists() && file.length() > MIN_MODEL_BYTES) file else null
    }

    fun refreshLocalStatus(context: Context) {
        val appContext = context.applicationContext
        _states.update { current ->
            EsrganModelSpec.entries.associateWith { spec ->
                if (activeJobs[spec.id]?.isActive == true) {
                    current[spec] ?: ModelDownloadState.NotDownloaded
                } else {
                    val file = getModelFile(appContext, spec)
                    if (file.exists() && file.length() > MIN_MODEL_BYTES) {
                        ModelDownloadState.Downloaded(file.absolutePath, file.length())
                    } else {
                        ModelDownloadState.NotDownloaded
                    }
                }
            }
        }
    }

    fun startDownload(context: Context, spec: EsrganModelSpec) {
        if (activeJobs[spec.id]?.isActive == true) return
        val url = spec.resolveUrl()
        if (!url.startsWith("https://")) {
            updateState(
                spec,
                ModelDownloadState.Error(
                    "Model URL not configured in Eclipse Core (${spec.remoteVarKey})."
                )
            )
            return
        }

        val appContext = context.applicationContext
        val dir = getModelsDir(appContext)
        val partFile = File(dir, "${spec.fileName}.part")
        val targetFile = File(dir, spec.fileName)

        val job = scope.launch {
            try {
                if (partFile.exists()) partFile.delete()
                updateState(spec, ModelDownloadState.Downloading(0f, 0L, 0L))

                val conn = openFollowingRedirects(url)
                try {
                    val code = conn.responseCode
                    if (code != HttpURLConnection.HTTP_OK) {
                        updateState(
                            spec,
                            ModelDownloadState.Error("Download failed (HTTP $code).")
                        )
                        return@launch
                    }

                    val totalBytes = conn.contentLengthLong.coerceAtLeast(0L)
                    var downloaded = 0L
                    var lastEmit = 0L

                    BufferedInputStream(conn.inputStream).use { input ->
                        FileOutputStream(partFile).use { output ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buf)
                                if (read == -1) break
                                output.write(buf, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (now - lastEmit >= 120L || (totalBytes > 0L && downloaded >= totalBytes)) {
                                    lastEmit = now
                                    val frac = if (totalBytes > 0L) {
                                        (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                    } else {
                                        -1f
                                    }
                                    updateState(
                                        spec,
                                        ModelDownloadState.Downloading(frac, downloaded, totalBytes)
                                    )
                                }
                            }
                            output.flush()
                        }
                    }

                    if (downloaded <= MIN_MODEL_BYTES) {
                        partFile.delete()
                        updateState(
                            spec,
                            ModelDownloadState.Error(
                                "Model integrity check failed (file too small: ${formatMb(downloaded)})."
                            )
                        )
                        return@launch
                    }

                    if (targetFile.exists()) targetFile.delete()
                    if (!partFile.renameTo(targetFile)) {
                        partFile.copyTo(targetFile, overwrite = true)
                        partFile.delete()
                    }

                    updateState(
                        spec,
                        ModelDownloadState.Downloaded(targetFile.absolutePath, targetFile.length())
                    )
                } finally {
                    conn.disconnect()
                }
            } catch (_: CancellationException) {
                partFile.delete()
                updateState(spec, ModelDownloadState.NotDownloaded)
            } catch (t: Throwable) {
                partFile.delete()
                updateState(
                    spec,
                    ModelDownloadState.Error(
                        "Download error: ${t.localizedMessage ?: "Network interrupted"}"
                    )
                )
            } finally {
                activeJobs.remove(spec.id)
            }
        }
        activeJobs[spec.id] = job
    }

    /**
     * Suspends to download [spec] directly onto `filesDir/models/` for on-demand upscaling,
     * keeping Settings UI state synchronized and supporting cancellation via [isCancelled].
     */
    fun downloadModelBlocking(
        context: Context,
        spec: EsrganModelSpec,
        isCancelled: () -> Boolean,
        onProgress: (Float, Long, Long) -> Unit
    ): File? {
        getDownloadedModelFile(context, spec)?.let { return it }
        val url = spec.resolveUrl()
        if (!url.startsWith("https://")) {
            updateState(spec, ModelDownloadState.Error("Invalid model URL."))
            return null
        }

        val appContext = context.applicationContext
        val dir = getModelsDir(appContext)
        val partFile = File(dir, "${spec.fileName}.part")
        val targetFile = File(dir, spec.fileName)

        return try {
            if (partFile.exists()) partFile.delete()
            updateState(spec, ModelDownloadState.Downloading(0f, 0L, 0L))
            onProgress(0f, 0L, 0L)

            val conn = openFollowingRedirects(url)
            try {
                val code = conn.responseCode
                if (code != HttpURLConnection.HTTP_OK) {
                    updateState(spec, ModelDownloadState.Error("Download failed (HTTP $code)."))
                    return null
                }

                val totalBytes = conn.contentLengthLong.coerceAtLeast(0L)
                var downloaded = 0L
                var lastEmit = 0L

                BufferedInputStream(conn.inputStream).use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            if (isCancelled()) throw CancellationException("Cancelled")
                            val read = input.read(buf)
                            if (read == -1) break
                            output.write(buf, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 160L || (totalBytes > 0L && downloaded >= totalBytes)) {
                                lastEmit = now
                                val frac = if (totalBytes > 0L) {
                                    (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    -1f
                                }
                                updateState(spec, ModelDownloadState.Downloading(frac, downloaded, totalBytes))
                                onProgress(frac, downloaded, totalBytes)
                            }
                        }
                        output.flush()
                    }
                }

                if (downloaded <= MIN_MODEL_BYTES) {
                    partFile.delete()
                    updateState(
                        spec,
                        ModelDownloadState.Error("Model file too small (${formatMb(downloaded)}).")
                    )
                    return null
                }

                if (targetFile.exists()) targetFile.delete()
                if (!partFile.renameTo(targetFile)) {
                    partFile.copyTo(targetFile, overwrite = true)
                    partFile.delete()
                }
                updateState(
                    spec,
                    ModelDownloadState.Downloaded(targetFile.absolutePath, targetFile.length())
                )
                targetFile
            } finally {
                conn.disconnect()
            }
        } catch (_: CancellationException) {
            partFile.delete()
            updateState(spec, ModelDownloadState.NotDownloaded)
            null
        } catch (t: Throwable) {
            partFile.delete()
            updateState(
                spec,
                ModelDownloadState.Error("Download error: ${t.localizedMessage ?: "Network interrupted"}")
            )
            null
        }
    }

    fun cancelDownload(spec: EsrganModelSpec) {
        activeJobs.remove(spec.id)?.cancel()
    }

    fun deleteModel(context: Context, spec: EsrganModelSpec) {
        cancelDownload(spec)
        val file = getModelFile(context, spec)
        val partFile = File(getModelsDir(context), "${spec.fileName}.part")
        if (file.exists()) file.delete()
        if (partFile.exists()) partFile.delete()
        updateState(spec, ModelDownloadState.NotDownloaded)
    }

    private fun updateState(spec: EsrganModelSpec, state: ModelDownloadState) {
        _states.update { it + (spec to state) }
    }

    private fun openFollowingRedirects(startUrl: String): HttpURLConnection {
        var current = startUrl
        repeat(MAX_REDIRECTS) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                connectTimeout = 12000
                readTimeout = 30000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", USER_AGENT)
            }
            val code = conn.responseCode
            if (code in listOf(
                    HttpURLConnection.HTTP_MOVED_PERM,
                    HttpURLConnection.HTTP_MOVED_TEMP,
                    HttpURLConnection.HTTP_SEE_OTHER,
                    307,
                    308
                )
            ) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) {
                    throw IllegalStateException("Redirect missing Location header")
                }
                val resolved = URL(URL(current), loc).toString()
                if (!resolved.startsWith("https://")) {
                    throw IllegalStateException("Blocked non-HTTPS redirect")
                }
                current = resolved
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects while downloading model")
    }

    fun formatMb(bytes: Long): String {
        val mb = bytes.toDouble() / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f MB", mb)
    }
}
