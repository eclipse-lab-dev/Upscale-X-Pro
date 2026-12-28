package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import com.example.data.AppPreferences
import com.example.data.BitrateQuality
import com.example.data.OutputCodec
import com.example.data.UpscaleEngine
import com.example.data.UpscaleJob
import com.example.remote.EclipseRemoteConfig
import com.example.remote.EclipseRemoteManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

data class UpscaleJobProgress(
    val jobId: String,
    val stage: String,
    val progressFraction: Float,
    val processedFrames: Int = 0,
    val totalFrames: Int = 0,
    val fps: Float = 0f,
    val etaSeconds: Long = -1L,
    val outputPath: String? = null,
    val errorMessage: String? = null
)

/**
 * Audio-preserving, unlimited-duration streaming video upscaling orchestrator.
 * Supports:
 *  - Engine 1: Tiled Real-ESRGAN ONNX Runtime + EGL encoder surface
 *  - Engine 2: OpenGL ES 3.0 GPU Fast-AI shader pipeline directly onto encoder surface
 *  - Engine 3: Optional Cloud Worker multipart upload/poll/download client
 *
 * Zero watermark and verbatim audio track passthrough via MediaExtractor -> MediaMuxer.
 */
object VideoPipelineOrchestrator {

    private val _activeProgress = MutableStateFlow<UpscaleJobProgress?>(null)
    val activeProgress: StateFlow<UpscaleJobProgress?> = _activeProgress.asStateFlow()

    private val cancelFlags = mutableMapOf<String, AtomicBoolean>()

    fun requestCancel(jobId: String) {
        cancelFlags[jobId]?.set(true)
    }

    fun clearProgress() {
        _activeProgress.value = null
    }

    fun getExportsDir(context: Context): File {
        return File(context.applicationContext.filesDir, "exports").apply { mkdirs() }
    }

