package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.BitmapFactory
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.theme.UpscaleThemeTokens
import com.example.ui.theme.upscaleColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Renders the razor-sharp bundled app icon (`R.drawable.ic_launcher_foreground_art`)
 * inside a rounded clipped container for top bar, LaunchSplashOverlay, and Settings -> About.
 */
@Composable
fun AppLauncherIcon(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    cornerRadius: Dp = 10.dp,
    contentDescription: String = "UpscaleX Pro icon"
) {
    val shape = RoundedCornerShape(cornerRadius)
    Image(
        painter = painterResource(id = R.drawable.ic_launcher_foreground_art),
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(shape)
    )
}

/**
 * Silky multi-stop ambient mesh background matching the active theme.
 * Aurora Glass blends velvet indigo (#1A1132), soft lavender-violet, misty periwinkle,
 * and a gentle rose-gold/peach top-right atmospheric glow (~18% alpha).
 * AMOLED Ghost keeps pure #000000 OLED black with a subtle soft breathing aura.
 */
@Composable
fun AmbientGlowBackground(
    ambientPrimary: Color = UpscaleThemeTokens.AuroraViolet,
    ambientSecondary: Color = UpscaleThemeTokens.AuroraPeriwinkle,
    pulseFraction: Float = 0.5f,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val ext = MaterialTheme.upscaleColors
    val bgColor = MaterialTheme.colorScheme.background
    val pulse = pulseFraction.coerceIn(0f, 1f)

    val topLeftGlow = if (ext.isAmoled) {
        ambientPrimary.copy(alpha = 0.08f + 0.05f * pulse)
    } else {
        ambientPrimary.copy(alpha = 0.52f + 0.14f * pulse)
    }
    val bottomRightGlow = if (ext.isAmoled) {
        ambientSecondary.copy(alpha = 0.06f + 0.04f * pulse)
    } else {
        ambientSecondary.copy(alpha = 0.42f + 0.12f * pulse)
    }
    val roseGoldGlow = if (ext.isAmoled) {
        Color.White.copy(alpha = 0.025f)
    } else {
        UpscaleThemeTokens.AuroraRoseGold.copy(alpha = 0.17f + 0.04f * pulse)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .drawBehind {
                // Soft lavender-violet / live ambient bloom (top-left)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(topLeftGlow, Color.Transparent),
                        center = Offset(size.width * 0.16f, size.height * 0.18f),
                        radius = size.maxDimension * (0.58f + 0.04f * pulse)
                    ),
                    radius = size.maxDimension * (0.58f + 0.04f * pulse),
                    center = Offset(size.width * 0.16f, size.height * 0.18f)
                )
                // Warm rose-gold / peach atmospheric mist (top-right)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(roseGoldGlow, Color.Transparent),
                        center = Offset(size.width * 0.90f, size.height * 0.10f),
                        radius = size.maxDimension * 0.46f
                    ),
                    radius = size.maxDimension * 0.46f,
                    center = Offset(size.width * 0.90f, size.height * 0.10f)
                )
                // Misty periwinkle / live secondary ambient bloom (bottom-right)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(bottomRightGlow, Color.Transparent),
                        center = Offset(size.width * 0.84f, size.height * 0.74f),
                        radius = size.maxDimension * (0.60f + 0.04f * pulse)
                    ),
                    radius = size.maxDimension * (0.60f + 0.04f * pulse),
                    center = Offset(size.width * 0.84f, size.height * 0.74f)
                )
                if (!ext.isAmoled) {
                    // Subtle center-bottom depth veil keeping typography razor legible
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                UpscaleThemeTokens.AuroraPeriwinkle.copy(alpha = 0.20f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.28f, size.height * 0.82f),
                            radius = size.maxDimension * 0.48f
                        ),
                        radius = size.maxDimension * 0.48f,
                        center = Offset(size.width * 0.28f, size.height * 0.82f)
                    )
                }
            },
        content = content
    )
}

/**
 * Airy frosted Aurora Glass card with vertical white sheen (0.11f -> 0.04f)
 * and ultra-clean 0.8dp hairline border.
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    strong: Boolean = false,
    borderColor: Color = MaterialTheme.upscaleColors.glassBorder,
    content: @Composable ColumnScope.() -> Unit
) {
    val ext = MaterialTheme.upscaleColors
    val fillBrush = if (strong) {
        Brush.verticalGradient(listOf(ext.glassFillStrongTop, ext.glassFillStrongBottom))
    } else {
        Brush.verticalGradient(listOf(ext.glassFillTop, ext.glassFillBottom))
    }

    Column(
        modifier = modifier
            .clip(shape)
            .background(
                color = if (ext.isAmoled) {
                    Color(0xFF0A0A0C).copy(alpha = 0.72f)
                } else {
                    UpscaleThemeTokens.AuroraBackground.copy(alpha = 0.34f)
                }
            )
            .background(fillBrush)
            .border(width = 0.8.dp, color = borderColor, shape = shape),
        content = content
    )
}

/**
 * Small frosted glass pill badge used in hero header and status rows.
 */
