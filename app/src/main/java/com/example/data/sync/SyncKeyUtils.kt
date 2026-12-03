package com.example.data.sync

import com.example.data.local.ContactEntity
import com.example.data.local.DepartmentEntity
import com.example.data.local.FollowUpNoteEntity
import com.example.data.local.QuickNoteEntity
import com.example.data.local.SubtaskEntity
import com.example.data.local.TaskEntity

object SyncKeyUtils {
    private val unsafeChars = Regex("[^A-Za-z0-9_-]")

    fun sanitizeDocId(raw: String, maxLen: Int = 120): String {
        val cleaned = raw.replace(unsafeChars, "_").trim('_')
        return cleaned.ifEmpty { "doc_default" }.take(maxLen)
    }

    fun taskSyncKey(task: TaskEntity): String {
        return sanitizeDocId("task_${task.workspaceEnum.name}_${task.ticketId}_${task.createdAtMillis}")
    }

    fun contactSyncKey(contact: ContactEntity): String {
        return sanitizeDocId("contact_${contact.workspaceEnum.name}_${contact.createdAtMillis}")
    }

    fun followUpNoteSyncKey(taskSyncKey: String, note: FollowUpNoteEntity): String {
        return sanitizeDocId("note_${taskSyncKey}_${note.createdAtMillis}")
    }

    fun subtaskSyncKey(taskSyncKey: String, subtask: SubtaskEntity): String {
        val titleHash = subtask.title.trim().lowercase().hashCode().toUInt().toString(16)
        return sanitizeDocId("sub_${taskSyncKey}_${subtask.sortOrder}_$titleHash")
    }

    fun departmentSyncKey(department: DepartmentEntity): String {
        val nameHash = department.name.trim().lowercase().hashCode().toUInt().toString(16)
        return sanitizeDocId("dept_${department.workspaceEnum.name}_$nameHash")
    }

    fun departmentSyncKey(name: String, workspaceName: String): String {
        val nameHash = name.trim().lowercase().hashCode().toUInt().toString(16)
        return sanitizeDocId("dept_${workspaceName.uppercase()}_$nameHash")
    }

    fun quickNoteSyncKey(note: QuickNoteEntity): String {
        return sanitizeDocId("qnote_${note.workspaceEnum.name}_${note.createdAt}")
    }
}
