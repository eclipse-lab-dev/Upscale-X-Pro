package com.example.remote

import com.example.BuildConfig
import com.example.data.AppPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

enum class EclipseSyncStatus {
    IDLE,
    SYNCING,
    SYNCED,
    CACHED,
    OFFLINE
}

/**
 * Manages Eclipse Core configuration for `upscalexpro` from `eclipse-lab-dev/Hikari-Deck`.
 * Loads cached JSON immediately on startup, then refreshes asynchronously with request deduplication.
 */
object EclipseRemoteManager {

    const val APP_ID = EclipseRemoteConfig.APP_ID

    private const val PRIMARY_API_URL =
        "https://api.github.com/repos/eclipse-lab-dev/Hikari-Deck/contents/remote-control/apps-config.json"
    private const val FALLBACK_RAW_URL =
        "https://raw.githubusercontent.com/eclipse-lab-dev/Hikari-Deck/main/remote-control/apps-config.json"
    private const val USER_AGENT = "UpscaleXPro-Android"
    private const val RESUME_THROTTLE_MS = 10L * 60L * 1000L // 10 minutes

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshMutex = Mutex()

    @Volatile
    private var appPrefs: AppPreferences? = null

    private val _config = MutableStateFlow(EclipseRemoteConfig())
    val config: StateFlow<EclipseRemoteConfig> = _config.asStateFlow()

    private val _syncStatus = MutableStateFlow(EclipseSyncStatus.IDLE)
    val syncStatus: StateFlow<EclipseSyncStatus> = _syncStatus.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    fun init(prefs: AppPreferences) {
        appPrefs = prefs
        val cachedJson = prefs.getCachedEclipseConfig()
        val cachedTs = prefs.getEclipseLastRefreshMs()
        if (!cachedJson.isNullOrBlank()) {
            val parsed = EclipseRemoteConfig.parseFromRootJson(cachedJson, "cache", cachedTs)
            if (parsed != null) {
                _config.value = parsed
                _syncStatus.value = EclipseSyncStatus.CACHED
                prefs.applyRemoteDefaultThemeIfUnset(
                    parsed.remoteVars[EclipseRemoteConfig.VAR_DEFAULT_THEME].orEmpty()
                )
            }
        }
        refreshAsync(force = true)
    }

    fun refreshOnResumeIfStale() {
        val prefs = appPrefs ?: return
        val elapsed = System.currentTimeMillis() - prefs.getEclipseLastRefreshMs()
        if (elapsed >= RESUME_THROTTLE_MS) {
            refreshAsync(force = false)
        }
    }

    fun refreshAsync(force: Boolean = true, onComplete: ((Boolean) -> Unit)? = null) {
        scope.launch {
            val ok = refreshInternal(force)
            if (onComplete != null) {
                withContext(Dispatchers.Main) {
                    onComplete(ok)
                }
            }
        }
    }

    private suspend fun refreshInternal(force: Boolean): Boolean {
        val prefs = appPrefs ?: return false
        if (!refreshMutex.tryLock()) {
            return false // Deduplicate concurrent refreshes
        }
        return try {
            if (!force) {
                val elapsed = System.currentTimeMillis() - prefs.getEclipseLastRefreshMs()
                if (elapsed < RESUME_THROTTLE_MS) return false
            }

            _syncStatus.value = EclipseSyncStatus.SYNCING
            _lastError.value = null

            val now = System.currentTimeMillis()

            // 1. Primary: GitHub Contents API (raw JSON)
            val primaryBody = fetchUrl(
                url = PRIMARY_API_URL,
                headers = mapOf(
                    "Accept" to "application/vnd.github.raw+json",
                    "Cache-Control" to "no-cache",
                    "User-Agent" to USER_AGENT
                )
            )
            if (!primaryBody.isNullOrBlank()) {
                val parsed = EclipseRemoteConfig.parseFromRootJson(primaryBody, "github_api", now)
                if (parsed != null) {
                    applyConfig(prefs, primaryBody, parsed, now)
                    return true
                }
            }

            // 2. Fallback: raw.githubusercontent.com with cache-busting timestamp
            val fallbackBody = fetchUrl(
                url = "$FALLBACK_RAW_URL?t=$now",
                headers = mapOf(
                    "Cache-Control" to "no-cache",
                    "User-Agent" to USER_AGENT
                )
            )
            if (!fallbackBody.isNullOrBlank()) {
                val parsed = EclipseRemoteConfig.parseFromRootJson(fallbackBody, "github_raw", now)
                if (parsed != null) {
                    applyConfig(prefs, fallbackBody, parsed, now)
                    return true
                }
            }

            // 3. Offline cache fallback
            val hasCache = !prefs.getCachedEclipseConfig().isNullOrBlank()
            _syncStatus.value = if (hasCache) EclipseSyncStatus.CACHED else EclipseSyncStatus.OFFLINE
            _lastError.value = if (hasCache) {
                "Using cached configuration (remote unreachable)"
            } else {
                "Remote config unavailable; using built-in defaults"
            }
            false
        } catch (t: Throwable) {
            _syncStatus.value = if (!prefs.getCachedEclipseConfig().isNullOrBlank()) {
                EclipseSyncStatus.CACHED
            } else {
                EclipseSyncStatus.OFFLINE
            }
            _lastError.value = t.localizedMessage ?: "Sync error"
            false
        } finally {
            refreshMutex.unlock()
        }
    }

    private fun applyConfig(
        prefs: AppPreferences,
        rawJson: String,
        parsed: EclipseRemoteConfig,
        timestampMs: Long
    ) {
        prefs.saveCachedEclipseConfig(rawJson, timestampMs)
        _config.value = parsed
        _syncStatus.value = EclipseSyncStatus.SYNCED
        _lastError.value = null
        prefs.applyRemoteDefaultThemeIfUnset(
            parsed.remoteVars[EclipseRemoteConfig.VAR_DEFAULT_THEME].orEmpty()
        )
    }

    private fun fetchUrl(url: String, headers: Map<String, String>): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 7000
                readTimeout = 9000
                requestMethod = "GET"
                useCaches = false
                instanceFollowRedirects = true
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            if (conn.responseCode == HttpURLConnection.HTTP_OK) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    // Convenience getters used across the app
    fun isFlagEnabled(key: String, default: Boolean = true): Boolean {
        return _config.value.featureFlags[key] ?: default
    }

    fun getVar(key: String, default: String = ""): String {
        val value = _config.value.remoteVars[key]
        return if (value.isNullOrBlank()) default else value
    }

    fun getIntVar(key: String, default: Int): Int {
        return _config.value.remoteVars[key]?.trim()?.toIntOrNull() ?: default
    }

    fun getLongVar(key: String, default: Long): Long {
        return _config.value.remoteVars[key]?.trim()?.toLongOrNull() ?: default
    }

    fun isForceUpdateRequired(currentVersionCode: Int = BuildConfig.VERSION_CODE): Boolean {
        val minRequired = _config.value.minVersionCode
        return minRequired > 0 && currentVersionCode < minRequired
    }

    fun hasEnabledDynamicModules(): Boolean = _config.value.enabledModules.isNotEmpty()
}
