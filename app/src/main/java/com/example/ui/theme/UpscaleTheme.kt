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
        displayName = "Obsidian Blue",
        subtitle = "Deep slate canvas with luminous sapphire accents"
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
    val heroScrimTop: Color,
    val heroScrimMid: Color,
    val heroScrimBottom: Color,
    val buttonGradientStart: Color,
    val buttonGradientMid: Color,
    val buttonGradientEnd: Color,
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
        accentGlow = Color(0xFF6366F1),
        glassSurface = Color(0xCC121826),
        glassSurfaceStrong = Color(0xE61A2236),
        glassBorder = Color(0xFF283552),
        heroScrimTop = Color(0x400B0F17),
        heroScrimMid = Color(0x990B0F17),
        heroScrimBottom = Color(0xFA0B0F17),
        buttonGradientStart = Color(0xFF7C3AED),
        buttonGradientMid = Color(0xFF3B82F6),
        buttonGradientEnd = Color(0xFF38BDF8),
        cyanGlow = Color(0xFF38BDF8),
        buttonContentColor = Color(0xFFFFFFFF),
        success = Color(0xFF22C55E),
        warning = Color(0xFFF59E0B),
        errorAccent = Color(0xFFF97316),
        isAmoled = false
    )
}

object UpscaleThemeTokens {
    // Obsidian Blue (Default)
    val ObsidianBackground = Color(0xFF0B0F17)
    val ObsidianSurface = Color(0xFF121826)
    val ObsidianSurfaceVariant = Color(0xFF1A2236)
    val ObsidianOutline = Color(0xFF283552)
    val ObsidianPrimary = Color(0xFF3B82F6)
    val ObsidianSecondary = Color(0xFF60A5FA)
    val ObsidianAccentGlow = Color(0xFF6366F1)
    val ObsidianOnBackground = Color(0xFFF1F5F9)
    val ObsidianOnSurfaceVariant = Color(0xFF94A3B8)

    // AMOLED Ghost
    val AmoledBackground = Color(0xFF000000)
    val AmoledSurface = Color(0xFF101010)
    val AmoledSurfaceVariant = Color(0xFF1A1A1A)
    val AmoledOutline = Color(0xFF2A2A2A)
    val AmoledPrimary = Color(0xFFFFFFFF)
    val AmoledSecondary = Color(0xFFD4D4D8)
    val AmoledAccentGlow = Color(0xFF60A5FA)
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
        targetValue = if (isAmoled) UpscaleThemeTokens.AmoledBackground else UpscaleThemeTokens.ObsidianBackground,
        animationSpec = animSpec,
        label = "theme_bg"
    )
    val surface by animateColorAsState(
        targetValue = if (isAmoled) UpscaleThemeTokens.AmoledSurface else UpscaleThemeTokens.ObsidianSurface,
        animationSpec = animSpec,
        label = "theme_surface"
    )
    val surfaceVariant by animateColorAsState(
        targetValue = if (isAmoled) UpscaleThemeTokens.AmoledSurfaceVariant else UpscaleThemeTokens.ObsidianSurfaceVariant,
        animationSpec = animSpec,
        label = "theme_surface_variant"
    )
    val outline by animateColorAsState(
        targetValue = if (isAmoled) UpscaleThemeTokens.AmoledOutline else UpscaleThemeTokens.ObsidianOutline,
        animationSpec = animSpec,
        label = "theme_outline"
    )
    val primary by animateColorAsState(
        targetValue = if (isAmoled) UpscaleThemeTokens.AmoledPrimary else UpscaleThemeTokens.ObsidianPrimary,
        animationSpec = animSpec,
        label = "theme_primary"
    )
    val secondary by animateColorAsState(
        targetValue = if (isAmoled) UpscaleThemeTokens.AmoledSecondary else UpscaleThemeTokens.ObsidianSecondary,
        animationSpec = animSpec,
        label = "theme_secondary"
    )
    val accentGlow by animateColorAsState(
        targetValue = if (isAmoled) UpscaleThemeTokens.AmoledAccentGlow else UpscaleThemeTokens.ObsidianAccentGlow,
        animationSpec = animSpec,
        label = "theme_accent_glow"
    )
    val onBackground by animateColorAsState(
        targetValue = if (isAmoled) UpscaleThemeTokens.AmoledOnBackground else UpscaleThemeTokens.ObsidianOnBackground,
        animationSpec = animSpec,
        label = "theme_on_bg"
    )
    val onSurfaceVariant by animateColorAsState(
        targetValue = if (isAmoled) UpscaleThemeTokens.AmoledOnSurfaceVariant else UpscaleThemeTokens.ObsidianOnSurfaceVariant,
        animationSpec = animSpec,
        label = "theme_on_surface_variant"
    )
    val glassSurface by animateColorAsState(
        targetValue = if (isAmoled) Color(0xCC101010) else Color(0xBA121826),
        animationSpec = animSpec,
        label = "theme_glass_surface"
    )
    val glassSurfaceStrong by animateColorAsState(
        targetValue = if (isAmoled) Color(0xE81A1A1A) else Color(0xE01A2236),
        animationSpec = animSpec,
        label = "theme_glass_surface_strong"
    )
    val glassBorder by animateColorAsState(
        targetValue = if (isAmoled) Color(0x66FFFFFF) else Color(0x6660A5FA),
        animationSpec = animSpec,
        label = "theme_glass_border"
    )
    val buttonStart by animateColorAsState(
        targetValue = if (isAmoled) Color(0xFF6D28D9) else Color(0xFF7C3AED),
        animationSpec = animSpec,
        label = "theme_btn_start"
    )
    val buttonMid by animateColorAsState(
        targetValue = if (isAmoled) Color(0xFF2563EB) else Color(0xFF3B82F6),
        animationSpec = animSpec,
        label = "theme_btn_mid"
    )
    val buttonEnd by animateColorAsState(
        targetValue = if (isAmoled) Color(0xFF0EA5E9) else Color(0xFF38BDF8),
        animationSpec = animSpec,
        label = "theme_btn_end"
    )

    val colorScheme = darkColorScheme(
        primary = primary,
        onPrimary = if (isAmoled) Color(0xFF000000) else Color(0xFFFFFFFF),
        primaryContainer = if (isAmoled) Color(0xFF1F2937) else Color(0xFF1E3A8A),
        onPrimaryContainer = Color(0xFFEFF6FF),
        secondary = secondary,
        onSecondary = Color(0xFF0B0F17),
        secondaryContainer = surfaceVariant,
        onSecondaryContainer = onBackground,
        tertiary = accentGlow,
        onTertiary = Color(0xFFFFFFFF),
        background = background,
        onBackground = onBackground,
        surface = surface,
        onSurface = onBackground,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = onSurfaceVariant,
        outline = outline,
        outlineVariant = outline.copy(alpha = 0.5f),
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
        glassBorder = glassBorder.copy(alpha = if (isAmoled) 0.22f else 0.28f),
        heroScrimTop = background.copy(alpha = if (isAmoled) 0.30f else 0.25f),
        heroScrimMid = background.copy(alpha = if (isAmoled) 0.72f else 0.65f),
        heroScrimBottom = background.copy(alpha = 0.98f),
        buttonGradientStart = buttonStart,
        buttonGradientMid = buttonMid,
        buttonGradientEnd = buttonEnd,
        cyanGlow = Color(0xFF38BDF8),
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
