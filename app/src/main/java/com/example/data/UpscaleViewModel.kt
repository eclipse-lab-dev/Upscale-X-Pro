package com.example.data

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.prefs.HistoryEntry
import com.example.data.prefs.HistoryRepository
import com.example.data.storage.MediaStoreExporter
import com.example.engine.AmbientColorPair
import com.example.engine.EsrganModelSpec
import com.example.engine.ModelDownloadManager
import com.example.engine.ModelDownloadState
import com.example.engine.UpscaleJobProgress
import com.example.engine.VideoAmbientColorExtractor
import com.example.engine.VideoMetadataExtractor
import com.example.engine.VideoPipelineOrchestrator
import com.example.remote.EclipseRemoteConfig
import com.example.remote.EclipseRemoteManager
import com.example.service.NotificationHelper
import com.example.service.VideoUpscaleForegroundService
import com.example.ui.theme.UpscaleThemeMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

data class StudioConfigState(
    val selectedVideo: SelectedVideoInfo? = null,
    val isLoadingMetadata: Boolean = false,
    val engine: UpscaleEngine = UpscaleEngine.GPU_FAST_AI,
    val scale: ScaleFactor = ScaleFactor.X4,
    val quality: BitrateQuality = BitrateQuality.ULTRA,
    val profile: ContentProfile = ContentProfile.LIVE_ACTION,
    val codec: OutputCodec = OutputCodec.H265
)

class UpscaleViewModel(application: Application) : AndroidViewModel(application) {

    val prefs = AppPreferences(application)

    private val _studioState = MutableStateFlow(StudioConfigState())
    val studioState: StateFlow<StudioConfigState> = _studioState.asStateFlow()

    val queueJobs: StateFlow<List<UpscaleJob>> = UpscaleQueueRepository.jobs
    val activeProgress: StateFlow<UpscaleJobProgress?> = UpscaleQueueRepository.activeProgress
    val historyEntries: StateFlow<List<HistoryEntry>> = HistoryRepository.entries

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    val themeMode: StateFlow<UpscaleThemeMode> = prefs.themeMode
    val reduceMotion: StateFlow<Boolean> = prefs.reduceMotion
    val appOpenAnimation: StateFlow<Boolean> = prefs.appOpenAnimation
    val cloudWorkerUrl: StateFlow<String> = prefs.cloudWorkerUrl
    val cloudWorkerToken: StateFlow<String> = prefs.cloudWorkerToken
    val selectedOnnxModelId: StateFlow<String> = prefs.selectedOnnxModelId

    val modelStates: StateFlow<Map<EsrganModelSpec, ModelDownloadState>> = ModelDownloadManager.states

