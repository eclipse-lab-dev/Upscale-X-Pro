package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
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
import androidx.core.content.ContextCompat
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
 * Safely renders the app's existing launcher icon (`R.mipmap.ic_launcher`) in Compose,
 * supporting both adaptive icon XML drawables and uploaded PNG/WebP mipmap assets.
 */
@Composable
fun AppLauncherIcon(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    cornerRadius: Dp = 10.dp,
    contentDescription: String = "UpscaleX Pro icon"
) {
    val context = LocalContext.current
    val iconBitmap: ImageBitmap? = remember(context) {
        try {
            val drawable = ContextCompat.getDrawable(context, R.mipmap.ic_launcher)
                ?: context.packageManager.getApplicationIcon(context.applicationInfo)
            val px = (drawable.intrinsicWidth.takeIf { it > 0 } ?: 192).coerceAtLeast(144).coerceAtMost(384)
            val bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
            bitmap.asImageBitmap()
        } catch (_: Throwable) {
            null
        }
    }

    val shape = RoundedCornerShape(cornerRadius)
    if (iconBitmap != null) {
        Image(
            bitmap = iconBitmap,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(shape)
        )
    } else {
        Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.upscaleColors.buttonGradientStart,
                            MaterialTheme.upscaleColors.buttonGradientEnd
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "UX",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = Color.White
            )
        }
    }
}

/**
 * GPU-friendly ambient radial glow backdrop matching the active theme.
 * Avoids expensive full-screen blur or per-frame RenderEffect calls.
 */
@Composable
fun AmbientGlowBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val bgColor = MaterialTheme.colorScheme.background
    val primaryGlow = if (MaterialTheme.upscaleColors.isAmoled) {
        MaterialTheme.upscaleColors.accentGlow.copy(alpha = 0.08f)
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
    }
    val secondaryGlow = if (MaterialTheme.upscaleColors.isAmoled) {
        Color.White.copy(alpha = 0.03f)
    } else {
        MaterialTheme.upscaleColors.accentGlow.copy(alpha = 0.14f)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(primaryGlow, Color.Transparent),
                        center = Offset(size.width * 0.22f, size.height * 0.08f),
                        radius = size.maxDimension * 0.58f
                    ),
                    radius = size.maxDimension * 0.58f,
                    center = Offset(size.width * 0.22f, size.height * 0.08f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(secondaryGlow, Color.Transparent),
                        center = Offset(size.width * 0.88f, size.height * 0.34f),
                        radius = size.maxDimension * 0.48f
                    ),
                    radius = size.maxDimension * 0.48f,
                    center = Offset(size.width * 0.88f, size.height * 0.34f)
                )
            },
        content = content
    )
}

/**
 * Translucent Liquid Glass card with a subtle 1dp border and gentle top highlight gradient.
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    strong: Boolean = false,
    borderColor: Color = MaterialTheme.upscaleColors.glassBorder,
    content: @Composable ColumnScope.() -> Unit
) {
    val fill = if (strong) {
        MaterialTheme.upscaleColors.glassSurfaceStrong
    } else {
        MaterialTheme.upscaleColors.glassSurface
    }
    val sheen = if (MaterialTheme.upscaleColors.isAmoled) {
        Color.White.copy(alpha = 0.05f)
    } else {
        Color.White.copy(alpha = 0.07f)
    }

    Column(
        modifier = modifier
            .clip(shape)
            .background(fill)
            .background(
                Brush.verticalGradient(
                    colors = listOf(sheen, Color.Transparent)
                )
            )
            .border(width = 1.dp, color = borderColor, shape = shape),
        content = content
    )
}

/**
 * Small glass pill badge used in hero header and status rows.
 */
