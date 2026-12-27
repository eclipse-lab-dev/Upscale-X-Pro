package com.example.data.prefs

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class HistoryEntry(
    val id: String,
    val fileName: String,
    val inputResolution: String,
    val outputResolution: String,
    val scale: String,
    val engine: String,
    val fileSizeBytes: Long,
    val contentUri: String,
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    fun resolutionBadge(): String {
        val height = outputResolution.substringAfter('×', "").toIntOrNull()
            ?: outputResolution.substringAfter('x', "").toIntOrNull()
            ?: 0
        val width = outputResolution.substringBefore('×', "").toIntOrNull()
            ?: outputResolution.substringBefore('x', "").toIntOrNull()
            ?: 0
        val maxDim = maxOf(width, height)
        return when {
            maxDim >= 7000 -> "8K"
            maxDim >= 3600 -> "4K"
            maxDim >= 2400 -> "2K"
            maxDim >= 1800 -> "FHD+"
            else -> scale
        }
    }

    fun compactTransitionBadge(): String {
        val inLabel = shortTier(inputResolution)
        val outLabel = resolutionBadge()
        return if (inLabel.isNotBlank()) "$inLabel → $outLabel" else outLabel
    }

    private fun shortTier(res: String): String {
        val h = res.substringAfter('×', "").toIntOrNull()
            ?: res.substringAfter('x', "").toIntOrNull()
            ?: return ""
        return when {
            h >= 2160 -> "4K"
            h >= 1440 -> "1440p"
            h >= 1080 -> "1080p"
            h >= 720 -> "720p"
            h >= 480 -> "480p"
            else -> "${h}p"
        }
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("fileName", fileName)
        put("inputResolution", inputResolution)
        put("outputResolution", outputResolution)
        put("scale", scale)
        put("engine", engine)
        put("fileSizeBytes", fileSizeBytes)
        put("contentUri", contentUri)
        put("createdAtMillis", createdAtMillis)
    }

    companion object {
        fun fromJson(obj: JSONObject): HistoryEntry = HistoryEntry(
            id = obj.optString("id"),
            fileName = obj.optString("fileName", "upscaled_video.mp4"),
            inputResolution = obj.optString("inputResolution", ""),
            outputResolution = obj.optString("outputResolution", ""),
            scale = obj.optString("scale", "2x"),
            engine = obj.optString("engine", "AI"),
            fileSizeBytes = obj.optLong("fileSizeBytes", 0L),
            contentUri = obj.optString("contentUri", ""),
            createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis())
        )
    }
}

/**
 * Persistent SharedPreferences JSON repository for completed upscaled videos.
 */
object HistoryRepository {

    private const val PREFS_NAME = "upscalex_history_prefs"
    private const val KEY_ENTRIES = "history_entries_json"

    @Volatile
    private var prefs: SharedPreferences? = null

    private val _entries = MutableStateFlow<List<HistoryEntry>>(emptyList())
    val entries: StateFlow<List<HistoryEntry>> = _entries.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        _entries.value = loadEntries(sp)
    }

    fun addEntry(context: Context, entry: HistoryEntry) {
        init(context)
        val updated = listOf(entry) + _entries.value.filterNot { it.id == entry.id }
        _entries.value = updated
        persist(updated)
    }

    fun removeEntry(context: Context, id: String, deleteUnderlyingMedia: Boolean = true) {
        init(context)
        val target = _entries.value.firstOrNull { it.id == id }
        if (deleteUnderlyingMedia && target != null && target.contentUri.isNotBlank()) {
            val uri = Uri.parse(target.contentUri)
            runCatching {
                when (uri.scheme) {
                    "content" -> context.contentResolver.delete(uri, null, null)
                    "file" -> uri.path?.let { File(it).delete() }
                }
            }
        }
        val updated = _entries.value.filterNot { it.id == id }
        _entries.value = updated
        persist(updated)
    }

    private fun persist(list: List<HistoryEntry>) {
        val arr = JSONArray().apply {
            list.forEach { put(it.toJson()) }
        }
        prefs?.edit()?.putString(KEY_ENTRIES, arr.toString())?.apply()
    }

    private fun loadEntries(sp: SharedPreferences): List<HistoryEntry> {
        val raw = sp.getString(KEY_ENTRIES, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { add(HistoryEntry.fromJson(it)) }
                }
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }
}
