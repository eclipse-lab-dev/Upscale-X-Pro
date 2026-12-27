package com.example.data

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.remote.EclipseRemoteConfig
import com.example.remote.EclipseRemoteManager
import com.example.ui.theme.UpscaleThemeMode
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

data class StudioConfigState(
    val selectedVideo: SelectedVideoInfo? = null,
    val isLoadingMetadata: Boolean = false,
    val engine: UpscaleEngine = UpscaleEngine.REAL_ESRGAN_ONNX,
    val scale: ScaleFactor = ScaleFactor.X4,
    val quality: BitrateQuality = BitrateQuality.ULTRA,
    val profile: ContentProfile = ContentProfile.LIVE_ACTION,
    val codec: OutputCodec = OutputCodec.H265
)

class UpscaleViewModel(application: Application) : AndroidViewModel(application) {

    val prefs = AppPreferences(application)

    private val _studioState = MutableStateFlow(StudioConfigState())
    val studioState: StateFlow<StudioConfigState> = _studioState.asStateFlow()

    private val _queueJobs = MutableStateFlow(UpscaleJob.listFromJson(prefs.getQueueJson()))
    val queueJobs: StateFlow<List<UpscaleJob>> = _queueJobs.asStateFlow()

    private val _historyVideos = MutableStateFlow(CompletedVideo.listFromJson(prefs.getHistoryJson()))
    val historyVideos: StateFlow<List<CompletedVideo>> = _historyVideos.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    val themeMode: StateFlow<UpscaleThemeMode> = prefs.themeMode
    val reduceMotion: StateFlow<Boolean> = prefs.reduceMotion
    val appOpenAnimation: StateFlow<Boolean> = prefs.appOpenAnimation
    val cloudWorkerUrl: StateFlow<String> = prefs.cloudWorkerUrl
    val cloudWorkerToken: StateFlow<String> = prefs.cloudWorkerToken

    fun setThemeMode(mode: UpscaleThemeMode) = prefs.setThemeMode(mode)
    fun setReduceMotion(enabled: Boolean) = prefs.setReduceMotion(enabled)
    fun setAppOpenAnimation(enabled: Boolean) = prefs.setAppOpenAnimation(enabled)
    fun setCloudWorkerConfig(url: String, token: String) {
        prefs.setCloudWorkerConfig(url, token)
        emitMessage("Cloud Worker settings saved")
    }

    fun onVideoPicked(uri: Uri) {
        val context = getApplication<Application>()
        // Persist read access where supported by the document provider
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        viewModelScope.launch {
            _studioState.value = _studioState.value.copy(isLoadingMetadata = true)
            val info = VideoMetadataHelper.extract(context, uri)
            if (info == null) {
                _studioState.value = _studioState.value.copy(isLoadingMetadata = false)
                emitMessage("Please choose a valid video file.")
            } else {
                _studioState.value = _studioState.value.copy(
                    selectedVideo = info,
                    isLoadingMetadata = false
                )
            }
        }
    }

    fun clearSelectedVideo() {
        _studioState.value = _studioState.value.copy(selectedVideo = null)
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
        val maxHeight = EclipseRemoteManager.getIntVar(EclipseRemoteConfig.VAR_MAX_OUTPUT_HEIGHT, 4320)
        val (targetW, targetH) = video.calculateTargetResolution(state.scale, maxHeight)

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
            etaLabel = "Queued — ready for processing engine"
        )

        val updated = listOf(job) + _queueJobs.value
        _queueJobs.value = updated
        prefs.saveQueueJson(UpscaleJob.listToJson(updated))
        emitMessage("Added \"${video.displayName}\" to Upscale Queue")
        return true
    }

    fun cancelOrRemoveJob(jobId: String) {
        val updated = _queueJobs.value.filterNot { it.id == jobId }
        _queueJobs.value = updated
        prefs.saveQueueJson(UpscaleJob.listToJson(updated))
        emitMessage("Removed job from queue")
    }

    fun deleteHistoryItem(id: String) {
        val updated = _historyVideos.value.filterNot { it.id == id }
        _historyVideos.value = updated
        prefs.saveHistoryJson(CompletedVideo.listToJson(updated))
        emitMessage("Removed video from history")
    }

    fun playCompletedVideo(item: CompletedVideo) {
        val context = getApplication<Application>()
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(item.outputUriString), "video/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            emitMessage("Unable to open video player for this file.")
        }
    }

    fun shareCompletedVideo(item: CompletedVideo) {
        val context = getApplication<Application>()
        runCatching {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "video/*"
                putExtra(Intent.EXTRA_STREAM, Uri.parse(item.outputUriString))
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
