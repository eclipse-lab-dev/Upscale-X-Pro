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
import androidx.compose.ui.draw.shadow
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
 * Midnight Violet-Obsidian uses deep #09071A with neon purple & icy cyan blooms.
 */
@Composable
fun AmbientGlowBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val bgColor = MaterialTheme.colorScheme.background
    val isAmoled = MaterialTheme.upscaleColors.isAmoled
    val primaryGlow = if (isAmoled) {
        MaterialTheme.upscaleColors.accentGlow.copy(alpha = 0.06f)
    } else {
        Color(0xFF9333EA).copy(alpha = 0.16f)
    }
    val secondaryGlow = if (isAmoled) {
        Color.White.copy(alpha = 0.03f)
    } else {
        Color(0xFF38BDF8).copy(alpha = 0.09f)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(primaryGlow, Color.Transparent),
                        center = Offset(size.width * 0.20f, size.height * 0.14f),
                        radius = size.maxDimension * 0.56f
                    ),
                    radius = size.maxDimension * 0.56f,
                    center = Offset(size.width * 0.20f, size.height * 0.14f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(secondaryGlow, Color.Transparent),
                        center = Offset(size.width * 0.86f, size.height * 0.62f),
                        radius = size.maxDimension * 0.48f
                    ),
                    radius = size.maxDimension * 0.48f,
                    center = Offset(size.width * 0.86f, size.height * 0.62f)
                )
            },
        content = content
    )
}

/**
 * Translucent Liquid Glass card with subtle violet border and gentle top sheen.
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
        Color(0xFFC4B5FD).copy(alpha = 0.07f)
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
    tint: Color = MaterialTheme.upscaleColors.cyanGlow,
    containerColor: Color = if (MaterialTheme.upscaleColors.isAmoled) {
        Color(0xC4101010)
    } else {
        Color(0xB8161036)
    },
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
 * Styled with translucent #161036 (72% alpha), violet-blue glowing borders, and lavender-white icons.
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
    val shape = RoundedCornerShape(16.dp)

    val bgColor by animateColorAsState(
        targetValue = when {
            !enabled -> MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)
            selected -> if (ext.isAmoled) Color(0xD91E1E1E) else Color(0xCC22154D)
            else -> ext.tileSurface
        },
        animationSpec = tween(200),
        label = "tile_bg"
    )

    val borderBrush = when {
        !enabled -> Brush.linearGradient(
            listOf(
                MaterialTheme.colorScheme.outline.copy(alpha = 0.28f),
                MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
            )
        )
        selected && !ext.isAmoled -> Brush.linearGradient(
            listOf(
                Color(0xFFC084FC).copy(alpha = 0.90f),
                Color(0xFF7C3AED).copy(alpha = 0.92f),
                Color(0xFF38BDF8).copy(alpha = 0.88f)
            )
        )
        selected && ext.isAmoled -> Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.72f), Color(0xFFA855F7).copy(alpha = 0.72f))
        )
        !ext.isAmoled -> Brush.linearGradient(
            listOf(
                Color(0xFF7C3AED).copy(alpha = 0.50f),
                Color(0xFF60A5FA).copy(alpha = 0.42f)
            )
        )
        else -> Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.18f))
        )
    }

    val iconTint = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        selected -> Color(0xFFF5F3FF)
        ext.isAmoled -> Color(0xFFE4E4E7)
        else -> Color(0xFFDDD6FE) // crisp lavender-white
    }

    Column(
        modifier = modifier
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
            .clip(shape)
            .background(bgColor)
            .then(
                if (selected && enabled && !ext.isAmoled) {
                    Modifier.drawBehind {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFF9333EA).copy(alpha = 0.28f),
                                    Color(0xFF38BDF8).copy(alpha = 0.10f),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.5f, size.height * 0.28f),
                                radius = size.maxDimension * 0.9f
                            ),
                            radius = size.maxDimension * 0.9f,
                            center = Offset(size.width * 0.5f, size.height * 0.28f)
                        )
                    }
                } else {
                    Modifier
                }
            )
            .border(
                width = if (selected && enabled) 1.25.dp else 1.dp,
                brush = borderBrush,
                shape = shape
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
                        Brush.linearGradient(
                            listOf(
                                Color(0xFF9333EA).copy(alpha = 0.48f),
                                Color(0xFF38BDF8).copy(alpha = 0.28f)
                            )
                        )
                    } else {
                        Brush.linearGradient(
                            listOf(
                                Color(0xFF7C3AED).copy(alpha = 0.20f),
                                Color(0xFF3B82F6).copy(alpha = 0.14f)
                            )
                        )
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
            color = if (enabled) Color(0xFFF5F3FF) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 12.sp
        )
        Text(
            text = activeLabel,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
            color = when {
                !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                selected -> ext.cyanGlow
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Safely renders the hero artwork background:
 * 1) Optional Eclipse Core `hero_image_url` (fetched/cached safely over HTTPS with built-in HttpURLConnection).
 * 2) Local bundled `res/drawable/upscalex_hero_bg` (plus `drawable-land-nodpi`) looked up dynamically via `getIdentifier`.
 * 3) GPU-friendly Midnight Violet radial glow fallback when neither asset is available.
 *
 * When [bottomScrimOnly] is true, the upper ~55% of the artwork stays completely unobstructed
 * with a smooth bottom-only fade into the active theme background (`#09071A` / `#000000`).
 */
