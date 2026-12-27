package com.example.engine

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.graphics.Bitmap
import android.graphics.Color
import java.io.Closeable
import java.io.File
import java.nio.FloatBuffer
import java.util.Collections
import kotlin.math.ceil
import kotlin.math.min

/**
 * Engine 1 — Tiled Real-ESRGAN ONNX Runtime upscaler.
 * Processes frames using overlapping 256×256 input tiles with 16px linear overlap feathering
 * to prevent OutOfMemoryError and eliminate tile seam artifacts.
 */
class OnnxRealEsrganEngine(
    private val modelFile: File,
    private val tileSize: Int = DEFAULT_TILE_SIZE,
    private val tileOverlap: Int = DEFAULT_TILE_OVERLAP
) : Closeable {

    private var env: OrtEnvironment? = null
    private var session: OrtSession? = null
    private var inputName: String = ""
    private var outputName: String = ""
    var activeExecutionProvider: String = "CPU"
        private set

    fun initialize() {
        if (session != null) return
        require(modelFile.exists() && modelFile.length() > 0L) {
            "Real-ESRGAN model file not found: ${modelFile.name}"
        }

        val ortEnv = OrtEnvironment.getEnvironment()
        env = ortEnv

        // Attempt NNAPI execution provider first, with safe fallback to multi-threaded CPU
        val ortSession = try {
            val nnapiOpts = OrtSession.SessionOptions().apply {
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT)
                addNnapi()
                setIntraOpNumThreads(maxOf(2, Runtime.getRuntime().availableProcessors() / 2))
            }
            val created = ortEnv.createSession(modelFile.absolutePath, nnapiOpts)
            nnapiOpts.close()
            activeExecutionProvider = "NNAPI"
            created
        } catch (_: Throwable) {
            val cpuOpts = OrtSession.SessionOptions().apply {
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                setIntraOpNumThreads(maxOf(2, Runtime.getRuntime().availableProcessors().coerceAtMost(6)))
            }
            val created = ortEnv.createSession(modelFile.absolutePath, cpuOpts)
            cpuOpts.close()
            activeExecutionProvider = "CPU"
            created
        }

        session = ortSession
        inputName = ortSession.inputNames.firstOrNull()
            ?: throw IllegalStateException("ONNX model has no input tensors")
        outputName = ortSession.outputNames.firstOrNull()
            ?: throw IllegalStateException("ONNX model has no output tensors")
    }

    /**
     * Upscales a single RGB Bitmap using overlapping feathered tiles, returning a Bitmap
     * scaled precisely to [targetWidth] x [targetHeight].
     */
    fun upscaleFrame(
        source: Bitmap,
        targetWidth: Int,
        targetHeight: Int,
        onCancelCheck: (() -> Boolean)? = null
    ): Bitmap {
        initialize()
        val ortEnv = env ?: throw IllegalStateException("ORT environment not initialized")
        val ortSession = session ?: throw IllegalStateException("ORT session not initialized")

        val argbSource = if (source.config == Bitmap.Config.ARGB_8888) {
            source
        } else {
            source.copy(Bitmap.Config.ARGB_8888, false)
        }
        val ownsArgB = argbSource !== source

        try {
            val srcW = argbSource.width
            val srcH = argbSource.height
            val step = (tileSize - tileOverlap * 2).coerceAtLeast(32)
            val cols = ceil(srcW.toDouble() / step.toDouble()).toInt().coerceAtLeast(1)
            val rows = ceil(srcH.toDouble() / step.toDouble()).toInt().coerceAtLeast(1)

            // Discover output scale from the first tile inference
            var inferredScale = 0
            var accR: FloatArray? = null
            var accG: FloatArray? = null
            var accB: FloatArray? = null
            var accW: FloatArray? = null
            var stitchW = 0
            var stitchH = 0

            val requestedOutputs = Collections.singleton(outputName)

            for (row in 0 until rows) {
                for (col in 0 until cols) {
                    if (onCancelCheck?.invoke() == true) {
                        throw InterruptedException("ONNX upscale cancelled")
                    }

                    val contentX = col * step
                    val contentY = row * step
                    val contentEndX = min(contentX + step, srcW)
                    val contentEndY = min(contentY + step, srcH)

                    val tileX = (contentX - tileOverlap).coerceAtLeast(0)
                    val tileY = (contentY - tileOverlap).coerceAtLeast(0)
                    val tileEndX = min(contentEndX + tileOverlap, srcW)
                    val tileEndY = min(contentEndY + tileOverlap, srcH)

                    val tw = (tileEndX - tileX).coerceAtLeast(1)
                    val th = (tileEndY - tileY).coerceAtLeast(1)

                    val tileBitmap = Bitmap.createBitmap(argbSource, tileX, tileY, tw, th)
                    var inputTensor: OnnxTensor? = null
                    var result: OrtSession.Result? = null
                    try {
                        val nchwInput = bitmapToNchwFloatBuffer(tileBitmap, tw, th)
                        inputTensor = OnnxTensor.createTensor(
                            ortEnv,
                            nchwInput,
                            longArrayOf(1L, 3L, th.toLong(), tw.toLong())
                        )

                        result = ortSession.run(
                            Collections.singletonMap(inputName, inputTensor),
                            requestedOutputs
                        )

                        val outTensor = result[0] as? OnnxTensor
                            ?: throw IllegalStateException("Unexpected ONNX output tensor type")
                        val shape = outTensor.info.shape
                        val outH = shape.getOrElse(2) { (th * 4).toLong() }.toInt()
                        val outW = shape.getOrElse(3) { (tw * 4).toLong() }.toInt()
                        val outBuffer = outTensor.floatBuffer.duplicate().apply { rewind() }

                        if (inferredScale == 0) {
                            inferredScale = (outW / tw).coerceAtLeast(1)
                            stitchW = srcW * inferredScale
                            stitchH = srcH * inferredScale
                            val totalPx = stitchW * stitchH
                            accR = FloatArray(totalPx)
                            accG = FloatArray(totalPx)
                            accB = FloatArray(totalPx)
                            accW = FloatArray(totalPx)
                        }

                        val scale = inferredScale
                        val outPlaneSize = outW * outH
                        val outData = FloatArray(outPlaneSize * 3)
                        outBuffer.get(outData, 0, minOf(outData.size, outBuffer.remaining()))

                        val dstStartX = tileX * scale
                        val dstStartY = tileY * scale
                        val featherPx = tileOverlap * scale

                        val hasLeftOverlap = tileX > 0
                        val hasTopOverlap = tileY > 0
                        val hasRightOverlap = tileEndX < srcW
                        val hasBottomOverlap = tileEndY < srcH

                        val rArr = accR!!
                        val gArr = accG!!
                        val bArr = accB!!
                        val wArr = accW!!

                        for (oy in 0 until outH) {
                            val gy = dstStartY + oy
                            if (gy >= stitchH) break

                            val wy = computeFeatherWeight(
                                index = oy,
                                length = outH,
                                feather = featherPx,
                                fadeStart = hasTopOverlap,
                                fadeEnd = hasBottomOverlap
                            )

                            val rowOffsetGlobal = gy * stitchW
                            val rowOffsetTile = oy * outW

                            for (ox in 0 until outW) {
                                val gx = dstStartX + ox
                                if (gx >= stitchW) break

                                val wx = computeFeatherWeight(
                                    index = ox,
                                    length = outW,
                                    feather = featherPx,
                                    fadeStart = hasLeftOverlap,
                                    fadeEnd = hasRightOverlap
                                )
                                val weight = wx * wy
                                val localIdx = rowOffsetTile + ox
                                val globalIdx = rowOffsetGlobal + gx

                                val rv = outData[localIdx].coerceIn(0f, 1f)
                                val gv = outData[outPlaneSize + localIdx].coerceIn(0f, 1f)
                                val bv = outData[outPlaneSize * 2 + localIdx].coerceIn(0f, 1f)

                                rArr[globalIdx] += rv * weight
                                gArr[globalIdx] += gv * weight
                                bArr[globalIdx] += bv * weight
                                wArr[globalIdx] += weight
                            }
                        }
                    } finally {
                        result?.close()
                        inputTensor?.close()
                        tileBitmap.recycle()
                    }
                }
            }

            val finalPixels = IntArray(stitchW * stitchH)
            val rArr = accR!!
            val gArr = accG!!
            val bArr = accB!!
            val wArr = accW!!

            for (i in finalPixels.indices) {
                val w = wArr[i].let { if (it > 0f) it else 1f }
                val r = ((rArr[i] / w) * 255f + 0.5f).toInt().coerceIn(0, 255)
                val g = ((gArr[i] / w) * 255f + 0.5f).toInt().coerceIn(0, 255)
                val b = ((bArr[i] / w) * 255f + 0.5f).toInt().coerceIn(0, 255)
                finalPixels[i] = Color.rgb(r, g, b)
            }

            val stitched = Bitmap.createBitmap(stitchW, stitchH, Bitmap.Config.ARGB_8888)
            stitched.setPixels(finalPixels, 0, stitchW, 0, 0, stitchW, stitchH)

            return if (stitchW == targetWidth && stitchH == targetHeight) {
                stitched
            } else {
                val resized = Bitmap.createScaledBitmap(stitched, targetWidth, targetHeight, true)
                stitched.recycle()
                resized
            }
        } finally {
            if (ownsArgB) argbSource.recycle()
        }
    }

    private fun computeFeatherWeight(
        index: Int,
        length: Int,
        feather: Int,
        fadeStart: Boolean,
        fadeEnd: Boolean
    ): Float {
        if (feather <= 0) return 1f
        var w = 1f
        if (fadeStart && index < feather) {
            w = minOf(w, (index + 1).toFloat() / feather.toFloat())
        }
        val distFromEnd = length - 1 - index
        if (fadeEnd && distFromEnd < feather) {
            w = minOf(w, (distFromEnd + 1).toFloat() / feather.toFloat())
        }
        return w.coerceIn(0.01f, 1f)
    }

    private fun bitmapToNchwFloatBuffer(bitmap: Bitmap, w: Int, h: Int): FloatBuffer {
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val planeSize = w * h
        val buffer = FloatBuffer.allocate(planeSize * 3)
        val inv255 = 1f / 255f

        for (i in 0 until planeSize) {
            buffer.put(i, ((pixels[i] shr 16) and 0xFF) * inv255)
            buffer.put(planeSize + i, ((pixels[i] shr 8) and 0xFF) * inv255)
            buffer.put(planeSize * 2 + i, (pixels[i] and 0xFF) * inv255)
        }
        buffer.rewind()
        return buffer
    }

    override fun close() {
        runCatching { session?.close() }
        session = null
        // OrtEnvironment is process-singleton; do not close globally unless desired
    }

    companion object {
        const val DEFAULT_TILE_SIZE = 256
        const val DEFAULT_TILE_OVERLAP = 16
    }
}
