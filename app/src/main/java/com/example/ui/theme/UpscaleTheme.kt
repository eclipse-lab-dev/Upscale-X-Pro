package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class UpscaleThemeMode(val storageKey: String, val displayName: String, val subtitle: String) {
    OBSIDIAN_BLUE(
        storageKey = "obsidian_blue",
        displayName = "Midnight Violet",
        subtitle = "Deep violet-obsidian canvas with neon purple & icy blue"
    ),
    AMOLED_GHOST(
        storageKey = "amoled_ghost",
        displayName = "AMOLED Ghost",
        subtitle = "True #000000 black with crisp monochrome contrast"
    );

    companion object {
        fun fromKey(key: String?): UpscaleThemeMode {
            return entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) }
                ?: OBSIDIAN_BLUE
        }
    }
}

@Immutable
data class UpscaleExtendedColors(
    val themeMode: UpscaleThemeMode,
    val accentGlow: Color,
    val glassSurface: Color,
    val glassSurfaceStrong: Color,
    val glassBorder: Color,
    val tileSurface: Color,
    val bottomBarSurface: Color,
    val bottomBarHairline: Color,
    val heroScrimTop: Color,
    val heroScrimMid: Color,
    val heroScrimBottom: Color,
    val buttonGradientStart: Color,
    val buttonGradientMid: Color,
    val buttonGradientEnd: Color,
    val buttonBorderStart: Color,
    val buttonBorderEnd: Color,
    val buttonGlowColor: Color,
    val cyanGlow: Color,
    val buttonContentColor: Color,
    val success: Color,
    val warning: Color,
    val errorAccent: Color,
    val isAmoled: Boolean
)

val LocalUpscaleColors = staticCompositionLocalOf {
    UpscaleExtendedColors(
        themeMode = UpscaleThemeMode.OBSIDIAN_BLUE,
        accentGlow = Color(0xFF9333EA),
        glassSurface = Color(0xC4130E2B),
        glassSurfaceStrong = Color(0xE01C1540),
        glassBorder = Color(0x737C3AED),
        tileSurface = Color(0xB8161036),
        bottomBarSurface = Color(0xF50B0820),
        bottomBarHairline = Color(0x5C7C3AED),
        heroScrimTop = Color.Transparent,
        heroScrimMid = Color(0x5509071A),
        heroScrimBottom = Color(0xFF09071A),
        buttonGradientStart = Color(0xFF9333EA),
        buttonGradientMid = Color(0xFF6366F1),
        buttonGradientEnd = Color(0xFF3B82F6),
        buttonBorderStart = Color(0xFFC084FC),
        buttonBorderEnd = Color(0xFF38BDF8),
        buttonGlowColor = Color(0xFF9333EA),
        cyanGlow = Color(0xFF38BDF8),
        buttonContentColor = Color(0xFFFFFFFF),
        success = Color(0xFF22C55E),
        warning = Color(0xFFF59E0B),
        errorAccent = Color(0xFFF97316),
        isAmoled = false
    )
}

object UpscaleThemeTokens {
    // Midnight Violet-Obsidian (Default)
    val MidnightBackground = Color(0xFF09071A)
    val MidnightSurface = Color(0xFF130E2B)
    val MidnightSurfaceVariant = Color(0xFF1C1540)
    val MidnightOutline = Color(0xFF5B3FD9)
    val MidnightVioletGlow = Color(0xFF7C3AED)
    val MidnightPrimary = Color(0xFF9333EA)
    val MidnightSecondary = Color(0xFFA855F7)
    val MidnightTertiary = Color(0xFF38BDF8)
    val MidnightOnBackground = Color(0xFFF5F3FF)
    val MidnightOnSurfaceVariant = Color(0xFFB8B0D8)
    val MidnightTileFill = Color(0xB8161036) // #161036 @ 72% alpha
    val MidnightBottomBar = Color(0xF50B0820) // #0B0820 surface

