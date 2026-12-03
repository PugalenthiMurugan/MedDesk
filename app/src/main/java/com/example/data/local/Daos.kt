package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY CASE WHEN status = 'DONE' THEN 1 ELSE 0 END ASC, CASE WHEN dueAtMillis IS NULL THEN 1 ELSE 0 END ASC, dueAtMillis ASC, createdAtMillis DESC")
    fun getAllTasksFlow(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE id = :taskId LIMIT 1")
    fun getTaskByIdFlow(taskId: Long): Flow<TaskEntity?>

    @Query("SELECT * FROM tasks WHERE id = :taskId LIMIT 1")
    suspend fun getTaskById(taskId: Long): TaskEntity?

    @Query("SELECT * FROM tasks")
    suspend fun getAllTasksSync(): List<TaskEntity>

    @Query("SELECT ticketId FROM tasks")
    suspend fun getAllTicketIdsSync(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: TaskEntity): Long

    @Update
    suspend fun updateTask(task: TaskEntity)

    @Query("SELECT * FROM tasks WHERE workspace = :workspace")
    suspend fun getTasksForWorkspaceSync(workspace: String): List<TaskEntity>

    @Query(
        """
        UPDATE tasks
        SET contactId = :contactId,
            assigneeContactId = :contactId,
            assigneeName = :assigneeName,
            assigneePhone = :assigneePhone,
            assigneeEmail = :assigneeEmail,
            updatedAtMillis = :updatedAtMillis
        WHERE contactId = :contactId OR assigneeContactId = :contactId
        """
    )
    suspend fun syncTasksByContactId(
        contactId: Long,
        assigneeName: String,
        assigneePhone: String,
        assigneeEmail: String,
        updatedAtMillis: Long
    ): Int

    @Query("DELETE FROM tasks WHERE id = :taskId")
    suspend fun deleteTaskById(taskId: Long)

    @Query("DELETE FROM tasks")
    suspend fun deleteAllTasks()
}

@Dao
interface FollowUpNoteDao {
    @Query("SELECT * FROM follow_up_notes WHERE taskId = :taskId ORDER BY createdAtMillis DESC")
    fun getNotesForTaskFlow(taskId: Long): Flow<List<FollowUpNoteEntity>>

    @Query("SELECT * FROM follow_up_notes ORDER BY createdAtMillis DESC")
    suspend fun getAllNotesSync(): List<FollowUpNoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNote(note: FollowUpNoteEntity): Long

    @Query("DELETE FROM follow_up_notes WHERE id = :noteId")
    suspend fun deleteNoteById(noteId: Long)

    @Query("DELETE FROM follow_up_notes")
    suspend fun deleteAllNotes()
}

@Dao
interface ContactDao {
    @Query("SELECT * FROM contacts ORDER BY name COLLATE NOCASE ASC")
    fun getAllContactsFlow(): Flow<List<ContactEntity>>

    @Query("SELECT * FROM contacts ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAllContactsSync(): List<ContactEntity>

    @Query("SELECT * FROM contacts WHERE id = :contactId LIMIT 1")
    suspend fun getContactById(contactId: Long): ContactEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertContact(contact: ContactEntity): Long

    @Update
    suspend fun updateContact(contact: ContactEntity)

    @Query("DELETE FROM contacts WHERE id = :contactId")
    suspend fun deleteContactById(contactId: Long)

    @Query("DELETE FROM contacts")
    suspend fun deleteAllContacts()
}

@Dao
interface DepartmentDao {
    @Query("SELECT * FROM departments ORDER BY sortOrder ASC, name COLLATE NOCASE ASC")
    fun getAllDepartmentsFlow(): Flow<List<DepartmentEntity>>

    @Query("SELECT * FROM departments ORDER BY sortOrder ASC, name COLLATE NOCASE ASC")
    suspend fun getAllDepartmentsSync(): List<DepartmentEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDepartment(department: DepartmentEntity)

    @Query("DELETE FROM departments WHERE name = :name AND workspace = :workspace AND isDefault = 0")
    suspend fun deleteCustomDepartment(name: String, workspace: String)

    @Query("DELETE FROM departments WHERE isDefault = 0")
    suspend fun deleteAllCustomDepartments()
}

@Dao
interface SubtaskDao {
    @Query("SELECT * FROM subtasks ORDER BY sortOrder ASC, id ASC")
    fun getAllSubtasksFlow(): Flow<List<SubtaskEntity>>

    @Query("SELECT * FROM subtasks WHERE taskId = :taskId ORDER BY sortOrder ASC, id ASC")
    fun getSubtasksForTaskFlow(taskId: Long): Flow<List<SubtaskEntity>>

    @Query("SELECT * FROM subtasks WHERE taskId = :taskId ORDER BY sortOrder ASC, id ASC")
    suspend fun getSubtasksForTaskSync(taskId: Long): List<SubtaskEntity>

    @Query("SELECT * FROM subtasks ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllSubtasksSync(): List<SubtaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubtask(subtask: SubtaskEntity): Long

    @Update
    suspend fun updateSubtask(subtask: SubtaskEntity)

    @Query("UPDATE subtasks SET isCompleted = :isCompleted WHERE id = :subtaskId")
    suspend fun setSubtaskCompleted(subtaskId: Long, isCompleted: Boolean)

    @Query("DELETE FROM subtasks WHERE id = :subtaskId")
    suspend fun deleteSubtaskById(subtaskId: Long)

    @Query("DELETE FROM subtasks WHERE taskId = :taskId")
    suspend fun deleteSubtasksForTask(taskId: Long)

    @Query("DELETE FROM subtasks")
    suspend fun deleteAllSubtasks()
}

@Dao
interface QuickNoteDao {
    @Query("SELECT * FROM quick_notes ORDER BY isPinned DESC, updatedAt DESC, id DESC")
    fun getAllQuickNotesFlow(): Flow<List<QuickNoteEntity>>

    @Query("SELECT * FROM quick_notes ORDER BY isPinned DESC, updatedAt DESC, id DESC")
    suspend fun getAllQuickNotesSync(): List<QuickNoteEntity>

    @Query("SELECT * FROM quick_notes WHERE id = :noteId LIMIT 1")
    suspend fun getQuickNoteById(noteId: Long): QuickNoteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuickNote(note: QuickNoteEntity): Long

    @Update
    suspend fun updateQuickNote(note: QuickNoteEntity)

    @Query("UPDATE quick_notes SET isPinned = :isPinned, updatedAt = :updatedAt WHERE id = :noteId")
    suspend fun setQuickNotePinned(noteId: Long, isPinned: Boolean, updatedAt: Long)

    @Query("DELETE FROM quick_notes WHERE id = :noteId")
    suspend fun deleteQuickNoteById(noteId: Long)

    @Query("DELETE FROM quick_notes")
    suspend fun deleteAllQuickNotes()
}