@Composable
fun LiquidGlassPill(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tint: Color = MaterialTheme.upscaleColors.cyanGlow,
    containerColor: Color = if (MaterialTheme.upscaleColors.isAmoled) {
        Color(0xB8101012)
    } else {
        Color.White.copy(alpha = 0.11f)
    },
    borderColor: Color = Color.White.copy(alpha = 0.22f)
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(containerColor)
            .border(0.8.dp, borderColor, RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(14.dp)
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.94f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Frosted Aurora Glass feature toggle tile used in the 4-column hero row.
 * Active tiles highlight with a crisp pure-white circular icon badge and dark plum icon.
 */
@Composable
fun LiquidGlassFeatureTile(
    title: String,
    activeLabel: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    testTag: String = ""
) {
    val ext = MaterialTheme.upscaleColors
    val shape = RoundedCornerShape(22.dp)

    val fillTop by animateColorAsState(
        targetValue = when {
            !enabled -> Color.White.copy(alpha = 0.04f)
            selected -> Color.White.copy(alpha = if (ext.isAmoled) 0.16f else 0.20f)
            else -> Color.White.copy(alpha = if (ext.isAmoled) 0.07f else 0.10f)
        },
        animationSpec = tween(200),
        label = "tile_fill_top"
    )
    val fillBottom by animateColorAsState(
        targetValue = when {
            !enabled -> Color.White.copy(alpha = 0.02f)
            selected -> Color.White.copy(alpha = if (ext.isAmoled) 0.07f else 0.09f)
            else -> Color.White.copy(alpha = if (ext.isAmoled) 0.03f else 0.04f)
        },
        animationSpec = tween(200),
        label = "tile_fill_bottom"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            !enabled -> Color.White.copy(alpha = 0.10f)
            selected -> Color.White.copy(alpha = 0.44f)
            else -> Color.White.copy(alpha = 0.18f)
        },
        animationSpec = tween(200),
        label = "tile_border"
    )

    Column(
        modifier = modifier
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
            .clip(shape)
            .background(
                color = if (ext.isAmoled) Color.Black.copy(alpha = 0.45f)
                else UpscaleThemeTokens.AuroraBackground.copy(alpha = 0.34f)
            )
            .background(Brush.verticalGradient(listOf(fillTop, fillBottom)))
            .border(width = 0.8.dp, color = borderColor, shape = shape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = Color.White),
                onClick = onClick
            )
            .padding(horizontal = 6.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(
                    if (selected && enabled) {
                        ext.pillActiveBg
                    } else {
                        Color.White.copy(alpha = 0.12f)
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = when {
                    !enabled -> Color.White.copy(alpha = 0.36f)
                    selected -> ext.pillActiveContent
                    else -> Color.White.copy(alpha = 0.92f)
                },
                modifier = Modifier.size(16.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp
            ),
            color = if (enabled) Color.White else Color.White.copy(alpha = 0.42f),
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 12.sp
        )
        Text(
            text = activeLabel,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
            color = when {
                !enabled -> Color.White.copy(alpha = 0.36f)
                selected -> Color.White
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Frosted glass capsule CTA (`RoundedCornerShape(50)`) with a pure-white circular icon badge
 * on the left, centered label (+ optional subtitle), and subtle `>>>` chevrons on the right.
 */
@Composable
fun FrostedCapsuleCta(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    showChevrons: Boolean = true,
    testTag: String = ""
) {
    val ext = MaterialTheme.upscaleColors
    val shape = RoundedCornerShape(50)

    val fillBrush = if (enabled) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (ext.isAmoled) 0.18f else 0.22f),
                Color.White.copy(alpha = if (ext.isAmoled) 0.08f else 0.10f)
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.06f),
                Color.White.copy(alpha = 0.03f)
            )
        )
    }

    Box(
        modifier = modifier
            .heightIn(min = 52.dp)
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
            .then(
                if (enabled && !ext.isAmoled) {
                    Modifier.shadow(
                        elevation = 16.dp,
                        shape = shape,
                        ambientColor = Color.Black.copy(alpha = 0.32f),
                        spotColor = UpscaleThemeTokens.AuroraPeriwinkle.copy(alpha = 0.42f)
                    )
                } else {
                    Modifier
                }
            )
            .clip(shape)
            .background(
                color = if (ext.isAmoled) Color(0xCC121216) else Color(0x7A271B4A)
            )
            .background(fillBrush)
            .border(
                width = 0.8.dp,
                color = Color.White.copy(alpha = if (enabled) 0.34f else 0.12f),
                shape = shape
            )
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = Color.White),
                onClick = onClick
            )
            .padding(start = 8.dp, end = 16.dp, top = 7.dp, bottom = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (enabled) ext.pillActiveBg else Color.White.copy(alpha = 0.24f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) ext.pillActiveContent else Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    ),
                    color = if (enabled) Color.White else Color.White.copy(alpha = 0.48f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                        color = if (enabled) Color.White.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.36f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (showChevrons) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((-8).dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = if (enabled) 0.34f else 0.14f),
                        modifier = Modifier.size(18.dp)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = if (enabled) 0.62f else 0.22f),
                        modifier = Modifier.size(18.dp)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = if (enabled) 0.94f else 0.30f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * Safely renders the hero artwork background with optional Ken Burns zoom/fade transform:
 * 1) Optional Eclipse Core `hero_image_url` (fetched/cached safely over HTTPS with HttpURLConnection).
 * 2) Static `R.drawable.upscalex_hero_bg` reference so R8 never strips it in release APKs.
 */
