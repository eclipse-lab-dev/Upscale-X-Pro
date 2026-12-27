package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.upscaleColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Process-scoped guard so the cold-start splash animation plays ONLY once per process launch
 * and never replays on rotation or configuration changes.
 */
object SplashProcessState {
    @Volatile
    var hasPlayedThisProcess: Boolean = false
}

/**
 * Non-blocking Compose cold-start launch overlay rendered above the already-initializing Home screen.
 * Respects local `App Open Animation`, `Reduce Motion`, and Eclipse Core remote flags.
 */
@Composable
fun LaunchSplashOverlay(
    localEnabled: Boolean,
    remoteEnabled: Boolean,
    reduceMotion: Boolean,
    durationMs: Long,
    modifier: Modifier = Modifier
) {
    val shouldPlayInitial = remember {
        val enabled = localEnabled && remoteEnabled && !SplashProcessState.hasPlayedThisProcess
        if (!enabled) {
            SplashProcessState.hasPlayedThisProcess = true
        }
        enabled
    }

    var visible by remember { mutableStateOf(shouldPlayInitial) }
    if (!visible) return

    val safeDuration = durationMs.coerceIn(400L, 3000L)
    val composeDensity = LocalDensity.current

    val overlayAlpha = remember { Animatable(1f) }
    val iconScale = remember { Animatable(if (reduceMotion) 1f else 0.72f) }
    val iconRotationY = remember { Animatable(if (reduceMotion) 0f else -14f) }
    val glowPulse = remember { Animatable(if (reduceMotion) 0.75f else 0.3f) }
    val textAlpha = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val textOffsetY = remember { Animatable(if (reduceMotion) 0f else 22f) }

    LaunchedEffect(Unit) {
        SplashProcessState.hasPlayedThisProcess = true

        if (reduceMotion) {
            delay(minOf(safeDuration, 600L))
            overlayAlpha.animateTo(0f, animationSpec = tween(200))
            visible = false
            return@LaunchedEffect
        }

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
            iconRotationY.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessLow
                )
            )
        }
        launch {
            glowPulse.animateTo(
                targetValue = 1f,
                animationSpec = tween((safeDuration * 0.55f).toInt(), easing = FastOutSlowInEasing)
            )
            glowPulse.animateTo(
                targetValue = 0.65f,
                animationSpec = tween((safeDuration * 0.35f).toInt(), easing = FastOutSlowInEasing)
            )
        }
        launch {
            delay(160L)
            textAlpha.animateTo(1f, animationSpec = tween(380, easing = FastOutSlowInEasing))
        }
        launch {
            delay(160L)
            textOffsetY.animateTo(0f, animationSpec = tween(420, easing = FastOutSlowInEasing))
        }

        delay(safeDuration)
        overlayAlpha.animateTo(0f, animationSpec = tween(300, easing = FastOutSlowInEasing))
        visible = false
    }

    val bg = MaterialTheme.colorScheme.background
    val primaryGlow = MaterialTheme.colorScheme.primary
    val accentGlow = MaterialTheme.upscaleColors.accentGlow

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = overlayAlpha.value }
            .background(bg)
            .drawBehind {
                val radius = size.minDimension * (0.48f + 0.12f * glowPulse.value)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primaryGlow.copy(alpha = 0.34f * glowPulse.value),
                            accentGlow.copy(alpha = 0.18f * glowPulse.value),
                            Color.Transparent
                        ),
                        center = Offset(size.width / 2f, size.height * 0.44f),
                        radius = radius
                    ),
                    radius = radius,
                    center = Offset(size.width / 2f, size.height * 0.44f)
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
                        rotationY = iconRotationY.value
                        cameraDistance = 12f * composeDensity.density
                    }
                    .size(104.dp)
                    .background(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                primaryGlow.copy(alpha = 0.32f * glowPulse.value),
                                Color.Transparent
                            )
                        ),
                        shape = RoundedCornerShape(30.dp)
                    )
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.24f),
                        shape = RoundedCornerShape(28.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                AppLauncherIcon(
                    size = 92.dp,
                    cornerRadius = 25.dp,
                    contentDescription = "UpscaleX Pro"
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            Column(
                modifier = Modifier
                    .alpha(textAlpha.value)
                    .graphicsLayer {
                        translationY = with(composeDensity) { textOffsetY.value.dp.toPx() }
                    },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp
                    ),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.app_subtitle),
                    style = MaterialTheme.typography.titleSmall.copy(
                        letterSpacing = 0.8.sp
                    ),
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}
