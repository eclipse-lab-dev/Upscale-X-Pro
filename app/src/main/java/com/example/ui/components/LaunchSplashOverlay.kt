package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.UpscaleThemeTokens
import com.example.ui.theme.upscaleColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Process-scoped guard so the cold-start splash animation plays ONCE per cold launch
 * and never replays on rotation or configuration changes.
 */
object SplashProcessState {
    @Volatile
    var hasPlayedThisProcess: Boolean = false
}

/**
 * Full-screen Aurora cold-start splash overlay rendered immediately on Frame 1:
 * - Spring scale-in (0.72f -> 1.0f) + glowing Aurora halo behind the rounded app icon
 * - Typewriter animation for "UpscaleX Pro" and "4x Video Upscaling" with blinking cyan "|" cursor
 * - Subtle diagonal light sweep across the "X"
 * - Holds cleanly for ~1400ms so the full animation is clearly visible, then cross-fades
 *   smoothly (tween(400)) into HomeScreen
 */
@Composable
fun LaunchSplashOverlay(
    visible: Boolean,
    reduceMotion: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!visible) return

    val fullTitle = "UpscaleX Pro"
    val fullSubtitle = "4x Video Upscaling"
    val cyanCursorColor = Color(0xFF67E8F9)

    val overlayAlpha = remember { Animatable(1f) }
    val iconScale = remember { Animatable(if (reduceMotion) 1f else 0.72f) }
    val iconAlpha = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val glowPulse = remember { Animatable(if (reduceMotion) 0.75f else 0.25f) }
    val cursorAlpha = remember { Animatable(if (reduceMotion) 0f else 1f) }
    val lightSweep = remember { Animatable(-0.4f) }

    var titleCount by remember { mutableIntStateOf(if (reduceMotion) fullTitle.length else 0) }
    var subtitleCount by remember { mutableIntStateOf(if (reduceMotion) fullSubtitle.length else 0) }

    val infiniteTransition = rememberInfiniteTransition(label = "splash_cursor_blink")
    val blinkOn by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(300, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "cursor_blink"
    )

    LaunchedEffect(Unit) {
        SplashProcessState.hasPlayedThisProcess = true

        if (reduceMotion) {
            delay(500L)
            overlayAlpha.animateTo(0f, animationSpec = tween(250))
            onFinished()
            return@LaunchedEffect
        }

        // Smooth spring scale-in + Aurora halo bloom
        launch {
            iconScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        launch {
            iconAlpha.animateTo(1f, animationSpec = tween(300, easing = FastOutSlowInEasing))
        }
        launch {
            glowPulse.animateTo(
                targetValue = 1f,
                animationSpec = tween(720, easing = FastOutSlowInEasing)
            )
            glowPulse.animateTo(
                targetValue = 0.78f,
                animationSpec = tween(680, easing = FastOutSlowInEasing)
            )
        }

        // Wait briefly so Frame 1 settles after system splash exits
        delay(120L)

        // Typewriter reveal for "UpscaleX Pro"
        for (i in 1..fullTitle.length) {
            titleCount = i
            delay(40L)
        }

        // Subtle diagonal light sweep across the "X"
        launch {
            lightSweep.animateTo(
                targetValue = 1.4f,
                animationSpec = tween(560, easing = FastOutSlowInEasing)
            )
        }

        // Typewriter reveal for "4x Video Upscaling"
        for (i in 1..fullSubtitle.length) {
            subtitleCount = i
            delay(26L)
        }

        // Hold cleanly so the full animation is clearly visible (~1400ms total hold)
        delay(420L)
        cursorAlpha.animateTo(0f, animationSpec = tween(240, easing = FastOutSlowInEasing))

        // Smooth cross-fade (400ms) into HomeScreen
        overlayAlpha.animateTo(0f, animationSpec = tween(400, easing = FastOutSlowInEasing))
        onFinished()
    }

    val ext = MaterialTheme.upscaleColors
    val bg = MaterialTheme.colorScheme.background
    val haloPrimary = if (ext.isAmoled) Color.White.copy(alpha = 0.16f) else UpscaleThemeTokens.AuroraPeriwinkle
    val haloRose = if (ext.isAmoled) Color.White.copy(alpha = 0.06f) else UpscaleThemeTokens.AuroraRoseGold

    val typedTitle = fullTitle.take(titleCount)
    val typedSubtitle = fullSubtitle.take(subtitleCount)
    val titleFinished = titleCount >= fullTitle.length

    val titleAnnotated = buildAnnotatedString {
        typedTitle.forEachIndexed { index, ch ->
            if (index == 7 && ch == 'X') {
                withStyle(
                    SpanStyle(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color(0xFFD6C7FF),
                                Color(0xFFC98CA7),
                                Color(0xFFC6D0FF)
                            )
                        ),
                        fontWeight = FontWeight.Black,
                        fontSize = 36.sp
                    )
                ) {
                    append(ch)
                }
            } else {
                withStyle(
                    SpanStyle(
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold
                    )
                ) {
                    append(ch)
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = overlayAlpha.value }
            .background(bg)
            .drawBehind {
                val radius = size.minDimension * (0.52f + 0.14f * glowPulse.value)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            haloPrimary.copy(alpha = (if (ext.isAmoled) 0.22f else 0.48f) * glowPulse.value),
                            haloRose.copy(alpha = (if (ext.isAmoled) 0.07f else 0.22f) * glowPulse.value),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.44f),
                        radius = radius
                    ),
                    radius = radius,
                    center = Offset(size.width * 0.5f, size.height * 0.44f)
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = iconScale.value
                        scaleY = iconScale.value
                        alpha = iconAlpha.value
                    }
                    .size(106.dp)
                    .background(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                haloPrimary.copy(alpha = 0.40f * glowPulse.value),
                                Color.Transparent
                            )
                        ),
                        shape = RoundedCornerShape(30.dp)
                    )
                    .border(
                        width = 0.9.dp,
                        color = Color.White.copy(alpha = 0.28f),
                        shape = RoundedCornerShape(28.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                AppLauncherIcon(
                    size = 94.dp,
                    cornerRadius = 25.dp,
                    contentDescription = "UpscaleX Pro"
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Typewriter Title with subtle diagonal light sweep across "X"
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        val sweepX = size.width * lightSweep.value
                        if (lightSweep.value > -0.35f && lightSweep.value < 1.35f) {
                            drawRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.White.copy(alpha = 0.65f),
                                        Color.Transparent
                                    ),
                                    start = Offset(sweepX - 60f, 0f),
                                    end = Offset(sweepX + 60f, size.height)
                                ),
                                blendMode = BlendMode.SrcAtop
                            )
                        }
                    }
            ) {
                Text(
                    text = titleAnnotated,
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontStyle = FontStyle.Italic,
                        fontSize = 31.sp,
                        letterSpacing = (-0.6).sp
                    ),
                    maxLines = 1
                )
                if (!titleFinished && cursorAlpha.value > 0.01f) {
                    Text(
                        text = "|",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Light
                        ),
                        color = cyanCursorColor.copy(alpha = blinkOn * cursorAlpha.value),
                        modifier = Modifier.alpha(cursorAlpha.value)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Typewriter Subtitle with blinking cyan cursor that fades out once complete
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = typedSubtitle,
                    style = MaterialTheme.typography.titleSmall.copy(
                        letterSpacing = 1.2.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = MaterialTheme.upscaleColors.cyanGlow,
                    maxLines = 1
                )
                if (titleFinished && cursorAlpha.value > 0.01f) {
                    Text(
                        text = "|",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Light
                        ),
                        color = cyanCursorColor.copy(alpha = blinkOn * cursorAlpha.value)
                    )
                }
            }
        }
    }
}
