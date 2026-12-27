package com.example.data

import android.content.Context
import com.example.engine.UpscaleJobProgress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Shared singleton queue repository keeping UpscaleViewModel/QueueScreen
 * and VideoUpscaleForegroundService 100% synchronized in real time.
 */
object UpscaleQueueRepository {

    @Volatile
    private var prefs: AppPreferences? = null

    private val _jobs = MutableStateFlow<List<UpscaleJob>>(emptyList())
    val jobs: StateFlow<List<UpscaleJob>> = _jobs.asStateFlow()

    private val _activeProgress = MutableStateFlow<UpscaleJobProgress?>(null)
    val activeProgress: StateFlow<UpscaleJobProgress?> = _activeProgress.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val ap = AppPreferences(context.applicationContext)
        prefs = ap
        _jobs.value = UpscaleJob.listFromJson(ap.getQueueJson())
    }

    fun getPrefs(context: Context): AppPreferences {
        init(context)
        return prefs!!
    }

    fun enqueue(context: Context, job: UpscaleJob) {
        init(context)
        _jobs.update { current ->
            val updated = listOf(job) + current
            prefs?.saveQueueJson(UpscaleJob.listToJson(updated))
            updated
        }
    }

    fun updateJob(context: Context, jobId: String, transform: (UpscaleJob) -> UpscaleJob) {
        init(context)
        _jobs.update { current ->
            val updated = current.map { if (it.id == jobId) transform(it) else it }
            prefs?.saveQueueJson(UpscaleJob.listToJson(updated))
            updated
        }
    }

    fun removeJob(context: Context, jobId: String) {
        init(context)
        _jobs.update { current ->
            val updated = current.filterNot { it.id == jobId }
            prefs?.saveQueueJson(UpscaleJob.listToJson(updated))
            updated
        }
    }

    fun nextPendingJob(prioritizedJobId: String? = null): UpscaleJob? {
        val current = _jobs.value
        if (!prioritizedJobId.isNullOrBlank()) {
            current.firstOrNull {
                it.id == prioritizedJobId &&
                    it.status != JobStatus.PROCESSING
            }?.let { return it }
        }
        return current.firstOrNull { it.status == JobStatus.PENDING }
    }

    fun setActiveProgress(progress: UpscaleJobProgress?) {
        _activeProgress.value = progress
    }

    fun clearStaleProcessingStates(context: Context) {
        init(context)
        _jobs.update { current ->
            val updated = current.map {
                if (it.status == JobStatus.PROCESSING) {
                    it.copy(status = JobStatus.PENDING, progress = 0f, etaLabel = "Ready to resume")
                } else {
                    it
                }
            }
            prefs?.saveQueueJson(UpscaleJob.listToJson(updated))
            updated
        }
    }
}
