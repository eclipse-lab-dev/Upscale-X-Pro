package com.example.updater

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.data.AppPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class UpdateInfo(
    val latestVersionName: String,
    val latestVersionCode: Int,
    val apkUrl: String,
    val releaseNotes: List<String>,
    val releasePageUrl: String
)

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data class UpToDate(val currentVersion: String) : UpdateUiState
    data class Available(val info: UpdateInfo) : UpdateUiState
    data class Downloading(
        val info: UpdateInfo,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : UpdateUiState {
        val progress: Float
            get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else -1f
    }
    data class ReadyToInstall(
        val info: UpdateInfo,
        val apkFile: File,
        val needsUnknownSourcesPermission: Boolean
    ) : UpdateUiState
    data class InstallerLaunched(val info: UpdateInfo, val apkFile: File) : UpdateUiState
    data class Error(
        val message: String,
        val info: UpdateInfo? = null,
        val canRetryDownload: Boolean = false
    ) : UpdateUiState
}

/**
 * Root-level sideload APK updater for `eclipse-lab-dev/Upscale-X-Pro`.
 * Checks `remote.json` via GitHub Contents API → raw GitHub → GitHub Releases API latest.
 */
object AppUpdateChecker {

    private const val PRIMARY_REMOTE_JSON_API =
        "https://api.github.com/repos/eclipse-lab-dev/Upscale-X-Pro/contents/remote.json"
    private const val FALLBACK_REMOTE_JSON_RAW =
        "https://raw.githubusercontent.com/eclipse-lab-dev/Upscale-X-Pro/main/remote.json"
    private const val FALLBACK_LATEST_RELEASE_API =
        "https://api.github.com/repos/eclipse-lab-dev/Upscale-X-Pro/releases/latest"
    private const val USER_AGENT = "UpscaleXPro-Android"
    private const val MIN_APK_BYTES = 1L * 1024L * 1024L // 1 MB sanity floor
    private const val RESUME_THROTTLE_MS = 10L * 60L * 1000L // 10 minutes
    private const val MAX_REDIRECTS = 8

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeCheckJob: Job? = null
    private var activeDownloadJob: Job? = null

    private val _state = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    private val _showSheet = MutableStateFlow(false)
    val showSheet: StateFlow<Boolean> = _showSheet.asStateFlow()

    fun checkOnResumeIfStale(prefs: AppPreferences) {
        val elapsed = System.currentTimeMillis() - prefs.getUpdateLastCheckMs()
        if (elapsed >= RESUME_THROTTLE_MS) {
            checkForUpdates(prefs, manual = false)
        }
    }

    fun checkForUpdates(prefs: AppPreferences, manual: Boolean) {
        if (activeDownloadJob?.isActive == true) {
            if (manual) _showSheet.value = true
            return
        }
        if (activeCheckJob?.isActive == true) return

        activeCheckJob = scope.launch {
            if (manual) {
                _state.value = UpdateUiState.Checking
                _showSheet.value = true
            }
            val now = System.currentTimeMillis()
            val update = fetchLatestUpdateInfo()
            prefs.saveUpdateLastCheckMs(now)

            if (update == null) {
                if (manual) {
                    _state.value = UpdateUiState.Error(
                        message = "Could not reach update server. Check your internet connection and try again."
                    )
                }
                return@launch
            }

            if (update.latestVersionCode > BuildConfig.VERSION_CODE && update.apkUrl.startsWith("https://")) {
                _state.value = UpdateUiState.Available(update)
                _showSheet.value = true
            } else {
                if (manual) {
                    _state.value = UpdateUiState.UpToDate(BuildConfig.VERSION_NAME)
                } else {
                    _state.value = UpdateUiState.Idle
                }
            }
        }
    }

