package com.example.data.backup

import com.squareup.moshi.JsonClass

enum class RestoreMode(val label: String) {
    MERGE("Merge"),
    REPLACE("Replace")
}

data class RestoreSummary(
    val tasksImported: Int,
    val contactsImported: Int,
    val mode: RestoreMode,
    val photosRestored: Int = 0
)

@JsonClass(generateAdapter = true)
data class DiaryBackupPayload(
    val schemaVersion: Int = 1,
    val exportedAtMillis: Long,
    val preReminderMinutes: Int,
    val defaultCountryCode: String = "+91",
    val hospitalTicketCounter: Int = 100,
    val personalTicketCounter: Int = 100,
    val quietHoursEnabled: Boolean = false,
    val quietHoursStartMinute: Int = 20 * 60,
    val quietHoursEndMinute: Int = 7 * 60,
    val quietHoursOffDays: List<Int> = listOf(1),
    val quietHoursAllowUrgent: Boolean = true,
    val personalWorkspaceName: String = "MyDesk",
    val hospitalAccentColorArgb: Long = 0xFF0F766EL,
    val personalAccentColorArgb: Long = 0xFF4F46E5L,
    val themePreference: String = "SYSTEM",
    val useDynamicWallpaperColors: Boolean = false,
    val fontScale: Float = 1.0f,
    val morningBriefingEnabled: Boolean = false,
    val morningBriefingMinute: Int = 8 * 60,
    val userFullName: String = "",
    val userDesignation: String = "",
    val userOrganization: String = "",
    val userPhone: String = "",
    val userEmail: String = "",
    val departments: List<DepartmentBackup>,
    val contacts: List<ContactBackup>,
    val tasks: List<TaskBackup>,
    val followUpNotes: List<FollowUpNoteBackup>,
    val subtasks: List<SubtaskBackup> = emptyList(),
    val quickNotes: List<QuickNoteBackup> = emptyList()
)

@JsonClass(generateAdapter = true)
data class DepartmentBackup(
    val name: String,
    val isDefault: Boolean,
    val sortOrder: Int,
    val workspace: String = "HOSPITAL"
)

@JsonClass(generateAdapter = true)
data class ContactBackup(
    val id: Long,
    val name: String,
    val roleOrDepartment: String,
    val phone: String,
    val email: String,
    val createdAtMillis: Long,
    val workspace: String = "HOSPITAL"
)

@JsonClass(generateAdapter = true)
data class TaskBackup(
    val id: Long,
    val ticketId: String,
    val title: String,
    val notes: String,
    val ownership: String,
    val department: String,
    val priority: String,
    val status: String,
    val dueAtMillis: Long?,
    val assigneeContactId: Long?,
    val assigneeName: String,
    val assigneePhone: String,
    val assigneeEmail: String,
    val reminderEnabled: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val completedAtMillis: Long?,
    val recurrence: String = "NONE",
    val photoPaths: String = "",
    val workspace: String = "HOSPITAL",
    val contactId: Long? = null
)

@JsonClass(generateAdapter = true)
data class FollowUpNoteBackup(
    val id: Long,
    val taskId: Long,
    val note: String,
    val createdAtMillis: Long
)

@JsonClass(generateAdapter = true)
data class SubtaskBackup(
    val id: Long,
    val taskId: Long,
    val title: String,
    val isCompleted: Boolean = false,
    val sortOrder: Int = 0
)

@JsonClass(generateAdapter = true)
data class QuickNoteBackup(
    val id: Long,
    val workspace: String = "HOSPITAL",
    val title: String,
    val content: String,
    val isPinned: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long
)