    private val ambientColorCache = object : LinkedHashMap<String, AmbientColorPair>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, AmbientColorPair>?): Boolean =
            size > 16
    }
    private val _selectedVideoAmbient = MutableStateFlow<AmbientColorPair?>(null)
    val selectedVideoAmbient: StateFlow<AmbientColorPair?> = _selectedVideoAmbient.asStateFlow()

    private val _activeJobAmbient = MutableStateFlow<AmbientColorPair?>(null)
    val activeJobAmbient: StateFlow<AmbientColorPair?> = _activeJobAmbient.asStateFlow()
    private var lastActiveJobUri: String? = null

    private var fallbackJobCoroutine: Job? = null
    private var fallbackJobId: String? = null

    init {
        UpscaleQueueRepository.init(application)
        HistoryRepository.init(application)
        ModelDownloadManager.init(application)
        NotificationHelper.ensureChannels(application)

        // Automatically track live ambient colors for the actively processing Queue job
        viewModelScope.launch {
            queueJobs.collect { jobs ->
                val processing = jobs.firstOrNull { it.status == JobStatus.PROCESSING }
                if (processing == null) {
                    lastActiveJobUri = null
                    _activeJobAmbient.value = null
                } else if (processing.uriString != lastActiveJobUri) {
                    lastActiveJobUri = processing.uriString
                    _activeJobAmbient.value = resolveAmbientColor(processing.uriString)
                }
            }
        }
    }

    private suspend fun resolveAmbientColor(uriString: String): AmbientColorPair {
        ambientColorCache[uriString]?.let { return it }
        val extracted = VideoAmbientColorExtractor.extractFromUri(getApplication(), uriString)
        ambientColorCache[uriString] = extracted
        return extracted
    }

    fun setThemeMode(mode: UpscaleThemeMode) = prefs.setThemeMode(mode)
    fun setReduceMotion(enabled: Boolean) = prefs.setReduceMotion(enabled)
    fun setAppOpenAnimation(enabled: Boolean) = prefs.setAppOpenAnimation(enabled)
    fun setCloudWorkerConfig(url: String, token: String) {
        prefs.setCloudWorkerConfig(url, token)
        emitMessage("Cloud Worker settings saved")
    }

    // AI Model Manager actions
    fun downloadModel(spec: EsrganModelSpec) {
        ModelDownloadManager.startDownload(getApplication(), spec)
    }

    fun cancelModelDownload(spec: EsrganModelSpec) {
        ModelDownloadManager.cancelDownload(spec)
    }

    fun deleteModel(spec: EsrganModelSpec) {
        ModelDownloadManager.deleteModel(getApplication(), spec)
        emitMessage("Removed ${spec.displayName}")
    }

    fun selectOnnxModel(spec: EsrganModelSpec) {
        prefs.setSelectedOnnxModelId(spec.id)
        emitMessage("Active AI model: ${spec.displayName}")
    }

    fun onVideoPicked(uri: Uri) {
        val context = getApplication<Application>()
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        viewModelScope.launch {
            _studioState.value = _studioState.value.copy(isLoadingMetadata = true)
            val info = VideoMetadataExtractor.extract(context, uri)
            if (info == null) {
                _studioState.value = _studioState.value.copy(isLoadingMetadata = false)
                _selectedVideoAmbient.value = null
                emitMessage("Please choose a valid video file.")
            } else {
                _studioState.value = _studioState.value.copy(
                    selectedVideo = info,
                    isLoadingMetadata = false
                )
                val ambient = resolveAmbientColor(info.uriString)
                if (_studioState.value.selectedVideo?.uriString == info.uriString) {
                    _selectedVideoAmbient.value = ambient
                }
            }
        }
    }

    fun clearSelectedVideo() {
        _studioState.value = _studioState.value.copy(selectedVideo = null)
        _selectedVideoAmbient.value = null
    }

    fun setEngine(engine: UpscaleEngine) {
        if (!EclipseRemoteManager.isFlagEnabled(engine.featureFlagKey, true)) {
            emitMessage("${engine.shortLabel} is currently disabled by Eclipse Core.")
            return
        }
        _studioState.value = _studioState.value.copy(engine = engine)
    }

    fun setScale(scale: ScaleFactor) {
        _studioState.value = _studioState.value.copy(scale = scale)
    }

    fun setQuality(quality: BitrateQuality) {
        _studioState.value = _studioState.value.copy(quality = quality)
    }

    fun setProfile(profile: ContentProfile) {
        _studioState.value = _studioState.value.copy(profile = profile)
    }

    fun setCodec(codec: OutputCodec) {
        _studioState.value = _studioState.value.copy(codec = codec)
    }

    // Hero 4-column Liquid Glass quick tile actions
    fun toggle4xBoost() {
        val next = if (_studioState.value.scale == ScaleFactor.X4) ScaleFactor.X2 else ScaleFactor.X4
        setScale(next)
        emitMessage("Scale set to ${next.label}")
    }

    fun toggleHdQuality() {
        val next = if (_studioState.value.quality == BitrateQuality.ULTRA) BitrateQuality.HIGH else BitrateQuality.ULTRA
        setQuality(next)
        emitMessage("Bitrate quality set to ${next.label}")
    }

    fun toggleAiEnhancement() {
        val esrganAllowed = EclipseRemoteManager.isFlagEnabled(EclipseRemoteConfig.FLAG_REALESRGAN_VIDEO_AI, true)
        val fastAllowed = EclipseRemoteManager.isFlagEnabled(EclipseRemoteConfig.FLAG_GPU_FAST_UPSCALE, true)
        val target = if (_studioState.value.engine == UpscaleEngine.REAL_ESRGAN_ONNX && fastAllowed) {
            UpscaleEngine.GPU_FAST_AI
        } else if (esrganAllowed) {
            UpscaleEngine.REAL_ESRGAN_ONNX
        } else if (fastAllowed) {
            UpscaleEngine.GPU_FAST_AI
        } else {
            emitMessage("No on-device AI engine enabled.")
            return
        }
        setEngine(target)
        emitMessage("Engine switched to ${target.shortLabel}")
    }

    fun toggleFastProcessing() {
        val fastAllowed = EclipseRemoteManager.isFlagEnabled(EclipseRemoteConfig.FLAG_GPU_FAST_UPSCALE, true)
        val cloudAllowed = EclipseRemoteManager.isFlagEnabled(EclipseRemoteConfig.FLAG_CLOUD_WORKER, true)
        val target = if (_studioState.value.engine == UpscaleEngine.GPU_FAST_AI && cloudAllowed) {
            UpscaleEngine.CLOUD_WORKER
        } else if (fastAllowed) {
            UpscaleEngine.GPU_FAST_AI
        } else if (cloudAllowed) {
            UpscaleEngine.CLOUD_WORKER
        } else {
            emitMessage("No fast processing engine enabled.")
            return
        }
        setEngine(target)
        emitMessage("Processing mode: ${target.shortLabel}")
    }

    fun addSelectedVideoToQueue(): Boolean {
        val state = _studioState.value
        val video = state.selectedVideo ?: return false
        val maxHeight = EclipseRemoteManager.getIntVar(EclipseRemoteConfig.VAR_MAX_OUTPUT_HEIGHT, 8192)
        val (targetW, targetH) = video.calculateTargetResolution(state.scale, maxHeight, state.codec)

        val effectiveEngine = ensureEnabledEngine(state.engine) ?: run {
            emitMessage("All upscaling engines are currently disabled remotely.")
            return false
        }

        val job = UpscaleJob(
            id = UUID.randomUUID().toString(),
            uriString = video.uriString,
            displayName = video.displayName,
            sourceWidth = video.effectiveWidth,
            sourceHeight = video.effectiveHeight,
            targetWidth = targetW,
            targetHeight = targetH,
            durationMs = video.durationMs,
            sourceSizeBytes = video.sizeBytes,
            engine = effectiveEngine,
            scale = state.scale,
            profile = state.profile,
            codec = state.codec,
            quality = state.quality,
            status = JobStatus.PENDING,
            progress = 0f,
            etaLabel = "Ready to start"
        )

        UpscaleQueueRepository.enqueue(getApplication(), job)
        emitMessage("Added \"${video.displayName}\" to Upscale Queue")
        return true
    }

    fun startJob(jobId: String) {
        val app = getApplication<Application>()
        val job = queueJobs.value.firstOrNull { it.id == jobId } ?: return

        if (job.status == JobStatus.PROCESSING) {
            emitMessage("This job is already processing.")
            return
        }

        val useForegroundService = EclipseRemoteManager.isFlagEnabled(
            EclipseRemoteConfig.FLAG_BACKGROUND_SERVICE,
            true
        )

        if (useForegroundService) {
            val activeAlready = queueJobs.value.any { it.status == JobStatus.PROCESSING }
            if (activeAlready) {
                UpscaleQueueRepository.updateJob(app, jobId) {
                    it.copy(status = JobStatus.PENDING, progress = 0f, etaLabel = "Queued behind active job")
                }
                emitMessage("Job queued to run next in background")
                return
            }
            UpscaleQueueRepository.updateJob(app, jobId) {
                it.copy(status = JobStatus.PENDING, progress = 0f, etaLabel = "Starting background service...")
            }
            runCatching {
                VideoUpscaleForegroundService.startQueue(app, jobId)
                emitMessage("Started \"${job.displayName}\" in background")
            }.onFailure {
                // Graceful fallback if OS restricts starting the service
                startJobInProcess(app, job)
            }
        } else {
            startJobInProcess(app, job)
        }
    }

    private fun startJobInProcess(app: Application, job: UpscaleJob) {
        if (fallbackJobId != null) {
            emitMessage("Another job is currently processing. Wait or cancel it first.")
            return
        }
        fallbackJobId = job.id
        UpscaleQueueRepository.updateJob(app, job.id) {
            it.copy(status = JobStatus.PROCESSING, progress = 0f, etaLabel = "Starting...")
        }

        fallbackJobCoroutine = viewModelScope.launch {
            val result = VideoPipelineOrchestrator.executeJob(
                context = app,
                prefs = prefs,
                job = job
            ) { progress ->
                UpscaleQueueRepository.setActiveProgress(progress)
                val etaStr = buildProgressSummary(progress)
                UpscaleQueueRepository.updateJob(app, job.id) {
                    it.copy(
                        status = JobStatus.PROCESSING,
                        progress = progress.progressFraction.coerceIn(0f, 1f),
                        etaLabel = etaStr
                    )
                }
            }

            fallbackJobId = null
            fallbackJobCoroutine = null
            UpscaleQueueRepository.setActiveProgress(null)

            val outPath = result.outputPath
            if (result.errorMessage == null && !outPath.isNullOrBlank()) {
                val export = MediaStoreExporter.exportToGallery(
                    context = app,
                    sourceFile = File(outPath),
                    desiredDisplayName = job.displayName,
                    scaleLabel = job.scale.label
                )
                if (export.success && export.contentUri != null) {
                    val inRes = if (job.sourceWidth > 0 && job.sourceHeight > 0) {
                        "${job.sourceWidth}×${job.sourceHeight}"
                    } else ""
                    val outRes = if (job.targetWidth > 0 && job.targetHeight > 0) {
                        "${job.targetWidth}×${job.targetHeight}"
                    } else job.scale.label

                    val entry = HistoryEntry(
                        id = job.id,
                        fileName = export.displayFileName.ifBlank { job.displayName },
                        inputResolution = inRes,
                        outputResolution = outRes,
                        scale = job.scale.label,
                        engine = job.engine.shortLabel,
                        fileSizeBytes = export.fileSizeBytes,
                        contentUri = export.contentUri.toString(),
                        createdAtMillis = System.currentTimeMillis()
                    )
                    HistoryRepository.addEntry(app, entry)
                    UpscaleQueueRepository.removeJob(app, job.id)
                    emitMessage("Saved \"${entry.fileName}\" to Movies/UpscaleXPro/")
                } else {
                    val reason = export.errorMessage ?: "Failed to save video to Movies/UpscaleXPro/"
                    UpscaleQueueRepository.updateJob(app, job.id) {
                        it.copy(status = JobStatus.FAILED, progress = 0f, etaLabel = reason)
                    }
                    emitMessage(reason)
                }
            } else {
                val isCancelled = result.errorMessage.equals("Cancelled", ignoreCase = true)
                UpscaleQueueRepository.updateJob(app, job.id) {
                    it.copy(
                        status = if (isCancelled) JobStatus.CANCELLED else JobStatus.FAILED,
                        progress = 0f,
                        etaLabel = result.errorMessage ?: "Failed"
                    )
                }
                emitMessage(result.errorMessage ?: "Upscaling failed")
            }
        }
    }

    fun cancelOrRemoveJob(jobId: String) {
        val app = getApplication<Application>()
        val target = queueJobs.value.firstOrNull { it.id == jobId }
        if (target?.status == JobStatus.PROCESSING) {
            if (fallbackJobId == jobId) {
                VideoPipelineOrchestrator.requestCancel(jobId)
                fallbackJobCoroutine?.cancel()
            } else {
                VideoUpscaleForegroundService.cancelCurrent(app)
            }
            emitMessage("Cancelling active job...")
            return
        }
        UpscaleQueueRepository.removeJob(app, jobId)
        emitMessage("Removed job from queue")
    }

    fun deleteHistoryItem(id: String) {
        HistoryRepository.removeEntry(getApplication(), id, deleteUnderlyingMedia = true)
        emitMessage("Removed video from history")
    }

    fun playHistoryEntry(item: HistoryEntry) {
        val context = getApplication<Application>()
        runCatching {
            val contentUri = resolveShareableUri(context, item.contentUri)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "video/mp4")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            emitMessage("Unable to open video player for this file.")
        }
    }

    fun shareHistoryEntry(item: HistoryEntry) {
        val context = getApplication<Application>()
        runCatching {
            val contentUri = resolveShareableUri(context, item.contentUri)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "video/mp4"
                putExtra(Intent.EXTRA_STREAM, contentUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Share upscaled video").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }.onFailure {
            emitMessage("Unable to share this video.")
        }
    }

    private fun resolveShareableUri(context: Application, uriString: String): Uri {
        val parsed = Uri.parse(uriString)
        return if (parsed.scheme == "file" && parsed.path != null) {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                File(parsed.path!!)
            )
        } else {
            parsed
        }
    }

    private fun buildProgressSummary(p: UpscaleJobProgress): String {
        val parts = mutableListOf<String>()
        parts.add("${(p.progressFraction * 100f).toInt()}%")
        if (p.totalFrames > 0) {
            parts.add("${p.processedFrames}/${p.totalFrames}f")
        }
        if (p.stage.contains("tile", ignoreCase = true)) {
            val tileSuffix = p.stage.substringAfter("•", "").trim()
            if (tileSuffix.isNotEmpty()) parts.add(tileSuffix)
        }
        if (p.fps > 0.1f) {
            parts.add(String.format("%.1f fps", p.fps))
        }
        if (p.etaSeconds > 0L) {
            parts.add("ETA ${NotificationHelper.formatEta(p.etaSeconds)}")
        }
        return if (parts.size == 1 && p.stage.isNotBlank()) p.stage else parts.joinToString(" • ")
    }

    private fun ensureEnabledEngine(preferred: UpscaleEngine): UpscaleEngine? {
        if (EclipseRemoteManager.isFlagEnabled(preferred.featureFlagKey, true)) return preferred
        return UpscaleEngine.entries.firstOrNull {
            EclipseRemoteManager.isFlagEnabled(it.featureFlagKey, true)
        }
    }

    fun emitMessage(msg: String) {
        _events.tryEmit(msg)
    }
}