@Composable
fun LiquidGlassPill(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tint: Color = MaterialTheme.colorScheme.secondary,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
    borderColor: Color = MaterialTheme.upscaleColors.glassBorder
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(containerColor)
            .border(1.dp, borderColor, RoundedCornerShape(50))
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
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Compact Liquid Glass feature toggle tile used in the 4-column hero row.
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
    val borderColor by animateColorAsState(
        targetValue = when {
            !enabled -> MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
            selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
            else -> ext.glassBorder
        },
        animationSpec = tween(200),
        label = "tile_border"
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            !enabled -> MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)
            selected -> MaterialTheme.colorScheme.primary.copy(alpha = if (ext.isAmoled) 0.18f else 0.22f)
            else -> ext.glassSurface
        },
        animationSpec = tween(200),
        label = "tile_bg"
    )
    val iconTint = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        selected -> if (ext.isAmoled) Color.White else MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val shape = RoundedCornerShape(16.dp)
    val activeBorderBrush = if (selected && enabled) {
        Brush.linearGradient(
            colors = listOf(
                ext.buttonGradientStart.copy(alpha = 0.85f),
                ext.buttonGradientMid.copy(alpha = 0.90f),
                ext.cyanGlow.copy(alpha = 0.85f)
            )
        )
    } else {
        null
    }

    Column(
        modifier = modifier
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
            .clip(shape)
            .background(bgColor)
            .then(
                if (selected && enabled) {
                    Modifier.drawBehind {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    ext.cyanGlow.copy(alpha = 0.18f),
                                    ext.buttonGradientStart.copy(alpha = 0.08f),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.5f, size.height * 0.25f),
                                radius = size.maxDimension * 0.85f
                            ),
                            radius = size.maxDimension * 0.85f,
                            center = Offset(size.width * 0.5f, size.height * 0.25f)
                        )
                    }
                } else {
                    Modifier
                }
            )
            .then(
                if (activeBorderBrush != null) {
                    Modifier.border(1.2.dp, activeBorderBrush, shape)
                } else {
                    Modifier.border(1.dp, borderColor, shape)
                }
            )
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = ext.cyanGlow),
                onClick = onClick
            )
            .padding(horizontal = 6.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(
                    if (selected && enabled) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = iconTint,
                modifier = Modifier.size(16.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.5.sp
            ),
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 12.sp
        )
        Text(
            text = activeLabel,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
            color = if (selected && enabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Safely renders the hero artwork background:
 * 1) Optional Eclipse Core `hero_image_url` (fetched/cached safely over HTTPS with built-in HttpURLConnection).
 * 2) Local bundled `res/drawable/upscalex_hero_bg` looked up dynamically via `getIdentifier` so the app compiles cleanly before artwork upload.
 * 3) GPU-friendly Obsidian Blue / AMOLED Ghost ambient radial glow fallback when neither asset is available.
 */
