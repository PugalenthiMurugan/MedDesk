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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MorningBriefingReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val app = context.applicationContext as? HospAdminApplication
        if (app == null) {
            pendingResult.finish()
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = app.container.settingsRepository
                val briefingConfig = settings.getMorningBriefingConfig()
                if (!briefingConfig.enabled) {
                    return@launch
                }

                // Always reschedule for the next day
                app.container.reminderScheduler.scheduleMorningBriefing(briefingConfig)

                val canNotify = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                } else {
                    true
                }
                if (!canNotify) return@launch

                val tasks = app.container.database.taskDao().getAllTasksSync()
                val appearance = settings.getAppearanceConfig()
                val summary = MorningBriefingFormatter.buildSummaryMessage(
                    tasks = tasks,
                    personalWorkspaceName = appearance.personalWorkspaceName
                )
                val counts = MorningBriefingFormatter.computeCounts(tasks)
                val expanded = buildString {
                    append(summary)
                    append("\nHospital due today: ${counts.hospitalDueToday}")
                    append(" • ${appearance.personalWorkspaceName} due today: ${counts.personalDueToday}")
                    if (counts.totalOverdue > 0) {
                        append(" • Overdue: ${counts.totalOverdue}")
                    }
                }

                val scheduler = app.container.reminderScheduler
                scheduler.ensureNotificationChannel()

                val tapIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(ReminderScheduler.EXTRA_OPEN_DASHBOARD, true)
                }
                val tapPendingIntent = PendingIntent.getActivity(
                    context,
                    ReminderScheduler.MORNING_BRIEFING_REQUEST_CODE,
                    tapIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val soundUri = ReminderScheduler.defaultNotificationSoundUri()
                val notification = NotificationCompat.Builder(
                    context,
                    ReminderScheduler.MORNING_BRIEFING_CHANNEL_ID
                )
                    .setSmallIcon(R.drawable.ic_notification_diary)
                    .setContentTitle("MedDesk Morning Briefing")
                    .setContentText(summary)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(expanded))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setSound(soundUri)
                    .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
                    .setAutoCancel(true)
                    .setContentIntent(tapPendingIntent)
                    .build()

                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                try {
                    manager.notify(ReminderScheduler.MORNING_BRIEFING_REQUEST_CODE, notification)
                } catch (_: SecurityException) {
                    // Notification permission revoked
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
