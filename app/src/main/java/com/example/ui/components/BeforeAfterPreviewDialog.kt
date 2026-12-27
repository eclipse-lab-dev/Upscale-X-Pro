package com.example.ui.components

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.data.ContentProfile
import com.example.data.OutputCodec
import com.example.data.ScaleFactor
import com.example.data.SelectedVideoInfo
import com.example.data.UpscaleEngine
import com.example.engine.EsrganModelSpec
import com.example.engine.GpuShaderUpscaler
import com.example.engine.ModelDownloadManager
import com.example.engine.OnnxRealEsrganEngine
import com.example.ui.theme.upscaleColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private sealed interface PreviewState {
    data object Loading : PreviewState
    data class Ready(
        val beforeBitmap: Bitmap,
        val afterBitmap: Bitmap,
        val beforeImage: ImageBitmap,
        val afterImage: ImageBitmap,
        val engineUsedLabel: String,
        val aspectRatio: Float
    ) : PreviewState
    data class Error(val message: String) : PreviewState
}

/**
 * 100% solid opaque Material 3 modal dialog with an interactive draggable
 * Before/After split-screen frame comparison and 1x / 2x zoom toggle.
 */
@Composable
fun BeforeAfterPreviewDialog(
    video: SelectedVideoInfo,
    engine: UpscaleEngine,
    scale: ScaleFactor,
    profile: ContentProfile,
    codec: OutputCodec,
    maxOutputHeight: Int,
    preferredModelId: String? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var previewState by remember(video.uriString, engine, scale, profile) {
        mutableStateOf<PreviewState>(PreviewState.Loading)
    }
    var splitFraction by remember { mutableFloatStateOf(0.5f) }
    var zoomed by remember { mutableStateOf(false) }

    val animatedZoom by animateFloatAsState(
        targetValue = if (zoomed) 2.0f else 1.0f,
        animationSpec = tween(220),
        label = "preview_zoom"
    )

    // Ensure generated bitmaps are released cleanly when dialog closes or re-runs
    DisposableEffect(previewState) {
        val current = previewState
        onDispose {
            if (current is PreviewState.Ready) {
                if (!current.beforeBitmap.isRecycled) current.beforeBitmap.recycle()
                if (!current.afterBitmap.isRecycled) current.afterBitmap.recycle()
            }
        }
    }

    LaunchedEffect(video.uriString, engine, scale, profile) {
        previewState = PreviewState.Loading
        previewState = withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, Uri.parse(video.uriString))
                val sampleTimeUs = ((video.durationMs.coerceAtLeast(1000L) * 0.15) * 1000.0).toLong()
                val rawFrame = retriever.getFrameAtTime(sampleTimeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: return@withContext PreviewState.Error("Unable to extract a sample frame from this video.")

                // Keep preview input bounded for crisp speed & safe memory
                val maxPreviewInput = 480
                val srcLongEdge = maxOf(rawFrame.width, rawFrame.height).coerceAtLeast(1)
                val inputBitmap = if (srcLongEdge > maxPreviewInput) {
                    val ratio = maxPreviewInput.toFloat() / srcLongEdge.toFloat()
                    val w = (rawFrame.width * ratio).roundToInt().coerceAtLeast(64)
                    val h = (rawFrame.height * ratio).roundToInt().coerceAtLeast(64)
                    Bitmap.createScaledBitmap(rawFrame, w, h, true).also {
                        if (it !== rawFrame) rawFrame.recycle()
                    }
                } else {
                    rawFrame
                }

                val outW = ((inputBitmap.width * scale.multiplier) / 16) * 16
                val outH = ((inputBitmap.height * scale.multiplier) / 16) * 16
                val safeOutW = outW.coerceIn(128, 1920)
                val safeOutH = outH.coerceIn(128, 1920)

                val modelSpec = EsrganModelSpec.forSelection(scale, profile, preferredModelId)
                val modelFile = if (engine == UpscaleEngine.REAL_ESRGAN_ONNX) {
                    ModelDownloadManager.getDownloadedModelFile(context, modelSpec)
                } else {
                    null
                }

                val (upscaled, label) = if (modelFile != null) {
                    try {
                        OnnxRealEsrganEngine(modelFile).use { onnx ->
                            val out = onnx.upscaleFrame(inputBitmap, safeOutW, safeOutH)
                            Pair(out, "Real-ESRGAN (${onnx.activeExecutionProvider})")
                        }
                    } catch (_: Throwable) {
                        val fallback = GpuShaderUpscaler().use { gpu ->
                            gpu.upscaleBitmap(inputBitmap, safeOutW, safeOutH, profile)
                        }
                        Pair(fallback, "GPU Fast-AI Fallback")
                    }
                } else {
                    val out = GpuShaderUpscaler().use { gpu ->
                        gpu.upscaleBitmap(inputBitmap, safeOutW, safeOutH, profile)
                    }
                    val engineNote = if (engine == UpscaleEngine.REAL_ESRGAN_ONNX) {
                        "GPU Fast-AI (download model for ONNX)"
                    } else {
                        "GPU Fast-AI (${profile.label})"
                    }
                    Pair(out, engineNote)
                }

                val beforeScaled = if (inputBitmap.width == upscaled.width && inputBitmap.height == upscaled.height) {
                    inputBitmap
                } else {
                    Bitmap.createScaledBitmap(inputBitmap, upscaled.width, upscaled.height, true).also {
                        inputBitmap.recycle()
                    }
                }

                val ratio = (upscaled.width.toFloat() / upscaled.height.toFloat()).coerceIn(0.6f, 2.0f)
                PreviewState.Ready(
                    beforeBitmap = beforeScaled,
                    afterBitmap = upscaled,
                    beforeImage = beforeScaled.asImageBitmap(),
                    afterImage = upscaled.asImageBitmap(),
                    engineUsedLabel = label,
                    aspectRatio = ratio
                )
            } catch (t: Throwable) {
                PreviewState.Error(t.localizedMessage ?: "Preview generation failed.")
            } finally {
                runCatching { retriever.release() }
            }
        }
    }

    SolidGlassDialog(onDismissRequest = onDismiss) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Before / After Preview",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = video.resolutionLabel(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = video.formattedTargetLabel(scale, maxOutputHeight, codec),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("close_preview_dialog_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Close preview",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        when (val current = previewState) {
            PreviewState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 3.dp
                        )
                        Text(
                            text = "Upscaling sample frame (~15%)...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            is PreviewState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = current.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.upscaleColors.errorAccent,
                        textAlign = TextAlign.Center
                    )
                }
            }

            is PreviewState.Ready -> {
                val density = LocalDensity.current
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(current.aspectRatio)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                val frac = (change.position.x / size.width.toFloat()).coerceIn(0.05f, 0.95f)
                                splitFraction = frac
                            }
                        }
                        .testTag("split_preview_canvas")
                ) {
                    val widthPx = with(density) { maxWidth.toPx() }
                    val dividerOffsetX = (widthPx * splitFraction).roundToInt()

                    // Layer 1: AFTER (full frame)
                    Image(
                        bitmap = current.afterImage,
                        contentDescription = "After upscaled frame",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = animatedZoom
                                scaleY = animatedZoom
                            }
                    )

                    // Layer 2: BEFORE (clipped to left of divider)
                    Image(
                        bitmap = current.beforeImage,
                        contentDescription = "Before original frame",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithContent {
                                clipRect(right = size.width * splitFraction) {
                                    this@drawWithContent.drawContent()
                                }
                            }
                            .graphicsLayer {
                                scaleX = animatedZoom
                                scaleY = animatedZoom
                            }
                    )

                    // Labels
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.72f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Before",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White
                        )
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.88f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "After",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White
                        )
                    }

                    // Draggable vertical split line & handle
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(2.dp)
                            .offset { IntOffset(dividerOffsetX - 1, 0) }
                            .background(Color.White)
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .offset {
                                val halfHandle = with(density) { 18.dp.roundToPx() }
                                IntOffset(dividerOffsetX - halfHandle, 0)
                            }
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface)
                            .border(2.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CompareArrows,
                            contentDescription = "Drag to compare",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = current.engineUsedLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = { zoomed = !zoomed },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("preview_zoom_toggle_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = if (zoomed) Icons.Outlined.ZoomOut else Icons.Outlined.ZoomIn,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (zoomed) "2x Zoom" else "1x Zoom")
                    }
                }
            }
        }
    }
}
