package com.example.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.example.data.backup.BackupSerializer
import com.example.data.backup.ContactBackup
import com.example.data.backup.DepartmentBackup
import com.example.data.backup.DiaryBackupPayload
import com.example.data.backup.FollowUpNoteBackup
import com.example.data.backup.QuickNoteBackup
import com.example.data.backup.RestoreMode
import com.example.data.backup.RestoreSummary
import com.example.data.backup.SubtaskBackup
import com.example.data.backup.TaskBackup
import com.example.data.local.AppDatabase
import com.example.data.local.ContactEntity
import com.example.data.local.DepartmentEntity
import com.example.data.local.FollowUpNoteEntity
import com.example.data.local.QuickNoteEntity
import com.example.data.local.SubtaskEntity
import com.example.data.local.TaskEntity
import com.example.data.model.AppFontScale
import com.example.data.model.PreReminderTiming
import com.example.data.model.TaskRecurrence
import com.example.data.model.TaskStatus
import com.example.data.model.ThemePreference
import com.example.data.model.Workspace
import com.example.data.preferences.AppearanceConfig
import com.example.data.preferences.MorningBriefingConfig
import com.example.data.preferences.QuietHoursConfig
import com.example.data.preferences.SettingsRepository
import com.example.data.preferences.UserProfile
import com.example.data.remote.FirebaseProvider
import com.example.data.sync.CloudSyncWorker
import com.example.data.sync.SyncKeyUtils
import com.example.notifications.ReminderScheduler
import com.example.util.DateTimeUtils
import com.example.util.PhotoAttachmentUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

data class TaskUndoRecord(
    val previousTask: TaskEntity,
    val spawnedRecurrenceTaskId: Long?,
    val message: String
)

