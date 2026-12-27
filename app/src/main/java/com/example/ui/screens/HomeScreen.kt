package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.Hd
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Queue
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.rounded.AddToQueue
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.BitrateQuality
import com.example.data.ContentProfile
import com.example.data.FormatUtils
import com.example.data.OutputCodec
import com.example.data.ScaleFactor
import com.example.data.SelectedVideoInfo
import com.example.data.StudioConfigState
import com.example.data.UpscaleEngine
import com.example.remote.EclipseRemoteConfig
import com.example.remote.RemoteBannerCard
import com.example.ui.components.AppLauncherIcon
import com.example.ui.components.BeforeAfterPreviewDialog
import com.example.ui.components.GlowingGradientButton
import com.example.ui.components.HeroArtworkBackground
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassFeatureTile
import com.example.ui.components.LiquidGlassPill
import com.example.ui.components.UpscaleXWordmark
import com.example.ui.theme.upscaleColors

@Composable
fun HomeScreen(
    studioState: StudioConfigState,
    remoteConfig: EclipseRemoteConfig,
    queueCount: Int,
    onVideoPicked: (android.net.Uri) -> Unit,
    onClearVideo: () -> Unit,
    onToggle4xBoost: () -> Unit,
    onToggleHdQuality: () -> Unit,
    onToggleAiEnhancement: () -> Unit,
    onToggleFastProcessing: () -> Unit,
    onSelectEngine: (UpscaleEngine) -> Unit,
    onSelectScale: (ScaleFactor) -> Unit,
    onSelectProfile: (ContentProfile) -> Unit,
    onSelectCodec: (OutputCodec) -> Unit,
    onAddToQueue: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Video-only document picker (zero image picker, zero storage permission)
    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onVideoPicked(uri)
        }
    }

    var showPreviewDialog by remember { mutableStateOf(false) }

    val heroImageUrl = remoteConfig.remoteVars[EclipseRemoteConfig.VAR_HERO_IMAGE_URL].orEmpty()
    val maxOutputHeight = remoteConfig.remoteVars[EclipseRemoteConfig.VAR_MAX_OUTPUT_HEIGHT]
        ?.toIntOrNull() ?: 2160
    val esrganEnabled = remoteConfig.featureFlags[EclipseRemoteConfig.FLAG_REALESRGAN_VIDEO_AI] ?: true
    val gpuFastEnabled = remoteConfig.featureFlags[EclipseRemoteConfig.FLAG_GPU_FAST_UPSCALE] ?: true
    val cloudEnabled = remoteConfig.featureFlags[EclipseRemoteConfig.FLAG_CLOUD_WORKER] ?: true

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Brand Bar
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppLauncherIcon(
                        size = 38.dp,
                        cornerRadius = 11.dp,
                        contentDescription = stringResource(R.string.app_name)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.3).sp
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Video-Only AI Studio",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    // Queue quick badge button (48dp touch target)
                    IconButton(
                        onClick = onOpenQueue,
                        modifier = Modifier.testTag("top_bar_queue_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Queue,
                                contentDescription = "Open Upscale Queue",
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.size(23.dp)
                            )
                            if (queueCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (queueCount > 9) "9+" else queueCount.toString(),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                        }
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("top_bar_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Open Settings",
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }
            }

            // Optional Eclipse Core Remote Banner
            if (remoteConfig.banner.enabled) {
                item {
                    RemoteBannerCard(banner = remoteConfig.banner)
                }
            }

            // Full-bleed Hero Card with HeroArtworkBackground
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(28.dp))
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.upscaleColors.glassBorder,
                            shape = RoundedCornerShape(28.dp)
                        )
                ) {
                    HeroArtworkBackground(
                        remoteHeroUrl = heroImageUrl,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 22.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            // Top pill
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LiquidGlassPill(
                                    text = stringResource(R.string.hero_pill_text),
                                    icon = Icons.Outlined.Verified,
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Hero Brand Wordmark Block
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                UpscaleXWordmark(scale = 1.02f)

                                // "— 4x Video Upscaling —" with subtle horizontal accent hairlines
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(1.dp)
                                            .background(
                                                Brush.horizontalGradient(
                                                    listOf(
                                                        Color.Transparent,
                                                        MaterialTheme.upscaleColors.cyanGlow.copy(alpha = 0.65f)
                                                    )
                                                )
                                            )
                                    )
                                    Text(
                                        text = stringResource(R.string.app_subtitle),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            letterSpacing = 0.6.sp
                                        ),
                                        color = MaterialTheme.upscaleColors.cyanGlow,
                                        maxLines = 1
                                    )
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(1.dp)
                                            .background(
                                                Brush.horizontalGradient(
                                                    listOf(
                                                        MaterialTheme.upscaleColors.buttonGradientStart.copy(alpha = 0.65f),
                                                        Color.Transparent
                                                    )
                                                )
                                            )
                                    )
                                }

                                Text(
                                    text = stringResource(R.string.app_tagline),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        letterSpacing = 0.8.sp
                                    ),
                                    color = Color.White.copy(alpha = 0.80f)
                                )
                            }

                            // Prominent glowing gradient "Select Video" CTA
                            GlowingGradientButton(
                                onClick = {
                                    videoPickerLauncher.launch(arrayOf("video/*"))
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(72.dp),
                                shape = RoundedCornerShape(22.dp),
                                testTag = "select_video_button"
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.20f))
                                            .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.select_video_title),
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = Color.White
                                        )
                                        Text(
                                            text = stringResource(R.string.select_video_subtitle),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.85f)
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }

                            // 4-Column Compact Liquid Glass Feature Tiles
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                LiquidGlassFeatureTile(
                                    title = stringResource(R.string.tile_4x_boost),
                                    activeLabel = studioState.scale.label,
                                    icon = Icons.Rounded.Bolt,
                                    selected = studioState.scale == ScaleFactor.X4,
                                    onClick = onToggle4xBoost,
                                    modifier = Modifier.weight(1f),
                                    testTag = "tile_4x_boost"
                                )
                                LiquidGlassFeatureTile(
                                    title = stringResource(R.string.tile_hd_quality),
                                    activeLabel = studioState.quality.label,
                                    icon = Icons.Outlined.Hd,
                                    selected = studioState.quality == BitrateQuality.ULTRA,
                                    onClick = onToggleHdQuality,
                                    modifier = Modifier.weight(1f),
                                    testTag = "tile_hd_quality"
                                )
                                LiquidGlassFeatureTile(
                                    title = stringResource(R.string.tile_ai_enhancement),
                                    activeLabel = if (studioState.engine == UpscaleEngine.REAL_ESRGAN_ONNX) "ESRGAN" else "GPU",
                                    icon = Icons.Rounded.AutoAwesome,
                                    selected = studioState.engine == UpscaleEngine.REAL_ESRGAN_ONNX,
                                    enabled = esrganEnabled || gpuFastEnabled,
                                    onClick = onToggleAiEnhancement,
                                    modifier = Modifier.weight(1f),
                                    testTag = "tile_ai_enhancement"
                                )
                                LiquidGlassFeatureTile(
                                    title = stringResource(R.string.tile_fast_processing),
                                    activeLabel = if (studioState.engine == UpscaleEngine.CLOUD_WORKER) "Cloud" else "Fast",
                                    icon = Icons.Outlined.Speed,
                                    selected = studioState.engine == UpscaleEngine.GPU_FAST_AI ||
                                        studioState.engine == UpscaleEngine.CLOUD_WORKER,
                                    enabled = gpuFastEnabled || cloudEnabled,
                                    onClick = onToggleFastProcessing,
                                    modifier = Modifier.weight(1f),
                                    testTag = "tile_fast_processing"
                                )
                            }
                        }
                    }
                }
            }

            // Loading state while probing selected video metadata
            item {
                AnimatedVisibility(visible = studioState.isLoadingMetadata) {
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Reading video metadata...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Sleek Liquid Glass Video Job Config Card (revealed after selecting a video)
            item {
                AnimatedVisibility(
                    visible = studioState.selectedVideo != null && !studioState.isLoadingMetadata,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    val video = studioState.selectedVideo
                    if (video != null) {
                        VideoJobConfigCard(
                            video = video,
                            state = studioState,
                            maxOutputHeight = maxOutputHeight,
                            esrganEnabled = esrganEnabled,
                            gpuFastEnabled = gpuFastEnabled,
                            cloudEnabled = cloudEnabled,
                            onClear = onClearVideo,
                            onChangeVideo = { videoPickerLauncher.launch(arrayOf("video/*")) },
                            onSelectEngine = onSelectEngine,
                            onSelectScale = onSelectScale,
                            onSelectProfile = onSelectProfile,
                            onSelectCodec = onSelectCodec,
                            onPreviewFrame = { showPreviewDialog = true },
                            onAddToQueue = onAddToQueue
                        )
                    }
                }
            }

            // Subtle compact studio hint when no video is selected yet
            if (studioState.selectedVideo == null && !studioState.isLoadingMetadata) {
                item {
                    LiquidGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
                                                MaterialTheme.upscaleColors.accentGlow.copy(alpha = 0.24f)
                                            )
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Ready for Video Upscaling",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Pick any MP4, MKV, MOV, or WebM video to configure 2x/4x AI enhancement, codec, and queue processing.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }

    val selectedForPreview = studioState.selectedVideo
    if (showPreviewDialog && selectedForPreview != null) {
        BeforeAfterPreviewDialog(
            video = selectedForPreview,
            engine = studioState.engine,
            scale = studioState.scale,
            profile = studioState.profile,
            codec = studioState.codec,
            maxOutputHeight = maxOutputHeight,
            onDismiss = { showPreviewDialog = false }
        )
    }
}

@Composable
private fun VideoJobConfigCard(
    video: SelectedVideoInfo,
    state: StudioConfigState,
    maxOutputHeight: Int,
    esrganEnabled: Boolean,
    gpuFastEnabled: Boolean,
    cloudEnabled: Boolean,
    onClear: () -> Unit,
    onChangeVideo: () -> Unit,
    onSelectEngine: (UpscaleEngine) -> Unit,
    onSelectScale: (ScaleFactor) -> Unit,
    onSelectProfile: (ContentProfile) -> Unit,
    onSelectCodec: (OutputCodec) -> Unit,
    onPreviewFrame: () -> Unit,
    onAddToQueue: () -> Unit
) {
    LiquidGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("video_job_config_card"),
        strong = true,
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Selected file header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                        .clickable { onChangeVideo() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Movie,
                        contentDescription = "Change video",
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = video.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(FormatUtils.formatDuration(video.durationMs))
                            append(" • ")
                            append(FormatUtils.formatFileSize(video.sizeBytes))
                            append(" • ")
                            append(video.fpsLabel())
                            append(if (video.hasAudio) " • Audio" else " • No audio")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onClear,
                    modifier = Modifier.testTag("clear_selected_video_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Clear selected video",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Source -> Target resolution strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.65f))
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Original",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = video.resolutionLabel(),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(20.dp)
                )
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Target (${state.scale.label})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = video.formattedTargetLabel(state.scale, maxOutputHeight, state.codec),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            // Engine Selector (gated by Eclipse Core flags)
            SectionLabel("Upscale Engine")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                UpscaleEngine.entries.forEach { engine ->
                    val enabled = when (engine) {
                        UpscaleEngine.REAL_ESRGAN_ONNX -> esrganEnabled
                        UpscaleEngine.GPU_FAST_AI -> gpuFastEnabled
                        UpscaleEngine.CLOUD_WORKER -> cloudEnabled
                    }
                    val selected = state.engine == engine
                    val icon = when (engine) {
                        UpscaleEngine.REAL_ESRGAN_ONNX -> Icons.Outlined.AutoAwesome
                        UpscaleEngine.GPU_FAST_AI -> Icons.Outlined.Speed
                        UpscaleEngine.CLOUD_WORKER -> Icons.Outlined.CloudUpload
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (selected && enabled) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                }
                            )
                            .border(
                                width = 1.dp,
                                color = if (selected && enabled) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                },
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable(enabled = enabled) { onSelectEngine(engine) }
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = when {
                                !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                selected -> MaterialTheme.colorScheme.secondary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(19.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = engine.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                            )
                            Text(
                                text = if (enabled) engine.description else "Disabled via Eclipse Core",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.45f)
                            )
                        }
                    }
                }
            }

            // Scale + Codec row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionLabel("Scale")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ScaleFactor.entries.forEach { scale ->
                            OptionChip(
                                label = scale.label,
                                selected = state.scale == scale,
                                onClick = { onSelectScale(scale) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionLabel("Codec")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutputCodec.entries.forEach { codec ->
                            OptionChip(
                                label = codec.label,
                                selected = state.codec == codec,
                                onClick = { onSelectCodec(codec) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Content Profile
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionLabel("Content Profile")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ContentProfile.entries.forEach { profile ->
                        OptionChip(
                            label = profile.label,
                            selected = state.profile == profile,
                            onClick = { onSelectProfile(profile) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Before / After Frame Preview action
            OutlinedButton(
                onClick = onPreviewFrame,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("preview_frame_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Compare,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Preview Frame (Before / After)",
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Primary Action: Add to Upscale Queue
            GlowingGradientButton(
                onClick = onAddToQueue,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp),
                testTag = "add_to_queue_button"
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddToQueue,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Add to Upscale Queue",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun OptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                }
            )
            .border(
                width = 1.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                },
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
