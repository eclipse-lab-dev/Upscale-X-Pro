package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryAlert
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Queue
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.FormatUtils
import com.example.data.JobStatus
import com.example.data.UpscaleJob
import com.example.engine.UpscaleJobProgress
import com.example.ui.components.FrostedCapsuleCta
import com.example.ui.components.LiquidGlassCard
import com.example.ui.theme.UpscaleThemeTokens
import com.example.ui.theme.upscaleColors

@Composable
fun QueueScreen(
    jobs: List<UpscaleJob>,
    activeProgress: UpscaleJobProgress?,
    isIgnoringBatteryOptimizations: Boolean,
    onRequestBatteryOptimizationSettings: () -> Unit,
    onStartJob: (String) -> Unit,
    onCancelOrRemove: (String) -> Unit,
    ambientPrimary: Color = UpscaleThemeTokens.AuroraViolet,
    ambientSecondary: Color = UpscaleThemeTokens.AuroraPeriwinkle,
    pulseFraction: Float = 0.5f,
    modifier: Modifier = Modifier
) {
    val hasActiveJob = jobs.any { it.status == JobStatus.PROCESSING }
    var tipDismissed by rememberSaveable { mutableStateOf(false) }
    val bottomDockPadding = 116.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomDockPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Queue",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = if (jobs.isEmpty()) {
                            "No active or pending jobs"
                        } else {
                            "${jobs.size} ${if (jobs.size == 1) "job" else "jobs"} in queue"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (hasActiveJob && !isIgnoringBatteryOptimizations && !tipDismissed) {
                item(key = "battery_opt_tip") {
                    LiquidGlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("queue_battery_tip_banner"),
                        shape = RoundedCornerShape(22.dp),
                        borderColor = MaterialTheme.upscaleColors.warning.copy(alpha = 0.50f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.BatteryAlert,
                                    contentDescription = "Battery optimization tip",
                                    tint = MaterialTheme.upscaleColors.warning,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Prevent Background Pause",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Battery optimization is active and may pause long upscales on Android / HyperOS.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { tipDismissed = true },
                                    modifier = Modifier.testTag("dismiss_battery_tip_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Dismiss tip",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = onRequestBatteryOptimizationSettings,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("queue_allow_background_button"),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text("Allow Background")
                            }
                        }
                    }
                }
            }

            if (jobs.isEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(24.dp))
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Queue,
                                    contentDescription = "Queue empty",
                                    tint = Color.White.copy(alpha = 0.92f),
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            Text(
                                text = "Queue Is Empty",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Select a video from Home to queue 2x/4x Real-ESRGAN AI, GPU Fast-AI, or Cloud Worker upscaling.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(jobs, key = { it.id }) { job ->
                    val live = if (activeProgress?.jobId == job.id) activeProgress else null
                    QueueJobCard(
                        job = job,
                        liveProgress = live,
                        ambientPrimary = ambientPrimary,
                        ambientSecondary = ambientSecondary,
                        pulseFraction = pulseFraction,
                        canStart = !hasActiveJob && job.status != JobStatus.PROCESSING,
                        onStart = { onStartJob(job.id) },
                        onCancelOrRemove = { onCancelOrRemove(job.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun QueueJobCard(
    job: UpscaleJob,
    liveProgress: UpscaleJobProgress?,
    ambientPrimary: Color,
    ambientSecondary: Color,
    pulseFraction: Float,
    canStart: Boolean,
    onStart: () -> Unit,
    onCancelOrRemove: () -> Unit
) {
    val isProcessing = job.status == JobStatus.PROCESSING
    val pulse = pulseFraction.coerceIn(0f, 1f)

    val badgeColor = when (job.status) {
        JobStatus.PROCESSING -> Color.White
        JobStatus.FAILED, JobStatus.CANCELLED -> MaterialTheme.upscaleColors.errorAccent
        JobStatus.PAUSED -> MaterialTheme.upscaleColors.warning
        JobStatus.PENDING -> MaterialTheme.colorScheme.secondary
    }

    val progressBarColor = if (isProcessing) {
        Color.White
    } else {
        badgeColor
    }

    val cardBorderColor = if (isProcessing) {
        ambientSecondary.copy(alpha = 0.45f + 0.30f * pulse)
    } else {
        MaterialTheme.upscaleColors.glassBorder
    }

    val progressFraction = (liveProgress?.progressFraction ?: job.progress).coerceIn(0f, 1f)
    val stageOrEta = when {
        liveProgress != null && isProcessing -> buildString {
            append(liveProgress.stage)
            if (liveProgress.totalFrames > 0) {
                append(" • ${liveProgress.processedFrames}/${liveProgress.totalFrames}f")
            }
            if (liveProgress.fps > 0.1f) {
                append(" • %.1f fps".format(liveProgress.fps))
            }
            if (liveProgress.etaSeconds > 0L) {
                append(" • ETA ${FormatUtils.formatDuration(liveProgress.etaSeconds * 1000L)}")
            }
        }
        else -> job.etaLabel
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isProcessing) {
                    Modifier.drawBehind {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    ambientPrimary.copy(alpha = 0.28f + 0.14f * pulse),
                                    ambientSecondary.copy(alpha = 0.16f + 0.08f * pulse),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.25f, size.height * 0.5f),
                                radius = size.maxDimension * (0.68f + 0.06f * pulse)
                            ),
                            radius = size.maxDimension * (0.68f + 0.06f * pulse),
                            center = Offset(size.width * 0.25f, size.height * 0.5f)
                        )
                    }
                } else {
                    Modifier
                }
            )
    ) {
        LiquidGlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("queue_job_${job.id}"),
            shape = RoundedCornerShape(24.dp),
            strong = isProcessing,
            borderColor = cardBorderColor
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (isProcessing) ambientPrimary.copy(alpha = 0.36f)
                                else Color.White.copy(alpha = 0.11f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Movie,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = job.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${job.engine.shortLabel} • ${job.scale.label} (${job.targetWidth}×${job.targetHeight}) • ${job.codec.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onCancelOrRemove,
                        modifier = Modifier.testTag("remove_job_${job.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Cancel or remove job",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Ambient-tinted frosted progress bar
                LinearProgressIndicator(
                    progress = { progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50)),
                    color = progressBarColor,
                    trackColor = if (isProcessing) {
                        ambientSecondary.copy(alpha = 0.24f)
                    } else {
                        Color.White.copy(alpha = 0.14f)
                    }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (isProcessing) Color.White
                                else badgeColor.copy(alpha = 0.16f)
                            )
                            .border(
                                0.8.dp,
                                if (isProcessing) Color.White else badgeColor.copy(alpha = 0.42f),
                                RoundedCornerShape(50)
                            )
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "${job.status.label}${if (isProcessing) " ${(progressFraction * 100).toInt()}%" else ""}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (isProcessing) MaterialTheme.upscaleColors.pillActiveContent else badgeColor
                        )
                    }
                    Text(
                        text = "${job.resolutionBadge()} • ${FormatUtils.formatFileSize(job.sourceSizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = stageOrEta,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (job.status == JobStatus.FAILED) {
                        MaterialTheme.upscaleColors.errorAccent
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )

                if (isProcessing) {
                    OutlinedButton(
                        onClick = onCancelOrRemove,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("cancel_job_${job.id}"),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text("Cancel Processing")
                    }
                } else if (canStart) {
                    val isRetry = job.status == JobStatus.FAILED || job.status == JobStatus.CANCELLED
                    FrostedCapsuleCta(
                        text = if (isRetry) "Retry Upscale" else "Start Upscale",
                        icon = if (isRetry) Icons.Rounded.Refresh else Icons.Rounded.PlayArrow,
                        onClick = onStart,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp),
                        showChevrons = true,
                        testTag = "start_job_${job.id}"
                    )
                }
            }
        }
    }
}
