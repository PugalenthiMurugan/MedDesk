package com.example.notifications

import com.example.data.model.TaskPriority
import com.example.data.model.Workspace
import com.example.data.preferences.QuietHoursConfig
import java.util.Calendar

object QuietHoursEvaluator {

    /**
     * Evaluates whether a notification should be silenced by Off-Duty Quiet Hours.
     * - Personal reminders ALWAYS deliver normally (never silenced).
     * - If Quiet Hours are disabled, returns false.
     * - If Urgent alerts are allowed during Quiet Hours and priority == URGENT, returns false.
     * - Otherwise silences if current day is in offDays OR current minute-of-day falls in [start, end).
     */
    fun shouldSilenceReminder(
        config: QuietHoursConfig,
        workspace: Workspace,
        priority: TaskPriority,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (workspace == Workspace.PERSONAL) return false
        if (!config.enabled) return false
        if (config.allowUrgent && priority == TaskPriority.URGENT) return false

        val calendar = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
        if (dayOfWeek in config.offDays) return true

        val nowMinute = (calendar.get(Calendar.HOUR_OF_DAY) * 60) + calendar.get(Calendar.MINUTE)
        val start = config.startMinute.coerceIn(0, 1439)
        val end = config.endMinute.coerceIn(0, 1439)

        if (start == end) return false

        return if (start < end) {
            nowMinute in start until end
        } else {
            // Overnight range, e.g., 20:00 (1200) -> 07:00 (420)
            nowMinute >= start || nowMinute < end
        }
    }
}