class DiaryRepository(
    private val database: AppDatabase,
    private val settingsRepository: SettingsRepository,
    private val reminderScheduler: ReminderScheduler,
    private val backupSerializer: BackupSerializer = BackupSerializer(),
    private val appContext: Context? = null,
    private val onWidgetDataChanged: () -> Unit = {}
) {
    private val taskDao = database.taskDao()
    private val noteDao = database.followUpNoteDao()
    private val contactDao = database.contactDao()
    private val departmentDao = database.departmentDao()
    private val subtaskDao = database.subtaskDao()
    private val quickNoteDao = database.quickNoteDao()

    val allTasksFlow: Flow<List<TaskEntity>> = taskDao.getAllTasksFlow().flowOn(Dispatchers.IO)
    val allContactsFlow: Flow<List<ContactEntity>> = contactDao.getAllContactsFlow().flowOn(Dispatchers.IO)
    val allDepartmentsFlow: Flow<List<DepartmentEntity>> = departmentDao.getAllDepartmentsFlow().flowOn(Dispatchers.IO)
    val allSubtasksFlow: Flow<List<SubtaskEntity>> = subtaskDao.getAllSubtasksFlow().flowOn(Dispatchers.IO)
    val allQuickNotesFlow: Flow<List<QuickNoteEntity>> = quickNoteDao.getAllQuickNotesFlow().flowOn(Dispatchers.IO)

    val preReminderTimingFlow: Flow<PreReminderTiming> = settingsRepository.preReminderTimingFlow
    val themePreferenceFlow: Flow<ThemePreference> = settingsRepository.themePreferenceFlow
    val defaultCountryCodeFlow: Flow<String> = settingsRepository.defaultCountryCodeFlow
    val quietHoursConfigFlow: Flow<QuietHoursConfig> = settingsRepository.quietHoursConfigFlow
    val appearanceConfigFlow: Flow<AppearanceConfig> = settingsRepository.appearanceConfigFlow
    val morningBriefingConfigFlow: Flow<MorningBriefingConfig> = settingsRepository.morningBriefingConfigFlow
    val hideWidgetTitlesWhenLockedFlow: Flow<Boolean> = settingsRepository.hideWidgetTitlesWhenLockedFlow
    val userProfileFlow: Flow<UserProfile> = settingsRepository.userProfileFlow
    val profileOnboardingCompletedFlow: Flow<Boolean> = settingsRepository.profileOnboardingCompletedFlow

    fun getTaskByIdFlow(taskId: Long): Flow<TaskEntity?> =
        taskDao.getTaskByIdFlow(taskId).flowOn(Dispatchers.IO)

    fun getNotesForTaskFlow(taskId: Long): Flow<List<FollowUpNoteEntity>> =
        noteDao.getNotesForTaskFlow(taskId).flowOn(Dispatchers.IO)

    fun getSubtasksForTaskFlow(taskId: Long): Flow<List<SubtaskEntity>> =
        subtaskDao.getSubtasksForTaskFlow(taskId).flowOn(Dispatchers.IO)

    suspend fun getTaskById(taskId: Long): TaskEntity? = withContext(Dispatchers.IO) {
        taskDao.getTaskById(taskId)
    }

    suspend fun getSubtasksForTaskSync(taskId: Long): List<SubtaskEntity> = withContext(Dispatchers.IO) {
        subtaskDao.getSubtasksForTaskSync(taskId)
    }

    suspend fun getQuickNoteById(noteId: Long): QuickNoteEntity? = withContext(Dispatchers.IO) {
        quickNoteDao.getQuickNoteById(noteId)
    }

    suspend fun getFollowUpNotesMapSync(
        taskIds: Collection<Long>? = null
    ): Map<Long, List<FollowUpNoteEntity>> = withContext(Dispatchers.IO) {
        val allNotes = noteDao.getAllNotesSync()
        val filtered = if (taskIds != null) {
            val idSet = taskIds.toSet()
            allNotes.filter { it.taskId in idSet }
        } else {
            allNotes
        }
        filtered
            .groupBy { it.taskId }
            .mapValues { (_, list) -> list.sortedBy { it.createdAtMillis } }
    }

    suspend fun generateNextTicketId(workspace: Workspace = Workspace.HOSPITAL): String = withContext(Dispatchers.IO) {
        val existingIds = taskDao.getAllTicketIdsSync()
        val maxInDb = maxNumberForPrefix(existingIds, workspace.ticketPrefix)
        val nextNum = settingsRepository.peekNextTicketNumber(workspace, maxInDb)
        "${workspace.ticketPrefix}-$nextNum"
    }

    private fun maxNumberForPrefix(existingIds: List<String>, prefix: String): Int {
        val regex = Regex("^${Regex.escape(prefix)}-(\\d+)$", RegexOption.IGNORE_CASE)
        return existingIds.mapNotNull { id ->
            regex.find(id.trim())?.groupValues?.getOrNull(1)?.toIntOrNull()
        }.maxOrNull() ?: 100
    }

    private fun computeNextTicketId(existingIds: List<String>, workspace: Workspace): String {
        val maxNumber = maxNumberForPrefix(existingIds, workspace.ticketPrefix)
        return "${workspace.ticketPrefix}-${maxNumber + 1}"
    }

    private fun extractTicketNumber(ticketId: String, prefix: String): Int? {
        val regex = Regex("^${Regex.escape(prefix)}-(\\d+)$", RegexOption.IGNORE_CASE)
        return regex.find(ticketId.trim())?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    suspend fun saveTask(task: TaskEntity, subtasks: List<SubtaskEntity>? = null): Long = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val workspace = task.workspaceEnum
        val previousTask = if (task.id != 0L) taskDao.getTaskById(task.id) else null
        val isDone = task.statusEnum == TaskStatus.DONE
        val transitionedToDone = isDone && (previousTask == null || previousTask.statusEnum != TaskStatus.DONE)
        val resolvedContactId = task.contactId ?: task.assigneeContactId
        val normalizedDueAtMillis = task.dueAtMillis?.let { DateTimeUtils.normalizeToMinuteMillis(it) }
        val normalizedTask = task.copy(
            workspace = workspace.name,
            dueAtMillis = normalizedDueAtMillis,
            contactId = resolvedContactId,
            assigneeContactId = resolvedContactId,
            updatedAtMillis = now,
            completedAtMillis = if (isDone) (task.completedAtMillis ?: now) else null
        )

        val savedId = if (normalizedTask.id == 0L) {
            val ticket = normalizedTask.ticketId.ifBlank { generateNextTicketId(workspace) }
            extractTicketNumber(ticket, workspace.ticketPrefix)?.let { num ->
                settingsRepository.commitTicketNumber(workspace, num)
            }
            taskDao.insertTask(normalizedTask.copy(ticketId = ticket, createdAtMillis = now))
        } else {
            taskDao.updateTask(normalizedTask)
            normalizedTask.id
        }

        if (subtasks != null) {
            database.withTransaction {
                subtaskDao.deleteSubtasksForTask(savedId)
                subtasks.forEachIndexed { index, item ->
                    val cleaned = item.title.trim()
                    if (cleaned.isNotEmpty()) {
                        subtaskDao.insertSubtask(
                            SubtaskEntity(
                                taskId = savedId,
                                title = cleaned,
                                isCompleted = item.isCompleted,
                                sortOrder = index
                            )
                        )
                    }
                }
            }
        }

        val finalTask = taskDao.getTaskById(savedId)
        if (finalTask != null) {
            if (finalTask.statusEnum == TaskStatus.DONE || !finalTask.reminderEnabled || finalTask.dueAtMillis == null) {
                reminderScheduler.cancelForTask(finalTask.id)
            } else {
                val preMins = settingsRepository.getPreReminderMinutes()
                reminderScheduler.scheduleForTask(finalTask, preMins)
            }
            if (transitionedToDone && finalTask.recurrenceEnum != TaskRecurrence.NONE) {
                spawnNextRecurrence(finalTask, now)
            }
        }
        val removedPhotoPaths = previousTask?.photoPathList.orEmpty()
            .filter { oldPath -> oldPath !in normalizedTask.photoPathList }
        if (removedPhotoPaths.isNotEmpty()) {
            cleanupUnusedPhotos(removedPhotoPaths)
        }
        onWidgetDataChanged()
        triggerBackgroundAutoSyncIfSignedIn()
        savedId
    }

    suspend fun updateTaskStatus(taskId: Long, newStatus: TaskStatus) = withContext(Dispatchers.IO) {
        val existing = taskDao.getTaskById(taskId) ?: return@withContext
        val wasDone = existing.statusEnum == TaskStatus.DONE
        val now = System.currentTimeMillis()
        val updated = existing.copy(
            status = newStatus.name,
            updatedAtMillis = now,
            completedAtMillis = if (newStatus == TaskStatus.DONE) (existing.completedAtMillis ?: now) else null
        )
        taskDao.updateTask(updated)
        if (newStatus == TaskStatus.DONE) {
            reminderScheduler.cancelForTask(taskId)
            if (!wasDone && updated.recurrenceEnum != TaskRecurrence.NONE) {
                spawnNextRecurrence(updated, now)
            }
        } else if (updated.reminderEnabled && updated.dueAtMillis != null) {
            val preMins = settingsRepository.getPreReminderMinutes()
            reminderScheduler.scheduleForTask(updated, preMins)
        }
        onWidgetDataChanged()
        triggerBackgroundAutoSyncIfSignedIn()
    }

    suspend fun completeTaskWithUndo(taskId: Long): TaskUndoRecord? = withContext(Dispatchers.IO) {
        val existing = taskDao.getTaskById(taskId) ?: return@withContext null
        val wasDone = existing.statusEnum == TaskStatus.DONE
        val now = System.currentTimeMillis()
        val updated = existing.copy(
            status = TaskStatus.DONE.name,
            updatedAtMillis = now,
            completedAtMillis = existing.completedAtMillis ?: now
        )
        taskDao.updateTask(updated)
        reminderScheduler.cancelForTask(taskId)
        val spawnedId = if (!wasDone && updated.recurrenceEnum != TaskRecurrence.NONE) {
            spawnNextRecurrence(updated, now)
        } else {
            null
        }
        onWidgetDataChanged()
        TaskUndoRecord(
            previousTask = existing,
            spawnedRecurrenceTaskId = spawnedId,
            message = "Marked ${existing.ticketId} Done"
        )
    }

    suspend fun snoozeTaskTomorrowWithUndo(taskId: Long): TaskUndoRecord? = withContext(Dispatchers.IO) {
        val existing = taskDao.getTaskById(taskId) ?: return@withContext null
        val now = System.currentTimeMillis()
        val tomorrowDue = DateTimeUtils.computeSnoozeTomorrowMillis(existing.dueAtMillis, now)
        val updated = existing.copy(
            dueAtMillis = tomorrowDue,
            updatedAtMillis = now
        )
        taskDao.updateTask(updated)
        if (updated.statusEnum.isOpen && updated.reminderEnabled) {
            val preMins = settingsRepository.getPreReminderMinutes()
            reminderScheduler.scheduleForTask(updated, preMins)
        }
        onWidgetDataChanged()
        TaskUndoRecord(
            previousTask = existing,
            spawnedRecurrenceTaskId = null,
            message = "Snoozed ${existing.ticketId} to tomorrow"
        )
    }

    suspend fun rescheduleTaskDueDate(taskId: Long, newDateMillis: Long) = withContext(Dispatchers.IO) {
        val existing = taskDao.getTaskById(taskId) ?: return@withContext
        val updatedDue = DateTimeUtils.rescheduleDateKeepingTime(existing.dueAtMillis, newDateMillis)
        val updated = existing.copy(
            dueAtMillis = updatedDue,
            updatedAtMillis = System.currentTimeMillis()
        )
        taskDao.updateTask(updated)
        if (updated.statusEnum.isOpen && updated.reminderEnabled) {
            val preMins = settingsRepository.getPreReminderMinutes()
            reminderScheduler.scheduleForTask(updated, preMins)
        }
        onWidgetDataChanged()
        triggerBackgroundAutoSyncIfSignedIn()
    }

    suspend fun undoTaskSwipe(record: TaskUndoRecord) = withContext(Dispatchers.IO) {
        if (record.spawnedRecurrenceTaskId != null) {
            reminderScheduler.cancelForTask(record.spawnedRecurrenceTaskId)
            taskDao.deleteTaskById(record.spawnedRecurrenceTaskId)
        }
        taskDao.updateTask(record.previousTask)
        val prev = record.previousTask
        if (prev.statusEnum == TaskStatus.DONE || !prev.reminderEnabled || prev.dueAtMillis == null) {
            reminderScheduler.cancelForTask(prev.id)
        } else {
            val preMins = settingsRepository.getPreReminderMinutes()
            reminderScheduler.scheduleForTask(prev, preMins)
        }
        onWidgetDataChanged()
        triggerBackgroundAutoSyncIfSignedIn()
    }

    private suspend fun spawnNextRecurrence(completedTask: TaskEntity, now: Long): Long {
        val recurrence = completedTask.recurrenceEnum
        if (recurrence == TaskRecurrence.NONE) return -1L
        val workspace = completedTask.workspaceEnum
        val baseDue = completedTask.dueAtMillis ?: now
        val nextDueMillis = DateTimeUtils.computeNextDueMillis(
            baseDueMillis = baseDue,
            recurrence = recurrence,
            nowMillis = now
        )
        val nextTicket = generateNextTicketId(workspace)
        extractTicketNumber(nextTicket, workspace.ticketPrefix)?.let { num ->
            settingsRepository.commitTicketNumber(workspace, num)
        }
        val nextTask = TaskEntity(
            ticketId = nextTicket,
            title = completedTask.title,
            notes = completedTask.notes,
            ownership = completedTask.ownership,
            department = completedTask.department,
            priority = completedTask.priority,
            status = TaskStatus.TO_DO.name,
            dueAtMillis = nextDueMillis,
            assigneeContactId = completedTask.contactId ?: completedTask.assigneeContactId,
            contactId = completedTask.contactId ?: completedTask.assigneeContactId,
            assigneeName = completedTask.assigneeName,
            assigneePhone = completedTask.assigneePhone,
            assigneeEmail = completedTask.assigneeEmail,
            reminderEnabled = true,
            recurrence = recurrence.name,
            photoPaths = completedTask.photoPaths,
            workspace = workspace.name,
            createdAtMillis = now,
            updatedAtMillis = now,
            completedAtMillis = null
        )
        val newId = taskDao.insertTask(nextTask)
        val sourceSubtasks = subtaskDao.getSubtasksForTaskSync(completedTask.id)
        sourceSubtasks.forEachIndexed { index, sub ->
            subtaskDao.insertSubtask(
                SubtaskEntity(
                    taskId = newId,
                    title = sub.title,
                    isCompleted = false,
                    sortOrder = index
                )
            )
        }
        val inserted = taskDao.getTaskById(newId)
        if (inserted != null) {
            val preMins = settingsRepository.getPreReminderMinutes()
            reminderScheduler.scheduleForTask(inserted, preMins)
        }
        return newId
    }

    suspend fun snoozeTask30Minutes(taskId: Long): Boolean = withContext(Dispatchers.IO) {
        val task = taskDao.getTaskById(taskId) ?: return@withContext false
        if (task.statusEnum == TaskStatus.DONE) return@withContext false
        val snoozeAt = DateTimeUtils.normalizeToMinuteMillis(System.currentTimeMillis() + 30 * 60_000L)
        reminderScheduler.scheduleSnoozeReminder(task, snoozeAt)
        true
    }

    suspend fun deleteTask(taskId: Long) = withContext(Dispatchers.IO) {
        val existing = taskDao.getTaskById(taskId)
        reminderScheduler.cancelForTask(taskId)
        taskDao.deleteTaskById(taskId)
        if (existing != null) {
            settingsRepository.addDeletedTombstone(SyncKeyUtils.taskSyncKey(existing))
            if (existing.photoPathList.isNotEmpty()) {
                cleanupUnusedPhotos(existing.photoPathList)
            }
        }
        onWidgetDataChanged()
        triggerBackgroundAutoSyncIfSignedIn()
    }

    private suspend fun triggerBackgroundAutoSyncIfSignedIn() {
        val ctx = appContext ?: return
        runCatching {
            if (FirebaseProvider.authOrNull(ctx)?.currentUser != null &&
                settingsRepository.getCloudSyncConfig().autoSyncEnabled
            ) {
                CloudSyncWorker.enqueueImmediateSync(ctx)
            }
        }
    }

    private suspend fun cleanupUnusedPhotos(candidatePaths: Collection<String>) {
        val ctx = appContext ?: return
        if (candidatePaths.isEmpty()) return
        val referenced = taskDao.getAllTasksSync()
            .flatMap { it.photoPathList }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()
        PhotoAttachmentUtils.deleteUnusedPhotoPaths(
            photosDir = PhotoAttachmentUtils.ensureTaskPhotosDir(ctx),
            candidatePaths = candidatePaths,
            stillReferencedPaths = referenced
        )
    }

    suspend fun addFollowUpNote(taskId: Long, noteText: String) = withContext(Dispatchers.IO) {
        val trimmed = noteText.trim()
        if (trimmed.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        noteDao.insertNote(
            FollowUpNoteEntity(
                taskId = taskId,
                note = trimmed,
                createdAtMillis = now
            )
        )
        val task = taskDao.getTaskById(taskId)
        if (task != null) {
            taskDao.updateTask(task.copy(updatedAtMillis = now))
        }
    }

    // Subtask operations
    suspend fun addSubtask(taskId: Long, title: String) = withContext(Dispatchers.IO) {
        val cleaned = title.trim()
        if (cleaned.isEmpty()) return@withContext
        val existing = subtaskDao.getSubtasksForTaskSync(taskId)
        val nextSort = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
        subtaskDao.insertSubtask(
            SubtaskEntity(
                taskId = taskId,
                title = cleaned,
                isCompleted = false,
                sortOrder = nextSort
            )
        )
        onWidgetDataChanged()
    }

    suspend fun toggleSubtask(subtaskId: Long, isCompleted: Boolean) = withContext(Dispatchers.IO) {
        subtaskDao.setSubtaskCompleted(subtaskId, isCompleted)
        onWidgetDataChanged()
    }

    suspend fun deleteSubtask(subtaskId: Long) = withContext(Dispatchers.IO) {
        subtaskDao.deleteSubtaskById(subtaskId)
        onWidgetDataChanged()
    }

    // Quick Scratchpad Notes operations
    suspend fun saveQuickNote(note: QuickNoteEntity): Long = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val normalized = note.copy(
            workspace = note.workspaceEnum.name,
            title = note.title.trim(),
            content = note.content.trim(),
            updatedAt = now
        )
        if (normalized.id == 0L) {
            quickNoteDao.insertQuickNote(normalized.copy(createdAt = now))
        } else {
            quickNoteDao.updateQuickNote(normalized)
            normalized.id
        }
    }

    suspend fun togglePinQuickNote(noteId: Long, pinned: Boolean) = withContext(Dispatchers.IO) {
        quickNoteDao.setQuickNotePinned(noteId, pinned, System.currentTimeMillis())
    }

    suspend fun deleteQuickNote(noteId: Long) = withContext(Dispatchers.IO) {
        val existing = quickNoteDao.getQuickNoteById(noteId)
        quickNoteDao.deleteQuickNoteById(noteId)
        if (existing != null) {
            settingsRepository.addDeletedTombstone(SyncKeyUtils.quickNoteSyncKey(existing))
        }
        triggerBackgroundAutoSyncIfSignedIn()
    }

    suspend fun saveContact(contact: ContactEntity): Long = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val normalized = contact.copy(
            name = contact.name.trim(),
            roleOrDepartment = contact.roleOrDepartment.trim(),
            phone = contact.phone.trim(),
            email = contact.email.trim(),
            workspace = contact.workspaceEnum.name
        )
        val savedId = database.withTransaction {
            val previous = if (normalized.id != 0L) contactDao.getContactById(normalized.id) else null
            val resolvedId = if (normalized.id == 0L) {
                contactDao.insertContact(normalized.copy(createdAtMillis = now))
            } else {
                contactDao.updateContact(normalized)
                normalized.id
            }
            val persisted = normalized.copy(id = resolvedId)
            syncContactToTasksInTransaction(
                contact = persisted,
                previousContact = previous,
                nowMillis = now
            )
            resolvedId
        }
        onWidgetDataChanged()
        triggerBackgroundAutoSyncIfSignedIn()
        savedId
    }

    suspend fun syncAllContactsToTasks(): Int = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        var syncedCount = 0
        database.withTransaction {
            val allContacts = contactDao.getAllContactsSync()
            allContacts.forEach { contact ->
                syncedCount += syncContactToTasksInTransaction(
                    contact = contact,
                    previousContact = null,
                    nowMillis = now
                )
            }
        }
        if (syncedCount > 0) {
            onWidgetDataChanged()
        }
        syncedCount
    }

    private suspend fun syncContactToTasksInTransaction(
        contact: ContactEntity,
        previousContact: ContactEntity?,
        nowMillis: Long
    ): Int {
        var updatedCount = taskDao.syncTasksByContactId(
            contactId = contact.id,
            assigneeName = contact.name,
            assigneePhone = contact.phone,
            assigneeEmail = contact.email,
            updatedAtMillis = nowMillis
        )

        val candidateNames = listOfNotNull(
            previousContact?.name?.trim()?.takeIf { it.isNotEmpty() },
            contact.name.trim().takeIf { it.isNotEmpty() }
        ).distinctBy { it.lowercase() }
        val candidatePhones = listOfNotNull(
            previousContact?.phone?.trim()?.takeIf { it.isNotEmpty() },
            contact.phone.trim().takeIf { it.isNotEmpty() }
        ).distinct()
        val candidateEmails = listOfNotNull(
            previousContact?.email?.trim()?.takeIf { it.isNotEmpty() },
            contact.email.trim().takeIf { it.isNotEmpty() }
        ).distinctBy { it.lowercase() }

        val workspaceTasks = taskDao.getTasksForWorkspaceSync(contact.workspaceEnum.name)
        workspaceTasks.forEach { task ->
            val linkedId = task.contactId ?: task.assigneeContactId
            if (linkedId == null) {
                val matchesName = task.assigneeName.trim().let { tName ->
                    tName.isNotEmpty() && candidateNames.any { it.equals(tName, ignoreCase = true) }
                }
                val matchesPhone = task.assigneePhone.trim().let { tPhone ->
                    tPhone.isNotEmpty() && candidatePhones.any { it.equals(tPhone, ignoreCase = true) }
                }
                val matchesEmail = task.assigneeEmail.trim().let { tEmail ->
                    tEmail.isNotEmpty() && candidateEmails.any { it.equals(tEmail, ignoreCase = true) }
                }
                if (matchesName || matchesPhone || matchesEmail) {
                    taskDao.updateTask(
                        task.copy(
                            contactId = contact.id,
                            assigneeContactId = contact.id,
                            assigneeName = contact.name,
                            assigneePhone = contact.phone,
                            assigneeEmail = contact.email,
                            updatedAtMillis = nowMillis
                        )
                    )
                    updatedCount++
                }
            }
        }
        return updatedCount
    }

    suspend fun deleteContact(contactId: Long) = withContext(Dispatchers.IO) {
        val existing = contactDao.getContactById(contactId)
        contactDao.deleteContactById(contactId)
        if (existing != null) {
            settingsRepository.addDeletedTombstone(SyncKeyUtils.contactSyncKey(existing))
        }
        triggerBackgroundAutoSyncIfSignedIn()
    }

    suspend fun addCustomDepartment(
        name: String,
        workspace: Workspace = Workspace.HOSPITAL
    ): Boolean = withContext(Dispatchers.IO) {
        val cleaned = name.trim()
        if (cleaned.isEmpty()) return@withContext false
        val existing = departmentDao.getAllDepartmentsSync()
        if (existing.any { it.name.equals(cleaned, ignoreCase = true) && it.workspaceEnum == workspace }) {
            return@withContext false
        }
        val maxSort = existing.filter { it.workspaceEnum == workspace }
            .maxOfOrNull { it.sortOrder } ?: 10
        departmentDao.insertDepartment(
            DepartmentEntity(
                name = cleaned,
                isDefault = false,
                sortOrder = maxSort + 1,
                workspace = workspace.name
            )
        )
        triggerBackgroundAutoSyncIfSignedIn()
        true
    }

    suspend fun deleteCustomDepartment(
        name: String,
        workspace: Workspace = Workspace.HOSPITAL
    ) = withContext(Dispatchers.IO) {
        departmentDao.deleteCustomDepartment(name, workspace.name)
        settingsRepository.addDeletedTombstone(SyncKeyUtils.departmentSyncKey(name, workspace.name))
        triggerBackgroundAutoSyncIfSignedIn()
    }

    suspend fun setPreReminderTiming(timing: PreReminderTiming) = withContext(Dispatchers.IO) {
        settingsRepository.setPreReminderTiming(timing)
        settingsRepository.setSettingsUpdatedAtMillis(System.currentTimeMillis())
        rescheduleAllActiveReminders()
    }

    suspend fun setThemePreference(theme: ThemePreference) = withContext(Dispatchers.IO) {
        settingsRepository.setThemePreference(theme)
        onWidgetDataChanged()
    }

    suspend fun setDefaultCountryCode(code: String) = withContext(Dispatchers.IO) {
        settingsRepository.setDefaultCountryCode(code)
        settingsRepository.setSettingsUpdatedAtMillis(System.currentTimeMillis())
    }

    suspend fun setQuietHoursConfig(config: QuietHoursConfig) = withContext(Dispatchers.IO) {
        settingsRepository.setQuietHoursConfig(config)
    }

    suspend fun setPersonalWorkspaceName(name: String) = withContext(Dispatchers.IO) {
        settingsRepository.setPersonalWorkspaceName(name)
        settingsRepository.setSettingsUpdatedAtMillis(System.currentTimeMillis())
        onWidgetDataChanged()
    }

    suspend fun setWorkspaceAccentColor(workspace: Workspace, argb: Long) = withContext(Dispatchers.IO) {
        settingsRepository.setWorkspaceAccentColor(workspace, argb)
        onWidgetDataChanged()
    }

    suspend fun setUseDynamicWallpaperColors(enabled: Boolean) = withContext(Dispatchers.IO) {
        settingsRepository.setUseDynamicWallpaperColors(enabled)
        onWidgetDataChanged()
    }

    suspend fun setFontScale(scale: Float) = withContext(Dispatchers.IO) {
        settingsRepository.setFontScale(scale)
    }

    suspend fun resetAccentColorsToDefaults() = withContext(Dispatchers.IO) {
        settingsRepository.resetAccentColorsToDefaults()
        onWidgetDataChanged()
    }

    suspend fun setMorningBriefingConfig(config: MorningBriefingConfig) = withContext(Dispatchers.IO) {
        settingsRepository.setMorningBriefingConfig(config)
        reminderScheduler.scheduleMorningBriefing(config)
    }

    suspend fun setHideWidgetTitlesWhenLocked(hide: Boolean) = withContext(Dispatchers.IO) {
        settingsRepository.setHideWidgetTitlesWhenLocked(hide)
        onWidgetDataChanged()
    }

    suspend fun setUserProfile(profile: UserProfile) = withContext(Dispatchers.IO) {
        settingsRepository.setUserProfile(profile)
        triggerBackgroundAutoSyncIfSignedIn()
    }

    suspend fun dismissProfileOnboarding() = withContext(Dispatchers.IO) {
        settingsRepository.setProfileOnboardingCompleted(true)
    }

    suspend fun rescheduleMorningBriefing() = withContext(Dispatchers.IO) {
        val config = settingsRepository.getMorningBriefingConfig()
        reminderScheduler.scheduleMorningBriefing(config)
    }

    fun canScheduleExactAlarms(): Boolean = reminderScheduler.canScheduleExactAlarms()

    fun scheduleTestReminderIn5Seconds() {
        reminderScheduler.scheduleTestReminderIn5Seconds()
    }

    suspend fun rescheduleAllActiveReminders() = withContext(Dispatchers.IO) {
        val preMins = settingsRepository.getPreReminderMinutes()
        val allTasks = taskDao.getAllTasksSync()
        allTasks.forEach { task ->
            if (task.reminderEnabled && task.statusEnum.isOpen && task.dueAtMillis != null) {
                reminderScheduler.scheduleForTask(task, preMins)
            } else {
                reminderScheduler.cancelForTask(task.id)
            }
        }
    }

    suspend fun exportBackupJson(): String = withContext(Dispatchers.IO) {
        val preMins = settingsRepository.getPreReminderMinutes()
        val countryCode = settingsRepository.getDefaultCountryCode()
        val hospitalCounter = settingsRepository.getTicketCounter(Workspace.HOSPITAL)
        val personalCounter = settingsRepository.getTicketCounter(Workspace.PERSONAL)
        val quietHours = settingsRepository.getQuietHoursConfig()
        val appearance = settingsRepository.getAppearanceConfig()
        val themePref = settingsRepository.getThemePreference()
        val morningBriefing = settingsRepository.getMorningBriefingConfig()
        val userProfile = settingsRepository.getUserProfile()

        val departments = departmentDao.getAllDepartmentsSync().map {
            DepartmentBackup(
                name = it.name,
                isDefault = it.isDefault,
                sortOrder = it.sortOrder,
                workspace = it.workspaceEnum.name
            )
        }
        val contacts = contactDao.getAllContactsSync().map {
            ContactBackup(
                id = it.id,
                name = it.name,
                roleOrDepartment = it.roleOrDepartment,
                phone = it.phone,
                email = it.email,
                createdAtMillis = it.createdAtMillis,
                workspace = it.workspaceEnum.name
            )
        }
        val tasks = taskDao.getAllTasksSync().map {
            TaskBackup(
                id = it.id,
                ticketId = it.ticketId,
                title = it.title,
                notes = it.notes,
                ownership = it.ownership,
                department = it.department,
                priority = it.priority,
                status = it.status,
                dueAtMillis = it.dueAtMillis,
                assigneeContactId = it.contactId ?: it.assigneeContactId,
                contactId = it.contactId ?: it.assigneeContactId,
                assigneeName = it.assigneeName,
                assigneePhone = it.assigneePhone,
                assigneeEmail = it.assigneeEmail,
                reminderEnabled = it.reminderEnabled,
                recurrence = it.recurrence,
                photoPaths = it.photoPaths,
                createdAtMillis = it.createdAtMillis,
                updatedAtMillis = it.updatedAtMillis,
                completedAtMillis = it.completedAtMillis,
                workspace = it.workspaceEnum.name
            )
        }
        val notes = noteDao.getAllNotesSync().map {
            FollowUpNoteBackup(
                id = it.id,
                taskId = it.taskId,
                note = it.note,
                createdAtMillis = it.createdAtMillis
            )
        }
        val subtasks = subtaskDao.getAllSubtasksSync().map {
            SubtaskBackup(
                id = it.id,
                taskId = it.taskId,
                title = it.title,
                isCompleted = it.isCompleted,
                sortOrder = it.sortOrder
            )
        }
        val quickNotes = quickNoteDao.getAllQuickNotesSync().map {
            QuickNoteBackup(
                id = it.id,
                workspace = it.workspaceEnum.name,
                title = it.title,
                content = it.content,
                isPinned = it.isPinned,
                createdAt = it.createdAt,
                updatedAt = it.updatedAt
            )
        }

        val payload = DiaryBackupPayload(
            schemaVersion = 5,
            exportedAtMillis = System.currentTimeMillis(),
            preReminderMinutes = preMins,
            defaultCountryCode = countryCode,
            hospitalTicketCounter = hospitalCounter,
            personalTicketCounter = personalCounter,
            quietHoursEnabled = quietHours.enabled,
            quietHoursStartMinute = quietHours.startMinute,
            quietHoursEndMinute = quietHours.endMinute,
            quietHoursOffDays = quietHours.offDays.sorted(),
            quietHoursAllowUrgent = quietHours.allowUrgent,
            personalWorkspaceName = appearance.personalWorkspaceName,
            hospitalAccentColorArgb = appearance.hospitalAccentColorArgb,
            personalAccentColorArgb = appearance.personalAccentColorArgb,
            themePreference = themePref.name,
            useDynamicWallpaperColors = appearance.useDynamicWallpaperColors,
            fontScale = appearance.fontScale,
            morningBriefingEnabled = morningBriefing.enabled,
            morningBriefingMinute = morningBriefing.minuteOfDay,
            userFullName = userProfile.fullName,
            userDesignation = userProfile.designation,
            userOrganization = userProfile.organization,
            userPhone = userProfile.phone,
            userEmail = userProfile.email,
            departments = departments,
            contacts = contacts,
            tasks = tasks,
            followUpNotes = notes,
            subtasks = subtasks,
            quickNotes = quickNotes
        )
        backupSerializer.toJson(payload)
    }

    suspend fun importBackupJson(
        json: String,
        mode: RestoreMode = RestoreMode.REPLACE
    ): Result<RestoreSummary> = withContext(Dispatchers.IO) {
        val payload = backupSerializer.fromJson(json)
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid MedDesk backup file."))

        val replacedOldPhotoPaths = if (mode == RestoreMode.REPLACE) {
            val allOld = taskDao.getAllTasksSync()
            allOld.forEach { reminderScheduler.cancelForTask(it.id) }
            allOld.flatMap { it.photoPathList }
        } else {
            emptyList()
        }

        var importedTasksCount = 0
        var importedContactsCount = 0

        database.withTransaction {
            if (mode == RestoreMode.REPLACE) {
                subtaskDao.deleteAllSubtasks()
                noteDao.deleteAllNotes()
                taskDao.deleteAllTasks()
                contactDao.deleteAllContacts()
                quickNoteDao.deleteAllQuickNotes()
                departmentDao.deleteAllCustomDepartments()
            }

            // Restore/merge departments & categories
            val existingDepts = departmentDao.getAllDepartmentsSync()
            val deptSet = existingDepts.map { "${it.workspaceEnum.name}:${it.name.lowercase()}" }.toMutableSet()
            var maxSort = existingDepts.maxOfOrNull { it.sortOrder } ?: 10

            AppDatabase.DEFAULT_PERSONAL_CATEGORIES.forEachIndexed { idx, category ->
                val key = "${Workspace.PERSONAL.name}:${category.lowercase()}"
                if (deptSet.add(key)) {
                    departmentDao.insertDepartment(
                        DepartmentEntity(
                            name = category,
                            isDefault = true,
                            sortOrder = idx,
                            workspace = Workspace.PERSONAL.name
                        )
                    )
                }
            }

            payload.departments.forEach { dept ->
                val resolvedWorkspace = Workspace.fromString(dept.workspace)
                val key = "${resolvedWorkspace.name}:${dept.name.trim().lowercase()}"
                if (dept.name.isNotBlank() && deptSet.add(key)) {
                    maxSort += 1
                    departmentDao.insertDepartment(
                        DepartmentEntity(
                            name = dept.name.trim(),
                            isDefault = dept.isDefault,
                            sortOrder = if (mode == RestoreMode.REPLACE) dept.sortOrder else maxSort,
                            workspace = resolvedWorkspace.name
                        )
                    )
                }
            }
            payload.tasks.forEach { t ->
                val resolvedWorkspace = Workspace.fromString(t.workspace)
                val key = "${resolvedWorkspace.name}:${t.department.trim().lowercase()}"
                if (t.department.isNotBlank() && deptSet.add(key)) {
                    maxSort += 1
                    departmentDao.insertDepartment(
                        DepartmentEntity(
                            name = t.department.trim(),
                            isDefault = false,
                            sortOrder = maxSort,
                            workspace = resolvedWorkspace.name
                        )
                    )
                }
            }

            // Restore/merge contacts
            val existingContacts = if (mode == RestoreMode.MERGE) contactDao.getAllContactsSync() else emptyList()
            val contactIdMap = mutableMapOf<Long, Long>()

            payload.contacts.forEach { c ->
                val resolvedWorkspace = Workspace.fromString(c.workspace)
                val matchedExisting = existingContacts.firstOrNull { existing ->
                    existing.name.equals(c.name, ignoreCase = true) &&
                        existing.phone == c.phone &&
                        existing.email.equals(c.email, ignoreCase = true) &&
                        existing.workspaceEnum == resolvedWorkspace
                }
                if (matchedExisting != null) {
                    contactIdMap[c.id] = matchedExisting.id
                } else {
                    val newId = contactDao.insertContact(
                        ContactEntity(
                            name = c.name,
                            roleOrDepartment = c.roleOrDepartment,
                            phone = c.phone,
                            email = c.email,
                            createdAtMillis = c.createdAtMillis,
                            workspace = resolvedWorkspace.name
                        )
                    )
                    contactIdMap[c.id] = newId
                    importedContactsCount++
                }
            }

            // Restore/merge tasks
            val existingTasks = if (mode == RestoreMode.MERGE) taskDao.getAllTasksSync() else emptyList()
            val usedTicketIds = existingTasks.map { it.ticketId }.toMutableList()
            val taskIdMap = mutableMapOf<Long, Long>()

            payload.tasks.forEach { t ->
                val resolvedWorkspace = Workspace.fromString(t.workspace)
                val exactMatch = existingTasks.firstOrNull { existing ->
                    existing.ticketId.equals(t.ticketId, ignoreCase = true) &&
                        existing.title == t.title &&
                        existing.createdAtMillis == t.createdAtMillis &&
                        existing.workspaceEnum == resolvedWorkspace
                }
                if (exactMatch != null) {
                    taskIdMap[t.id] = exactMatch.id
                } else {
                    val resolvedTicketId = if (
                        mode == RestoreMode.MERGE &&
                        usedTicketIds.any { it.equals(t.ticketId, ignoreCase = true) }
                    ) {
                        computeNextTicketId(usedTicketIds, resolvedWorkspace)
                    } else {
                        t.ticketId
                    }
                    usedTicketIds.add(resolvedTicketId)

                    val mappedContactId = (t.contactId ?: t.assigneeContactId)?.let { contactIdMap[it] }
                    val newTaskId = taskDao.insertTask(
                        TaskEntity(
                            ticketId = resolvedTicketId,
                            title = t.title,
                            notes = t.notes,
                            ownership = t.ownership,
                            department = t.department,
                            priority = t.priority,
                            status = t.status,
                            dueAtMillis = t.dueAtMillis,
                            assigneeContactId = mappedContactId,
                            contactId = mappedContactId,
                            assigneeName = t.assigneeName,
                            assigneePhone = t.assigneePhone,
                            assigneeEmail = t.assigneeEmail,
                            reminderEnabled = t.reminderEnabled,
                            recurrence = TaskRecurrence.fromString(t.recurrence).name,
                            photoPaths = t.photoPaths,
                            workspace = resolvedWorkspace.name,
                            createdAtMillis = t.createdAtMillis,
                            updatedAtMillis = t.updatedAtMillis,
                            completedAtMillis = t.completedAtMillis
                        )
                    )
                    taskIdMap[t.id] = newTaskId
                    importedTasksCount++
                }
            }

            // Restore/merge follow-up notes mapped to resolved task IDs
            val existingNotes = if (mode == RestoreMode.MERGE) noteDao.getAllNotesSync() else emptyList()
            payload.followUpNotes.forEach { n ->
                val mappedTaskId = taskIdMap[n.taskId]
                if (mappedTaskId != null) {
                    val alreadyExists = existingNotes.any { existing ->
                        existing.taskId == mappedTaskId &&
                            existing.note == n.note &&
                            existing.createdAtMillis == n.createdAtMillis
                    }
                    if (!alreadyExists) {
                        noteDao.insertNote(
                            FollowUpNoteEntity(
                                taskId = mappedTaskId,
                                note = n.note,
                                createdAtMillis = n.createdAtMillis
                            )
                        )
                    }
                }
            }

            // Restore/merge subtasks mapped to resolved task IDs
            val existingSubtasks = if (mode == RestoreMode.MERGE) subtaskDao.getAllSubtasksSync() else emptyList()
            payload.subtasks.forEach { s ->
                val mappedTaskId = taskIdMap[s.taskId]
                if (mappedTaskId != null) {
                    val alreadyExists = existingSubtasks.any { existing ->
                        existing.taskId == mappedTaskId &&
                            existing.title == s.title &&
                            existing.sortOrder == s.sortOrder
                    }
                    if (!alreadyExists) {
                        subtaskDao.insertSubtask(
                            SubtaskEntity(
                                taskId = mappedTaskId,
                                title = s.title,
                                isCompleted = s.isCompleted,
                                sortOrder = s.sortOrder
                            )
                        )
                    }
                }
            }

            // Restore/merge Quick Notes
            val existingQuickNotes = if (mode == RestoreMode.MERGE) quickNoteDao.getAllQuickNotesSync() else emptyList()
            payload.quickNotes.forEach { qn ->
                val resolvedWorkspace = Workspace.fromString(qn.workspace)
                val alreadyExists = existingQuickNotes.any { existing ->
                    existing.workspaceEnum == resolvedWorkspace &&
                        existing.title == qn.title &&
                        existing.content == qn.content &&
                        existing.createdAt == qn.createdAt
                }
                if (!alreadyExists) {
                    quickNoteDao.insertQuickNote(
                        QuickNoteEntity(
                            workspace = resolvedWorkspace.name,
                            title = qn.title,
                            content = qn.content,
                            isPinned = qn.isPinned,
                            createdAt = qn.createdAt,
                            updatedAt = qn.updatedAt
                        )
                    )
                }
            }
        }

        if (mode == RestoreMode.REPLACE) {
            settingsRepository.setPreReminderTiming(
                PreReminderTiming.fromMinutes(payload.preReminderMinutes)
            )
            settingsRepository.setDefaultCountryCode(payload.defaultCountryCode)
            settingsRepository.setTicketCounters(
                hospitalCounter = payload.hospitalTicketCounter,
                personalCounter = payload.personalTicketCounter
            )
            settingsRepository.setQuietHoursConfig(
                QuietHoursConfig(
                    enabled = payload.quietHoursEnabled,
                    startMinute = payload.quietHoursStartMinute,
                    endMinute = payload.quietHoursEndMinute,
                    offDays = payload.quietHoursOffDays.toSet(),
                    allowUrgent = payload.quietHoursAllowUrgent
                )
            )
            settingsRepository.setThemePreference(ThemePreference.fromString(payload.themePreference))
            settingsRepository.setAppearanceConfig(
                AppearanceConfig(
                    personalWorkspaceName = payload.personalWorkspaceName,
                    hospitalAccentColorArgb = payload.hospitalAccentColorArgb,
                    personalAccentColorArgb = payload.personalAccentColorArgb,
                    useDynamicWallpaperColors = payload.useDynamicWallpaperColors,
                    fontScale = AppFontScale.fromScale(payload.fontScale).scale
                )
            )
            val briefingConfig = MorningBriefingConfig(
                enabled = payload.morningBriefingEnabled,
                minuteOfDay = payload.morningBriefingMinute
            )
            settingsRepository.setMorningBriefingConfig(briefingConfig)
            reminderScheduler.scheduleMorningBriefing(briefingConfig)
            val importedProfile = UserProfile(
                fullName = payload.userFullName,
                designation = payload.userDesignation,
                organization = payload.userOrganization,
                phone = payload.userPhone,
                email = payload.userEmail
            )
            if (importedProfile.isConfigured) {
                settingsRepository.setUserProfile(importedProfile)
            }
        } else {
            val allTickets = taskDao.getAllTicketIdsSync()
            val maxHosp = maxNumberForPrefix(allTickets, Workspace.HOSPITAL.ticketPrefix)
            val maxPers = maxNumberForPrefix(allTickets, Workspace.PERSONAL.ticketPrefix)
            settingsRepository.commitTicketNumber(
                Workspace.HOSPITAL,
                maxOf(payload.hospitalTicketCounter, maxHosp)
            )
            settingsRepository.commitTicketNumber(
                Workspace.PERSONAL,
                maxOf(payload.personalTicketCounter, maxPers)
            )
            val existingProfile = settingsRepository.getUserProfile()
            val importedProfile = UserProfile(
                fullName = payload.userFullName,
                designation = payload.userDesignation,
                organization = payload.userOrganization,
                phone = payload.userPhone,
                email = payload.userEmail
            )
            if (!existingProfile.isConfigured && importedProfile.isConfigured) {
                settingsRepository.setUserProfile(importedProfile)
            }
        }
        if (replacedOldPhotoPaths.isNotEmpty()) {
            cleanupUnusedPhotos(replacedOldPhotoPaths)
        }
        rescheduleAllActiveReminders()
        onWidgetDataChanged()

        Result.success(
            RestoreSummary(
                tasksImported = importedTasksCount,
                contactsImported = importedContactsCount,
                mode = mode
            )
        )
    }
}
