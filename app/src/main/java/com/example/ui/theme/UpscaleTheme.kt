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
        displayName = "Aurora Glass",
        subtitle = "Velvet indigo mesh, soft lavender & rose-gold mist"
    ),
    AMOLED_GHOST(
        storageKey = "amoled_ghost",
        displayName = "AMOLED Ghost",
        subtitle = "Pure #000000 OLED black with frosted glass pills"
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
    val auroraViolet: Color,
    val auroraPeriwinkle: Color,
    val auroraRoseGold: Color,
    val glassSurface: Color,
    val glassSurfaceStrong: Color,
    val glassFillTop: Color,
    val glassFillBottom: Color,
    val glassFillStrongTop: Color,
    val glassFillStrongBottom: Color,
    val glassBorder: Color,
    val tileSurface: Color,
    val bottomBarSurface: Color,
    val bottomBarHairline: Color,
    val pillActiveBg: Color,
    val pillActiveContent: Color,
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
        accentGlow = Color(0xFFB59CF7),
        auroraViolet = Color(0xFF3E286B),
        auroraPeriwinkle = Color(0xFF594291),
        auroraRoseGold = Color(0xFFC98CA7),
        glassSurface = Color(0x1CFFFFFF),
        glassSurfaceStrong = Color(0x28FFFFFF),
        glassFillTop = Color.White.copy(alpha = 0.11f),
        glassFillBottom = Color.White.copy(alpha = 0.04f),
        glassFillStrongTop = Color.White.copy(alpha = 0.16f),
        glassFillStrongBottom = Color.White.copy(alpha = 0.06f),
        glassBorder = Color.White.copy(alpha = 0.20f),
        tileSurface = Color.White.copy(alpha = 0.08f),
        bottomBarSurface = Color(0xD91D1438),
        bottomBarHairline = Color.White.copy(alpha = 0.22f),
        pillActiveBg = Color(0xFFFFFFFF),
        pillActiveContent = Color(0xFF1A1132),
        heroScrimTop = Color.Transparent,
        heroScrimMid = Color(0x551A1132),
        heroScrimBottom = Color(0xFF1A1132),
        buttonGradientStart = Color(0xFF7B61C4),
        buttonGradientMid = Color(0xFF6350A8),
        buttonGradientEnd = Color(0xFF594291),
        buttonBorderStart = Color.White.copy(alpha = 0.34f),
        buttonBorderEnd = Color(0xFFC98CA7).copy(alpha = 0.36f),
        buttonGlowColor = Color(0xFF594291),
        cyanGlow = Color(0xFFC6D0FF),
        buttonContentColor = Color(0xFFFFFFFF),
        success = Color(0xFF34D399),
        warning = Color(0xFFF5B759),
        errorAccent = Color(0xFFF9945C),
        isAmoled = false
    )
}

object UpscaleThemeTokens {
    // Aurora Glass (Default)
    val AuroraBackground = Color(0xFF1A1132)       // deep velvet indigo
    val AuroraViolet = Color(0xFF3E286B)           // soft lavender-violet
    val AuroraPeriwinkle = Color(0xFF594291)       // misty periwinkle
    val AuroraRoseGold = Color(0xFFC98CA7)         // subtle warm rose-gold/peach glow
    val AuroraSurfaceSolid = Color(0xFF1E1538)     // 100% opaque surface for dialogs/sheets
    val AuroraSurfaceVariant = Color(0xFF291D48)   // opaque secondary surface
    val AuroraOutline = Color(0x38FFFFFF)          // ultra-clean hairline border
    val AuroraPrimary = Color(0xFFB59CF7)          // soft luminous lavender accent
    val AuroraSecondary = Color(0xFFC9BDF8)        // gentle mist lavender
    val AuroraTertiary = Color(0xFFC6D0FF)         // soft periwinkle highlight
    val AuroraOnBackground = Color(0xFFF8F6FF)
    val AuroraOnSurfaceVariant = Color(0xFFC8BFE0)
    val AuroraDockSurface = Color(0xD91E1438)      // frosted dark-violet capsule dock

    // Active Pill (Pure White + Dark Plum)
    val ActivePillBg = Color(0xFFFFFFFF)
    val ActivePillPlumText = Color(0xFF1A1132)

