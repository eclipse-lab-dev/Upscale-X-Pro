package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.ui.theme.UpscaleThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight SharedPreferences persistence for UpscaleX Pro settings,
 * Eclipse Core offline cache, update throttling, and job/history metadata.
 */
class AppPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(loadThemeMode())
    val themeMode: StateFlow<UpscaleThemeMode> = _themeMode.asStateFlow()

    private val _reduceMotion = MutableStateFlow(prefs.getBoolean(KEY_REDUCE_MOTION, false))
    val reduceMotion: StateFlow<Boolean> = _reduceMotion.asStateFlow()

    private val _appOpenAnimation = MutableStateFlow(prefs.getBoolean(KEY_APP_OPEN_ANIMATION, true))
    val appOpenAnimation: StateFlow<Boolean> = _appOpenAnimation.asStateFlow()

    private val _cloudWorkerUrl = MutableStateFlow(prefs.getString(KEY_CLOUD_WORKER_URL, "") ?: "")
    val cloudWorkerUrl: StateFlow<String> = _cloudWorkerUrl.asStateFlow()

    private val _cloudWorkerToken = MutableStateFlow(prefs.getString(KEY_CLOUD_WORKER_TOKEN, "") ?: "")
    val cloudWorkerToken: StateFlow<String> = _cloudWorkerToken.asStateFlow()

    private val _selectedOnnxModelId = MutableStateFlow(
        prefs.getString(KEY_SELECTED_ONNX_MODEL_ID, DEFAULT_ONNX_MODEL_ID) ?: DEFAULT_ONNX_MODEL_ID
    )
    val selectedOnnxModelId: StateFlow<String> = _selectedOnnxModelId.asStateFlow()

    fun hasUserSelectedTheme(): Boolean = prefs.contains(KEY_THEME_MODE)

    private fun loadThemeMode(): UpscaleThemeMode {
        val raw = prefs.getString(KEY_THEME_MODE, UpscaleThemeMode.OBSIDIAN_BLUE.storageKey)
        return UpscaleThemeMode.fromKey(raw)
    }

    fun setThemeMode(mode: UpscaleThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.storageKey).apply()
        _themeMode.value = mode
    }

    fun applyRemoteDefaultThemeIfUnset(remoteDefaultKey: String) {
        if (!hasUserSelectedTheme() && remoteDefaultKey.isNotBlank()) {
            val mode = UpscaleThemeMode.fromKey(remoteDefaultKey)
            _themeMode.value = mode
        }
    }

    fun setReduceMotion(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REDUCE_MOTION, enabled).apply()
        _reduceMotion.value = enabled
    }

    fun setAppOpenAnimation(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_APP_OPEN_ANIMATION, enabled).apply()
        _appOpenAnimation.value = enabled
    }

    fun setCloudWorkerConfig(url: String, token: String) {
        val cleanUrl = url.trim()
        val cleanToken = token.trim()
        prefs.edit()
            .putString(KEY_CLOUD_WORKER_URL, cleanUrl)
            .putString(KEY_CLOUD_WORKER_TOKEN, cleanToken)
            .apply()
        _cloudWorkerUrl.value = cleanUrl
        _cloudWorkerToken.value = cleanToken
    }

    fun setSelectedOnnxModelId(modelId: String) {
        val clean = modelId.trim().ifBlank { DEFAULT_ONNX_MODEL_ID }
        prefs.edit().putString(KEY_SELECTED_ONNX_MODEL_ID, clean).apply()
        _selectedOnnxModelId.value = clean
    }

    // Eclipse Core cache helpers
    fun getCachedEclipseConfig(): String? = prefs.getString(KEY_ECLIPSE_CONFIG_JSON, null)

    fun saveCachedEclipseConfig(json: String, timestampMs: Long) {
        prefs.edit()
            .putString(KEY_ECLIPSE_CONFIG_JSON, json)
            .putLong(KEY_ECLIPSE_LAST_REFRESH_MS, timestampMs)
            .apply()
    }

    fun getEclipseLastRefreshMs(): Long = prefs.getLong(KEY_ECLIPSE_LAST_REFRESH_MS, 0L)

    // Updater throttle helpers
    fun getUpdateLastCheckMs(): Long = prefs.getLong(KEY_UPDATE_LAST_CHECK_MS, 0L)

    fun saveUpdateLastCheckMs(timestampMs: Long) {
        prefs.edit().putLong(KEY_UPDATE_LAST_CHECK_MS, timestampMs).apply()
    }

    // Queue & History JSON persistence helpers (R8-safe via org.json)
    fun getQueueJson(): String? = prefs.getString(KEY_QUEUE_JSON, null)
    fun saveQueueJson(json: String) {
        prefs.edit().putString(KEY_QUEUE_JSON, json).apply()
    }

    fun getHistoryJson(): String? = prefs.getString(KEY_HISTORY_JSON, null)
    fun saveHistoryJson(json: String) {
        prefs.edit().putString(KEY_HISTORY_JSON, json).apply()
    }

    companion object {
        private const val PREFS_NAME = "upscalex_pro_prefs"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_REDUCE_MOTION = "reduce_motion"
        private const val KEY_APP_OPEN_ANIMATION = "app_open_animation"
        private const val KEY_CLOUD_WORKER_URL = "cloud_worker_url"
        private const val KEY_CLOUD_WORKER_TOKEN = "cloud_worker_token"
        private const val KEY_ECLIPSE_CONFIG_JSON = "eclipse_config_json"
        private const val KEY_ECLIPSE_LAST_REFRESH_MS = "eclipse_last_refresh_ms"
        private const val KEY_UPDATE_LAST_CHECK_MS = "update_last_check_ms"
        private const val KEY_QUEUE_JSON = "upscale_queue_json"
        private const val KEY_HISTORY_JSON = "upscale_history_json"
        private const val KEY_SELECTED_ONNX_MODEL_ID = "selected_onnx_model_id"
        const val DEFAULT_ONNX_MODEL_ID = "esrgan_anime_x4"
    }
}
