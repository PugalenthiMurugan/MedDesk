package com.example.notifications

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.HospAdminApplication
import com.example.MainActivity
import com.example.R
import com.example.data.model.TaskPriority
import com.example.data.model.TaskStatus
import com.example.data.model.Workspace
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class TaskReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val isTestAlert = intent.getBooleanExtra(ReminderScheduler.EXTRA_IS_TEST_ALERT, false)
        if (isTestAlert) {
            postTestAlertNotification(context)
            return
        }

        val taskId = intent.getLongExtra(ReminderScheduler.EXTRA_TASK_ID, -1L)
        if (taskId <= 0L) return

        val ticketId = intent.getStringExtra(ReminderScheduler.EXTRA_TICKET_ID).orEmpty()
        val title = intent.getStringExtra(ReminderScheduler.EXTRA_TITLE).orEmpty()
        val department = intent.getStringExtra(ReminderScheduler.EXTRA_DEPARTMENT).orEmpty()
        val isPreReminder = intent.getBooleanExtra(ReminderScheduler.EXTRA_IS_PRE_REMINDER, false)
        val isSnooze = intent.getBooleanExtra(ReminderScheduler.EXTRA_IS_SNOOZE, false)
        val preMinutes = intent.getIntExtra(ReminderScheduler.EXTRA_PRE_MINUTES, 30)
        val workspaceRaw = intent.getStringExtra(ReminderScheduler.EXTRA_WORKSPACE)
        val priorityRaw = intent.getStringExtra(ReminderScheduler.EXTRA_PRIORITY)

        val pendingResult = goAsync()
        val app = context.applicationContext as? HospAdminApplication

        CoroutineScope(Dispatchers.IO).launch {
            try {
                var silenceForQuietHours = false
                if (app != null) {
                    val repo = app.container.diaryRepository
                    val task = repo.getTaskById(taskId)
                    if (task != null && task.statusEnum == TaskStatus.DONE) {
                        return@launch
                    }
                    val resolvedWorkspace = task?.workspaceEnum ?: Workspace.fromString(workspaceRaw)
                    val resolvedPriority = task?.priorityEnum
                        ?: TaskPriority.fromString(priorityRaw ?: TaskPriority.NORMAL.name)
                    val quietConfig = app.container.settingsRepository.getQuietHoursConfig()

                    silenceForQuietHours = QuietHoursEvaluator.shouldSilenceReminder(
                        config = quietConfig,
                        workspace = resolvedWorkspace,
                        priority = resolvedPriority
                    )
                }

                val scheduler = ReminderScheduler(context)
                scheduler.ensureNotificationChannel()

                val notificationId = when {
                    isSnooze -> ((taskId * 10L) + 3L).toInt()
                    isPreReminder -> ((taskId * 10L) + 1L).toInt()
                    else -> ((taskId * 10L) + 2L).toInt()
                }

                val tapIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(ReminderScheduler.EXTRA_TASK_ID, taskId)
                }
                val tapPendingIntent = PendingIntent.getActivity(
                    context,
                    taskId.toInt(),
                    tapIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val markDoneIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                    action = NotificationActionReceiver.ACTION_MARK_DONE
                    putExtra(ReminderScheduler.EXTRA_TASK_ID, taskId)
                    putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
                }
                val markDonePendingIntent = PendingIntent.getBroadcast(
                    context,
                    ((taskId * 100L) + 1L).toInt(),
                    markDoneIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val snoozeIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                    action = NotificationActionReceiver.ACTION_SNOOZE_30M
                    putExtra(ReminderScheduler.EXTRA_TASK_ID, taskId)
                    putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
                }
                val snoozePendingIntent = PendingIntent.getBroadcast(
                    context,
                    ((taskId * 100L) + 2L).toInt(),
                    snoozeIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val header = when {
                    isSnooze -> "[$ticketId] Snoozed Reminder • $department"
                    isPreReminder -> {
                        val timingText = if (preMinutes >= 60) "1 hour" else "$preMinutes min"
                        "[$ticketId] Due in $timingText • $department"
                    }
                    else -> "[$ticketId] Due Now • $department"
                }

                val channelId = if (silenceForQuietHours) {
                    ReminderScheduler.SILENT_CHANNEL_ID
                } else {
                    ReminderScheduler.CHANNEL_ID
                }

                val builder = NotificationCompat.Builder(context, channelId)
                    .setSmallIcon(R.drawable.ic_notification_diary)
                    .setContentTitle(header)
                    .setContentText(title)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(title))
                    .setCategory(NotificationCompat.CATEGORY_REMINDER)
                    .setAutoCancel(true)
                    .setContentIntent(tapPendingIntent)
                    .addAction(
                        R.drawable.ic_check_notification,
                        "Mark Done",
                        markDonePendingIntent
                    )
                    .addAction(
                        R.drawable.ic_snooze_notification,
                        "Snooze 30m",
                        snoozePendingIntent
                    )

                if (silenceForQuietHours) {
                    builder
                        .setPriority(NotificationCompat.PRIORITY_LOW)
                        .setSilent(true)
                } else {
                    val soundUri = ReminderScheduler.defaultNotificationSoundUri()
                    builder
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .setSound(soundUri)
                        .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
                        .setVibrate(ReminderScheduler.REMINDER_VIBRATION_PATTERN)
                }

                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                try {
                    manager.notify(notificationId, builder.build())
                } catch (_: SecurityException) {
                    // Notification permission revoked
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun postTestAlertNotification(context: Context) {
        val scheduler = ReminderScheduler(context)
        scheduler.ensureNotificationChannel()

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(ReminderScheduler.EXTRA_OPEN_DASHBOARD, true)
        }
        val tapPendingIntent = PendingIntent.getActivity(
            context,
            ReminderScheduler.TEST_ALERT_REQUEST_CODE,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val soundUri = ReminderScheduler.defaultNotificationSoundUri()
        val notification = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_diary)
            .setContentTitle("MedDesk Test Alert")
            .setContentText("Exact timing, notification sound, and vibration are active.")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("Exact timing, notification sound, and vibration are active for MedDesk reminders.")
            )
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setSound(soundUri)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
            .setVibrate(ReminderScheduler.REMINDER_VIBRATION_PATTERN)
            .setAutoCancel(true)
            .setContentIntent(tapPendingIntent)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        try {
            manager.notify(ReminderScheduler.TEST_ALERT_REQUEST_CODE, notification)
        } catch (_: SecurityException) {
            // Notification permission revoked
        }
    }
}
