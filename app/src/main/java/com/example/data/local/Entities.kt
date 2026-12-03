package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.TaskOwnership
import com.example.data.model.TaskPriority
import com.example.data.model.TaskRecurrence
import com.example.data.model.TaskStatus
import com.example.data.model.Workspace
import com.example.util.PhotoAttachment
import com.example.util.PhotoAttachmentUtils

@Entity(
    tableName = "tasks",
    indices = [
        Index(value = ["workspace"]),
        Index(value = ["status"]),
        Index(value = ["dueAtMillis"]),
        Index(value = ["contactId"])
    ]
)
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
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
    val recurrence: String = TaskRecurrence.NONE.name,
    val photoPaths: String = "",
    val workspace: String = Workspace.HOSPITAL.name,
    val contactId: Long? = null
) {
    val ownershipEnum: TaskOwnership
        get() = TaskOwnership.fromString(ownership)

    val priorityEnum: TaskPriority
        get() = TaskPriority.fromString(priority)

    val statusEnum: TaskStatus
        get() = TaskStatus.fromString(status)

    val recurrenceEnum: TaskRecurrence
        get() = TaskRecurrence.fromString(recurrence)

    val workspaceEnum: Workspace
        get() = Workspace.fromString(workspace)

    val photoAttachments: List<PhotoAttachment>
        get() = PhotoAttachmentUtils.parsePhotoAttachments(photoPaths)

    val photoPathList: List<String>
        get() = photoAttachments.map { it.path }
}

@Entity(
    tableName = "follow_up_notes",
    foreignKeys = [
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["taskId"])]
)
data class FollowUpNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    val note: String,
    val createdAtMillis: Long
)

@Entity(tableName = "contacts")
data class ContactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val roleOrDepartment: String,
    val phone: String,
    val email: String,
    val createdAtMillis: Long,
    val workspace: String = Workspace.HOSPITAL.name
) {
    val workspaceEnum: Workspace
        get() = Workspace.fromString(workspace)
}

@Entity(tableName = "departments")
data class DepartmentEntity(
    @PrimaryKey val name: String,
    val isDefault: Boolean = false,
    val sortOrder: Int = 0,
    val workspace: String = Workspace.HOSPITAL.name
) {
    val workspaceEnum: Workspace
        get() = Workspace.fromString(workspace)
}

@Entity(
    tableName = "subtasks",
    foreignKeys = [
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["taskId"])]
)
data class SubtaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    val title: String,
    val isCompleted: Boolean = false,
    val sortOrder: Int = 0
)

@Entity(tableName = "quick_notes")
data class QuickNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workspace: String = Workspace.HOSPITAL.name,
    val title: String,
    val content: String,
    val isPinned: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long
) {
    val workspaceEnum: Workspace
        get() = Workspace.fromString(workspace)
}