    suspend fun executeJob(
        context: Context,
        prefs: AppPreferences,
        job: UpscaleJob,
        onProgressUpdate: (UpscaleJobProgress) -> Unit = {}
    ): UpscaleJobProgress = withContext(Dispatchers.IO) {
        val cancelFlag = AtomicBoolean(false)
        cancelFlags[job.id] = cancelFlag
        val appContext = context.applicationContext
        val outputFile = File(getExportsDir(appContext), "upscalex_${job.id}.mp4")

        fun emit(progress: UpscaleJobProgress) {
            _activeProgress.value = progress
            onProgressUpdate(progress)
        }

        try {
            if (outputFile.exists()) outputFile.delete()

            if (job.engine == UpscaleEngine.CLOUD_WORKER) {
                emit(UpscaleJobProgress(job.id, "Connecting to Cloud Worker...", 0.02f))
                val result = CloudWorkerUpscaler.runJob(
                    context = appContext,
                    prefs = prefs,
                    job = job,
                    outputFile = outputFile,
                    isCancelled = { cancelFlag.get() },
                    onProgress = { stage, frac ->
                        emit(UpscaleJobProgress(job.id, stage, frac))
                    }
                )
                return@withContext if (result.success && result.outputFile != null) {
                    val done = UpscaleJobProgress(
                        jobId = job.id,
                        stage = "Completed",
                        progressFraction = 1f,
                        outputPath = result.outputFile.absolutePath
                    )
                    emit(done)
                    done
                } else {
                    outputFile.delete()
                    val failed = UpscaleJobProgress(
                        jobId = job.id,
                        stage = if (cancelFlag.get()) "Cancelled" else "Failed",
                        progressFraction = 0f,
                        errorMessage = result.errorMessage ?: "Cloud Worker failed"
                    )
                    emit(failed)
                    failed
                }
            }

            // Local Engine pipeline (Real-ESRGAN AI ONNX or GPU Fast-AI)
            val onnxEngine: OnnxRealEsrganEngine? = if (job.engine == UpscaleEngine.REAL_ESRGAN_ONNX) {
                val spec = EsrganModelSpec.forSelection(
                    scale = job.scale,
                    profile = job.profile,
                    preferredModelId = prefs.selectedOnnxModelId.value
                )
                var modelFile = ModelDownloadManager.getDownloadedModelFile(appContext, spec)
                if (modelFile == null) {
                    emit(UpscaleJobProgress(job.id, "Downloading AI model (${spec.displayName})...", 0.01f))
                    modelFile = ModelDownloadManager.downloadModelBlocking(
                        context = appContext,
                        spec = spec,
                        isCancelled = { cancelFlag.get() }
                    ) { frac, downloaded, total ->
                        val mapped = if (frac >= 0f) (0.01f + frac * 0.13f) else 0.05f
                        val sizeText = if (total > 0L) {
                            "${ModelDownloadManager.formatMb(downloaded)} / ${ModelDownloadManager.formatMb(total)}"
                        } else {
                            ModelDownloadManager.formatMb(downloaded)
                        }
                        emit(
                            UpscaleJobProgress(
                                jobId = job.id,
                                stage = "Downloading AI model • $sizeText",
                                progressFraction = mapped
                            )
                        )
                    }
                    if (cancelFlag.get()) {
                        throw InterruptedException("Cancelled by user")
                    }
                    if (modelFile == null) {
                        val failed = UpscaleJobProgress(
                            jobId = job.id,
                            stage = "Failed",
                            progressFraction = 0f,
                            errorMessage = "Could not download ${spec.displayName}. Check your internet connection or switch to GPU Fast-AI."
                        )
                        emit(failed)
                        return@withContext failed
                    }
                }
                emit(UpscaleJobProgress(job.id, "Loading ${spec.displayName}...", 0.15f))
                OnnxRealEsrganEngine(modelFile).also { it.initialize() }
            } else {
                null
            }

            onnxEngine.use { engine ->
                val result = runLocalMediaPipeline(
                    context = appContext,
                    job = job,
                    outputFile = outputFile,
                    onnxEngine = engine,
                    isCancelled = { cancelFlag.get() },
                    onEmit = ::emit
                )
                result
            }
        } catch (_: CancellationException) {
            outputFile.delete()
            val cancelled = UpscaleJobProgress(
                jobId = job.id,
                stage = "Cancelled",
                progressFraction = 0f,
                errorMessage = "Cancelled"
            )
            emit(cancelled)
            cancelled
        } catch (_: InterruptedException) {
            outputFile.delete()
            val cancelled = UpscaleJobProgress(
                jobId = job.id,
                stage = "Cancelled",
                progressFraction = 0f,
                errorMessage = "Cancelled"
            )
            emit(cancelled)
            cancelled
        } catch (t: Throwable) {
            outputFile.delete()
            val failed = UpscaleJobProgress(
                jobId = job.id,
                stage = "Failed",
                progressFraction = 0f,
                errorMessage = t.localizedMessage ?: "Upscaling pipeline error"
            )
            emit(failed)
            failed
        } finally {
            cancelFlags.remove(job.id)
        }
    }

