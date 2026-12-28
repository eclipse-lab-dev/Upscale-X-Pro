package com.example.engine

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import java.io.Closeable
import java.io.File
import java.nio.FloatBuffer
import java.util.Collections
import kotlin.math.ceil
import kotlin.math.min

/**
 * Engine 1 — Tiled Real-ESRGAN ONNX Runtime upscaler.
 * Uses multi-threaded CPU execution with ALL_OPT (avoiding NNAPI hangs on dynamic shapes),
 * replicate-padded 128×128 overlapping tiles, and low-memory Canvas tile stitching directly
 * into a single native-backed output Bitmap so peak JVM heap stays under ~15 MB even at 4K/8K.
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

        // Use multi-threaded CPU execution by default; NNAPI stalls/hangs on HyperOS/Snapdragon/MediaTek
        val cpuThreads = Runtime.getRuntime().availableProcessors().coerceIn(2, 6)
        val cpuOpts = OrtSession.SessionOptions().apply {
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            setIntraOpNumThreads(cpuThreads)
        }
        val ortSession = ortEnv.createSession(modelFile.absolutePath, cpuOpts)
        cpuOpts.close()
        activeExecutionProvider = "CPU ${cpuThreads}T"

        session = ortSession
        inputName = ortSession.inputNames.firstOrNull()
            ?: throw IllegalStateException("ONNX model has no input tensors")
        outputName = ortSession.outputNames.firstOrNull()
            ?: throw IllegalStateException("ONNX model has no output tensors")
    }

    /**
     * Upscales a single RGB Bitmap using replicate-padded overlapping tiles drawn directly onto
     * a single native-backed output Bitmap via Canvas, cropping each tile's overlap margins to
     * prevent seams without allocating full-frame JVM float accumulator arrays.
     */
    fun upscaleFrame(
        source: Bitmap,
        targetWidth: Int,
        targetHeight: Int,
        onCancelCheck: (() -> Boolean)? = null,
        onTileProgress: ((completedTiles: Int, totalTiles: Int) -> Unit)? = null
    ): Bitmap {
        initialize()
        val ortEnv = env ?: throw IllegalStateException("ORT environment not initialized")
        val ortSession = session ?: throw IllegalStateException("ORT session not initialized")

        val safeTargetW = targetWidth.coerceAtLeast(1)
        val safeTargetH = targetHeight.coerceAtLeast(1)

        val argbSource = if (source.config == Bitmap.Config.ARGB_8888) {
            source
        } else {
            source.copy(Bitmap.Config.ARGB_8888, false)
        }
        val ownsArgB = argbSource !== source

        val outputBitmap = Bitmap.createBitmap(safeTargetW, safeTargetH, Bitmap.Config.ARGB_8888)
        var returnBitmap = false

        try {
            val canvas = Canvas(outputBitmap)
            val paint = Paint(Paint.FILTER_BITMAP_FLAG)
            val srcRect = Rect()
            val dstRect = Rect()

            val srcW = argbSource.width
            val srcH = argbSource.height
            val step = (tileSize - tileOverlap * 2).coerceAtLeast(32)
            val cols = ceil(srcW.toDouble() / step.toDouble()).toInt().coerceAtLeast(1)
            val rows = ceil(srcH.toDouble() / step.toDouble()).toInt().coerceAtLeast(1)
            val totalTiles = cols * rows
            var completedTiles = 0

            val requestedOutputs = Collections.singleton(outputName)
            val fixedTileW = tileSize
            val fixedTileH = tileSize
            val tilePixels = IntArray(fixedTileW * fixedTileH)
            val nchwBuffer = FloatBuffer.allocate(fixedTileW * fixedTileH * 3)
            val inputShape = longArrayOf(1L, 3L, fixedTileH.toLong(), fixedTileW.toLong())

            // Single-tile reusable scratch buffers (lazily sized on first inference)
            var inferredScale = 0
            var tileOutData: FloatArray? = null
            var tileOutPixels: IntArray? = null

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

                    val tw = (tileEndX - tileX).coerceIn(1, fixedTileW)
                    val th = (tileEndY - tileY).coerceIn(1, fixedTileH)

                    var inputTensor: OnnxTensor? = null
                    var result: OrtSession.Result? = null
                    var tileOutBitmap: Bitmap? = null
                    try {
                        extractPaddedTileToNchw(
                            source = argbSource,
                            tileX = tileX,
                            tileY = tileY,
                            validW = tw,
                            validH = th,
                            paddedW = fixedTileW,
                            paddedH = fixedTileH,
                            scratchPixels = tilePixels,
                            nchwBuffer = nchwBuffer
                        )
                        inputTensor = OnnxTensor.createTensor(
                            ortEnv,
                            nchwBuffer,
                            inputShape
                        )

                        result = ortSession.run(
                            Collections.singletonMap(inputName, inputTensor),
                            requestedOutputs
                        )

                        val outTensor = result[0] as? OnnxTensor
                            ?: throw IllegalStateException("Unexpected ONNX output tensor type")
                        val shape = outTensor.info.shape
                        val outH = shape.getOrElse(2) { (fixedTileH * 4).toLong() }.toInt().coerceAtLeast(1)
                        val outW = shape.getOrElse(3) { (fixedTileW * 4).toLong() }.toInt().coerceAtLeast(1)
                        val outBuffer = outTensor.floatBuffer.duplicate().apply { rewind() }

                        if (inferredScale == 0) {
                            inferredScale = (outW / fixedTileW).coerceAtLeast(1)
                        }
                        val scale = inferredScale

                        val outPlaneSize = outW * outH
                        val floatSize = outPlaneSize * 3
                        val dataBuf = tileOutData?.takeIf { it.size == floatSize }
                            ?: FloatArray(floatSize).also { tileOutData = it }
                        val pxBuf = tileOutPixels?.takeIf { it.size == outPlaneSize }
                            ?: IntArray(outPlaneSize).also { tileOutPixels = it }

                        val copyCount = minOf(dataBuf.size, outBuffer.remaining())
                        outBuffer.get(dataBuf, 0, copyCount)

                        for (i in 0 until outPlaneSize) {
                            val r = (dataBuf[i].coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
                            val g = (dataBuf[outPlaneSize + i].coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
                            val b = (dataBuf[outPlaneSize * 2 + i].coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
                            pxBuf[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                        }

                        tileOutBitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                        tileOutBitmap.setPixels(pxBuf, 0, outW, 0, 0, outW, outH)

                        // Crop away overlap padding margins so only the valid core region is drawn
                        val cropLeft = ((contentX - tileX) * scale).coerceIn(0, outW - 1)
                        val cropTop = ((contentY - tileY) * scale).coerceIn(0, outH - 1)
                        val cropRight = ((contentEndX - tileX) * scale).coerceIn(cropLeft + 1, outW)
                        val cropBottom = ((contentEndY - tileY) * scale).coerceIn(cropTop + 1, outH)
                        srcRect.set(cropLeft, cropTop, cropRight, cropBottom)

                        // Exact integer edge alignment eliminates 1px seams between adjacent tiles
                        val dstLeft = (contentX.toLong() * safeTargetW / srcW).toInt()
                        val dstTop = (contentY.toLong() * safeTargetH / srcH).toInt()
                        val dstRight = (contentEndX.toLong() * safeTargetW / srcW).toInt()
                            .coerceAtLeast(dstLeft + 1)
                        val dstBottom = (contentEndY.toLong() * safeTargetH / srcH).toInt()
                            .coerceAtLeast(dstTop + 1)
                        dstRect.set(dstLeft, dstTop, dstRight, dstBottom)

                        canvas.drawBitmap(tileOutBitmap, srcRect, dstRect, paint)
                    } finally {
                        tileOutBitmap?.recycle()
                        result?.close()
                        inputTensor?.close()
                    }

                    completedTiles++
                    onTileProgress?.invoke(completedTiles, totalTiles)
                }
            }

            returnBitmap = true
            return outputBitmap
        } finally {
            if (!returnBitmap) {
                outputBitmap.recycle()
            }
            if (ownsArgB) argbSource.recycle()
        }
    }

    /**
     * Extracts `[validW x validH]` from [source] and replicate-pads right/bottom edges
     * into a fixed `[paddedW x paddedH]` reusable NCHW float buffer so tensor shapes stay constant.
     */
    private fun extractPaddedTileToNchw(
        source: Bitmap,
        tileX: Int,
        tileY: Int,
        validW: Int,
        validH: Int,
        paddedW: Int,
        paddedH: Int,
        scratchPixels: IntArray,
        nchwBuffer: FloatBuffer
    ) {
        source.getPixels(scratchPixels, 0, paddedW, tileX, tileY, validW, validH)

        // Replicate edge pixels across any padding area for artifact-free borders
        if (validW < paddedW) {
            for (y in 0 until validH) {
                val rowOff = y * paddedW
                val edgePixel = scratchPixels[rowOff + validW - 1]
                for (x in validW until paddedW) {
                    scratchPixels[rowOff + x] = edgePixel
                }
            }
        }
        if (validH < paddedH) {
            val lastRowOff = (validH - 1) * paddedW
            for (y in validH until paddedH) {
                System.arraycopy(scratchPixels, lastRowOff, scratchPixels, y * paddedW, paddedW)
            }
        }

        val planeSize = paddedW * paddedH
        val inv255 = 1f / 255f
        nchwBuffer.clear()

        for (i in 0 until planeSize) {
            val px = scratchPixels[i]
            nchwBuffer.put(i, ((px shr 16) and 0xFF) * inv255)
            nchwBuffer.put(planeSize + i, ((px shr 8) and 0xFF) * inv255)
            nchwBuffer.put(planeSize * 2 + i, (px and 0xFF) * inv255)
        }
        nchwBuffer.rewind()
    }

    override fun close() {
        runCatching { session?.close() }
        session = null
    }

    companion object {
        const val DEFAULT_TILE_SIZE = 128
        const val DEFAULT_TILE_OVERLAP = 8
    }
}
