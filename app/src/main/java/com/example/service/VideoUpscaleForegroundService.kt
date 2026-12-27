package com.example.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.data.FormatUtils
import com.example.data.JobStatus
import com.example.data.UpscaleJob
import com.example.data.UpscaleQueueRepository
import com.example.data.prefs.HistoryEntry
import com.example.data.prefs.HistoryRepository
import com.example.data.storage.MediaStoreExporter
import com.example.engine.UpscaleJobProgress
import com.example.engine.VideoPipelineOrchestrator
import com.example.remote.EclipseRemoteConfig
import com.example.remote.EclipseRemoteManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Dedicated Foreground Service (`dataSync`) executing queued video upscaling jobs sequentially
 * via [VideoPipelineOrchestrator], keeping progress synchronized via [UpscaleQueueRepository],
 * holding a PARTIAL_WAKE_LOCK strictly during active encoding, and exporting finished MP4s
 * to `Movies/UpscaleXPro/` via [MediaStoreExporter].
 */
class VideoUpscaleForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var workerJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    @Volatile
    private var currentJobId: String? = null
    private val cancelAllRequested = AtomicBoolean(false)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        UpscaleQueueRepository.init(this)
        HistoryRepository.init(this)
        NotificationHelper.ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START_QUEUE
        val requestedJobId = intent?.getStringExtra(EXTRA_JOB_ID)

        when (action) {
            ACTION_CANCEL_CURRENT -> {
                currentJobId?.let { VideoPipelineOrchestrator.requestCancel(it) }
                return START_NOT_STICKY
            }

            ACTION_CANCEL_ALL -> {
                cancelAllRequested.set(true)
                currentJobId?.let { VideoPipelineOrchestrator.requestCancel(it) }
                workerJob?.cancel()
                stopForegroundCleanly()
                return START_NOT_STICKY
            }

            ACTION_START_QUEUE -> {
                if (!EclipseRemoteManager.isFlagEnabled(EclipseRemoteConfig.FLAG_BACKGROUND_SERVICE, true)) {
                    stopSelf()
                    return START_NOT_STICKY
                }

                // Promote immediately to Foreground Service (mandatory within 5s on Android 8+)
                val initialNotif = NotificationHelper.buildProgressNotification(
                    context = this,
                    videoTitle = "Preparing video queue...",
                    engineAndScaleLabel = "UpscaleX Pro",
                    progressPercent = 0,
                    processedFrames = 0,
                    totalFrames = 0,
                    etaSeconds = -1L,
                    stageLabel = "Starting..."
                )
                startForegroundCompat(initialNotif)

                if (workerJob?.isActive != true) {
                    cancelAllRequested.set(false)
                    workerJob = serviceScope.launch {
                        processQueueLoop(requestedJobId)
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun processQueueLoop(firstJobId: String?) {
        var prioritizedId = firstJobId
        val prefs = UpscaleQueueRepository.getPrefs(this)

        try {
            acquireWakeLock()

            while (!cancelAllRequested.get()) {
                val job = UpscaleQueueRepository.nextPendingJob(prioritizedId)
                    ?: break
                prioritizedId = null
                currentJobId = job.id

                val engineAndScale = "${job.scale.label} ${job.engine.shortLabel}"
                UpscaleQueueRepository.updateJob(this, job.id) {
                    it.copy(status = JobStatus.PROCESSING, progress = 0f, etaLabel = "Starting...")
                }

                var lastNotifMs = 0L
                val result = VideoPipelineOrchestrator.executeJob(
                    context = this,
                    prefs = prefs,
                    job = job
                ) { progress ->
                    UpscaleQueueRepository.setActiveProgress(progress)
                    val summary = formatQueueSummary(progress)
                    UpscaleQueueRepository.updateJob(this, job.id) {
                        it.copy(
                            status = JobStatus.PROCESSING,
                            progress = progress.progressFraction.coerceIn(0f, 1f),
                            etaLabel = summary
                        )
                    }

                    val now = System.currentTimeMillis()
                    if (now - lastNotifMs >= 450L || progress.progressFraction >= 0.99f) {
                        lastNotifMs = now
                        val notif = NotificationHelper.buildProgressNotification(
                            context = this,
                            videoTitle = job.displayName,
                            engineAndScaleLabel = engineAndScale,
                            progressPercent = (progress.progressFraction * 100f).toInt(),
                            processedFrames = progress.processedFrames,
                            totalFrames = progress.totalFrames,
                            etaSeconds = progress.etaSeconds,
                            stageLabel = progress.stage
                        )
                        NotificationHelper.updateProgressNotification(this, notif)
                    }
                }

                val outPath = result.outputPath
                if (result.errorMessage == null && !outPath.isNullOrBlank()) {
                    val export = MediaStoreExporter.exportToGallery(
                        context = this,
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
                        HistoryRepository.addEntry(this, entry)
                        UpscaleQueueRepository.removeJob(this, job.id)

                        NotificationHelper.showCompletionNotification(
                            context = this,
                            jobId = job.id,
                            videoTitle = job.displayName,
                            resolutionBadge = entry.compactTransitionBadge(),
                            fileSizeBytes = export.fileSizeBytes
                        )
                    } else {
                        val reason = export.errorMessage ?: "Failed to save video to Movies/UpscaleXPro/"
                        UpscaleQueueRepository.updateJob(this, job.id) {
                            it.copy(status = JobStatus.FAILED, progress = 0f, etaLabel = reason)
                        }
                        NotificationHelper.showErrorNotification(this, job.id, job.displayName, reason)
                    }
                } else {
                    val isCancelled = result.errorMessage.equals("Cancelled", ignoreCase = true)
                    val reason = result.errorMessage ?: "Upscaling failed"
                    UpscaleQueueRepository.updateJob(this, job.id) {
                        it.copy(
                            status = if (isCancelled) JobStatus.CANCELLED else JobStatus.FAILED,
                            progress = 0f,
                            etaLabel = reason
                        )
                    }
                    if (!isCancelled) {
                        NotificationHelper.showErrorNotification(this, job.id, job.displayName, reason)
                    }
                }

                UpscaleQueueRepository.setActiveProgress(null)
                currentJobId = null
            }
        } finally {
            currentJobId = null
            UpscaleQueueRepository.setActiveProgress(null)
            releaseWakeLock()
            stopForegroundCleanly()
        }
    }

    private fun startForegroundCompat(notification: android.app.Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NotificationHelper.PROGRESS_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NotificationHelper.PROGRESS_NOTIFICATION_ID, notification)
        }
    }

    private fun stopForegroundCleanly() {
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        stopSelf()
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG).apply {
            setReferenceCounted(false)
            // Bounded safety timeout (3 hours max per continuous queue run)
            acquire(3L * 60L * 60L * 1000L)
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
        wakeLock = null
    }

    private fun formatQueueSummary(p: UpscaleJobProgress): String {
        val parts = mutableListOf<String>()
        parts.add("${(p.progressFraction * 100f).toInt()}%")
        if (p.totalFrames > 0) parts.add("${p.processedFrames}/${p.totalFrames}f")
        if (p.stage.contains("tile", ignoreCase = true)) {
            val tileSuffix = p.stage.substringAfter("•", "").trim()
            if (tileSuffix.isNotEmpty()) parts.add(tileSuffix)
        }
        if (p.fps > 0.1f) parts.add("%.1f fps".format(p.fps))
        if (p.etaSeconds > 0L) parts.add("ETA ${NotificationHelper.formatEta(p.etaSeconds)}")
        return if (parts.size == 1 && p.stage.isNotBlank()) p.stage else parts.joinToString(" • ")
    }

    override fun onDestroy() {
        currentJobId?.let { VideoPipelineOrchestrator.requestCancel(it) }
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START_QUEUE = "upscale.x.pro.action.START_QUEUE"
        const val ACTION_CANCEL_CURRENT = "upscale.x.pro.action.CANCEL_CURRENT"
        const val ACTION_CANCEL_ALL = "upscale.x.pro.action.CANCEL_ALL"
        const val EXTRA_JOB_ID = "extra_job_id"
        private const val WAKE_LOCK_TAG = "UpscaleXPro::VideoUpscaleWakeLock"

        fun startQueue(context: Context, jobId: String? = null) {
            val intent = Intent(context, VideoUpscaleForegroundService::class.java).apply {
                action = ACTION_START_QUEUE
                if (!jobId.isNullOrBlank()) putExtra(EXTRA_JOB_ID, jobId)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun cancelCurrent(context: Context) {
            val intent = Intent(context, VideoUpscaleForegroundService::class.java).apply {
                action = ACTION_CANCEL_CURRENT
            }
            runCatching { context.startService(intent) }
        }

        fun cancelAll(context: Context) {
            val intent = Intent(context, VideoUpscaleForegroundService::class.java).apply {
                action = ACTION_CANCEL_ALL
            }
            runCatching { context.startService(intent) }
        }
    }
}