@SuppressLint("DiscouragedApi")
@Composable
fun HeroArtworkBackground(
    remoteHeroUrl: String = "",
    modifier: Modifier = Modifier,
    imageAlignment: Alignment = Alignment.Center,
    imageScale: Float = 1f,
    imageAlpha: Float = 1f,
    bottomScrimOnly: Boolean = true,
    rightEdgeFade: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val context = LocalContext.current
    val ext = MaterialTheme.upscaleColors
    val bgBase = MaterialTheme.colorScheme.background

    var remoteBitmap by remember(remoteHeroUrl) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(remoteHeroUrl) {
        val clean = remoteHeroUrl.trim()
        if (clean.startsWith("https://")) {
            remoteBitmap = loadOrCacheHeroBitmap(context.cacheDir, clean)
        } else {
            remoteBitmap = null
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(0.dp))
            .background(bgBase)
    ) {
        val imageModifier = Modifier
            .matchParentSize()
            .graphicsLayer {
                scaleX = imageScale
                scaleY = imageScale
                alpha = imageAlpha
            }

        if (remoteBitmap != null) {
            Image(
                bitmap = remoteBitmap!!,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = imageAlignment,
                modifier = imageModifier
            )
        } else {
            // Direct static R.drawable reference guarantees R8 never strips upscalex_hero_bg in release APKs
            Image(
                painter = painterResource(id = R.drawable.upscalex_hero_bg),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = imageAlignment,
                modifier = imageModifier
            )
        }

        if (rightEdgeFade) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            0.00f to Color.Transparent,
                            0.50f to Color.Transparent,
                            0.78f to bgBase.copy(alpha = 0.68f),
                            1.00f to bgBase
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            0.00f to Color.Transparent,
                            0.72f to Color.Transparent,
                            1.00f to bgBase
                        )
                    )
            )
        } else {
            val scrimBrush = if (bottomScrimOnly) {
                Brush.verticalGradient(
                    0.00f to Color.Transparent,
                    0.46f to Color.Transparent,
                    0.68f to bgBase.copy(alpha = 0.64f),
                    0.88f to bgBase.copy(alpha = 0.90f),
                    1.00f to bgBase.copy(alpha = 0.98f)
                )
            } else {
                Brush.verticalGradient(
                    0.0f to ext.heroScrimTop,
                    0.48f to ext.heroScrimMid,
                    1.0f to ext.heroScrimBottom
                )
            }

            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(scrimBrush)
            )
        }

        content()
    }
}

