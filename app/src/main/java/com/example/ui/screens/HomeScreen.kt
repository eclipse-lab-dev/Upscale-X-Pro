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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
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
    selectedOnnxModelId: String = "",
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
        ?.toIntOrNull() ?: 8192
    val esrganEnabled = remoteConfig.featureFlags[EclipseRemoteConfig.FLAG_REALESRGAN_VIDEO_AI] ?: true
    val gpuFastEnabled = remoteConfig.featureFlags[EclipseRemoteConfig.FLAG_GPU_FAST_UPSCALE] ?: true
    val cloudEnabled = remoteConfig.featureFlags[EclipseRemoteConfig.FLAG_CLOUD_WORKER] ?: true

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 600.dp

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Optional Eclipse Core Remote Banner (shown above hero only when enabled)
            if (remoteConfig.banner.enabled) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        RemoteBannerCard(
                            banner = remoteConfig.banner,
                            modifier = Modifier.widthIn(max = 960.dp)
                        )
                    }
                }
            }

            // Responsive Hero Section: Full-bleed portrait vs side-by-side landscape/tablet
            item {
                if (isWide) {
                    WideLandscapeHero(
                        heroImageUrl = heroImageUrl,
                        hasBannerAbove = remoteConfig.banner.enabled,
                        queueCount = queueCount,
                        studioState = studioState,
                        esrganEnabled = esrganEnabled,
                        gpuFastEnabled = gpuFastEnabled,
                        cloudEnabled = cloudEnabled,
                        onSelectVideo = { videoPickerLauncher.launch(arrayOf("video/*")) },
                        onToggle4xBoost = onToggle4xBoost,
                        onToggleHdQuality = onToggleHdQuality,
                        onToggleAiEnhancement = onToggleAiEnhancement,
                        onToggleFastProcessing = onToggleFastProcessing,
                        onOpenQueue = onOpenQueue,
                        onOpenSettings = onOpenSettings
                    )
                } else {
                    PortraitFullBleedHero(
                        heroImageUrl = heroImageUrl,
                        hasBannerAbove = remoteConfig.banner.enabled,
                        queueCount = queueCount,
                        studioState = studioState,
                        esrganEnabled = esrganEnabled,
                        gpuFastEnabled = gpuFastEnabled,
                        cloudEnabled = cloudEnabled,
                        onSelectVideo = { videoPickerLauncher.launch(arrayOf("video/*")) },
                        onToggle4xBoost = onToggle4xBoost,
                        onToggleHdQuality = onToggleHdQuality,
                        onToggleAiEnhancement = onToggleAiEnhancement,
                        onToggleFastProcessing = onToggleFastProcessing,
                        onOpenQueue = onOpenQueue,
                        onOpenSettings = onOpenSettings
                    )
                }
            }

            // Loading state while probing selected video metadata
            item {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedVisibility(
                        visible = studioState.isLoadingMetadata,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 760.dp)
                            .padding(horizontal = 16.dp)
                    ) {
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
            }

            // Sleek Liquid Glass Video Job Config Card (revealed after selecting a video)
            item {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedVisibility(
                        visible = studioState.selectedVideo != null && !studioState.isLoadingMetadata,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 760.dp)
                            .padding(horizontal = 16.dp)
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
            }

            // Subtle compact studio hint when no video is selected yet
            if (studioState.selectedVideo == null && !studioState.isLoadingMetadata) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        LiquidGlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 760.dp)
                                .padding(horizontal = 16.dp),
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
                                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                                                    MaterialTheme.upscaleColors.cyanGlow.copy(alpha = 0.22f)
                                                )
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.upscaleColors.cyanGlow,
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
            }

            item { Spacer(modifier = Modifier.height(10.dp)) }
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
            preferredModelId = selectedOnnxModelId,
            onDismiss = { showPreviewDialog = false }
        )
    }
}

