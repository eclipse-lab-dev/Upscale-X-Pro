package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Reusable typographic hero wordmark for UpscaleX Pro:
 * - Bold italic pure white "Upscale" with subtle drop shadow
 * - Oversized bold italic "X" with diagonal-vertical Electric-Violet -> Blue -> Icy-Blue gradient
 * - Centered bold italic "Pro" beneath "Upscale" in icy-blue -> violet gradient
 * - Glowing curved upward Bezier arrow sweeping beneath "Pro" and pointing past "X"
 */
@Composable
fun UpscaleXWordmark(
    modifier: Modifier = Modifier,
    scale: Float = 1f
) {
    val s = scale.coerceIn(0.6f, 1.6f)

    val xGradient = Brush.linearGradient(
        colors = listOf(
            Color(0xFFC084FC), // Luminous Lavender-Violet
            Color(0xFF9333EA), // Neon Purple
            Color(0xFF38BDF8)  // Icy Blue
        ),
        start = Offset(0f, 0f),
        end = Offset(92f * s, 140f * s)
    )

    val proGradient = Brush.horizontalGradient(
        colors = listOf(
            Color(0xFF38BDF8), // Icy Blue
            Color(0xFFA855F7)  // Glowing Lavender-Purple
        )
    )

    Box(
        modifier = modifier.padding(top = (2f * s).dp, bottom = (4f * s).dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.Top
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = (8f * s).dp)
            ) {
                Text(
                    text = "Upscale",
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.ExtraBold,
                        fontStyle = FontStyle.Italic,
                        fontSize = (42f * s).sp,
                        lineHeight = (44f * s).sp,
                        letterSpacing = (-1.4f * s).sp,
                        color = Color.White,
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.58f),
                            offset = Offset(0f, 4f * s),
                            blurRadius = 12f * s
                        )
                    ),
                    maxLines = 1
                )
                Text(
                    text = "Pro",
                    modifier = Modifier.offset(y = (-6f * s).dp),
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.ExtraBold,
                        fontStyle = FontStyle.Italic,
                        fontSize = (24f * s).sp,
                        lineHeight = (26f * s).sp,
                        letterSpacing = (0.4f * s).sp,
                        brush = proGradient,
                        shadow = Shadow(
                            color = Color(0xFF3B82F6).copy(alpha = 0.45f),
                            offset = Offset(0f, 2f * s),
                            blurRadius = 10f * s
                        )
                    ),
                    maxLines = 1
                )
            }

            // Oversized stylized "X" overlapping tightly beside "Upscale"
            Text(
                text = "X",
                modifier = Modifier.offset(x = (-3f * s).dp, y = (-4f * s).dp),
                style = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Black,
                    fontStyle = FontStyle.Italic,
                    fontSize = (64f * s).sp,
                    lineHeight = (64f * s).sp,
                    letterSpacing = (-2f * s).sp,
                    brush = xGradient,
                    shadow = Shadow(
                        color = Color(0xFF38BDF8).copy(alpha = 0.42f),
                        offset = Offset(0f, 4f * s),
                        blurRadius = 16f * s
                    )
                ),
                maxLines = 1
            )
        }

        // Curved upward glowing Bezier arrow sweeping beneath "Pro" and pointing up-right past "X"
        Canvas(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .width((212f * s).dp)
                .height((56f * s).dp)
                .offset(x = (14f * s).dp, y = (6f * s).dp)
        ) {
            val w = size.width
            val h = size.height

            val p0 = Offset(w * 0.14f, h * 0.78f)
            val ctrl = Offset(w * 0.62f, h * 0.96f)
            val p1 = Offset(w * 0.95f, h * 0.18f)

            val curvePath = Path().apply {
                moveTo(p0.x, p0.y)
                quadraticTo(ctrl.x, ctrl.y, p1.x, p1.y)
            }

            val arrowBrush = Brush.linearGradient(
                colors = listOf(
                    Color(0xFF38BDF8).copy(alpha = 0.20f),
                    Color(0xFF38BDF8),
                    Color(0xFF818CF8)
                ),
                start = p0,
                end = p1
            )

            // Soft wide glow pass
            drawPath(
                path = curvePath,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF38BDF8).copy(alpha = 0.0f),
                        Color(0xFF38BDF8).copy(alpha = 0.34f),
                        Color(0xFF818CF8).copy(alpha = 0.42f)
                    ),
                    start = p0,
                    end = p1
                ),
                style = Stroke(
                    width = 10f * s,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            // Crisp core arc
            drawPath(
                path = curvePath,
                brush = arrowBrush,
                style = Stroke(
                    width = 3.2f * s,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            // Tangent angle at t = 1 for quadratic Bezier is (p1 - ctrl)
            val angle = atan2(p1.y - ctrl.y, p1.x - ctrl.x)
            val headLen = 12f * s
            val wingSpread = 0.56f

            val wingA = Offset(
                x = p1.x - headLen * cos(angle - wingSpread),
                y = p1.y - headLen * sin(angle - wingSpread)
            )
            val wingB = Offset(
                x = p1.x - headLen * cos(angle + wingSpread),
                y = p1.y - headLen * sin(angle + wingSpread)
            )

            val headPath = Path().apply {
                moveTo(wingA.x, wingA.y)
                lineTo(p1.x, p1.y)
                lineTo(wingB.x, wingB.y)
            }

            // Arrowhead glow
            drawPath(
                path = headPath,
                color = Color(0xFF818CF8).copy(alpha = 0.38f),
                style = Stroke(
                    width = 7f * s,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            // Arrowhead crisp stroke
            drawPath(
                path = headPath,
                color = Color(0xFF93C5FD),
                style = Stroke(
                    width = 3.2f * s,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }
    }
}
