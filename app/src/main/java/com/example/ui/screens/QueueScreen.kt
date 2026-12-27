package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryAlert
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Queue
import androidx.compose.material.icons.outlined.Refresh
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
import com.example.ui.components.GlowingGradientButton
import com.example.ui.components.LiquidGlassCard
import com.example.ui.theme.upscaleColors

@Composable
fun QueueScreen(
    jobs: List<UpscaleJob>,
    activeProgress: UpscaleJobProgress?,
    isIgnoringBatteryOptimizations: Boolean,
    onRequestBatteryOptimizationSettings: () -> Unit,
    onStartJob: (String) -> Unit,
    onCancelOrRemove: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val hasActiveJob = jobs.any { it.status == JobStatus.PROCESSING }
    var tipDismissed by rememberSaveable { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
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
                        shape = RoundedCornerShape(18.dp),
                        borderColor = MaterialTheme.upscaleColors.warning.copy(alpha = 0.55f)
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
                                shape = RoundedCornerShape(12.dp)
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
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Queue,
                                    contentDescription = "Queue empty",
                                    tint = MaterialTheme.colorScheme.secondary,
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
    canStart: Boolean,
    onStart: () -> Unit,
    onCancelOrRemove: () -> Unit
) {
    val badgeColor = when (job.status) {
        JobStatus.PROCESSING -> MaterialTheme.colorScheme.secondary
        JobStatus.FAILED, JobStatus.CANCELLED -> MaterialTheme.upscaleColors.errorAccent
        JobStatus.PAUSED -> MaterialTheme.upscaleColors.warning
        JobStatus.PENDING -> MaterialTheme.colorScheme.primary
    }

    val progressFraction = (liveProgress?.progressFraction ?: job.progress).coerceIn(0f, 1f)
    val stageOrEta = when {
        liveProgress != null && job.status == JobStatus.PROCESSING -> buildString {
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

    LiquidGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("queue_job_${job.id}"),
        shape = RoundedCornerShape(20.dp),
        strong = job.status == JobStatus.PROCESSING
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
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Movie,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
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

            // Progress bar
            LinearProgressIndicator(
                progress = { progressFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50)),
                color = badgeColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(badgeColor.copy(alpha = 0.18f))
                        .border(1.dp, badgeColor.copy(alpha = 0.45f), RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "${job.status.label}${if (job.status == JobStatus.PROCESSING) " ${(progressFraction * 100).toInt()}%" else ""}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = badgeColor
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

            if (job.status == JobStatus.PROCESSING) {
                OutlinedButton(
                    onClick = onCancelOrRemove,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("cancel_job_${job.id}"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Cancel Processing")
                }
            } else if (canStart) {
                GlowingGradientButton(
                    onClick = onStart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    testTag = "start_job_${job.id}"
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (job.status == JobStatus.FAILED || job.status == JobStatus.CANCELLED) {
                                Icons.Outlined.Refresh
                            } else {
                                Icons.Outlined.PlayArrow
                            },
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (job.status == JobStatus.FAILED || job.status == JobStatus.CANCELLED) {
                                "Retry Upscale"
                            } else {
                                "Start Upscale"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}