    // AMOLED Ghost
    val AmoledBackground = Color(0xFF000000)
    val AmoledSurface = Color(0xFF101010)
    val AmoledSurfaceVariant = Color(0xFF1A1A1A)
    val AmoledOutline = Color(0xFF2A2A2A)
    val AmoledPrimary = Color(0xFFFFFFFF)
    val AmoledSecondary = Color(0xFFD4D4D8)
    val AmoledAccentGlow = Color(0xFFA855F7)
    val AmoledOnBackground = Color(0xFFFAFAFA)
    val AmoledOnSurfaceVariant = Color(0xFF8E8E93)

    val DialogScrim = Color.Black.copy(alpha = 0.68f)
}

private val UpscaleTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.8).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.4).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        letterSpacing = 0.1.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.3.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.4.sp
    )
)

private val UpscaleShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun UpscaleTheme(
    themeMode: UpscaleThemeMode = UpscaleThemeMode.OBSIDIAN_BLUE,
    reduceMotion: Boolean = false,
    content: @Composable () -> Unit
) {
    val duration = if (reduceMotion) 0 else 280
    val animSpec = tween<Color>(durationMillis = duration)

    val isAmoled = themeMode == UpscaleThemeMode.AMOLED_GHOST

    val background by animateColorAsState(
        targetValue = if (isAmoled) UpscaleThemeTokens.AmoledBackground else UpscaleThemeTokens.MidnightBackground,
        animationSpec = animSpec,
        label = "theme_bg"
    )
    val surface by animateColorAsState(
        targetValue = if (isAmoled) UpscaleThemeTokens.AmoledSurface else UpscaleThemeTokens.MidnightSurface,
        animationSpec = animSpec,
        label = "theme_surface"
    )
    val surfaceVariant by animateColorAsState(
        targetValue = if (isAmoled) UpscaleThemeTokens.AmoledSurfaceVariant else UpscaleThemeTokens.MidnightSurfaceVariant,
        animationSpec = animSpec,
        label = "theme_surface_variant"
    )
    val outline by animateColorAsState(
        targetValue = if (isAmoled) UpscaleThemeTokens.AmoledOutline else UpscaleThemeTokens.MidnightOutline.copy(alpha = 0.55f),
        animationSpec = animSpec,
        label = "theme_outline"
    )
    val primary by animateColorAsState(
        targetValue = if (isAmoled) UpscaleThemeTokens.AmoledPrimary else UpscaleThemeTokens.MidnightPrimary,
        animationSpec = animSpec,
        label = "theme_primary"
    )
    val secondary by animateColorAsState(
        targetValue = if (isAmoled) UpscaleThemeTokens.AmoledSecondary else UpscaleThemeTokens.MidnightSecondary,
        animationSpec = animSpec,
        label = "theme_secondary"
    )
    val accentGlow by animateColorAsState(
        targetValue = if (isAmoled) UpscaleThemeTokens.AmoledAccentGlow else UpscaleThemeTokens.MidnightVioletGlow,
        animationSpec = animSpec,
        label = "theme_accent_glow"
    )
    val onBackground by animateColorAsState(
        targetValue = if (isAmoled) UpscaleThemeTokens.AmoledOnBackground else UpscaleThemeTokens.MidnightOnBackground,
        animationSpec = animSpec,
        label = "theme_on_bg"
    )
    val onSurfaceVariant by animateColorAsState(
        targetValue = if (isAmoled) UpscaleThemeTokens.AmoledOnSurfaceVariant else UpscaleThemeTokens.MidnightOnSurfaceVariant,
        animationSpec = animSpec,
        label = "theme_on_surface_variant"
    )
    val glassSurface by animateColorAsState(
        targetValue = if (isAmoled) Color(0xCC101010) else Color(0xC2130E2B),
        animationSpec = animSpec,
        label = "theme_glass_surface"
    )
    val glassSurfaceStrong by animateColorAsState(
        targetValue = if (isAmoled) Color(0xEB1A1A1A) else Color(0xE01C1540),
        animationSpec = animSpec,
        label = "theme_glass_surface_strong"
    )
    val glassBorder by animateColorAsState(
        targetValue = if (isAmoled) Color(0x3DFFFFFF) else UpscaleThemeTokens.MidnightVioletGlow.copy(alpha = 0.44f),
        animationSpec = animSpec,
        label = "theme_glass_border"
    )
    val tileSurface by animateColorAsState(
        targetValue = if (isAmoled) Color(0xC4141414) else UpscaleThemeTokens.MidnightTileFill,
        animationSpec = animSpec,
        label = "theme_tile_surface"
    )
    val bottomBarSurface by animateColorAsState(
        targetValue = if (isAmoled) Color(0xF5060606) else UpscaleThemeTokens.MidnightBottomBar,
        animationSpec = animSpec,
        label = "theme_bottom_bar"
    )
    val bottomBarHairline by animateColorAsState(
        targetValue = if (isAmoled) Color(0x38FFFFFF) else UpscaleThemeTokens.MidnightVioletGlow.copy(alpha = 0.38f),
        animationSpec = animSpec,
        label = "theme_bottom_bar_hairline"
    )

    val colorScheme = darkColorScheme(
        primary = primary,
        onPrimary = if (isAmoled) Color(0xFF000000) else Color(0xFFF5F3FF),
        primaryContainer = if (isAmoled) Color(0xFF1F1B2E) else Color(0xFF2E1065),
        onPrimaryContainer = Color(0xFFF5F3FF),
        secondary = secondary,
        onSecondary = Color(0xFF09071A),
        secondaryContainer = surfaceVariant,
        onSecondaryContainer = onBackground,
        tertiary = UpscaleThemeTokens.MidnightTertiary,
        onTertiary = Color(0xFF09071A),
        background = background,
        onBackground = onBackground,
        surface = surface,
        onSurface = onBackground,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = onSurfaceVariant,
        outline = outline,
        outlineVariant = if (isAmoled) outline.copy(alpha = 0.5f) else UpscaleThemeTokens.MidnightOutline.copy(alpha = 0.35f),
        surfaceContainerLowest = background,
        surfaceContainerLow = surface,
        surfaceContainer = surface,
        surfaceContainerHigh = surfaceVariant,
        surfaceContainerHighest = surfaceVariant
    )

    val extendedColors = UpscaleExtendedColors(
        themeMode = themeMode,
        accentGlow = accentGlow,
        glassSurface = glassSurface,
        glassSurfaceStrong = glassSurfaceStrong,
        glassBorder = glassBorder,
        tileSurface = tileSurface,
        bottomBarSurface = bottomBarSurface,
        bottomBarHairline = bottomBarHairline,
        heroScrimTop = Color.Transparent,
        heroScrimMid = background.copy(alpha = 0.36f),
        heroScrimBottom = background,
        buttonGradientStart = Color(0xFF9333EA),
        buttonGradientMid = Color(0xFF6366F1),
        buttonGradientEnd = Color(0xFF3B82F6),
        buttonBorderStart = Color(0xFFC084FC),
        buttonBorderEnd = Color(0xFF38BDF8),
        buttonGlowColor = Color(0xFF9333EA),
        cyanGlow = UpscaleThemeTokens.MidnightTertiary,
        buttonContentColor = Color(0xFFFFFFFF),
        success = Color(0xFF22C55E),
        warning = Color(0xFFF59E0B),
        errorAccent = Color(0xFFF97316),
        isAmoled = isAmoled
    )

    CompositionLocalProvider(LocalUpscaleColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = UpscaleTypography,
            shapes = UpscaleShapes,
            content = content
        )
    }
}

val MaterialTheme.upscaleColors: UpscaleExtendedColors
    @Composable
    @ReadOnlyComposable
    get() = LocalUpscaleColors.current