    // AMOLED Ghost
    val AmoledBackground = Color(0xFF000000)
    val AmoledSurfaceSolid = Color(0xFF101010)     // 100% opaque surface for dialogs/sheets
    val AmoledSurfaceVariant = Color(0xFF1A1A1A)
    val AmoledOutline = Color(0x33FFFFFF)
    val AmoledPrimary = Color(0xFFFFFFFF)
    val AmoledSecondary = Color(0xFFE4E4E7)
    val AmoledAccentGlow = Color(0xFFD8D0F5)
    val AmoledOnBackground = Color(0xFFFAFAFA)
    val AmoledOnSurfaceVariant = Color(0xFFA1A1AA)
    val AmoledDockSurface = Color(0xD90E0E10)

    val DialogScrim = Color.Black.copy(alpha = 0.72f)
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
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun UpscaleTheme(
    themeMode: UpscaleThemeMode = UpscaleThemeMode.OBSIDIAN_BLUE,
    reduceMotion: Boolean = false,
    content: @Composable () -> Unit
) {
    val duration = if (reduceMotion) 0 else 320
    val animSpec = tween<Color>(durationMillis = duration)

    val isAmoled = themeMode == UpscaleThemeMode.AMOLED_GHOST

    val background by animateColorAsState(
        targetValue = if (isAmoled) UpscaleThemeTokens.AmoledBackground else UpscaleThemeTokens.AuroraBackground,
        animationSpec = animSpec,
        label = "theme_bg"
    )
    val surface by animateColorAsState(
        targetValue = if (isAmoled) UpscaleThemeTokens.AmoledSurfaceSolid else UpscaleThemeTokens.AuroraSurfaceSolid,
        animationSpec = animSpec,
        label = "theme_surface"
    )
    val surfaceVariant by animateColorAsState(
        targetValue = if (isAmoled) UpscaleThemeTokens.AmoledSurfaceVariant else UpscaleThemeTokens.AuroraSurfaceVariant,
        animationSpec = animSpec,
        label = "theme_surface_variant"
    )
    val outline by animateColorAsState(
        targetValue = if (isAmoled) UpscaleThemeTokens.AmoledOutline else UpscaleThemeTokens.AuroraOutline,
        animationSpec = animSpec,
        label = "theme_outline"
    )
    val primary by animateColorAsState(
        targetValue = if (isAmoled) UpscaleThemeTokens.AmoledPrimary else UpscaleThemeTokens.AuroraPrimary,
        animationSpec = animSpec,
        label = "theme_primary"
    )
    val secondary by animateColorAsState(
        targetValue = if (isAmoled) UpscaleThemeTokens.AmoledSecondary else UpscaleThemeTokens.AuroraSecondary,
        animationSpec = animSpec,
        label = "theme_secondary"
    )
    val accentGlow by animateColorAsState(
        targetValue = if (isAmoled) UpscaleThemeTokens.AmoledAccentGlow else UpscaleThemeTokens.AuroraPrimary,
        animationSpec = animSpec,
        label = "theme_accent_glow"
    )
    val onBackground by animateColorAsState(
        targetValue = if (isAmoled) UpscaleThemeTokens.AmoledOnBackground else UpscaleThemeTokens.AuroraOnBackground,
        animationSpec = animSpec,
        label = "theme_on_bg"
    )
    val onSurfaceVariant by animateColorAsState(
        targetValue = if (isAmoled) UpscaleThemeTokens.AmoledOnSurfaceVariant else UpscaleThemeTokens.AuroraOnSurfaceVariant,
        animationSpec = animSpec,
        label = "theme_on_surface_variant"
    )
    val glassFillTop by animateColorAsState(
        targetValue = if (isAmoled) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.11f),
        animationSpec = animSpec,
        label = "theme_glass_top"
    )
    val glassFillBottom by animateColorAsState(
        targetValue = if (isAmoled) Color.White.copy(alpha = 0.03f) else Color.White.copy(alpha = 0.04f),
        animationSpec = animSpec,
        label = "theme_glass_bottom"
    )
    val glassBorder by animateColorAsState(
        targetValue = if (isAmoled) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.20f),
        animationSpec = animSpec,
        label = "theme_glass_border"
    )
    val bottomBarSurface by animateColorAsState(
        targetValue = if (isAmoled) UpscaleThemeTokens.AmoledDockSurface else UpscaleThemeTokens.AuroraDockSurface,
        animationSpec = animSpec,
        label = "theme_bottom_bar"
    )
    val bottomBarHairline by animateColorAsState(
        targetValue = Color.White.copy(alpha = 0.22f),
        animationSpec = animSpec,
        label = "theme_bottom_bar_hairline"
    )

    val colorScheme = darkColorScheme(
        primary = primary,
        onPrimary = if (isAmoled) Color(0xFF000000) else UpscaleThemeTokens.AuroraBackground,
        primaryContainer = if (isAmoled) Color(0xFF1F1F24) else UpscaleThemeTokens.AuroraViolet,
        onPrimaryContainer = Color(0xFFF8F6FF),
        secondary = secondary,
        onSecondary = UpscaleThemeTokens.AuroraBackground,
        secondaryContainer = surfaceVariant,
        onSecondaryContainer = onBackground,
        tertiary = UpscaleThemeTokens.AuroraTertiary,
        onTertiary = UpscaleThemeTokens.AuroraBackground,
        background = background,
        onBackground = onBackground,
        surface = surface,
        onSurface = onBackground,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = onSurfaceVariant,
        outline = outline,
        outlineVariant = Color.White.copy(alpha = 0.12f),
        surfaceContainerLowest = background,
        surfaceContainerLow = surface,
        surfaceContainer = surface,
        surfaceContainerHigh = surfaceVariant,
        surfaceContainerHighest = surfaceVariant
    )

    val extendedColors = UpscaleExtendedColors(
        themeMode = themeMode,
        accentGlow = accentGlow,
        auroraViolet = if (isAmoled) Color(0xFF1F1F24) else UpscaleThemeTokens.AuroraViolet,
        auroraPeriwinkle = if (isAmoled) Color(0xFF2B2B33) else UpscaleThemeTokens.AuroraPeriwinkle,
        auroraRoseGold = if (isAmoled) Color(0xFF3A3038) else UpscaleThemeTokens.AuroraRoseGold,
        glassSurface = glassFillTop,
        glassSurfaceStrong = Color.White.copy(alpha = if (isAmoled) 0.11f else 0.15f),
        glassFillTop = glassFillTop,
        glassFillBottom = glassFillBottom,
        glassFillStrongTop = Color.White.copy(alpha = if (isAmoled) 0.13f else 0.16f),
        glassFillStrongBottom = Color.White.copy(alpha = if (isAmoled) 0.05f else 0.06f),
        glassBorder = glassBorder,
        tileSurface = Color.White.copy(alpha = if (isAmoled) 0.07f else 0.09f),
        bottomBarSurface = bottomBarSurface,
        bottomBarHairline = bottomBarHairline,
        pillActiveBg = UpscaleThemeTokens.ActivePillBg,
        pillActiveContent = if (isAmoled) Color(0xFF0A0A0C) else UpscaleThemeTokens.ActivePillPlumText,
        heroScrimTop = Color.Transparent,
        heroScrimMid = background.copy(alpha = 0.34f),
        heroScrimBottom = background,
        buttonGradientStart = if (isAmoled) Color(0x2EFFFFFF) else Color(0xFF6B53AE),
        buttonGradientMid = if (isAmoled) Color(0x1FFFFFFF) else Color(0xFF564096),
        buttonGradientEnd = if (isAmoled) Color(0x24FFFFFF) else Color(0xFF47357D),
        buttonBorderStart = Color.White.copy(alpha = 0.34f),
        buttonBorderEnd = if (isAmoled) Color.White.copy(alpha = 0.22f) else UpscaleThemeTokens.AuroraRoseGold.copy(alpha = 0.38f),
        buttonGlowColor = if (isAmoled) Color.White.copy(alpha = 0.18f) else UpscaleThemeTokens.AuroraPeriwinkle,
        cyanGlow = if (isAmoled) Color(0xFFE4E4E7) else UpscaleThemeTokens.AuroraTertiary,
        buttonContentColor = Color(0xFFFFFFFF),
        success = Color(0xFF34D399),
        warning = Color(0xFFF5B759),
        errorAccent = Color(0xFFF9945C),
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