    private fun runLocalMediaPipeline(
        context: Context,
        job: UpscaleJob,
        outputFile: File,
        onnxEngine: OnnxRealEsrganEngine?,
        isCancelled: () -> Boolean,
        onEmit: (UpscaleJobProgress) -> Unit
    ): UpscaleJobProgress {
        val uri = Uri.parse(job.uriString)
        val videoExtractor = MediaExtractor()
        var audioExtractor: MediaExtractor? = null
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var gpuUpscaler: GpuShaderUpscaler? = null

        try {
            videoExtractor.setDataSource(context, uri, null)

            var videoTrackIndex = -1
            var videoFormat: MediaFormat? = null
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null

            for (i in 0 until videoExtractor.trackCount) {
                val fmt = videoExtractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (videoTrackIndex == -1 && mime.startsWith("video/", ignoreCase = true)) {
                    videoTrackIndex = i
                    videoFormat = fmt
                } else if (audioTrackIndex == -1 && mime.startsWith("audio/", ignoreCase = true)) {
                    audioTrackIndex = i
                    audioFormat = fmt
                }
            }

            if (videoTrackIndex == -1 || videoFormat == null) {
                throw IllegalStateException("No video track found in the selected file.")
            }

            videoExtractor.selectTrack(videoTrackIndex)

            val srcMime = videoFormat.getString(MediaFormat.KEY_MIME).orEmpty()
            val srcDurationUs = if (videoFormat.containsKey(MediaFormat.KEY_DURATION)) {
                videoFormat.getLong(MediaFormat.KEY_DURATION)
            } else {
                job.durationMs * 1000L
            }
            val srcFps = if (videoFormat.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                runCatching { videoFormat.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat() }
                    .getOrElse { runCatching { videoFormat.getFloat(MediaFormat.KEY_FRAME_RATE) }.getOrDefault(30f) }
                    .coerceIn(1f, 120f)
            } else {
                30f
            }
            val srcRotation = if (videoFormat.containsKey(MediaFormat.KEY_ROTATION)) {
                videoFormat.getInteger(MediaFormat.KEY_ROTATION)
            } else {
                0
            }

            val estimatedTotalFrames = if (srcDurationUs > 0L) {
                ((srcDurationUs / 1_000_000.0) * srcFps).toInt().coerceAtLeast(1)
            } else {
                0
            }

            val targetW = VideoMetadataExtractor.alignTo16(job.targetWidth.coerceAtLeast(320))
            val targetH = VideoMetadataExtractor.alignTo16(job.targetHeight.coerceAtLeast(240))

            // Output bitrate calculated from Quality preset and capped by Eclipse Core remote var
            val maxMbps = EclipseRemoteManager.getVar(
                EclipseRemoteConfig.VAR_MAX_OUTPUT_BITRATE_MBPS,
                "60"
            ).toIntOrNull()?.coerceIn(2, 160) ?: 60
            val pixelRatio = ((targetW.toDouble() * targetH.toDouble()) / (1920.0 * 1080.0)).coerceIn(0.4, 8.0)
            val baseMbps = if (job.quality == BitrateQuality.ULTRA) 16.0 else 9.0
            val targetBitrateBps = ((baseMbps * pixelRatio).coerceIn(2.0, maxMbps.toDouble()) * 1_000_000.0).toInt()

            val preferredMime = if (job.codec == OutputCodec.H265) "video/hevc" else "video/avc"
            val encResult = createVideoEncoderWithFallback(
                preferredMime = preferredMime,
                targetW = targetW,
                targetH = targetH,
                targetBitrateBps = targetBitrateBps,
                fps = srcFps.toInt().coerceIn(1, 60)
            )
            encoder = encResult.codec
            val encoderInputSurface = encoder.createInputSurface()
            encoder.start()

            gpuUpscaler = GpuShaderUpscaler().apply {
                attachWindowSurface(encoderInputSurface, encResult.encodeWidth, encResult.encodeHeight)
            }

            // Configure decoder using flexible YUV420 Image output
            videoFormat.setInteger(
                MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible
            )
            decoder = MediaCodec.createDecoderByType(srcMime).apply {
                configure(videoFormat, null, null, 0)
                start()
            }

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4).apply {
                if (encResult.rotateForPortrait) {
                    setOrientationHint(90)
                }
            }
            var muxerVideoTrack = -1
            var muxerAudioTrack = -1
            var muxerStarted = false
            var decoderOutputFormat: MediaFormat = videoFormat

            val decInfo = MediaCodec.BufferInfo()
            val encInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var decodeDone = false
            var encodeDone = false

            var processedFrames = 0
            val startTimeNs = System.nanoTime()
            var lastEmitMs = 0L

            val engineStageLabel = if (onnxEngine != null) {
                "AI Upscaling (${onnxEngine.activeExecutionProvider})"
            } else {
                "GPU Fast-AI Upscaling"
            }

            onEmit(
                UpscaleJobProgress(
                    jobId = job.id,
                    stage = engineStageLabel,
                    progressFraction = 0.03f,
                    totalFrames = estimatedTotalFrames
                )
            )

            while (!encodeDone) {
                if (isCancelled()) throw InterruptedException("Cancelled by user")

                // 1. Feed compressed video samples to decoder
                if (!inputDone) {
                    val inIdx = decoder.dequeueInputBuffer(TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sampleSize = videoExtractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                decoder.queueInputBuffer(
                                    inIdx,
                                    0,
                                    sampleSize,
                                    videoExtractor.sampleTime,
                                    0
                                )
                                videoExtractor.advance()
                            }
                        }
                    }
                }

