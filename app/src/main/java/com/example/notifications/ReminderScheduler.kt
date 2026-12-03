package com.example.notifications

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import com.example.MainActivity
import com.example.data.local.TaskEntity
import com.example.data.model.TaskStatus
import com.example.data.preferences.MorningBriefingConfig
import com.example.util.DateTimeUtils

class ReminderScheduler(private val context: Context) {

    companion object {
        const val LEGACY_CHANNEL_ID = "hospadmin_task_reminders"
        const val CHANNEL_ID = "meddesk_reminders_sound_v2"
        const val CHANNEL_NAME = "Task & Follow-Up Reminders"
        const val SILENT_CHANNEL_ID = "meddesk_reminders_silent_v2"
        const val SILENT_CHANNEL_NAME = "Off-Duty Quiet Reminders"
        const val MORNING_BRIEFING_CHANNEL_ID = "meddesk_morning_briefing"
        const val MORNING_BRIEFING_CHANNEL_NAME = "Daily Morning Briefing"
        const val MORNING_BRIEFING_REQUEST_CODE = 99001
        const val TEST_ALERT_REQUEST_CODE = 99002

        const val EXTRA_OPEN_DASHBOARD = "extra_open_dashboard"
        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_TICKET_ID = "extra_ticket_id"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_DEPARTMENT = "extra_department"
        const val EXTRA_IS_PRE_REMINDER = "extra_is_pre_reminder"
        const val EXTRA_IS_SNOOZE = "extra_is_snooze"
        const val EXTRA_IS_TEST_ALERT = "extra_is_test_alert"
        const val EXTRA_PRE_MINUTES = "extra_pre_minutes"
        const val EXTRA_WORKSPACE = "extra_workspace"
        const val EXTRA_PRIORITY = "extra_priority"

        val REMINDER_VIBRATION_PATTERN = longArrayOf(0L, 250L, 120L, 250L)

        fun defaultNotificationSoundUri(): Uri {
            return RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        }
    }

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            // Remove old reminder channel so Android cannot reuse previously cached silent settings
            if (manager.getNotificationChannel(LEGACY_CHANNEL_ID) != null) {
                manager.deleteNotificationChannel(LEGACY_CHANNEL_ID)
            }

            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val soundUri = defaultNotificationSoundUri()
                val audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Pre-due, due-time, and snoozed alerts for MedDesk tasks"
                    setSound(soundUri, audioAttributes)
                    enableVibration(true)
                    vibrationPattern = REMINDER_VIBRATION_PATTERN
                    enableLights(true)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
                manager.createNotificationChannel(channel)
            }

            if (manager.getNotificationChannel(SILENT_CHANNEL_ID) == null) {
                val silentChannel = NotificationChannel(
                    SILENT_CHANNEL_ID,
                    SILENT_CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Hospital reminders delivered quietly during Off-Duty Quiet Hours"
                    setSound(null, null)
                    enableVibration(false)
                    enableLights(false)
                    lockscreenVisibility = Notification.VISIBILITY_PRIVATE
                }
                manager.createNotificationChannel(silentChannel)
            }

            if (manager.getNotificationChannel(MORNING_BRIEFING_CHANNEL_ID) == null) {
                val soundUri = defaultNotificationSoundUri()
                val audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val briefingChannel = NotificationChannel(
                    MORNING_BRIEFING_CHANNEL_ID,
                    MORNING_BRIEFING_CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Daily workload summary across Hospital and Personal workspaces"
                    setSound(soundUri, audioAttributes)
                    enableVibration(true)
                    vibrationPattern = REMINDER_VIBRATION_PATTERN
                }
                manager.createNotificationChannel(briefingChannel)
            }
        }
    }

    fun scheduleForTask(task: TaskEntity, preReminderMinutes: Int) {
        cancelForTask(task.id)

        val rawDueAt = task.dueAtMillis ?: return
        if (!task.reminderEnabled || task.statusEnum == TaskStatus.DONE) {
            return
        }

        ensureNotificationChannel()
        val now = System.currentTimeMillis()
        val dueAt = DateTimeUtils.normalizeToMinuteMillis(rawDueAt)

        // 1. Pre-reminder alarm
        val preTriggerAt = DateTimeUtils.normalizeToMinuteMillis(dueAt - (preReminderMinutes * 60_000L))
        if (preTriggerAt > now) {
            scheduleExactOrInexact(
                triggerAtMillis = preTriggerAt,
                pendingIntent = buildPendingIntent(
                    task = task,
                    isPreReminder = true,
                    isSnooze = false,
                    preMinutes = preReminderMinutes,
                    requestCode = preRequestCode(task.id)
                ),
                showAppPendingIntent = buildShowTaskPendingIntent(task.id)
            )
        }

        // 2. Exact due-time alarm
        if (dueAt > now) {
            scheduleExactOrInexact(
                triggerAtMillis = dueAt,
                pendingIntent = buildPendingIntent(
                    task = task,
                    isPreReminder = false,
                    isSnooze = false,
                    preMinutes = 0,
                    requestCode = dueRequestCode(task.id)
                ),
                showAppPendingIntent = buildShowTaskPendingIntent(task.id)
            )
        }
    }

    fun scheduleSnoozeReminder(task: TaskEntity, triggerAtMillis: Long) {
        if (task.statusEnum == TaskStatus.DONE) return
        ensureNotificationChannel()
        val normalizedTrigger = DateTimeUtils.normalizeToMinuteMillis(triggerAtMillis)
        scheduleExactOrInexact(
            triggerAtMillis = normalizedTrigger,
            pendingIntent = buildPendingIntent(
                task = task,
                isPreReminder = false,
                isSnooze = true,
                preMinutes = 0,
                requestCode = snoozeRequestCode(task.id)
            ),
            showAppPendingIntent = buildShowTaskPendingIntent(task.id)
        )
    }

    fun scheduleTestReminderIn5Seconds() {
        ensureNotificationChannel()
        val triggerAt = System.currentTimeMillis() + 5_000L
        val intent = Intent(context, TaskReminderReceiver::class.java).apply {
            putExtra(EXTRA_IS_TEST_ALERT, true)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            TEST_ALERT_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactOrInexact(
            triggerAtMillis = triggerAt,
            pendingIntent = pendingIntent,
            showAppPendingIntent = buildShowDashboardPendingIntent(TEST_ALERT_REQUEST_CODE)
        )
    }

    fun cancelForTask(taskId: Long) {
        val dummyIntent = Intent(context, TaskReminderReceiver::class.java)
        listOf(preRequestCode(taskId), dueRequestCode(taskId), snoozeRequestCode(taskId)).forEach { code ->
            val pending = PendingIntent.getBroadcast(
                context,
                code,
                dummyIntent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            pending?.let {
                alarmManager.cancel(it)
                it.cancel()
            }
        }
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        notificationManager?.let { manager ->
            manager.cancel(preRequestCode(taskId))
            manager.cancel(dueRequestCode(taskId))
            manager.cancel(snoozeRequestCode(taskId))
        }
    }

    private fun scheduleExactOrInexact(
        triggerAtMillis: Long,
        pendingIntent: PendingIntent,
        showAppPendingIntent: PendingIntent
    ) {
        val canExact = canScheduleExactAlarms()
        try {
            if (canExact) {
                alarmManager.setAlarmClock(
                    AlarmManager.AlarmClockInfo(triggerAtMillis, showAppPendingIntent),
                    pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
        } catch (_: SecurityException) {
            try {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            } catch (_: SecurityException) {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
        }
    }

    private fun buildShowTaskPendingIntent(taskId: Long): PendingIntent {
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_TASK_ID, taskId)
        }
        return PendingIntent.getActivity(
            context,
            (taskId.toInt() + 100_000),
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildShowDashboardPendingIntent(requestCode: Int): PendingIntent {
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_DASHBOARD, true)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildPendingIntent(
        task: TaskEntity,
        isPreReminder: Boolean,
        isSnooze: Boolean,
        preMinutes: Int,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, TaskReminderReceiver::class.java).apply {
            putExtra(EXTRA_TASK_ID, task.id)
            putExtra(EXTRA_TICKET_ID, task.ticketId)
            putExtra(EXTRA_TITLE, task.title)
            putExtra(EXTRA_DEPARTMENT, task.department)
            putExtra(EXTRA_IS_PRE_REMINDER, isPreReminder)
            putExtra(EXTRA_IS_SNOOZE, isSnooze)
            putExtra(EXTRA_PRE_MINUTES, preMinutes)
            putExtra(EXTRA_WORKSPACE, task.workspace)
            putExtra(EXTRA_PRIORITY, task.priority)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun scheduleMorningBriefing(config: MorningBriefingConfig) {
        cancelMorningBriefing()
        if (!config.enabled) return
        ensureNotificationChannel()
        val triggerAt = MorningBriefingFormatter.computeNextTriggerMillis(config.minuteOfDay)
        val intent = Intent(context, MorningBriefingReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            MORNING_BRIEFING_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactOrInexact(
            triggerAtMillis = triggerAt,
            pendingIntent = pendingIntent,
            showAppPendingIntent = buildShowDashboardPendingIntent(MORNING_BRIEFING_REQUEST_CODE)
        )
    }

    fun cancelMorningBriefing() {
        val intent = Intent(context, MorningBriefingReceiver::class.java)
        val pending = PendingIntent.getBroadcast(
            context,
            MORNING_BRIEFING_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        pending?.let {
            alarmManager.cancel(it)
            it.cancel()
        }
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        notificationManager?.cancel(MORNING_BRIEFING_REQUEST_CODE)
    }

    private fun preRequestCode(taskId: Long): Int = ((taskId * 10L) + 1L).toInt()
    private fun dueRequestCode(taskId: Long): Int = ((taskId * 10L) + 2L).toInt()
    private fun snoozeRequestCode(taskId: Long): Int = ((taskId * 10L) + 3L).toInt()
}
