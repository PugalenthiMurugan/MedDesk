package com.example.util

import com.example.data.local.TaskEntity
import com.example.data.model.TaskRecurrence
import com.example.data.model.TaskStatus
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object DateTimeUtils {
    private val dateFormatter = SimpleDateFormat("EEE, dd MMM yyyy", Locale.getDefault())
    private val shortDateFormatter = SimpleDateFormat("dd MMM", Locale.getDefault())
    private val timeFormatter = SimpleDateFormat("hh:mm a", Locale.getDefault())
    private val dateTimeFormatter = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
    private val logTimestampFormatter = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())

    fun formatDate(millis: Long): String = dateFormatter.format(Date(millis))

    fun formatShortDate(millis: Long): String = shortDateFormatter.format(Date(millis))

    fun formatTime(millis: Long): String = timeFormatter.format(Date(millis))

    fun formatDateTime(millis: Long): String = dateTimeFormatter.format(Date(millis))

    fun formatLogTimestamp(millis: Long): String = logTimestampFormatter.format(Date(millis))

    fun startOfDayMillis(referenceMillis: Long = System.currentTimeMillis()): Long {
        return Calendar.getInstance().apply {
            timeInMillis = referenceMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun endOfDayMillis(referenceMillis: Long = System.currentTimeMillis()): Long {
        return Calendar.getInstance().apply {
            timeInMillis = referenceMillis
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
    }

    fun isSameDay(aMillis: Long, bMillis: Long): Boolean {
        val calA = Calendar.getInstance().apply { timeInMillis = aMillis }
        val calB = Calendar.getInstance().apply { timeInMillis = bMillis }
        return calA.get(Calendar.YEAR) == calB.get(Calendar.YEAR) &&
            calA.get(Calendar.DAY_OF_YEAR) == calB.get(Calendar.DAY_OF_YEAR)
    }

    fun isOverdue(task: TaskEntity, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val due = task.dueAtMillis ?: return false
        return task.statusEnum != TaskStatus.DONE && due < nowMillis
    }

    fun formatOverdueAging(task: TaskEntity, nowMillis: Long = System.currentTimeMillis()): String? {
        if (!isOverdue(task, nowMillis)) return null
        val due = task.dueAtMillis ?: return null
        val diffMillis = (nowMillis - due).coerceAtLeast(0L)
        val totalMins = diffMillis / 60_000L
        val totalHours = totalMins / 60L
        val totalDays = totalHours / 24L
        return when {
            totalDays >= 1L -> "Overdue by $totalDays ${if (totalDays == 1L) "day" else "days"}"
            totalHours >= 1L -> "Overdue by $totalHours ${if (totalHours == 1L) "hour" else "hours"}"
            else -> "Overdue by ${totalMins.coerceAtLeast(1L)} min"
        }
    }

    fun isDueToday(task: TaskEntity, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val due = task.dueAtMillis ?: return false
        return task.statusEnum != TaskStatus.DONE && isSameDay(due, nowMillis)
    }

    const val ARCHIVE_DONE_AGE_MILLIS = 90L * 24L * 60L * 60L * 1000L

    fun isCompletedToday(task: TaskEntity, nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (task.statusEnum != TaskStatus.DONE) return false
        val completed = task.completedAtMillis ?: task.updatedAtMillis
        return isSameDay(completed, nowMillis)
    }

    fun isArchivedCompletedTask(task: TaskEntity, nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (task.statusEnum != TaskStatus.DONE) return false
        val completedAt = task.completedAtMillis ?: task.updatedAtMillis
        return completedAt < (nowMillis - ARCHIVE_DONE_AGE_MILLIS)
    }

    fun formatDueSummary(task: TaskEntity, nowMillis: Long = System.currentTimeMillis()): String {
        val due = task.dueAtMillis ?: return "No due date"
        if (task.statusEnum == TaskStatus.DONE) {
            return "Due ${formatDateTime(due)}"
        }
        val diff = due - nowMillis
        return if (diff < 0) {
            val overdueMins = abs(diff) / 60_000L
            when {
                overdueMins < 60 -> "Overdue ${overdueMins.coerceAtLeast(1)}m (${formatTime(due)})"
                overdueMins < 24 * 60 -> "Overdue ${overdueMins / 60}h ${overdueMins % 60}m"
                else -> "Overdue ${overdueMins / (24 * 60)}d (${formatShortDate(due)})"
            }
        } else if (isSameDay(due, nowMillis)) {
            "Today, ${formatTime(due)}"
        } else {
            val tomorrowCal = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                add(Calendar.DAY_OF_YEAR, 1)
            }
            if (isSameDay(due, tomorrowCal.timeInMillis)) {
                "Tomorrow, ${formatTime(due)}"
            } else {
                formatDateTime(due)
            }
        }
    }

    fun normalizeToMinuteMillis(millis: Long): Long {
        return Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun combineDateAndTime(dateMillis: Long, hourOfDay: Int, minute: Int): Long {
        val dateCal = Calendar.getInstance().apply { timeInMillis = dateMillis }
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, dateCal.get(Calendar.YEAR))
            set(Calendar.MONTH, dateCal.get(Calendar.MONTH))
            set(Calendar.DAY_OF_MONTH, dateCal.get(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, hourOfDay)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun computeNextDueMillis(
        baseDueMillis: Long,
        recurrence: TaskRecurrence,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        if (recurrence == TaskRecurrence.NONE) return normalizeToMinuteMillis(baseDueMillis)
        val cal = Calendar.getInstance().apply {
            timeInMillis = baseDueMillis
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        var iterations = 0
        do {
            when (recurrence) {
                TaskRecurrence.DAILY -> cal.add(Calendar.DAY_OF_YEAR, 1)
                TaskRecurrence.WEEKLY -> cal.add(Calendar.WEEK_OF_YEAR, 1)
                TaskRecurrence.MONTHLY -> cal.add(Calendar.MONTH, 1)
                TaskRecurrence.NONE -> Unit
            }
            iterations++
        } while (cal.timeInMillis <= nowMillis && iterations < 1000)
        return cal.timeInMillis
    }

    fun computeSnoozeTomorrowMillis(
        currentDueMillis: Long?,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        if (currentDueMillis == null) {
            return Calendar.getInstance().apply {
                timeInMillis = nowMillis
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 9)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }
        val cal = Calendar.getInstance().apply {
            timeInMillis = currentDueMillis
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        cal.add(Calendar.DAY_OF_YEAR, 1)
        // If the task was more than 1 day overdue, push it to tomorrow at the same time of day
        if (cal.timeInMillis <= nowMillis) {
            val origCal = Calendar.getInstance().apply { timeInMillis = currentDueMillis }
            cal.timeInMillis = nowMillis
            cal.add(Calendar.DAY_OF_YEAR, 1)
            cal.set(Calendar.HOUR_OF_DAY, origCal.get(Calendar.HOUR_OF_DAY))
            cal.set(Calendar.MINUTE, origCal.get(Calendar.MINUTE))
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun rescheduleDateKeepingTime(
        existingDueMillis: Long?,
        newDateMillis: Long
    ): Long {
        val existingCal = Calendar.getInstance().apply {
            if (existingDueMillis != null) {
                timeInMillis = existingDueMillis
            } else {
                set(Calendar.HOUR_OF_DAY, 10)
                set(Calendar.MINUTE, 0)
            }
        }
        return combineDateAndTime(
            dateMillis = newDateMillis,
            hourOfDay = existingCal.get(Calendar.HOUR_OF_DAY),
            minute = existingCal.get(Calendar.MINUTE)
        )
    }
}