                // 2. Drain decoded frame -> upscale -> render onto encoder EGL surface
                if (!decodeDone) {
                    val outIdx = decoder.dequeueOutputBuffer(decInfo, TIMEOUT_US)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            decoderOutputFormat = runCatching { decoder.outputFormat }.getOrDefault(videoFormat)
                        }
                        outIdx >= 0 -> {
                            val isEos = (decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                            if (decInfo.size > 0) {
                                val image = decoder.getOutputImage(outIdx)
                                if (image != null) {
                                    val rawBitmap = yuvImageToBitmap(image, decoderOutputFormat)
                                    image.close()
                                    val frameBitmap = rotateBitmapIfNeeded(rawBitmap, srcRotation)

                                    val ptsNs = decInfo.presentationTimeUs.coerceAtLeast(0L) * 1000L
                                    if (onnxEngine != null) {
                                        val frameSpan = 0.91f / maxOf(estimatedTotalFrames, 1).toFloat()
                                        var lastTileEmitMs = 0L
                                        val upscaled = onnxEngine.upscaleFrame(
                                            source = frameBitmap,
                                            targetWidth = targetW,
                                            targetHeight = targetH,
                                            onCancelCheck = isCancelled,
                                            onTileProgress = { completedTiles, totalTiles ->
                                                val nowTileMs = System.currentTimeMillis()
                                                if (completedTiles == 1 ||
                                                    completedTiles == totalTiles ||
                                                    nowTileMs - lastTileEmitMs >= 160L
                                                ) {
                                                    lastTileEmitMs = nowTileMs
                                                    val tileFrac = completedTiles.toFloat() / totalTiles.coerceAtLeast(1).toFloat()
                                                    val overallFrac = (0.03f + (processedFrames + tileFrac) * frameSpan)
                                                        .coerceIn(0.03f, 0.94f)
                                                    val stageLabel = if (processedFrames == 0) {
                                                        "AI Frame 1 • tile $completedTiles/$totalTiles"
                                                    } else {
                                                        "$engineStageLabel • tile $completedTiles/$totalTiles"
                                                    }
                                                    onEmit(
                                                        UpscaleJobProgress(
                                                            jobId = job.id,
                                                            stage = stageLabel,
                                                            progressFraction = overallFrac,
                                                            processedFrames = processedFrames,
                                                            totalFrames = estimatedTotalFrames
                                                        )
                                                    )
                                                }
                                            }
                                        )
                                        gpuUpscaler.renderToAttachedSurface(
                                            source = upscaled,
                                            profile = job.profile,
                                            presentationTimeNs = ptsNs,
                                            usePassthroughOnly = true,
                                            rotateForPortrait = encResult.rotateForPortrait
                                        )
                                        upscaled.recycle()
                                    } else {
                                        gpuUpscaler.renderToAttachedSurface(
                                            source = frameBitmap,
                                            profile = job.profile,
                                            presentationTimeNs = ptsNs,
                                            usePassthroughOnly = false,
                                            rotateForPortrait = encResult.rotateForPortrait
                                        )
                                    }
                                    if (frameBitmap !== rawBitmap) frameBitmap.recycle()
                                    rawBitmap.recycle()

                                    processedFrames++
                                    val nowMs = System.currentTimeMillis()
                                    if (nowMs - lastEmitMs >= 160L) {
                                        lastEmitMs = nowMs
                                        val elapsedSec = ((System.nanoTime() - startTimeNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                                        val currentFps = (processedFrames / elapsedSec).toFloat()
                                        val frac = if (srcDurationUs > 0L) {
                                            (decInfo.presentationTimeUs.toFloat() / srcDurationUs.toFloat())
                                                .coerceIn(0.03f, 0.94f)
                                        } else {
                                            0.5f
                                        }
                                        val etaSec = if (estimatedTotalFrames > processedFrames && currentFps > 0.05f) {
                                            ((estimatedTotalFrames - processedFrames) / currentFps).toLong()
                                        } else {
                                            -1L
                                        }
                                        onEmit(
                                            UpscaleJobProgress(
                                                jobId = job.id,
                                                stage = engineStageLabel,
                                                progressFraction = frac,
                                                processedFrames = processedFrames,
                                                totalFrames = estimatedTotalFrames,
                                                fps = currentFps,
                                                etaSeconds = etaSec
                                            )
                                        )
                                    }
                                }
                            }
                            decoder.releaseOutputBuffer(outIdx, false)
                            if (isEos) {
                                decodeDone = true
                                encoder.signalEndOfInputStream()
                            }
                        }
                    }
                }

                // 3. Drain encoded video packets -> MediaMuxer
                while (true) {
                    val encOutIdx = encoder.dequeueOutputBuffer(encInfo, if (decodeDone) TIMEOUT_US else 0L)
                    if (encOutIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        break
                    } else if (encOutIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (!muxerStarted) {
                            muxerVideoTrack = muxer.addTrack(encoder.outputFormat)
                            if (audioTrackIndex != -1 && audioFormat != null) {
                                runCatching {
                                    muxerAudioTrack = muxer.addTrack(audioFormat)
                                }
                            }
                            muxer.start()
                            muxerStarted = true
                        }
                    } else if (encOutIdx >= 0) {
                        val encBuf = encoder.getOutputBuffer(encOutIdx)
                        if (encBuf != null && encInfo.size > 0 && muxerStarted &&
                            (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                        ) {
                            encBuf.position(encInfo.offset)
                            encBuf.limit(encInfo.offset + encInfo.size)
                            muxer.writeSampleData(muxerVideoTrack, encBuf, encInfo)
                        }
                        encoder.releaseOutputBuffer(encOutIdx, false)
                        if ((encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            encodeDone = true
                            break
                        }
                    }
                }
            }

            // 4. Verbatim Audio Track Passthrough (zero re-encoding, 100% synced)
            if (muxerStarted && muxerAudioTrack != -1 && audioTrackIndex != -1) {
                onEmit(
                    UpscaleJobProgress(
                        jobId = job.id,
                        stage = "Muxing original audio...",
                        progressFraction = 0.96f,
                        processedFrames = processedFrames,
                        totalFrames = maxOf(estimatedTotalFrames, processedFrames)
                    )
                )
                audioExtractor = MediaExtractor().apply {
                    setDataSource(context, uri, null)
                    selectTrack(audioTrackIndex)
                }
                val audioBuffer = ByteBuffer.allocate(256 * 1024)
                val audioInfo = MediaCodec.BufferInfo()
                while (!isCancelled()) {
                    audioBuffer.clear()
                    val read = audioExtractor.readSampleData(audioBuffer, 0)
                    if (read < 0) break
                    audioInfo.offset = 0
                    audioInfo.size = read
                    audioInfo.presentationTimeUs = audioExtractor.sampleTime
                    audioInfo.flags = audioExtractor.sampleFlags
                    muxer.writeSampleData(muxerAudioTrack, audioBuffer, audioInfo)
                    audioExtractor.advance()
                }
            }

            if (isCancelled()) throw InterruptedException("Cancelled by user")

            val elapsedSec = ((System.nanoTime() - startTimeNs) / 1_000_000_000.0).coerceAtLeast(0.05)
            val finalFps = (processedFrames / elapsedSec).toFloat()
            val done = UpscaleJobProgress(
                jobId = job.id,
                stage = "Completed",
                progressFraction = 1f,
                processedFrames = processedFrames,
                totalFrames = maxOf(estimatedTotalFrames, processedFrames),
                fps = finalFps,
                etaSeconds = 0L,
                outputPath = outputFile.absolutePath
            )
            onEmit(done)
            return done
        } finally {
            runCatching { gpuUpscaler?.close() }
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor?.release() }
        }
    }

    /**
     * Converts a decoded YUV_420_888 [Image] to an ARGB_8888 [Bitmap] using exact
     * BT.709 / BT.601 Limited-Range or Full-Range matrices matching [videoFormat].
     * Defaults to BT.709 Limited-Range for HD (>= 720p) and BT.601 Limited-Range for SD.
     */
    private fun yuvImageToBitmap(image: Image, videoFormat: MediaFormat): Bitmap {
        val w = image.width
        val h = image.height

        val colorStandard = if (videoFormat.containsKey(MediaFormat.KEY_COLOR_STANDARD)) {
            runCatching { videoFormat.getInteger(MediaFormat.KEY_COLOR_STANDARD) }
                .getOrDefault(if (maxOf(w, h) >= 720) MediaFormat.COLOR_STANDARD_BT709 else MediaFormat.COLOR_STANDARD_BT601_PAL)
        } else {
            if (maxOf(w, h) >= 720) MediaFormat.COLOR_STANDARD_BT709 else MediaFormat.COLOR_STANDARD_BT601_PAL
        }
        val colorRange = if (videoFormat.containsKey(MediaFormat.KEY_COLOR_RANGE)) {
            runCatching { videoFormat.getInteger(MediaFormat.KEY_COLOR_RANGE) }
                .getOrDefault(MediaFormat.COLOR_RANGE_LIMITED)
        } else {
            MediaFormat.COLOR_RANGE_LIMITED
        }

        val isFullRange = colorRange == MediaFormat.COLOR_RANGE_FULL
        val isBt709 = colorStandard == MediaFormat.COLOR_STANDARD_BT709 ||
            colorStandard == MediaFormat.COLOR_STANDARD_BT2020

        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]

        val yBuf = yPlane.buffer
        val uBuf = uPlane.buffer
        val vBuf = vPlane.buffer

        val yRowStride = yPlane.rowStride
        val yPixelStride = yPlane.pixelStride
        val uRowStride = uPlane.rowStride
        val uPixelStride = uPlane.pixelStride
        val vRowStride = vPlane.rowStride
        val vPixelStride = vPlane.pixelStride

        val pixels = IntArray(w * h)
        for (y in 0 until h) {
            val yRowOffset = y * yRowStride
            val uvRow = y shr 1
            val uRowOffset = uvRow * uRowStride
            val vRowOffset = uvRow * vRowStride
            val outOffset = y * w
            for (x in 0 until w) {
                val uvCol = x shr 1
                val yVal = yBuf.get(yRowOffset + x * yPixelStride).toInt() and 0xFF
                val uVal = (uBuf.get(uRowOffset + uvCol * uPixelStride).toInt() and 0xFF) - 128
                val vVal = (vBuf.get(vRowOffset + uvCol * vPixelStride).toInt() and 0xFF) - 128

                val r: Int
                val g: Int
                val b: Int
                if (isFullRange) {
                    if (isBt709) {
                        r = (yVal + 1.574800f * vVal).toInt().coerceIn(0, 255)
                        g = (yVal - 0.187324f * uVal - 0.468124f * vVal).toInt().coerceIn(0, 255)
                        b = (yVal + 1.855600f * uVal).toInt().coerceIn(0, 255)
                    } else {
                        r = (yVal + 1.402000f * vVal).toInt().coerceIn(0, 255)
                        g = (yVal - 0.344136f * uVal - 0.714136f * vVal).toInt().coerceIn(0, 255)
                        b = (yVal + 1.772000f * uVal).toInt().coerceIn(0, 255)
                    }
                } else {
                    val yF = (yVal - 16).coerceAtLeast(0) * 1.164383f
                    if (isBt709) {
                        r = (yF + 1.792741f * vVal).toInt().coerceIn(0, 255)
                        g = (yF - 0.213249f * uVal - 0.532909f * vVal).toInt().coerceIn(0, 255)
                        b = (yF + 2.112402f * uVal).toInt().coerceIn(0, 255)
                    } else {
                        r = (yF + 1.596027f * vVal).toInt().coerceIn(0, 255)
                        g = (yF - 0.391762f * uVal - 0.812968f * vVal).toInt().coerceIn(0, 255)
                        b = (yF + 2.017232f * uVal).toInt().coerceIn(0, 255)
                    }
                }
                pixels[outOffset + x] = Color.rgb(r, g, b)
            }
        }
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
        return bitmap
    }

    private fun rotateBitmapIfNeeded(source: Bitmap, rotationDegrees: Int): Bitmap {
        val norm = ((rotationDegrees % 360) + 360) % 360
        if (norm == 0) return source
        val matrix = Matrix().apply { postRotate(norm.toFloat()) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    private data class EncoderSelection(
        val codec: MediaCodec,
        val mime: String,
        val encodeWidth: Int,
        val encodeHeight: Int,
        val rotateForPortrait: Boolean
    )

    private fun isSoftwareEncoder(info: MediaCodecInfo): Boolean {
        val lower = info.name.lowercase()
        val isKnownSw = lower.startsWith("c2.android.") || lower.startsWith("omx.google.")
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            info.isSoftwareOnly || isKnownSw
        } else {
            isKnownSw
        }
    }

    /**
     * Scans `MediaCodecList(ALL_CODECS)` and returns the best encoder name for `(mime, encWidth, encHeight)`:
     *  1) Hardware encoders supporting `(encWidth, encHeight)` first (preferring size+rate match).
     *  2) Software encoders (`c2.android.hevc.encoder`, `c2.android.avc.encoder`, `OMX.google.*`)
     *     supporting `(encWidth, encHeight)` (or `areSizeAndRateSupported`) as fallback.
     */
    private fun selectEncoderName(
        mime: String,
        encWidth: Int,
        encHeight: Int,
        fps: Int = 30
    ): String? {
        return selectEncoderCandidates(mime, encWidth, encHeight, fps).firstOrNull()
    }

    private fun selectEncoderCandidates(
        mime: String,
        encWidth: Int,
        encHeight: Int,
        fps: Int = 30
    ): List<String> {
        val hwRate = mutableListOf<String>()
        val hwSize = mutableListOf<String>()
        val swRate = mutableListOf<String>()
        val swSize = mutableListOf<String>()

        runCatching {
            val list = MediaCodecList(MediaCodecList.ALL_CODECS)
            for (info in list.codecInfos) {
                if (!info.isEncoder) continue
                if (!info.supportedTypes.any { it.equals(mime, ignoreCase = true) }) continue
                val caps = runCatching { info.getCapabilitiesForType(mime) }.getOrNull() ?: continue
                val videoCaps = caps.videoCapabilities ?: continue

                val supportsRate = runCatching {
                    videoCaps.areSizeAndRateSupported(encWidth, encHeight, fps.toDouble())
                }.getOrDefault(false)
                val supportsSize = supportsRate || runCatching {
                    videoCaps.isSizeSupported(encWidth, encHeight)
                }.getOrDefault(false)

                if (!supportsSize) continue

                if (isSoftwareEncoder(info)) {
                    if (supportsRate) swRate.add(info.name) else swSize.add(info.name)
                } else {
                    if (supportsRate) hwRate.add(info.name) else hwSize.add(info.name)
                }
            }
        }

        return buildList {
            addAll(hwRate)
            addAll(hwSize)
            addAll(swRate)
            addAll(swSize)
        }.distinct()
    }

    private fun queryEncoderSupportedHeightsUpper(mime: String, hardwareOnly: Boolean): Int? {
        var bestUpper: Int? = null
        runCatching {
            val list = MediaCodecList(MediaCodecList.ALL_CODECS)
            for (info in list.codecInfos) {
                if (!info.isEncoder) continue
                if (!info.supportedTypes.any { it.equals(mime, ignoreCase = true) }) continue
                if (hardwareOnly && isSoftwareEncoder(info)) continue
                val caps = runCatching { info.getCapabilitiesForType(mime) }.getOrNull() ?: continue
                val upperH = caps.videoCapabilities?.supportedHeights?.upper ?: continue
                if (upperH > (bestUpper ?: 0)) {
                    bestUpper = upperH
                }
            }
        }
        return bestUpper
    }

    /**
     * Safely initializes a video encoder with explicit BT.709 Limited-Range SDR color metadata.
     *
     * Uses `MediaCodecList(ALL_CODECS)` with hardware-first -> software-fallback selection:
     *  1) Tries hardware encoders first at both portrait `(targetW, targetH)` and rotated landscape
     *     `(targetH, targetW)` (paired with GPU -90° rotation + `MediaMuxer.setOrientationHint(90)`).
     *  2) If no hardware encoder supports the target size (e.g. 1080p-capped devices), falls back
     *     to built-in Android software encoders (`c2.android.hevc.encoder` / `c2.android.avc.encoder`
     *     / `OMX.google.*`) via `MediaCodec.createByCodecName(...)`.
     */
    private fun createVideoEncoderWithFallback(
        preferredMime: String,
        targetW: Int,
        targetH: Int,
        targetBitrateBps: Int,
        fps: Int
    ): EncoderSelection {
        val mimes = buildList {
            add(preferredMime)
            val alt = if (preferredMime == MediaFormat.MIMETYPE_VIDEO_HEVC) {
                MediaFormat.MIMETYPE_VIDEO_AVC
            } else {
                MediaFormat.MIMETYPE_VIDEO_HEVC
            }
            add(alt)
        }
        val bitrateCandidates = listOf(
            targetBitrateBps.coerceIn(1_500_000, 60_000_000),
            (targetBitrateBps / 2).coerceIn(1_500_000, 24_000_000),
            8_000_000
        ).distinct()

        val colorFlagAttempts = listOf(true, false)
        var lastError: Throwable? = null

        // Phase 1: Hardware encoders across preferred/alt MIME (and rotated landscape for portrait targets).
        // Phase 2: Software encoders (c2.android.hevc/avc, OMX.google.*) for true 2K/4K on 1080p-capped chips.
        for (preferHardwarePhase in listOf(true, false)) {
            for (mime in mimes) {
                val upperH = queryEncoderSupportedHeightsUpper(mime, hardwareOnly = preferHardwarePhase)
                val mustRotateFirst = targetH > targetW && upperH != null && targetH > upperH
                val dimensionAttempts = buildList {
                    if (mustRotateFirst) {
                        add(Triple(targetH, targetW, true))
                        add(Triple(targetW, targetH, false))
                    } else {
                        add(Triple(targetW, targetH, false))
                        if (targetH > targetW) {
                            add(Triple(targetH, targetW, true))
                        }
                    }
                }

                for ((encW, encH, rotatePortrait) in dimensionAttempts) {
                    val bestName = selectEncoderName(mime, encW, encH, fps)
                    val matchingNames = selectEncoderCandidates(mime, encW, encH, fps)
                        .filter { name ->
                            val isSw = name.startsWith("c2.android.", ignoreCase = true) ||
                                name.startsWith("omx.google.", ignoreCase = true)
                            if (preferHardwarePhase) !isSw else isSw
                        }
                    val namesToTry = buildList {
                        addAll(matchingNames)
                        if (!preferHardwarePhase && bestName != null && bestName !in matchingNames) {
                            add(bestName)
                        }
                        if (isEmpty() && !preferHardwarePhase) {
                            // Safe last-resort fallback to default system encoder for this MIME
                            add("")
                        }
                    }

                    for (codecName in namesToTry) {
                        for (includeColorMeta in colorFlagAttempts) {
                            for (bitrate in bitrateCandidates) {
                                var candidate: MediaCodec? = null
                                try {
                                    val format = MediaFormat.createVideoFormat(mime, encW, encH).apply {
                                        setInteger(
                                            MediaFormat.KEY_COLOR_FORMAT,
                                            MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
                                        )
                                        setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                                        setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                                        setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                                        if (includeColorMeta) {
                                            setInteger(
                                                MediaFormat.KEY_COLOR_STANDARD,
                                                MediaFormat.COLOR_STANDARD_BT709
                                            )
                                            setInteger(
                                                MediaFormat.KEY_COLOR_RANGE,
                                                MediaFormat.COLOR_RANGE_LIMITED
                                            )
                                            setInteger(
                                                MediaFormat.KEY_COLOR_TRANSFER,
                                                MediaFormat.COLOR_TRANSFER_SDR_VIDEO
                                            )
                                        }
                                    }
                                    candidate = if (codecName.isNotEmpty()) {
                                        MediaCodec.createByCodecName(codecName)
                                    } else {
                                        MediaCodec.createEncoderByType(mime)
                                    }
                                    candidate.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                                    return EncoderSelection(candidate, mime, encW, encH, rotatePortrait)
                                } catch (t: Throwable) {
                                    lastError = t
                                    runCatching { candidate?.release() }
                                }
                            }
                        }
                    }
                }
            }
        }
        throw IllegalStateException(
            "No compatible video encoder found for ${targetW}×${targetH} (${lastError?.localizedMessage ?: "unsupported format"})."
        )
    }

    private const val TIMEOUT_US = 10_000L
}