@SuppressLint("DiscouragedApi")
@Composable
fun HeroArtworkBackground(
    remoteHeroUrl: String = "",
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val context = LocalContext.current
    val ext = MaterialTheme.upscaleColors
    val bgBase = MaterialTheme.colorScheme.background

    val localResId = remember(context) {
        context.resources.getIdentifier("upscalex_hero_bg", "drawable", context.packageName)
    }

    var remoteBitmap by remember(remoteHeroUrl) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(remoteHeroUrl) {
        val clean = remoteHeroUrl.trim()
        if (clean.startsWith("https://")) {
            remoteBitmap = loadOrCacheHeroBitmap(context.cacheDir, clean)
        } else {
            remoteBitmap = null
        }
    }

    Box(modifier = modifier.background(bgBase)) {
        when {
            remoteBitmap != null -> {
                Image(
                    bitmap = remoteBitmap!!,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
            }
            localResId != 0 -> {
                Image(
                    painter = painterResource(id = localResId),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
            }
            else -> {
                // Polished GPU-friendly ambient radial glow fallback before hero artwork is uploaded
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .drawBehind {
                            val topGlow = if (ext.isAmoled) {
                                ext.accentGlow.copy(alpha = 0.24f)
                            } else {
                                Color(0xFF3B82F6).copy(alpha = 0.36f)
                            }
                            val rightGlow = if (ext.isAmoled) {
                                Color.White.copy(alpha = 0.08f)
                            } else {
                                Color(0xFF6366F1).copy(alpha = 0.32f)
                            }
                            drawRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        if (ext.isAmoled) Color(0xFF06090F) else Color(0xFF0E172A),
                                        if (ext.isAmoled) Color(0xFF000000) else Color(0xFF0B0F17)
                                    ),
                                    start = Offset.Zero,
                                    end = Offset(size.width, size.height)
                                )
                            )
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(topGlow, Color.Transparent),
                                    center = Offset(size.width * 0.50f, size.height * 0.22f),
                                    radius = size.maxDimension * 0.65f
                                ),
                                radius = size.maxDimension * 0.65f,
                                center = Offset(size.width * 0.50f, size.height * 0.22f)
                            )
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(rightGlow, Color.Transparent),
                                    center = Offset(size.width * 0.85f, size.height * 0.50f),
                                    radius = size.maxDimension * 0.52f
                                ),
                                radius = size.maxDimension * 0.52f,
                                center = Offset(size.width * 0.85f, size.height * 0.50f)
                            )
                            // Subtle architectural horizon arc for studio depth
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(Color.Transparent, Color(0xFF60A5FA).copy(alpha = 0.10f), Color.Transparent),
                                    center = Offset(size.width * 0.18f, size.height * 0.12f),
                                    radius = size.maxDimension * 0.42f
                                ),
                                radius = size.maxDimension * 0.42f,
                                center = Offset(size.width * 0.18f, size.height * 0.12f)
                            )
                        }
                )
            }
        }

        // Smooth bottom-weighted dark gradient scrim matching active theme
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to ext.heroScrimTop,
                        0.48f to ext.heroScrimMid,
                        1.0f to ext.heroScrimBottom
                    )
                )
        )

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
 * Liquid Glass bottom navigation bar respecting `WindowInsets.navigationBars`
 * and 48dp minimum touch targets.
 */
@Composable
fun LiquidGlassBottomBar(
    items: List<NavTabItem>,
    selectedRoute: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = MaterialTheme.upscaleColors
    val barBg = if (ext.isAmoled) Color(0xF0080808) else Color(0xEB0E1422)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(barBg)
            .border(
                width = 0.5.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
            )
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val isSelected = item.route == selectedRoute
                val pillColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = if (ext.isAmoled) 0.16f else 0.20f)
                    } else {
                        Color.Transparent
                    },
                    animationSpec = tween(200),
                    label = "nav_pill_${item.route}"
                )
                val tintColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        if (ext.isAmoled) Color.White else MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    animationSpec = tween(200),
                    label = "nav_tint_${item.route}"
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nav_tab_${item.route}")
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(
                            role = Role.Tab,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(bounded = true, color = MaterialTheme.colorScheme.primary),
                            onClick = { onSelect(item.route) }
                        )
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(pillColor)
                            .padding(horizontal = 16.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                            contentDescription = item.label,
                            tint = tintColor,
                            modifier = Modifier.size(21.dp)
                        )
                        if (item.badgeCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                    }
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = tintColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Solid opaque modal dialog container obeying UpscaleX Pro Liquid Glass contrast rules:
 * 100% solid `MaterialTheme.colorScheme.surface` fill + 1dp `outline` border + 0.68f black scrim.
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
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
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
 * Gradient CTA button used for "Select Video" and "Add to Upscale Queue".
 */
@Composable
fun GlowingGradientButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(20.dp),
    testTag: String = "",
    content: @Composable BoxScope.() -> Unit
) {
    val ext = MaterialTheme.upscaleColors
    val brush = if (enabled) {
        Brush.horizontalGradient(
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
                Color.White.copy(alpha = 0.28f),
                ext.cyanGlow.copy(alpha = 0.55f),
                Color.White.copy(alpha = 0.32f)
            )
        )
    } else {
        null
    }

    Box(
        modifier = modifier
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
            .clip(shape)
            .background(brush)
            .then(
                if (glowBorder != null) {
                    Modifier.border(width = 1.dp, brush = glowBorder, shape = shape)
                } else {
                    Modifier.border(
                        width = 1.dp,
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
