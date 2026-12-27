package com.example.data.storage

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Exports completed upscaled MP4 files to the public device gallery under `Movies/UpscaleXPro/`.
 *  - Android 10+ (API 29+): MediaStore IS_PENDING write flow
 *  - Android 8–9 (API 26–28): Public Movies directory + MediaScannerConnection scan
 *
 * Deletes the temporary internal MP4 ONLY after verified export succeeds.
 */
object MediaStoreExporter {

    private const val SUBFOLDER = "UpscaleXPro"

    data class ExportResult(
        val success: Boolean,
        val contentUri: Uri? = null,
        val fileSizeBytes: Long = 0L,
        val displayFileName: String = "",
        val errorMessage: String? = null
    )

    suspend fun exportToGallery(
        context: Context,
        sourceFile: File,
        desiredDisplayName: String,
        scaleLabel: String
    ): ExportResult = withContext(Dispatchers.IO) {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) {
            return@withContext ExportResult(
                success = false,
                errorMessage = "Source video file is missing or empty."
            )
        }

        val appContext = context.applicationContext
        val safeBase = desiredDisplayName
            .substringBeforeLast('.')
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .trim('_')
            .ifBlank { "upscalex_video" }
        val finalName = "${safeBase}_${scaleLabel}_${System.currentTimeMillis() / 1000L}.mp4"
        val expectedBytes = sourceFile.length()

        return@withContext if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            exportViaMediaStoreQ(appContext, sourceFile, finalName, expectedBytes)
        } else {
            exportViaLegacyMoviesDir(appContext, sourceFile, finalName, expectedBytes)
        }
    }

    private fun exportViaMediaStoreQ(
        context: Context,
        sourceFile: File,
        finalName: String,
        expectedBytes: Long
    ): ExportResult {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, finalName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(
                MediaStore.Video.Media.RELATIVE_PATH,
                "${Environment.DIRECTORY_MOVIES}/$SUBFOLDER"
            )
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }

        val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values)
            ?: return ExportResult(
                success = false,
                errorMessage = "Unable to create MediaStore gallery entry."
            )

        return try {
            var copied = 0L
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        out.write(buf, 0, read)
                        copied += read
                    }
                    out.flush()
                }
            } ?: throw IllegalStateException("Failed to open MediaStore output stream")

            if (copied <= 0L) {
                throw IllegalStateException("Exported gallery file is empty")
            }

            val doneValues = ContentValues().apply {
                put(MediaStore.Video.Media.IS_PENDING, 0)
            }
            resolver.update(uri, doneValues, null, null)

            // Delete internal temporary file ONLY after verified export
            sourceFile.delete()

            ExportResult(
                success = true,
                contentUri = uri,
                fileSizeBytes = copied.takeIf { it > 0L } ?: expectedBytes,
                displayFileName = finalName
            )
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            ExportResult(
                success = false,
                errorMessage = "Gallery export failed: ${t.localizedMessage ?: "Unknown error"}"
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun exportViaLegacyMoviesDir(
        context: Context,
        sourceFile: File,
        finalName: String,
        expectedBytes: Long
    ): ExportResult {
        return try {
            val moviesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
            val targetDir = File(moviesDir, SUBFOLDER).apply { mkdirs() }
            val dest = File(targetDir, finalName)

            var copied = 0L
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(dest).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        out.write(buf, 0, read)
                        copied += read
                    }
                    out.flush()
                }
            }

            if (!dest.exists() || dest.length() <= 0L) {
                dest.delete()
                return ExportResult(
                    success = false,
                    errorMessage = "Legacy Movies export failed (empty file)."
                )
            }

            MediaScannerConnection.scanFile(
                context,
                arrayOf(dest.absolutePath),
                arrayOf("video/mp4"),
                null
            )

            sourceFile.delete()

            ExportResult(
                success = true,
                contentUri = Uri.fromFile(dest),
                fileSizeBytes = copied.takeIf { it > 0L } ?: expectedBytes,
                displayFileName = finalName
            )
        } catch (t: Throwable) {
            ExportResult(
                success = false,
                errorMessage = "Gallery export failed: ${t.localizedMessage ?: "Unknown error"}"
            )
        }
    }
}