@SuppressLint("DiscouragedApi")
@Composable
fun HeroArtworkBackground(
    remoteHeroUrl: String = "",
    modifier: Modifier = Modifier,
    imageAlignment: Alignment = Alignment.Center,
    bottomScrimOnly: Boolean = true,
    rightEdgeFade: Boolean = false,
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
                    alignment = imageAlignment,
                    modifier = Modifier.matchParentSize()
                )
            }
            localResId != 0 -> {
                Image(
                    painter = painterResource(id = localResId),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = imageAlignment,
                    modifier = Modifier.matchParentSize()
                )
            }
            else -> {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .drawBehind {
                            val violetGlow = if (ext.isAmoled) {
                                ext.accentGlow.copy(alpha = 0.22f)
                            } else {
                                Color(0xFF9333EA).copy(alpha = 0.38f)
                            }
                            val blueGlow = if (ext.isAmoled) {
                                Color.White.copy(alpha = 0.08f)
                            } else {
                                Color(0xFF38BDF8).copy(alpha = 0.26f)
                            }
                            drawRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        if (ext.isAmoled) Color(0xFF06040C) else Color(0xFF140B33),
                                        bgBase
                                    ),
                                    start = Offset.Zero,
                                    end = Offset(size.width, size.height)
                                )
                            )
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(violetGlow, Color.Transparent),
                                    center = Offset(size.width * 0.45f, size.height * 0.24f),
                                    radius = size.maxDimension * 0.65f
                                ),
                                radius = size.maxDimension * 0.65f,
                                center = Offset(size.width * 0.45f, size.height * 0.24f)
                            )
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(blueGlow, Color.Transparent),
                                    center = Offset(size.width * 0.86f, size.height * 0.48f),
                                    radius = size.maxDimension * 0.50f
                                ),
                                radius = size.maxDimension * 0.50f,
                                center = Offset(size.width * 0.86f, size.height * 0.48f)
                            )
                        }
                )
            }
        }

        if (rightEdgeFade) {
            // Soft right-edge horizontal fade into theme background for side-by-side landscape hero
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
            // Subtle bottom edge blend so there is never a hard horizontal cut below landscape artwork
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
            // Smooth bottom-only gradient scrim melting seamlessly into #09071A / #000000
            val scrimBrush = if (bottomScrimOnly) {
                Brush.verticalGradient(
                    0.00f to Color.Transparent,
                    0.46f to Color.Transparent,
                    0.66f to bgBase.copy(alpha = 0.72f),
                    0.86f to bgBase.copy(alpha = 0.96f),
                    1.00f to bgBase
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
 * Midnight Violet bottom navigation bar (`#0B0820`) with subtle top purple hairline
 * and a soft radial violet glow pill behind the active icon & label.
 */
@Composable
fun LiquidGlassBottomBar(
    items: List<NavTabItem>,
    selectedRoute: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = MaterialTheme.upscaleColors

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(ext.bottomBarSurface)
    ) {
        // Subtle top purple hairline
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.8.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color.Transparent,
                            ext.bottomBarHairline,
                            ext.bottomBarHairline,
                            Color.Transparent
                        )
                    )
                )
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val isSelected = item.route == selectedRoute
                val tintColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        Color(0xFFF5F3FF)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    animationSpec = tween(200),
                    label = "nav_tint_${item.route}"
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nav_tab_${item.route}")
                        .clip(RoundedCornerShape(18.dp))
                        .then(
                            if (isSelected) {
                                Modifier.drawBehind {
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            colors = listOf(
                                                Color(0xFF9333EA).copy(alpha = if (ext.isAmoled) 0.30f else 0.44f),
                                                Color(0xFFA855F7).copy(alpha = if (ext.isAmoled) 0.14f else 0.22f),
                                                Color.Transparent
                                            ),
                                            center = Offset(size.width * 0.5f, size.height * 0.5f),
                                            radius = size.maxDimension * 0.62f
                                        ),
                                        radius = size.maxDimension * 0.62f,
                                        center = Offset(size.width * 0.5f, size.height * 0.5f)
                                    )
                                }
                            } else {
                                Modifier
                            }
                        )
                        .clickable(
                            role = Role.Tab,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(bounded = true, color = Color(0xFFA855F7)),
                            onClick = { onSelect(item.route) }
                        )
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .then(
                                    if (isSelected) {
                                        Modifier
                                            .background(
                                                Brush.horizontalGradient(
                                                    listOf(
                                                        Color(0xFF9333EA).copy(alpha = if (ext.isAmoled) 0.24f else 0.34f),
                                                        Color(0xFFA855F7).copy(alpha = if (ext.isAmoled) 0.18f else 0.26f)
                                                    )
                                                )
                                            )
                                            .border(
                                                width = 0.8.dp,
                                                color = Color(0xFFA855F7).copy(alpha = if (ext.isAmoled) 0.40f else 0.55f),
                                                shape = RoundedCornerShape(50)
                                            )
                                    } else {
                                        Modifier
                                    }
                                )
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label,
                                tint = if (isSelected && !ext.isAmoled) Color(0xFFF5F3FF) else tintColor,
                                modifier = Modifier.size(21.dp)
                            )
                            if (item.badgeCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(ext.cyanGlow)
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
}

/**
 * Solid opaque modal dialog container obeying UpscaleX Pro contrast rules:
 * 100% solid `MaterialTheme.colorScheme.surface` (`#130E2B` / `#101010`) + 1dp `outline` border + 0.68f black scrim.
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
 * Luminous gradient CTA button (`#9333EA` -> `#6366F1` -> `#3B82F6`)
 * with glowing 1.5dp border (`#C084FC` -> `#38BDF8`) and subtle purple outer glow.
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
                if (enabled) {
                    Modifier.shadow(
                        elevation = 18.dp,
                        shape = shape,
                        ambientColor = ext.buttonGlowColor,
                        spotColor = ext.buttonGlowColor
                    )
                } else {
                    Modifier
                }
            )
            .clip(shape)
            .background(brush)
            .then(
                if (glowBorder != null) {
                    Modifier.border(width = 1.5.dp, brush = glowBorder, shape = shape)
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
