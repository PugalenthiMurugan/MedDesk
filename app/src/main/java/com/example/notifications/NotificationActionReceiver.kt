package com.example.notifications

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.HospAdminApplication
import com.example.data.model.TaskStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NotificationActionReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_MARK_DONE = "com.example.notifications.ACTION_MARK_DONE"
        const val ACTION_SNOOZE_30M = "com.example.notifications.ACTION_SNOOZE_30M"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(ReminderScheduler.EXTRA_TASK_ID, -1L)
        if (taskId <= 0L) return

        val action = intent.action ?: return
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

        val pendingResult = goAsync()
        val app = context.applicationContext as? HospAdminApplication
        if (app == null) {
            pendingResult.finish()
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = app.container.diaryRepository
                when (action) {
                    ACTION_MARK_DONE -> {
                        // Marks task Done in Room, handles recurrence spawn, and cancels pending alarms
                        repo.updateTaskStatus(taskId, TaskStatus.DONE)
                    }
                    ACTION_SNOOZE_30M -> {
                        repo.snoozeTask30Minutes(taskId)
                    }
                }
                if (notificationId != -1) {
                    notificationManager?.cancel(notificationId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
