package com.example.data.model

enum class Workspace(val label: String, val ticketPrefix: String) {
    HOSPITAL("Hospital", "MED"),
    PERSONAL("Personal", "PER");

    companion object {
        fun fromString(value: String?): Workspace =
            entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) } ?: HOSPITAL
    }
}

enum class TaskOwnership(val label: String) {
    MY_TASK("My Task"),
    ASSIGNED("Assigned");

    companion object {
        fun fromString(value: String): TaskOwnership =
            entries.firstOrNull { it.name == value } ?: MY_TASK
    }
}

enum class TaskPriority(val label: String, val sortWeight: Int) {
    URGENT("Urgent", 0),
    HIGH("High", 1),
    NORMAL("Normal", 2);

    companion object {
        fun fromString(value: String): TaskPriority =
            entries.firstOrNull { it.name == value } ?: NORMAL
    }
}

enum class TaskStatus(val label: String) {
    TO_DO("To Do"),
    IN_PROGRESS("In Progress"),
    PENDING("Pending"),
    DONE("Done");

    val isOpen: Boolean
        get() = this != DONE

    companion object {
        fun fromString(value: String): TaskStatus =
            entries.firstOrNull { it.name == value } ?: TO_DO
    }
}

enum class TaskRecurrence(val label: String) {
    NONE("None"),
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly");

    companion object {
        fun fromString(value: String?): TaskRecurrence =
            entries.firstOrNull { it.name == value } ?: NONE
    }
}

enum class PreReminderTiming(val minutes: Int, val label: String) {
    FIFTEEN_MIN(15, "15 min before"),
    THIRTY_MIN(30, "30 min before"),
    ONE_HOUR(60, "1 hour before");

    companion object {
        fun fromMinutes(minutes: Int): PreReminderTiming =
            entries.firstOrNull { it.minutes == minutes } ?: THIRTY_MIN
    }
}

enum class ThemePreference(val label: String) {
    SYSTEM("System Default"),
    LIGHT("Light"),
    DARK("Dark");

    companion object {
        fun fromString(value: String): ThemePreference =
            entries.firstOrNull { it.name == value } ?: SYSTEM
    }
}

enum class DashboardCardFilter(val label: String) {
    NONE("All Open"),
    OVERDUE("Overdue"),
    DUE_TODAY("Due Today"),
    PENDING_FOLLOW_UPS("Pending Follow-Ups"),
    COMPLETED_TODAY("Completed Today")
}

enum class TaskSegmentFilter(val label: String) {
    ALL("All"),
    MY_TASKS("My Tasks"),
    ASSIGNED("Assigned")
}

enum class AppFontScale(val scale: Float, val label: String, val shortLabel: String) {
    SMALL(0.9f, "Small (0.9x)", "Small"),
    NORMAL(1.0f, "Normal (1.0x)", "Normal"),
    LARGE(1.15f, "Large (1.15x)", "Large"),
    EXTRA_LARGE(1.3f, "Extra Large (1.3x)", "Extra Large");

    companion object {
        fun fromScale(value: Float?): AppFontScale {
            if (value == null || value.isNaN()) return NORMAL
            return entries.minByOrNull { kotlin.math.abs(it.scale - value) } ?: NORMAL
        }
    }
}