@Composable
private fun PortraitFullBleedHero(
    heroImageUrl: String,
    hasBannerAbove: Boolean,
    queueCount: Int,
    studioState: StudioConfigState,
    esrganEnabled: Boolean,
    gpuFastEnabled: Boolean,
    cloudEnabled: Boolean,
    onSelectVideo: () -> Unit,
    onToggle4xBoost: () -> Unit,
    onToggleHdQuality: () -> Unit,
    onToggleAiEnhancement: () -> Unit,
    onToggleFastProcessing: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenSettings: () -> Unit
) {
    HeroArtworkBackground(
        remoteHeroUrl = heroImageUrl,
        imageAlignment = Alignment.TopCenter,
        bottomScrimOnly = true,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 460.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 460.dp)
        ) {
            // Minimal floating top bar (edge-to-edge behind status bar)
            MinimalFloatingTopBar(
                queueCount = queueCount,
                applyStatusBarsPadding = !hasBannerAbove,
                onOpenQueue = onOpenQueue,
                onOpenSettings = onOpenSettings
            )

            // Wordmark placed high in the dark purple sakura space above the character's head
            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                UpscaleXWordmark(scale = 0.86f)
            }

            // Open transparent space over the character's eyes, face, and hand so nothing overlaps her
            Spacer(modifier = Modifier.height(198.dp))

            // Subtitle, tagline, CTA, 4 feature tiles, and feature pill cleanly over the bottom scrim
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                HeroSubtitleStack()
                SelectVideoCta(onClick = onSelectVideo)
                FeatureTilesRow(
                    studioState = studioState,
                    esrganEnabled = esrganEnabled,
                    gpuFastEnabled = gpuFastEnabled,
                    cloudEnabled = cloudEnabled,
                    onToggle4xBoost = onToggle4xBoost,
                    onToggleHdQuality = onToggleHdQuality,
                    onToggleAiEnhancement = onToggleAiEnhancement,
                    onToggleFastProcessing = onToggleFastProcessing
                )
                LiquidGlassPill(
                    text = stringResource(R.string.hero_pill_text),
                    icon = Icons.Outlined.Verified,
                    tint = MaterialTheme.upscaleColors.cyanGlow
                )
            }
        }
    }
}

