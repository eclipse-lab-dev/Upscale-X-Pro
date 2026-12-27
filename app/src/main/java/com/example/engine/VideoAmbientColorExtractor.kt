package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

data class AmbientColorPair(
    val primary: Color,
    val secondary: Color
) {
    companion object {
        val DefaultAurora = AmbientColorPair(
            primary = Color(0xFF3E286B),   // soft lavender-violet
            secondary = Color(0xFF594291)  // misty periwinkle
        )
    }
}

/**
 * Lightweight, R8-safe pure-Kotlin video ambient color extractor.
 * Extracts a thumbnail frame on Dispatchers.IO, downsamples to 24×24, and selects
 * 2 balanced vibrant atmospheric hues with graceful fallback to Aurora Glass defaults.
 */
object VideoAmbientColorExtractor {

    private const val SAMPLE_SIZE = 24
    private const val HUE_BINS = 12

    suspend fun extractFromUri(
        context: Context,
        uriString: String
    ): AmbientColorPair = withContext(Dispatchers.IO) {
        if (uriString.isBlank()) return@withContext AmbientColorPair.DefaultAurora

        val retriever = MediaMetadataRetriever()
        var rawFrame: Bitmap? = null
        var tiny: Bitmap? = null
        try {
            retriever.setDataSource(context.applicationContext, Uri.parse(uriString))
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val sampleTimeUs = if (durationMs > 1000L) (durationMs * 150L) else 0L

            rawFrame = retriever.getFrameAtTime(sampleTimeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return@withContext AmbientColorPair.DefaultAurora

            tiny = Bitmap.createScaledBitmap(rawFrame, SAMPLE_SIZE, SAMPLE_SIZE, true)
            val pixels = IntArray(SAMPLE_SIZE * SAMPLE_SIZE)
            tiny.getPixels(pixels, 0, SAMPLE_SIZE, 0, 0, SAMPLE_SIZE, SAMPLE_SIZE)

            val binWeight = FloatArray(HUE_BINS)
            val binSumH = FloatArray(HUE_BINS)
            val binSumS = FloatArray(HUE_BINS)
            val binSumV = FloatArray(HUE_BINS)
            val hsv = FloatArray(3)

            for (px in pixels) {
                AndroidColor.colorToHSV(px, hsv)
                val h = hsv[0]
                val s = hsv[1]
                val v = hsv[2]

                // Skip near-black, near-white, or washed-out gray pixels
                if (v < 0.14f || v > 0.96f || s < 0.18f) continue

                val valueBias = (1f - abs(v - 0.56f) * 1.4f).coerceIn(0.2f, 1f)
                val weight = s * valueBias
                val bin = ((h / 30f).toInt()).coerceIn(0, HUE_BINS - 1)

                binWeight[bin] += weight
                binSumH[bin] += h * weight
                binSumS[bin] += s * weight
                binSumV[bin] += v * weight
            }

            var bestBin = -1
            var bestWeight = 0f
            for (i in 0 until HUE_BINS) {
                if (binWeight[i] > bestWeight) {
                    bestWeight = binWeight[i]
                    bestBin = i
                }
            }

            if (bestBin == -1 || bestWeight < 0.8f) {
                return@withContext AmbientColorPair.DefaultAurora
            }

            val pW = binWeight[bestBin]
            val pH = (binSumH[bestBin] / pW)
            val pS = (binSumS[bestBin] / pW).coerceIn(0.38f, 0.72f)
            val pV = (binSumV[bestBin] / pW).coerceIn(0.42f, 0.66f)

            // Look for a second distinct hue bin (at least 2 bins = 60 degrees away)
            var secondBin = -1
            var secondWeight = 0f
            for (i in 0 until HUE_BINS) {
                val dist = minOf(abs(i - bestBin), HUE_BINS - abs(i - bestBin))
                if (dist >= 2 && binWeight[i] > secondWeight) {
                    secondWeight = binWeight[i]
                    secondBin = i
                }
            }

            val sH: Float
            val sS: Float
            val sV: Float
            if (secondBin != -1 && secondWeight >= bestWeight * 0.22f) {
                val sw = binWeight[secondBin]
                sH = binSumH[secondBin] / sw
                sS = (binSumS[secondBin] / sw).coerceIn(0.34f, 0.68f)
                sV = (binSumV[secondBin] / sw).coerceIn(0.44f, 0.70f)
            } else {
                // Harmonious analogous tint if video is monochromatic
                sH = (pH + 38f) % 360f
                sS = (pS * 0.88f).coerceIn(0.32f, 0.64f)
                sV = (pV + 0.08f).coerceIn(0.46f, 0.72f)
            }

            val primaryColor = Color(AndroidColor.HSVToColor(floatArrayOf(pH, pS, pV)))
            val secondaryColor = Color(AndroidColor.HSVToColor(floatArrayOf(sH, sS, sV)))
            AmbientColorPair(primary = primaryColor, secondary = secondaryColor)
        } catch (_: Throwable) {
            AmbientColorPair.DefaultAurora
        } finally {
            runCatching { if (tiny != null && tiny !== rawFrame && !tiny.isRecycled) tiny.recycle() }
            runCatching { if (rawFrame != null && !rawFrame.isRecycled) rawFrame.recycle() }
            runCatching { retriever.release() }
        }
    }
}
