package com.example.remote

import org.json.JSONArray
import org.json.JSONObject

data class RemoteBanner(
    val enabled: Boolean = false,
    val title: String = "",
    val message: String = "",
    val ctaLabel: String = "",
    val ctaUrl: String = "",
    val style: String = "info"
)

data class DynamicModule(
    val id: String,
    val title: String,
    val description: String,
    val url: String,
    val enabled: Boolean,
    val badge: String = ""
)

data class EclipseRemoteConfig(
    val appId: String = "upscalexpro",
    val maintenanceMode: Boolean = false,
    val maintenanceMessage: String = "",
    val minVersionCode: Int = 0,
    val updateUrl: String = "",
    val banner: RemoteBanner = RemoteBanner(),
    val featureFlags: Map<String, Boolean> = defaultFeatureFlags(),
    val remoteVars: Map<String, String> = defaultRemoteVars(),
    val dynamicModules: List<DynamicModule> = emptyList(),
    val updatedAtMs: Long = 0L,
    val source: String = "defaults"
) {
    val enabledModules: List<DynamicModule>
        get() = dynamicModules.filter { it.enabled && it.url.startsWith("https://") }

    companion object {
        const val APP_ID = "upscalexpro"

        // Feature Flag keys
        const val FLAG_REALESRGAN_VIDEO_AI = "realesrgan_video_ai_enabled"
        const val FLAG_GPU_FAST_UPSCALE = "gpu_fast_upscale_enabled"
        const val FLAG_CLOUD_WORKER = "cloud_worker_enabled"
        const val FLAG_SPLASH_ANIMATION = "splash_animation_enabled"
        const val FLAG_BACKGROUND_SERVICE = "background_service_enabled"

        // Remote Variable keys
        const val VAR_ESRGAN_X2_URL = "esrgan_x2_onnx_url"
        const val VAR_ESRGAN_X4_URL = "esrgan_x4_onnx_url"
        const val VAR_ESRGAN_ANIME_URL = "esrgan_anime_onnx_url"
        const val VAR_CLOUD_API_URL = "cloud_upscale_api_url"
        const val VAR_HERO_IMAGE_URL = "hero_image_url"
        const val VAR_SPLASH_DURATION_MS = "splash_duration_ms"
        const val VAR_DEFAULT_THEME = "default_theme"
        const val VAR_MAX_OUTPUT_HEIGHT = "max_output_height"
        const val VAR_MAX_OUTPUT_BITRATE_MBPS = "max_output_bitrate_mbps"

        fun defaultFeatureFlags(): Map<String, Boolean> = mapOf(
            FLAG_REALESRGAN_VIDEO_AI to true,
            FLAG_GPU_FAST_UPSCALE to true,
            FLAG_CLOUD_WORKER to true,
            FLAG_SPLASH_ANIMATION to true,
            FLAG_BACKGROUND_SERVICE to true
        )

        fun defaultRemoteVars(): Map<String, String> = mapOf(
            VAR_ESRGAN_X2_URL to "",
            VAR_ESRGAN_X4_URL to "",
            VAR_ESRGAN_ANIME_URL to "",
            VAR_CLOUD_API_URL to "",
            VAR_HERO_IMAGE_URL to "",
            VAR_SPLASH_DURATION_MS to "1200",
            VAR_DEFAULT_THEME to "obsidian_blue",
            VAR_MAX_OUTPUT_HEIGHT to "8192",
            VAR_MAX_OUTPUT_BITRATE_MBPS to "60"
        )

        /**
         * R8-safe manual org.json parser supporting wrapped (`apps.upscalexpro`),
         * keyed (`upscalexpro`), or direct app config JSON schemas.
         */
        fun parseFromRootJson(rawJson: String, source: String, timestampMs: Long): EclipseRemoteConfig? {
            return try {
                val root = JSONObject(rawJson)
                val appObj = extractAppObject(root, APP_ID) ?: return null

                val flags = defaultFeatureFlags().toMutableMap()
                appObj.optJSONObject("featureFlags")?.let { flagsObj ->
                    val keys = flagsObj.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        flags[key] = flagsObj.optBoolean(key, flags[key] ?: false)
                    }
                }
                // Support snake_case alias
                appObj.optJSONObject("feature_flags")?.let { flagsObj ->
                    val keys = flagsObj.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        flags[key] = flagsObj.optBoolean(key, flags[key] ?: false)
                    }
                }

                val vars = defaultRemoteVars().toMutableMap()
                appObj.optJSONObject("remoteVars")?.let { varsObj ->
                    val keys = varsObj.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        if (!varsObj.isNull(key)) {
                            vars[key] = varsObj.opt(key)?.toString() ?: ""
                        }
                    }
                }
                appObj.optJSONObject("remote_vars")?.let { varsObj ->
                    val keys = varsObj.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        if (!varsObj.isNull(key)) {
                            vars[key] = varsObj.opt(key)?.toString() ?: ""
                        }
                    }
                }

                val bannerObj = appObj.optJSONObject("banner")
                val banner = if (bannerObj != null) {
                    RemoteBanner(
                        enabled = bannerObj.optBoolean("enabled", false),
                        title = bannerObj.optString("title", ""),
                        message = bannerObj.optString("message", ""),
                        ctaLabel = bannerObj.optString("ctaLabel", bannerObj.optString("cta_label", "")),
                        ctaUrl = bannerObj.optString("ctaUrl", bannerObj.optString("cta_url", "")),
                        style = bannerObj.optString("style", "info")
                    )
                } else {
                    RemoteBanner()
                }

                val modules = mutableListOf<DynamicModule>()
                val modulesArray: JSONArray? = appObj.optJSONArray("dynamicModules")
                    ?: appObj.optJSONArray("dynamic_modules")
                if (modulesArray != null) {
                    for (i in 0 until modulesArray.length()) {
                        val m = modulesArray.optJSONObject(i) ?: continue
                        val id = m.optString("id", "module_$i")
                        val title = m.optString("title", "").trim()
                        val url = m.optString("url", "").trim()
                        if (title.isNotEmpty() && url.isNotEmpty()) {
                            modules.add(
                                DynamicModule(
                                    id = id,
                                    title = title,
                                    description = m.optString("description", ""),
                                    url = url,
                                    enabled = m.optBoolean("enabled", true),
                                    badge = m.optString("badge", "")
                                )
                            )
                        }
                    }
                }

                EclipseRemoteConfig(
                    appId = APP_ID,
                    maintenanceMode = appObj.optBoolean(
                        "maintenanceMode",
                        appObj.optBoolean("maintenance_mode", false)
                    ),
                    maintenanceMessage = appObj.optString(
                        "maintenanceMessage",
                        appObj.optString("maintenance_message", "")
                    ),
                    minVersionCode = appObj.optInt(
                        "minVersionCode",
                        appObj.optInt("min_version_code", 0)
                    ),
                    updateUrl = appObj.optString(
                        "updateUrl",
                        appObj.optString("update_url", DEFAULT_RELEASES_URL)
                    ),
                    banner = banner,
                    featureFlags = flags,
                    remoteVars = vars,
                    dynamicModules = modules,
                    updatedAtMs = timestampMs,
                    source = source
                )
            } catch (_: Throwable) {
                null
            }
        }

        private fun extractAppObject(root: JSONObject, appId: String): JSONObject? {
            // Case 1: { "apps": { "upscalexpro": { ... } } }
            root.optJSONObject("apps")?.let { appsObj ->
                appsObj.optJSONObject(appId)?.let { return it }
            }
            // Case 2: { "upscalexpro": { ... } }
            root.optJSONObject(appId)?.let { return it }
            // Case 3: { "apps": [ { "appId": "upscalexpro", ... } ] }
            root.optJSONArray("apps")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val id = item.optString("appId", item.optString("app_id", item.optString("id", "")))
                    if (id.equals(appId, ignoreCase = true)) return item
                }
            }
            // Case 4: Direct app object matching appId
            val rootId = root.optString("appId", root.optString("app_id", ""))
            if (rootId.equals(appId, ignoreCase = true)) return root
            return null
        }

        const val DEFAULT_RELEASES_URL =
            "https://github.com/eclipse-lab-dev/Upscale-X-Pro/releases/latest"
    }
}