private suspend fun loadOrCacheHeroBitmap(cacheDir: File, urlString: String): ImageBitmap? =
    withContext(Dispatchers.IO) {
        try {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(urlString.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
                .take(24)
            val heroDir = File(cacheDir, "hero").apply { mkdirs() }
            val file = File(heroDir, "hero_$digest.img")

            if (file.exists() && file.length() > 1024L) {
                val cached = BitmapFactory.decodeFile(file.absolutePath)
                if (cached != null) return@withContext cached.asImageBitmap()
            }

            val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 12000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "UpscaleXPro-Android")
            }
            try {
                if (conn.responseCode == HttpURLConnection.HTTP_OK) {
                    val bytes = conn.inputStream.use { it.readBytes() }
                    if (bytes.size in 1024..(12 * 1024 * 1024)) {
                        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        if (decoded != null) {
                            FileOutputStream(file).use { out -> out.write(bytes) }
                            return@withContext decoded.asImageBitmap()
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }
            null
        } catch (_: Throwable) {
            null
        }
    }

data class NavTabItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val badgeCount: Int = 0
)

/**
 * Centered floating frosted glass capsule dock (`RoundedCornerShape(50)`).
 * Selected tab animates smoothly into a crisp pure-white pill (#FFFFFF) with dark plum icon (#1A1132).
 * Unselected tabs sit on subtle translucent circles with a clean white dot badge on Queue when active.
 */
@Composable
fun LiquidGlassBottomBar(
    items: List<NavTabItem>,
    selectedRoute: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = MaterialTheme.upscaleColors
    val dockShape = RoundedCornerShape(50)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 24.dp, end = 24.dp, bottom = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .shadow(
                    elevation = 18.dp,
                    shape = dockShape,
                    ambientColor = Color.Black.copy(alpha = 0.45f),
                    spotColor = Color.Black.copy(alpha = 0.45f)
                )
                .clip(dockShape)
                .background(ext.bottomBarSurface)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = if (ext.isAmoled) 0.08f else 0.14f),
                            Color.White.copy(alpha = 0.02f)
                        )
                    )
                )
                .border(0.8.dp, ext.bottomBarHairline, dockShape)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val isSelected = item.route == selectedRoute
                val pillBg by animateColorAsState(
                    targetValue = if (isSelected) {
                        ext.pillActiveBg
                    } else {
                        Color.White.copy(alpha = 0.08f)
                    },
                    animationSpec = tween(220),
                    label = "dock_pill_bg_${item.route}"
                )
                val iconTint by animateColorAsState(
                    targetValue = if (isSelected) {
                        ext.pillActiveContent
                    } else {
                        Color.White.copy(alpha = 0.88f)
                    },
                    animationSpec = tween(220),
                    label = "dock_icon_tint_${item.route}"
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("nav_tab_${item.route}")
                        .clip(CircleShape)
                        .clickable(
                            role = Role.Tab,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(bounded = false, radius = 28.dp, color = Color.White),
                            onClick = { onSelect(item.route) }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .then(
                                if (isSelected) {
                                    Modifier.shadow(
                                        elevation = 10.dp,
                                        shape = CircleShape,
                                        ambientColor = Color.White.copy(alpha = 0.45f),
                                        spotColor = Color.White.copy(alpha = 0.45f)
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .clip(CircleShape)
                            .background(pillBg)
                            .padding(
                                horizontal = if (isSelected) 18.dp else 12.dp,
                                vertical = 10.dp
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                            contentDescription = item.label,
                            tint = iconTint,
                            modifier = Modifier.size(22.dp)
                        )
                        if (item.badgeCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isSelected) ext.pillActiveContent else ext.cyanGlow
                                    )
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Solid opaque modal dialog container obeying UpscaleX Pro contrast rules:
 * 100% solid `MaterialTheme.colorScheme.surface` (`#1E1538` / `#101010`) + 0.8dp hairline border + dark scrim.
 */
@Composable
fun SolidGlassDialog(
    onDismissRequest: () -> Unit,
    dismissOnClickOutside: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            dismissOnBackPress = dismissOnClickOutside,
            dismissOnClickOutside = dismissOnClickOutside,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(UpscaleThemeTokens.DialogScrim)
                .clickable(
                    enabled = dismissOnClickOutside,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismissRequest
                )
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.18f)),
                tonalElevation = 0.dp,
                shadowElevation = 24.dp
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    content = content
                )
            }
        }
    }
}

/**
 * Frosted Aurora Glass primary button used in UpdateBottomSheet and secondary primary CTAs.
 */
@Composable
fun GlowingGradientButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(50),
    testTag: String = "",
    content: @Composable BoxScope.() -> Unit
) {
    val ext = MaterialTheme.upscaleColors
    val brush = if (enabled) {
        Brush.verticalGradient(
            listOf(
                ext.buttonGradientStart,
                ext.buttonGradientMid,
                ext.buttonGradientEnd
            )
        )
    } else {
        Brush.horizontalGradient(
            listOf(
                MaterialTheme.colorScheme.surfaceVariant,
                MaterialTheme.colorScheme.surfaceVariant
            )
        )
    }
    val glowBorder = if (enabled) {
        Brush.horizontalGradient(
            listOf(
                ext.buttonBorderStart,
                ext.buttonBorderEnd
            )
        )
    } else {
        null
    }

    Box(
        modifier = modifier
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
            .then(
                if (enabled && !ext.isAmoled) {
                    Modifier.shadow(
                        elevation = 14.dp,
                        shape = shape,
                        ambientColor = ext.buttonGlowColor.copy(alpha = 0.5f),
                        spotColor = ext.buttonGlowColor.copy(alpha = 0.5f)
                    )
                } else {
                    Modifier
                }
            )
            .clip(shape)
            .background(brush)
            .then(
                if (glowBorder != null) {
                    Modifier.border(width = 0.9.dp, brush = glowBorder, shape = shape)
                } else {
                    Modifier.border(
                        width = 0.8.dp,
                        color = MaterialTheme.colorScheme.outline,
                        shape = shape
                    )
                }
            )
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = Color.White),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center,
        content = content
    )
}