@Composable
private fun WideLandscapeHero(
    heroImageUrl: String,
    hasBannerAbove: Boolean,
    queueCount: Int,
    studioState: StudioConfigState,
    esrganEnabled: Boolean,
    gpuFastEnabled: Boolean,
    cloudEnabled: Boolean,
    onSelectVideo: () -> Unit,
    onToggle4xBoost: () -> Unit,
    onToggleHdQuality: () -> Unit,
    onToggleAiEnhancement: () -> Unit,
    onToggleFastProcessing: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .heightIn(min = 460.dp)
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Left half: Landscape hero artwork with soft right-edge fade into background
        HeroArtworkBackground(
            remoteHeroUrl = heroImageUrl,
            imageAlignment = Alignment.Center,
            bottomScrimOnly = false,
            rightEdgeFade = true,
            modifier = Modifier
                .weight(1.05f)
                .fillMaxHeight()
                .heightIn(min = 460.dp)
        ) {
            // Minimal brand badge in top-left corner
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .then(
                        if (!hasBannerAbove) {
                            Modifier.windowInsetsPadding(WindowInsets.statusBars)
                        } else {
                            Modifier
                        }
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                BrandChip()
            }
        }

        // Right half: Clean control deck with zero overlap and zero clipping
        Column(
            modifier = Modifier
                .weight(0.95f)
                .fillMaxHeight()
                .then(
                    if (!hasBannerAbove) {
                        Modifier.windowInsetsPadding(WindowInsets.statusBars)
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = 24.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Minimal top-right action icons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TopBarActionIcons(
                    queueCount = queueCount,
                    onOpenQueue = onOpenQueue,
                    onOpenSettings = onOpenSettings
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 440.dp)
                    .padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                HeroBrandStack(wordmarkScale = 0.96f)
                SelectVideoCta(onClick = onSelectVideo)
                FeatureTilesRow(
                    studioState = studioState,
                    esrganEnabled = esrganEnabled,
                    gpuFastEnabled = gpuFastEnabled,
                    cloudEnabled = cloudEnabled,
                    onToggle4xBoost = onToggle4xBoost,
                    onToggleHdQuality = onToggleHdQuality,
                    onToggleAiEnhancement = onToggleAiEnhancement,
                    onToggleFastProcessing = onToggleFastProcessing
                )
                LiquidGlassPill(
                    text = stringResource(R.string.hero_pill_text),
                    icon = Icons.Outlined.Verified,
                    tint = MaterialTheme.upscaleColors.cyanGlow
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun MinimalFloatingTopBar(
    queueCount: Int,
    applyStatusBarsPadding: Boolean,
    onOpenQueue: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (applyStatusBarsPadding) {
                    Modifier.windowInsetsPadding(WindowInsets.statusBars)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BrandChip()
        Spacer(modifier = Modifier.weight(1f))
        TopBarActionIcons(
            queueCount = queueCount,
            onOpenQueue = onOpenQueue,
            onOpenSettings = onOpenSettings
        )
    }
}

@Composable
private fun BrandChip() {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0x8A09071A))
            .border(
                width = 0.8.dp,
                color = Color(0xFF7C3AED).copy(alpha = 0.42f),
                shape = RoundedCornerShape(50)
            )
            .padding(start = 6.dp, end = 14.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        AppLauncherIcon(
            size = 30.dp,
            cornerRadius = 9.dp,
            contentDescription = stringResource(R.string.app_name)
        )
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.2).sp
            ),
            color = Color(0xFFF5F3FF),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TopBarActionIcons(
    queueCount: Int,
    onOpenQueue: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        IconButton(
            onClick = onOpenQueue,
            modifier = Modifier
                .testTag("top_bar_queue_button")
                .clip(CircleShape)
                .background(Color(0x8A09071A))
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.Queue,
                    contentDescription = "Open Upscale Queue",
                    tint = Color(0xFFF5F3FF),
                    modifier = Modifier.size(21.dp)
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
                            color = Color(0xFFF5F3FF)
                        )
                    }
                }
            }
        }
        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier
                .testTag("top_bar_settings_button")
                .clip(CircleShape)
                .background(Color(0x8A09071A))
        ) {
            Icon(
                imageVector = Icons.Outlined.Settings,
                contentDescription = "Open Settings",
                tint = Color(0xFFF5F3FF),
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

@Composable
private fun HeroBrandStack(wordmarkScale: Float) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        UpscaleXWordmark(scale = wordmarkScale)
        HeroSubtitleStack()
    }
}

@Composable
private fun HeroSubtitleStack() {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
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
                                MaterialTheme.upscaleColors.cyanGlow.copy(alpha = 0.72f)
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
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.72f),
                                Color.Transparent
                            )
                        )
                    )
            )
        }

        Text(
            text = stringResource(R.string.app_tagline),
            style = MaterialTheme.typography.bodySmall.copy(
                letterSpacing = 0.9.sp
            ),
            color = Color(0xFFF5F3FF).copy(alpha = 0.86f)
        )
    }
}

@Composable
private fun SelectVideoCta(onClick: () -> Unit) {
    GlowingGradientButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(68.dp),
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
                    .border(1.dp, Color.White.copy(alpha = 0.42f), CircleShape),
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
                    color = Color.White.copy(alpha = 0.88f)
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
}

@Composable
private fun FeatureTilesRow(
    studioState: StudioConfigState,
    esrganEnabled: Boolean,
    gpuFastEnabled: Boolean,
    cloudEnabled: Boolean,
    onToggle4xBoost: () -> Unit,
    onToggleHdQuality: () -> Unit,
    onToggleAiEnhancement: () -> Unit,
    onToggleFastProcessing: () -> Unit
) {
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
            val targetRes = video.calculateTargetResolutionDetails(state.scale, maxOutputHeight, state.codec)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.65f))
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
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
                            text = if (targetRes.width > 0 && targetRes.height > 0) {
                                "${targetRes.width}×${targetRes.height}"
                            } else {
                                "${state.scale.label} output"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
                if (targetRes.isEncoderCapped) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.End)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.upscaleColors.warning.copy(alpha = 0.16f))
                            .border(
                                0.8.dp,
                                MaterialTheme.upscaleColors.warning.copy(alpha = 0.55f),
                                RoundedCornerShape(50)
                            )
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "Device encoder max",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.upscaleColors.warning
                        )
                    }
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