    fun startDownload(context: Context, info: UpdateInfo) {
        if (activeDownloadJob?.isActive == true) return
        val appContext = context.applicationContext
        _showSheet.value = true

        activeDownloadJob = scope.launch {
            val updatesDir = File(appContext.cacheDir, "updates").apply { mkdirs() }
            val tempFile = File(updatesDir, "update.apk.part")
            val apkFile = File(updatesDir, "update.apk")

            try {
                if (tempFile.exists()) tempFile.delete()
                if (apkFile.exists()) apkFile.delete()

                _state.value = UpdateUiState.Downloading(info, 0L, 0L)

                val conn = openConnectionFollowingRedirects(info.apkUrl)
                try {
                    val code = conn.responseCode
                    if (code != HttpURLConnection.HTTP_OK) {
                        _state.value = UpdateUiState.Error(
                            message = "Download failed (HTTP $code). Please retry later.",
                            info = info,
                            canRetryDownload = true
                        )
                        return@launch
                    }

                    val totalBytes = conn.contentLengthLong.coerceAtLeast(0L)
                    var downloaded = 0L
                    var lastEmitMs = 0L

                    BufferedInputStream(conn.inputStream).use { input ->
                        FileOutputStream(tempFile).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (now - lastEmitMs >= 120L || (totalBytes > 0L && downloaded >= totalBytes)) {
                                    lastEmitMs = now
                                    _state.value = UpdateUiState.Downloading(info, downloaded, totalBytes)
                                }
                            }
                            output.flush()
                        }
                    }

                    if (downloaded <= MIN_APK_BYTES) {
                        tempFile.delete()
                        _state.value = UpdateUiState.Error(
                            message = "Downloaded file is too small to be a valid APK (${formatMb(downloaded)}).",
                            info = info,
                            canRetryDownload = true
                        )
                        return@launch
                    }

                    if (!hasApkMagicBytes(tempFile)) {
                        tempFile.delete()
                        _state.value = UpdateUiState.Error(
                            message = "Downloaded file failed APK integrity verification (invalid archive header).",
                            info = info,
                            canRetryDownload = true
                        )
                        return@launch
                    }

                    if (!tempFile.renameTo(apkFile)) {
                        tempFile.copyTo(apkFile, overwrite = true)
                        tempFile.delete()
                    }

                    // Verify signing certificate compatibility against currently installed package
                    val sigResult = verifySigningCompatibility(appContext, apkFile)
                    if (!sigResult.compatible) {
                        apkFile.delete()
                        _state.value = UpdateUiState.Error(
                            message = sigResult.reason,
                            info = info,
                            canRetryDownload = true
                        )
                        return@launch
                    }

                    val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                        !appContext.packageManager.canRequestPackageInstalls()

                    _state.value = UpdateUiState.ReadyToInstall(
                        info = info,
                        apkFile = apkFile,
                        needsUnknownSourcesPermission = needsPermission
                    )
                } finally {
                    conn.disconnect()
                }
            } catch (_: CancellationException) {
                tempFile.delete()
                _state.value = UpdateUiState.Available(info)
            } catch (t: Throwable) {
                tempFile.delete()
                _state.value = UpdateUiState.Error(
                    message = "Update download error: ${t.localizedMessage ?: "Network interrupted"}",
                    info = info,
                    canRetryDownload = true
                )
            }
        }
    }

    fun cancelDownload() {
        activeDownloadJob?.cancel()
        activeDownloadJob = null
    }

    fun dismissSheet() {
        if (activeDownloadJob?.isActive != true) {
            _showSheet.value = false
        }
    }

    fun refreshInstallPermissionState(context: Context) {
        val current = _state.value
        if (current is UpdateUiState.ReadyToInstall) {
            val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                !context.packageManager.canRequestPackageInstalls()
            _state.value = current.copy(needsUnknownSourcesPermission = needsPermission)
        }
    }

    fun openUnknownSourcesSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        }
    }

    fun launchApkInstaller(context: Context, info: UpdateInfo, apkFile: File): Boolean {
        if (!apkFile.exists()) {
            _state.value = UpdateUiState.Error(
                message = "Update file was cleared by the system. Please download again.",
                info = info,
                canRetryDownload = true
            )
            return false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            _state.value = UpdateUiState.ReadyToInstall(
                info = info,
                apkFile = apkFile,
                needsUnknownSourcesPermission = true
            )
            openUnknownSourcesSettings(context)
            return false
        }

        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            // Never claim installation succeeded before Android confirms it
            _state.value = UpdateUiState.InstallerLaunched(info, apkFile)
            true
        } catch (t: Throwable) {
            _state.value = UpdateUiState.Error(
                message = "Unable to launch package installer: ${t.localizedMessage ?: "Unknown error"}",
                info = info,
                canRetryDownload = true
            )
            false
        }
    }

    private fun fetchLatestUpdateInfo(): UpdateInfo? {
        // 1. Primary: GitHub Contents API for remote.json
        val apiBody = fetchText(
            url = PRIMARY_REMOTE_JSON_API,
            headers = mapOf(
                "Accept" to "application/vnd.github.raw+json",
                "Cache-Control" to "no-cache",
                "User-Agent" to USER_AGENT
            )
        )
        if (!apiBody.isNullOrBlank()) {
            parseRemoteJson(apiBody)?.let { return it }
        }

        // 2. Fallback: raw GitHub remote.json
        val rawBody = fetchText(
            url = "$FALLBACK_REMOTE_JSON_RAW?t=${System.currentTimeMillis()}",
            headers = mapOf(
                "Cache-Control" to "no-cache",
                "User-Agent" to USER_AGENT
            )
        )
        if (!rawBody.isNullOrBlank()) {
            parseRemoteJson(rawBody)?.let { return it }
        }

        // 3. Fallback: GitHub Releases latest API
        val releaseBody = fetchText(
            url = FALLBACK_LATEST_RELEASE_API,
            headers = mapOf(
                "Accept" to "application/vnd.github+json",
                "User-Agent" to USER_AGENT
            )
        )
        if (!releaseBody.isNullOrBlank()) {
            parseGitHubLatestRelease(releaseBody)?.let { return it }
        }

        return null
    }

    private fun parseRemoteJson(json: String): UpdateInfo? {
        return try {
            val obj = JSONObject(json)
            val versionCode = obj.optInt("latestVersionCode", 0)
            val versionName = obj.optString("latestVersionName", "").trim()
            val apkUrl = obj.optString("apkUrl", "").trim()
            val releasePage = obj.optString(
                "releaseUrl",
                "https://github.com/eclipse-lab-dev/Upscale-X-Pro/releases/latest"
            )
            if (versionCode <= 0 || versionName.isEmpty() || apkUrl.isEmpty()) return null

            val notes = mutableListOf<String>()
            val notesArray: JSONArray? = obj.optJSONArray("releaseNotes")
            if (notesArray != null) {
                for (i in 0 until notesArray.length()) {
                    val line = notesArray.optString(i, "").trim()
                    if (line.isNotEmpty()) notes.add(line)
                }
            } else {
                val notesStr = obj.optString("releaseNotes", "")
                notes.addAll(parseNotesText(notesStr))
            }

            UpdateInfo(
                latestVersionName = versionName,
                latestVersionCode = versionCode,
                apkUrl = apkUrl,
                releaseNotes = notes,
                releasePageUrl = releasePage
            )
        } catch (_: Throwable) {
            null
        }
    }

    private fun parseGitHubLatestRelease(json: String): UpdateInfo? {
        return try {
            val obj = JSONObject(json)
            val tag = obj.optString("tag_name", "").removePrefix("v").trim()
            if (tag.isEmpty()) return null

            val htmlUrl = obj.optString(
                "html_url",
                "https://github.com/eclipse-lab-dev/Upscale-X-Pro/releases/latest"
            )
            val assets = obj.optJSONArray("assets") ?: return null
            var apkUrl = ""
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name", "")
                if (name.endsWith(".apk", ignoreCase = true)) {
                    apkUrl = asset.optString("browser_download_url", "")
                    if (name.contains(tag)) break
                }
            }
            if (apkUrl.isEmpty()) return null

            val derivedCode = deriveVersionCodeFromTag(tag)
            val notes = parseNotesText(obj.optString("body", ""))

            UpdateInfo(
                latestVersionName = tag,
                latestVersionCode = derivedCode,
                apkUrl = apkUrl,
                releaseNotes = notes,
                releasePageUrl = htmlUrl
            )
        } catch (_: Throwable) {
            null
        }
    }

    private fun deriveVersionCodeFromTag(tag: String): Int {
        // Fallback heuristic when only GitHub Releases API is available
        val parts = tag.split(".").mapNotNull { it.filter { c -> c.isDigit() }.toIntOrNull() }
        if (parts.isEmpty()) return 0
        val major = parts.getOrElse(0) { 0 }
        val minor = parts.getOrElse(1) { 0 }
        val patch = parts.getOrElse(2) { 0 }
        return if (major == 1 && minor == 0 && patch == 0) 1 else (major * 10000 + minor * 100 + patch)
    }

    private fun parseNotesText(raw: String): List<String> {
        return raw.lines()
            .map { it.trim().removePrefix("- ").removePrefix("* ").removePrefix("• ").trim() }
            .filter { it.isNotEmpty() }
            .take(8)
    }

    private fun fetchText(url: String, headers: Map<String, String>): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 10000
                instanceFollowRedirects = true
                useCaches = false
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

    private fun openConnectionFollowingRedirects(startUrl: String): HttpURLConnection {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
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
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Redirect missing Location header")
                }
                val resolved = URL(URL(currentUrl), location).toString()
                if (!resolved.startsWith("https://")) {
                    throw IllegalStateException("Blocked non-HTTPS redirect during APK download")
                }
                currentUrl = resolved
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects while downloading update")
    }

    private fun hasApkMagicBytes(file: File): Boolean {
        return try {
            file.inputStream().use { input ->
                val header = ByteArray(2)
                val read = input.read(header)
                read == 2 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()
            }
        } catch (_: Throwable) {
            false
        }
    }

    private data class SignatureCheckResult(val compatible: Boolean, val reason: String = "")

    @Suppress("DEPRECATION")
    private fun verifySigningCompatibility(context: Context, apkFile: File): SignatureCheckResult {
        return try {
            val pm = context.packageManager
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                PackageManager.GET_SIGNATURES
            }
            val installedInfo: PackageInfo = pm.getPackageInfo(context.packageName, flags)
            val archiveInfo: PackageInfo = pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
                ?: return SignatureCheckResult(
                    false,
                    "Unable to inspect downloaded APK package metadata."
                )

            if (archiveInfo.packageName != context.packageName) {
                return SignatureCheckResult(
                    false,
                    "Downloaded APK package ID (${archiveInfo.packageName}) does not match UpscaleX Pro."
                )
            }

            val installedDigests = extractSignatureDigests(installedInfo)
            val archiveDigests = extractSignatureDigests(archiveInfo)

            if (installedDigests.isEmpty() || archiveDigests.isEmpty()) {
                return SignatureCheckResult(
                    false,
                    "Could not verify APK signing certificates."
                )
            }

            val matches = installedDigests.intersect(archiveDigests).isNotEmpty()
            if (!matches) {
                SignatureCheckResult(
                    false,
                    "Update rejected: signing certificate does not match the installed app. Install manually only if migrating keys."
                )
            } else {
                SignatureCheckResult(true)
            }
        } catch (t: Throwable) {
            SignatureCheckResult(
                false,
                "Certificate check failed: ${t.localizedMessage ?: "Unknown error"}"
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun extractSignatureDigests(info: PackageInfo): Set<String> {
        val signatures: Array<out Signature> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo ?: return emptySet()
            if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
        } else {
            info.signatures ?: return emptySet()
        }

        val md = MessageDigest.getInstance("SHA-256")
        return signatures.map { sig ->
            md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    fun formatMb(bytes: Long): String {
        val mb = bytes.toDouble() / (1024.0 * 1024.0)
        return String.format("%.1f MB", mb)
    }
}
