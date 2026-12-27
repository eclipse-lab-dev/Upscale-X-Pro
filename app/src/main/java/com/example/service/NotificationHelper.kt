package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.FormatUtils
import java.util.Locale

/**
 * Manages UpscaleX Pro notification channels and builders:
 *  - `upscale_progress` (IMPORTANCE_LOW, silent): ongoing live upscaling updates
 *  - `upscale_complete` (IMPORTANCE_DEFAULT): completion & failure alerts
 */
object NotificationHelper {

    const val CHANNEL_PROGRESS = "upscale_progress"
    const val CHANNEL_COMPLETE = "upscale_complete"

    const val PROGRESS_NOTIFICATION_ID = 4001
    private const val COMPLETE_NOTIFICATION_BASE_ID = 4100

    const val EXTRA_OPEN_TAB = "extra_open_tab"
    const val TAB_QUEUE = "queue"
    const val TAB_HISTORY = "history"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val progressChannel = NotificationChannel(
            CHANNEL_PROGRESS,
            "Upscaling Progress",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Silent ongoing progress updates while videos are upscaling"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }

        val completeChannel = NotificationChannel(
            CHANNEL_COMPLETE,
            "Upscale Alerts",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Alerts when video upscaling completes or encounters an error"
            setShowBadge(true)
        }

        nm.createNotificationChannel(progressChannel)
        nm.createNotificationChannel(completeChannel)
    }

    fun canPostNotifications(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun buildProgressNotification(
        context: Context,
        videoTitle: String,
        engineAndScaleLabel: String,
        progressPercent: Int,
        processedFrames: Int,
        totalFrames: Int,
        etaSeconds: Long,
        stageLabel: String
    ): Notification {
        ensureChannels(context)
        val safePercent = progressPercent.coerceIn(0, 100)

        val openQueueIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_TAB, TAB_QUEUE)
        }
        val contentPending = PendingIntent.getActivity(
            context,
            1001,
            openQueueIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cancelIntent = Intent(context, VideoUpscaleForegroundService::class.java).apply {
            action = VideoUpscaleForegroundService.ACTION_CANCEL_CURRENT
        }
        val cancelPending = PendingIntent.getService(
            context,
            1002,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val detailLine = buildString {
            append("$safePercent%")
            if (totalFrames > 0 && processedFrames > 0) {
                append(" • $processedFrames/${totalFrames}f")
            }
            if (etaSeconds > 0L) {
                append(" • ETA ${formatEta(etaSeconds)}")
            } else if (stageLabel.isNotBlank() && safePercent < 100) {
                append(" • $stageLabel")
            }
        }

        return NotificationCompat.Builder(context, CHANNEL_PROGRESS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("$engineAndScaleLabel — $videoTitle")
            .setContentText(detailLine)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(100, safePercent, false)
            .setContentIntent(contentPending)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Cancel",
                cancelPending
            )
            .build()
    }

    fun showCompletionNotification(
        context: Context,
        jobId: String,
        videoTitle: String,
        resolutionBadge: String,
        fileSizeBytes: Long
    ) {
        if (!canPostNotifications(context)) return
        ensureChannels(context)

        val openHistoryIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_TAB, TAB_HISTORY)
        }
        val pending = PendingIntent.getActivity(
            context,
            jobId.hashCode(),
            openHistoryIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(context, CHANNEL_COMPLETE)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Upscale Complete")
            .setContentText("$videoTitle • $resolutionBadge • ${FormatUtils.formatFileSize(fileSizeBytes)}")
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pending)
            .build()

        runCatching {
            val id = COMPLETE_NOTIFICATION_BASE_ID + (jobId.hashCode() and 0x0FFF)
            NotificationManagerCompat.from(context).notify(id, notif)
        }
    }

    fun showErrorNotification(
        context: Context,
        jobId: String,
        videoTitle: String,
        reason: String
    ) {
        if (!canPostNotifications(context)) return
        ensureChannels(context)

        val openQueueIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_TAB, TAB_QUEUE)
        }
        val pending = PendingIntent.getActivity(
            context,
            (jobId.hashCode() xor 0x33),
            openQueueIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(context, CHANNEL_COMPLETE)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Upscale Failed")
            .setContentText("$videoTitle — $reason")
            .setStyle(NotificationCompat.BigTextStyle().bigText("$videoTitle — $reason"))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pending)
            .build()

        runCatching {
            val id = COMPLETE_NOTIFICATION_BASE_ID + (jobId.hashCode() and 0x0FFF)
            NotificationManagerCompat.from(context).notify(id, notif)
        }
    }

    fun updateProgressNotification(context: Context, notification: Notification) {
        if (!canPostNotifications(context)) return
        runCatching {
            NotificationManagerCompat.from(context).notify(PROGRESS_NOTIFICATION_ID, notification)
        }
    }

    fun formatEta(seconds: Long): String {
        if (seconds <= 0L) return "0s"
        val hrs = seconds / 3600L
        val mins = (seconds % 3600L) / 60L
        val secs = seconds % 60L
        return when {
            hrs > 0L -> String.format(Locale.US, "%dh %02dm", hrs, mins)
            mins > 0L -> String.format(Locale.US, "%dm %02ds", mins, secs)
            else -> "${secs}s"
        }
    }
}
