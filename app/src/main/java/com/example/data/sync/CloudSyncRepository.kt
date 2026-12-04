package com.example.data.sync

import android.content.Context
import androidx.room.withTransaction
import com.example.data.local.AppDatabase
import com.example.data.local.ContactEntity
import com.example.data.local.DepartmentEntity
import com.example.data.local.FollowUpNoteEntity
import com.example.data.local.QuickNoteEntity
import com.example.data.local.SubtaskEntity
import com.example.data.local.TaskEntity
import com.example.data.model.PreReminderTiming
import com.example.data.model.TaskOwnership
import com.example.data.model.TaskPriority
import com.example.data.model.TaskRecurrence
import com.example.data.model.TaskStatus
import com.example.data.model.Workspace
import com.example.data.preferences.SettingsRepository
import com.example.data.preferences.UserProfile
import com.example.data.remote.FirebaseProvider
import com.example.data.remote.FirestoreErrorHandler
import com.example.data.remote.OperationType
import com.example.notifications.ReminderScheduler
import com.example.util.DateTimeUtils
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

data class CloudSyncResult(
    val pushedCount: Int,
    val pulledCount: Int,
    val syncedAtMillis: Long
)

class CloudSyncRepository(
    private val context: Context,
    private val database: AppDatabase,
    private val settingsRepository: SettingsRepository,
    private val reminderScheduler: ReminderScheduler,
    private val onLocalDataMutated: () -> Unit = {}
) {
    private val taskDao = database.taskDao()
    private val noteDao = database.followUpNoteDao()
    private val contactDao = database.contactDao()
    private val departmentDao = database.departmentDao()
    private val subtaskDao = database.subtaskDao()
    private val quickNoteDao = database.quickNoteDao()

    suspend fun syncNow(): Result<CloudSyncResult> = withContext(Dispatchers.IO) {
        val auth = FirebaseProvider.authOrNull(context)
            ?: return@withContext Result.failure(IllegalStateException("Cloud sync requires Firebase configuration on this build."))
        val firestore = FirebaseProvider.firestoreOrNull(context)
            ?: return@withContext Result.failure(IllegalStateException("Cloud sync requires Firebase configuration on this build."))
        val uid = auth.currentUser?.uid
            ?: return@withContext Result.failure(IllegalStateException("Sign in with Google to sync with cloud."))

        val userDoc = firestore.collection("users").document(uid)
        val serverEstimate = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        var pushedCount = 0
        var pulledCount = 0

        try {
            val tombstones = settingsRepository.getDeletedTombstones()

            val contactsSnap = userDoc.collection("contacts").get().await()
            val deptsSnap = userDoc.collection("departments").get().await()
            val tasksSnap = userDoc.collection("tasks").get().await()
            val notesSnap = userDoc.collection("followUpNotes").get().await()
            val subtasksSnap = userDoc.collection("subtasks").get().await()
            val quickNotesSnap = userDoc.collection("quickNotes").get().await()
            val metaSnap = userDoc.collection("meta").document("profile_settings").get().await()

            val remoteContacts = contactsSnap.documents.associateBy { it.id }
            val remoteDepts = deptsSnap.documents.associateBy { it.id }
            val remoteTasks = tasksSnap.documents.associateBy { it.id }
            val remoteNotes = notesSnap.documents.associateBy { it.id }
            val remoteSubtasks = subtasksSnap.documents.associateBy { it.id }
            val remoteQuickNotes = quickNotesSnap.documents.associateBy { it.id }

            // 1. Sync Contacts (local <-> remote)
            val localContacts = contactDao.getAllContactsSync()
            val localContactByKey = localContacts.associateBy { SyncKeyUtils.contactSyncKey(it) }
            val syncedContactIdByKey = mutableMapOf<String, Long>()
            localContactByKey.forEach { (k, c) -> syncedContactIdByKey[k] = c.id }

            for ((key, local) in localContactByKey) {
                val remoteDoc = remoteContacts[key]
                val remoteUpdated = (remoteDoc?.get("updatedAtMillis") as? Number)?.toLong() ?: -1L
                val remoteDeleted = remoteDoc?.getBoolean("deleted") == true
                val localUpdated = local.createdAtMillis

                if (remoteDoc == null) {
                    pushContact(userDoc, key, local, deleted = false, updatedAtMillis = localUpdated, existingCreatedAt = null)
                    pushedCount++
                } else if (remoteDeleted && remoteUpdated >= localUpdated) {
                    contactDao.deleteContactById(local.id)
                    syncedContactIdByKey.remove(key)
                    pulledCount++
                } else if (localUpdated > remoteUpdated) {
                    pushContact(
                        userDoc,
                        key,
                        local,
                        deleted = false,
                        updatedAtMillis = localUpdated,
                        existingCreatedAt = remoteDoc.getTimestamp("createdAt", serverEstimate)
                    )
                    pushedCount++
                } else if (remoteUpdated > localUpdated) {
                    val merged = ContactEntity(
                        id = local.id,
                        name = remoteDoc.getString("name").orEmpty().ifBlank { local.name },
                        roleOrDepartment = remoteDoc.getString("roleOrDepartment").orEmpty(),
                        phone = remoteDoc.getString("phone").orEmpty(),
                        email = remoteDoc.getString("email").orEmpty(),
                        createdAtMillis = (remoteDoc.get("createdAtMillis") as? Number)?.toLong() ?: local.createdAtMillis,
                        workspace = Workspace.fromString(remoteDoc.getString("workspace")).name
                    )
                    contactDao.updateContact(merged)
                    pulledCount++
                }
            }

            for ((key, remoteDoc) in remoteContacts) {
                if (key !in localContactByKey) {
                    val remoteUpdated = (remoteDoc.get("updatedAtMillis") as? Number)?.toLong() ?: 0L
                    val remoteDeleted = remoteDoc.getBoolean("deleted") == true
                    val tombstoneTs = tombstones[key] ?: -1L
                    if (tombstoneTs >= remoteUpdated && !remoteDeleted) {
                        pushTombstoneContact(userDoc, key, remoteDoc, tombstoneTs)
                        pushedCount++
                    } else if (!remoteDeleted) {
                        val name = remoteDoc.getString("name").orEmpty().trim()
                        if (name.isNotEmpty()) {
                            val newId = contactDao.insertContact(
                                ContactEntity(
                                    name = name,
                                    roleOrDepartment = remoteDoc.getString("roleOrDepartment").orEmpty(),
                                    phone = remoteDoc.getString("phone").orEmpty(),
                                    email = remoteDoc.getString("email").orEmpty(),
                                    createdAtMillis = (remoteDoc.get("createdAtMillis") as? Number)?.toLong()
                                        ?: System.currentTimeMillis(),
                                    workspace = Workspace.fromString(remoteDoc.getString("workspace")).name
                                )
                            )
                            syncedContactIdByKey[key] = newId
                            pulledCount++
                        }
                    }
                }
            }

            // Push tombstones for deleted contacts absent remotely or older remotely
            for ((key, deletedAt) in tombstones) {
                if (key.startsWith("contact_")) {
                    val remoteDoc = remoteContacts[key]
                    val remoteUpdated = (remoteDoc?.get("updatedAtMillis") as? Number)?.toLong() ?: -1L
                    val remoteDeleted = remoteDoc?.getBoolean("deleted") == true
                    if (remoteDoc != null && !remoteDeleted && deletedAt > remoteUpdated) {
                        pushTombstoneContact(userDoc, key, remoteDoc, deletedAt)
                        pushedCount++
                    }
                }
            }

            // 2. Sync Departments
            val localDepts = departmentDao.getAllDepartmentsSync()
            val localDeptByKey = localDepts.associateBy { SyncKeyUtils.departmentSyncKey(it) }
            val nowMillis = System.currentTimeMillis()
            for ((key, local) in localDeptByKey) {
                val remoteDoc = remoteDepts[key]
                val remoteUpdated = (remoteDoc?.get("updatedAtMillis") as? Number)?.toLong() ?: -1L
                val remoteDeleted = remoteDoc?.getBoolean("deleted") == true
                if (remoteDoc == null) {
                    pushDepartment(userDoc, key, local, deleted = false, updatedAtMillis = nowMillis, existingCreatedAt = null)
                    pushedCount++
                } else if (remoteDeleted && !local.isDefault && remoteUpdated > nowMillis - 86_400_000L * 365L) {
                    // Only delete custom departments if explicitly marked deleted remotely
                    val tombstoneTs = tombstones[key] ?: 0L
                    if (remoteUpdated >= tombstoneTs) {
                        departmentDao.deleteCustomDepartment(local.name, local.workspaceEnum.name)
                        pulledCount++
                    }
                }
            }
            for ((key, remoteDoc) in remoteDepts) {
                if (key !in localDeptByKey) {
                    val remoteUpdated = (remoteDoc.get("updatedAtMillis") as? Number)?.toLong() ?: 0L
                    val remoteDeleted = remoteDoc.getBoolean("deleted") == true
                    val tombstoneTs = tombstones[key] ?: -1L
                    if (tombstoneTs >= remoteUpdated && !remoteDeleted) {
                        pushTombstoneDepartment(userDoc, key, remoteDoc, tombstoneTs)
                        pushedCount++
                    } else if (!remoteDeleted) {
                        val name = remoteDoc.getString("name").orEmpty().trim()
                        if (name.isNotEmpty()) {
                            departmentDao.insertDepartment(
                                DepartmentEntity(
                                    name = name,
                                    isDefault = remoteDoc.getBoolean("isDefault") == true,
                                    sortOrder = (remoteDoc.get("sortOrder") as? Number)?.toInt() ?: 10,
                                    workspace = Workspace.fromString(remoteDoc.getString("workspace")).name
                                )
                            )
                            pulledCount++
                        }
                    }
                }
            }

            // 3. Sync Tasks (Last-Updated Timestamp Conflict Resolution)
            val contactKeyByLocalId = syncedContactIdByKey.entries.associate { (k, v) -> v to k }
            val localTasks = taskDao.getAllTasksSync()
            val localTaskByKey = localTasks.associateBy { SyncKeyUtils.taskSyncKey(it) }
            val taskIdBySyncKey = mutableMapOf<String, Long>()
            localTaskByKey.forEach { (k, t) -> taskIdBySyncKey[k] = t.id }

            for ((key, local) in localTaskByKey) {
                val remoteDoc = remoteTasks[key]
                val remoteUpdated = (remoteDoc?.get("updatedAtMillis") as? Number)?.toLong() ?: -1L
                val remoteDeleted = remoteDoc?.getBoolean("deleted") == true
                val contactKey = (local.contactId ?: local.assigneeContactId)?.let { contactKeyByLocalId[it] }.orEmpty()

                if (remoteDoc == null) {
                    pushTask(userDoc, key, local, contactKey, deleted = false, updatedAtMillis = local.updatedAtMillis, existingCreatedAt = null)
                    pushedCount++
                } else if (remoteDeleted && remoteUpdated >= local.updatedAtMillis) {
                    reminderScheduler.cancelForTask(local.id)
                    taskDao.deleteTaskById(local.id)
                    taskIdBySyncKey.remove(key)
                    pulledCount++
                } else if (local.updatedAtMillis > remoteUpdated) {
                    pushTask(
                        userDoc,
                        key,
                        local,
                        contactKey,
                        deleted = false,
                        updatedAtMillis = local.updatedAtMillis,
                        existingCreatedAt = remoteDoc.getTimestamp("createdAt", serverEstimate)
                    )
                    pushedCount++
                } else if (remoteUpdated > local.updatedAtMillis) {
                    val mappedContactId = remoteDoc.getString("contactSyncKey")?.takeIf { it.isNotBlank() }?.let { syncedContactIdByKey[it] }
                        ?: local.contactId
                    val remotePhotoPaths = remoteDoc.getString("photoPaths").orEmpty()
                    val resolvedPhotoPaths = if (local.photoPaths.isNotBlank()) local.photoPaths else remotePhotoPaths
                    val updatedTask = TaskEntity(
                        id = local.id,
                        ticketId = remoteDoc.getString("ticketId").orEmpty().ifBlank { local.ticketId },
                        title = remoteDoc.getString("title").orEmpty().ifBlank { local.title },
                        notes = remoteDoc.getString("notes").orEmpty(),
                        ownership = TaskOwnership.fromString(remoteDoc.getString("ownership").orEmpty()).name,
                        department = remoteDoc.getString("department").orEmpty().ifBlank { local.department },
                        priority = TaskPriority.fromString(remoteDoc.getString("priority").orEmpty()).name,
                        status = TaskStatus.fromString(remoteDoc.getString("status").orEmpty()).name,
                        dueAtMillis = (remoteDoc.get("dueAtMillis") as? Number)?.toLong()?.let {
                            DateTimeUtils.normalizeToMinuteMillis(it)
                        },
                        assigneeContactId = mappedContactId,
                        contactId = mappedContactId,
                        assigneeName = remoteDoc.getString("assigneeName").orEmpty(),
                        assigneePhone = remoteDoc.getString("assigneePhone").orEmpty(),
                        assigneeEmail = remoteDoc.getString("assigneeEmail").orEmpty(),
                        reminderEnabled = remoteDoc.getBoolean("reminderEnabled") == true,
                        createdAtMillis = local.createdAtMillis,
                        updatedAtMillis = remoteUpdated,
                        completedAtMillis = (remoteDoc.get("completedAtMillis") as? Number)?.toLong(),
                        recurrence = TaskRecurrence.fromString(remoteDoc.getString("recurrence")).name,
                        photoPaths = resolvedPhotoPaths,
                        workspace = Workspace.fromString(remoteDoc.getString("workspace")).name
                    )
                    taskDao.updateTask(updatedTask)
                    pulledCount++
                }
            }

            val existingTicketIds = taskDao.getAllTicketIdsSync().toMutableSet()
            for ((key, remoteDoc) in remoteTasks) {
                if (key !in localTaskByKey) {
                    val remoteUpdated = (remoteDoc.get("updatedAtMillis") as? Number)?.toLong() ?: 0L
                    val remoteDeleted = remoteDoc.getBoolean("deleted") == true
                    val tombstoneTs = tombstones[key] ?: -1L
                    if (tombstoneTs >= remoteUpdated && !remoteDeleted) {
                        pushTombstoneTask(userDoc, key, remoteDoc, tombstoneTs)
                        pushedCount++
                    } else if (!remoteDeleted) {
                        val title = remoteDoc.getString("title").orEmpty().trim()
                        if (title.isNotEmpty()) {
                            val ws = Workspace.fromString(remoteDoc.getString("workspace"))
                            val rawTicket = remoteDoc.getString("ticketId").orEmpty().ifBlank {
                                "${ws.ticketPrefix}-101"
                            }
                            val resolvedTicket = if (rawTicket in existingTicketIds) {
                                val nextNum = settingsRepository.peekNextTicketNumber(ws, 100)
                                settingsRepository.commitTicketNumber(ws, nextNum)
                                "${ws.ticketPrefix}-$nextNum"
                            } else {
                                rawTicket
                            }
                            existingTicketIds.add(resolvedTicket)
                            val mappedContactId = remoteDoc.getString("contactSyncKey")
                                ?.takeIf { it.isNotBlank() }
                                ?.let { syncedContactIdByKey[it] }
                            val newTaskId = taskDao.insertTask(
                                TaskEntity(
                                    ticketId = resolvedTicket,
                                    title = title,
                                    notes = remoteDoc.getString("notes").orEmpty(),
                                    ownership = TaskOwnership.fromString(remoteDoc.getString("ownership").orEmpty()).name,
                                    department = remoteDoc.getString("department").orEmpty().ifBlank {
                                        if (ws == Workspace.PERSONAL) "Home" else "ICU"
                                    },
                                    priority = TaskPriority.fromString(remoteDoc.getString("priority").orEmpty()).name,
                                    status = TaskStatus.fromString(remoteDoc.getString("status").orEmpty()).name,
                                    dueAtMillis = (remoteDoc.get("dueAtMillis") as? Number)?.toLong()?.let {
                                        DateTimeUtils.normalizeToMinuteMillis(it)
                                    },
                                    assigneeContactId = mappedContactId,
                                    contactId = mappedContactId,
                                    assigneeName = remoteDoc.getString("assigneeName").orEmpty(),
                                    assigneePhone = remoteDoc.getString("assigneePhone").orEmpty(),
                                    assigneeEmail = remoteDoc.getString("assigneeEmail").orEmpty(),
                                    reminderEnabled = remoteDoc.getBoolean("reminderEnabled") == true,
                                    createdAtMillis = (remoteDoc.get("createdAtMillis") as? Number)?.toLong() ?: nowMillis,
                                    updatedAtMillis = remoteUpdated,
                                    completedAtMillis = (remoteDoc.get("completedAtMillis") as? Number)?.toLong(),
                                    recurrence = TaskRecurrence.fromString(remoteDoc.getString("recurrence")).name,
                                    photoPaths = remoteDoc.getString("photoPaths").orEmpty(),
                                    workspace = ws.name
                                )
                            )
                            taskIdBySyncKey[key] = newTaskId
                            pulledCount++
                        }
                    }
                }
            }

            for ((key, deletedAt) in tombstones) {
                if (key.startsWith("task_")) {
                    val remoteDoc = remoteTasks[key]
                    val remoteUpdated = (remoteDoc?.get("updatedAtMillis") as? Number)?.toLong() ?: -1L
                    val remoteDeleted = remoteDoc?.getBoolean("deleted") == true
                    if (remoteDoc != null && !remoteDeleted && deletedAt > remoteUpdated) {
                        pushTombstoneTask(userDoc, key, remoteDoc, deletedAt)
                        pushedCount++
                    }
                }
            }

            // 4. Sync Follow-Up Notes
            val taskSyncKeyByLocalId = taskIdBySyncKey.entries.associate { (k, v) -> v to k }
            val localNotes = noteDao.getAllNotesSync()
            val localNoteByKey = localNotes.mapNotNull { n ->
                val taskKey = taskSyncKeyByLocalId[n.taskId] ?: return@mapNotNull null
                SyncKeyUtils.followUpNoteSyncKey(taskKey, n) to (n to taskKey)
            }.toMap()

            for ((key, pair) in localNoteByKey) {
                val (local, taskKey) = pair
                if (key !in remoteNotes) {
                    pushFollowUpNote(userDoc, key, taskKey, local)
                    pushedCount++
                }
            }
            for ((key, remoteDoc) in remoteNotes) {
                if (key !in localNoteByKey && remoteDoc.getBoolean("deleted") != true) {
                    val taskKey = remoteDoc.getString("taskSyncKey").orEmpty()
                    val localTaskId = taskIdBySyncKey[taskKey]
                    val noteText = remoteDoc.getString("note").orEmpty().trim()
                    if (localTaskId != null && noteText.isNotEmpty()) {
                        noteDao.insertNote(
                            FollowUpNoteEntity(
                                taskId = localTaskId,
                                note = noteText,
                                createdAtMillis = (remoteDoc.get("createdAtMillis") as? Number)?.toLong() ?: nowMillis
                            )
                        )
                        pulledCount++
                    }
                }
            }

            // 5. Sync Subtasks
            val localSubtasks = subtaskDao.getAllSubtasksSync()
            val localSubtaskByKey = localSubtasks.mapNotNull { sub ->
                val taskKey = taskSyncKeyByLocalId[sub.taskId] ?: return@mapNotNull null
                SyncKeyUtils.subtaskSyncKey(taskKey, sub) to (sub to taskKey)
            }.toMap()

            for ((key, pair) in localSubtaskByKey) {
                val (local, taskKey) = pair
                val remoteDoc = remoteSubtasks[key]
                val remoteCompleted = remoteDoc?.getBoolean("isCompleted") == true
                if (remoteDoc == null) {
                    pushSubtask(userDoc, key, taskKey, local, nowMillis, null)
                    pushedCount++
                } else if (remoteCompleted != local.isCompleted) {
                    val remoteUpdated = (remoteDoc.get("updatedAtMillis") as? Number)?.toLong() ?: 0L
                    val parentUpdated = taskDao.getTaskById(local.taskId)?.updatedAtMillis ?: 0L
                    if (parentUpdated > remoteUpdated) {
                        pushSubtask(
                            userDoc,
                            key,
                            taskKey,
                            local,
                            parentUpdated,
                            remoteDoc.getTimestamp("createdAt", serverEstimate)
                        )
                        pushedCount++
                    } else {
                        subtaskDao.setSubtaskCompleted(local.id, remoteCompleted)
                        pulledCount++
                    }
                }
            }
            for ((key, remoteDoc) in remoteSubtasks) {
                if (key !in localSubtaskByKey && remoteDoc.getBoolean("deleted") != true) {
                    val taskKey = remoteDoc.getString("taskSyncKey").orEmpty()
                    val localTaskId = taskIdBySyncKey[taskKey]
                    val title = remoteDoc.getString("title").orEmpty().trim()
                    if (localTaskId != null && title.isNotEmpty()) {
                        subtaskDao.insertSubtask(
                            SubtaskEntity(
                                taskId = localTaskId,
                                title = title,
                                isCompleted = remoteDoc.getBoolean("isCompleted") == true,
                                sortOrder = (remoteDoc.get("sortOrder") as? Number)?.toInt() ?: 0
                            )
                        )
                        pulledCount++
                    }
                }
            }

            // 6. Sync Quick Notes
            val localQuickNotes = quickNoteDao.getAllQuickNotesSync()
            val localQuickNoteByKey = localQuickNotes.associateBy { SyncKeyUtils.quickNoteSyncKey(it) }
            for ((key, local) in localQuickNoteByKey) {
                val remoteDoc = remoteQuickNotes[key]
                val remoteUpdated = (remoteDoc?.get("updatedAtMillis") as? Number)?.toLong() ?: -1L
                val remoteDeleted = remoteDoc?.getBoolean("deleted") == true
                if (remoteDoc == null) {
                    pushQuickNote(userDoc, key, local, false, local.updatedAt, null)
                    pushedCount++
                } else if (remoteDeleted && remoteUpdated >= local.updatedAt) {
                    quickNoteDao.deleteQuickNoteById(local.id)
                    pulledCount++
                } else if (local.updatedAt > remoteUpdated) {
                    pushQuickNote(
                        userDoc,
                        key,
                        local,
                        false,
                        local.updatedAt,
                        remoteDoc.getTimestamp("createdAt", serverEstimate)
                    )
                    pushedCount++
                } else if (remoteUpdated > local.updatedAt) {
                    quickNoteDao.updateQuickNote(
                        local.copy(
                            workspace = Workspace.fromString(remoteDoc.getString("workspace")).name,
                            title = remoteDoc.getString("title").orEmpty(),
                            content = remoteDoc.getString("content").orEmpty(),
                            isPinned = remoteDoc.getBoolean("isPinned") == true,
                            updatedAt = remoteUpdated
                        )
                    )
                    pulledCount++
                }
            }
            for ((key, remoteDoc) in remoteQuickNotes) {
                if (key !in localQuickNoteByKey) {
                    val remoteUpdated = (remoteDoc.get("updatedAtMillis") as? Number)?.toLong() ?: 0L
                    val remoteDeleted = remoteDoc.getBoolean("deleted") == true
                    val tombstoneTs = tombstones[key] ?: -1L
                    if (tombstoneTs >= remoteUpdated && !remoteDeleted) {
                        pushTombstoneQuickNote(userDoc, key, remoteDoc, tombstoneTs)
                        pushedCount++
                    } else if (!remoteDeleted) {
                        quickNoteDao.insertQuickNote(
                            QuickNoteEntity(
                                workspace = Workspace.fromString(remoteDoc.getString("workspace")).name,
                                title = remoteDoc.getString("title").orEmpty(),
                                content = remoteDoc.getString("content").orEmpty(),
                                isPinned = remoteDoc.getBoolean("isPinned") == true,
                                createdAt = (remoteDoc.get("createdAtMillis") as? Number)?.toLong() ?: nowMillis,
                                updatedAt = remoteUpdated
                            )
                        )
                        pulledCount++
                    }
                }
            }
            for ((key, deletedAt) in tombstones) {
                if (key.startsWith("qnote_")) {
                    val remoteDoc = remoteQuickNotes[key]
                    val remoteUpdated = (remoteDoc?.get("updatedAtMillis") as? Number)?.toLong() ?: -1L
                    val remoteDeleted = remoteDoc?.getBoolean("deleted") == true
                    if (remoteDoc != null && !remoteDeleted && deletedAt > remoteUpdated) {
                        pushTombstoneQuickNote(userDoc, key, remoteDoc, deletedAt)
                        pushedCount++
                    }
                }
            }

            // 7. Sync User Profile & Workspace Meta Settings
            val localMetaUpdated = settingsRepository.getSettingsUpdatedAtMillis()
            val remoteMetaUpdated = (metaSnap.get("updatedAtMillis") as? Number)?.toLong() ?: -1L
            val localProfile = settingsRepository.getUserProfile()
            val localAppearance = settingsRepository.getAppearanceConfig()
            val localHospCounter = settingsRepository.getTicketCounter(Workspace.HOSPITAL)
            val localPersCounter = settingsRepository.getTicketCounter(Workspace.PERSONAL)
            val localPreReminder = settingsRepository.getPreReminderMinutes()
            val localCountry = settingsRepository.getDefaultCountryCode()

            if (!metaSnap.exists() || localMetaUpdated > remoteMetaUpdated) {
                val metaMap = hashMapOf<String, Any>(
                    "userFullName" to localProfile.fullName.take(200),
                    "userDesignation" to localProfile.designation.take(200),
                    "userOrganization" to localProfile.organization.take(200),
                    "userPhone" to localProfile.phone.take(60),
                    "userEmail" to localProfile.email.take(200),
                    "personalWorkspaceName" to localAppearance.personalWorkspaceName.ifBlank { "MyDesk" }.take(80),
                    "hospitalTicketCounter" to maxOf(localHospCounter, (metaSnap.get("hospitalTicketCounter") as? Number)?.toInt() ?: 100, 100),
                    "personalTicketCounter" to maxOf(localPersCounter, (metaSnap.get("personalTicketCounter") as? Number)?.toInt() ?: 100, 100),
                    "preReminderMinutes" to localPreReminder.coerceAtLeast(0),
                    "defaultCountryCode" to localCountry.ifBlank { "+91" }.take(10),
                    "updatedAtMillis" to maxOf(localMetaUpdated, nowMillis),
                    "createdAt" to (metaSnap.getTimestamp("createdAt", serverEstimate) ?: FieldValue.serverTimestamp()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                userDoc.collection("meta").document("profile_settings").set(metaMap).await()
                pushedCount++
            } else if (remoteMetaUpdated > localMetaUpdated) {
                val remoteProfile = UserProfile(
                    fullName = metaSnap.getString("userFullName").orEmpty(),
                    designation = metaSnap.getString("userDesignation").orEmpty(),
                    organization = metaSnap.getString("userOrganization").orEmpty(),
                    phone = metaSnap.getString("userPhone").orEmpty(),
                    email = metaSnap.getString("userEmail").orEmpty()
                )
                if (remoteProfile.isConfigured) {
                    settingsRepository.setUserProfile(remoteProfile)
                }
                metaSnap.getString("personalWorkspaceName")?.takeIf { it.isNotBlank() }?.let {
                    settingsRepository.setPersonalWorkspaceName(it)
                }
                val rHosp = (metaSnap.get("hospitalTicketCounter") as? Number)?.toInt() ?: 100
                val rPers = (metaSnap.get("personalTicketCounter") as? Number)?.toInt() ?: 100
                settingsRepository.setTicketCounters(
                    maxOf(localHospCounter, rHosp),
                    maxOf(localPersCounter, rPers)
                )
                (metaSnap.get("preReminderMinutes") as? Number)?.toInt()?.let { mins ->
                    settingsRepository.setPreReminderTiming(PreReminderTiming.fromMinutes(mins))
                }
                metaSnap.getString("defaultCountryCode")?.takeIf { it.isNotBlank() }?.let {
                    settingsRepository.setDefaultCountryCode(it)
                }
                settingsRepository.setSettingsUpdatedAtMillis(remoteMetaUpdated)
                pulledCount++
            }

            if (pulledCount > 0) {
                database.withTransaction { }
                val preMins = settingsRepository.getPreReminderMinutes()
                taskDao.getAllTasksSync().forEach { task ->
                    if (task.reminderEnabled && task.statusEnum.isOpen && task.dueAtMillis != null) {
                        reminderScheduler.scheduleForTask(task, preMins)
                    } else {
                        reminderScheduler.cancelForTask(task.id)
                    }
                }
                onLocalDataMutated()
            }

            val completedAt = System.currentTimeMillis()
            val summaryMsg = "Synced ($pushedCount pushed, $pulledCount pulled)"
            settingsRepository.recordCloudSyncStatus(completedAt, summaryMsg)
            Result.success(CloudSyncResult(pushedCount = pushedCount, pulledCount = pulledCount, syncedAtMillis = completedAt))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, "users/$uid", auth)
            settingsRepository.recordCloudSyncStatus(
                System.currentTimeMillis(),
                "Sync failed: ${e.message ?: "Offline or permission error"}"
            )
            Result.failure(e)
        }
    }

    private suspend fun pushTask(
        userDoc: com.google.firebase.firestore.DocumentReference,
        syncKey: String,
        task: TaskEntity,
        contactSyncKey: String,
        deleted: Boolean,
        updatedAtMillis: Long,
        existingCreatedAt: Timestamp?
    ) {
        val data = hashMapOf<String, Any?>(
            "syncKey" to syncKey.take(140),
            "ticketId" to task.ticketId.ifBlank { "MED-101" }.take(40),
            "title" to task.title.ifBlank { "Untitled Task" }.take(500),
            "notes" to task.notes.take(10000),
            "ownership" to task.ownershipEnum.name,
            "department" to task.department.ifBlank { "General" }.take(100),
            "priority" to task.priorityEnum.name,
            "status" to task.statusEnum.name,
            "dueAtMillis" to task.dueAtMillis,
            "assigneeName" to task.assigneeName.take(200),
            "assigneePhone" to task.assigneePhone.take(60),
            "assigneeEmail" to task.assigneeEmail.take(200),
            "contactSyncKey" to contactSyncKey.take(140),
            "reminderEnabled" to task.reminderEnabled,
            "recurrence" to task.recurrenceEnum.name,
            "photoPaths" to task.photoPaths.take(10000),
            "workspace" to task.workspaceEnum.name,
            "createdAtMillis" to task.createdAtMillis,
            "updatedAtMillis" to updatedAtMillis,
            "completedAtMillis" to task.completedAtMillis,
            "deleted" to deleted,
            "createdAt" to (existingCreatedAt ?: FieldValue.serverTimestamp()),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        userDoc.collection("tasks").document(syncKey).set(data).await()
    }

    private suspend fun pushTombstoneTask(
        userDoc: com.google.firebase.firestore.DocumentReference,
        syncKey: String,
        remoteDoc: DocumentSnapshot,
        deletedAtMillis: Long
    ) {
        val data = hashMapOf<String, Any?>(
            "syncKey" to syncKey.take(140),
            "ticketId" to remoteDoc.getString("ticketId").orEmpty().ifBlank { "MED-101" }.take(40),
            "title" to remoteDoc.getString("title").orEmpty().ifBlank { "Deleted Task" }.take(500),
            "notes" to "",
            "ownership" to TaskOwnership.fromString(remoteDoc.getString("ownership").orEmpty()).name,
            "department" to remoteDoc.getString("department").orEmpty().ifBlank { "ICU" }.take(100),
            "priority" to TaskPriority.fromString(remoteDoc.getString("priority").orEmpty()).name,
            "status" to TaskStatus.fromString(remoteDoc.getString("status").orEmpty()).name,
            "dueAtMillis" to null,
            "assigneeName" to "",
            "assigneePhone" to "",
            "assigneeEmail" to "",
            "contactSyncKey" to "",
            "reminderEnabled" to false,
            "recurrence" to TaskRecurrence.NONE.name,
            "photoPaths" to "",
            "workspace" to Workspace.fromString(remoteDoc.getString("workspace")).name,
            "createdAtMillis" to ((remoteDoc.get("createdAtMillis") as? Number)?.toLong() ?: deletedAtMillis),
            "updatedAtMillis" to deletedAtMillis,
            "completedAtMillis" to null,
            "deleted" to true,
            "createdAt" to (remoteDoc.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        userDoc.collection("tasks").document(syncKey).set(data).await()
    }

    private suspend fun pushContact(
        userDoc: com.google.firebase.firestore.DocumentReference,
        syncKey: String,
        contact: ContactEntity,
        deleted: Boolean,
        updatedAtMillis: Long,
        existingCreatedAt: Timestamp?
    ) {
        val data = hashMapOf<String, Any>(
            "syncKey" to syncKey.take(140),
            "name" to contact.name.ifBlank { "Contact" }.take(200),
            "roleOrDepartment" to contact.roleOrDepartment.take(200),
            "phone" to contact.phone.take(60),
            "email" to contact.email.take(200),
            "workspace" to contact.workspaceEnum.name,
            "createdAtMillis" to contact.createdAtMillis,
            "updatedAtMillis" to updatedAtMillis,
            "deleted" to deleted,
            "createdAt" to (existingCreatedAt ?: FieldValue.serverTimestamp()),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        userDoc.collection("contacts").document(syncKey).set(data).await()
    }

    private suspend fun pushTombstoneContact(
        userDoc: com.google.firebase.firestore.DocumentReference,
        syncKey: String,
        remoteDoc: DocumentSnapshot,
        deletedAtMillis: Long
    ) {
        val data = hashMapOf<String, Any>(
            "syncKey" to syncKey.take(140),
            "name" to remoteDoc.getString("name").orEmpty().ifBlank { "Deleted Contact" }.take(200),
            "roleOrDepartment" to "",
            "phone" to "",
            "email" to "",
            "workspace" to Workspace.fromString(remoteDoc.getString("workspace")).name,
            "createdAtMillis" to ((remoteDoc.get("createdAtMillis") as? Number)?.toLong() ?: deletedAtMillis),
            "updatedAtMillis" to deletedAtMillis,
            "deleted" to true,
            "createdAt" to (remoteDoc.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        userDoc.collection("contacts").document(syncKey).set(data).await()
    }

    private suspend fun pushDepartment(
        userDoc: com.google.firebase.firestore.DocumentReference,
        syncKey: String,
        dept: DepartmentEntity,
        deleted: Boolean,
        updatedAtMillis: Long,
        existingCreatedAt: Timestamp?
    ) {
        val data = hashMapOf<String, Any>(
            "syncKey" to syncKey.take(140),
            "name" to dept.name.ifBlank { "General" }.take(100),
            "isDefault" to dept.isDefault,
            "sortOrder" to dept.sortOrder,
            "workspace" to dept.workspaceEnum.name,
            "updatedAtMillis" to updatedAtMillis,
            "deleted" to deleted,
            "createdAt" to (existingCreatedAt ?: FieldValue.serverTimestamp()),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        userDoc.collection("departments").document(syncKey).set(data).await()
    }

    private suspend fun pushTombstoneDepartment(
        userDoc: com.google.firebase.firestore.DocumentReference,
        syncKey: String,
        remoteDoc: DocumentSnapshot,
        deletedAtMillis: Long
    ) {
        val data = hashMapOf<String, Any>(
            "syncKey" to syncKey.take(140),
            "name" to remoteDoc.getString("name").orEmpty().ifBlank { "Deleted" }.take(100),
            "isDefault" to false,
            "sortOrder" to ((remoteDoc.get("sortOrder") as? Number)?.toInt() ?: 10),
            "workspace" to Workspace.fromString(remoteDoc.getString("workspace")).name,
            "updatedAtMillis" to deletedAtMillis,
            "deleted" to true,
            "createdAt" to (remoteDoc.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        userDoc.collection("departments").document(syncKey).set(data).await()
    }

    private suspend fun pushFollowUpNote(
        userDoc: com.google.firebase.firestore.DocumentReference,
        syncKey: String,
        taskSyncKey: String,
        note: FollowUpNoteEntity
    ) {
        val data = hashMapOf<String, Any>(
            "syncKey" to syncKey.take(140),
            "taskSyncKey" to taskSyncKey.take(140),
            "note" to note.note.ifBlank { "-" }.take(10000),
            "createdAtMillis" to note.createdAtMillis,
            "updatedAtMillis" to note.createdAtMillis,
            "deleted" to false,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        userDoc.collection("followUpNotes").document(syncKey).set(data).await()
    }

    private suspend fun pushSubtask(
        userDoc: com.google.firebase.firestore.DocumentReference,
        syncKey: String,
        taskSyncKey: String,
        subtask: SubtaskEntity,
        updatedAtMillis: Long,
        existingCreatedAt: Timestamp?
    ) {
        val data = hashMapOf<String, Any>(
            "syncKey" to syncKey.take(140),
            "taskSyncKey" to taskSyncKey.take(140),
            "title" to subtask.title.ifBlank { "Checklist item" }.take(500),
            "isCompleted" to subtask.isCompleted,
            "sortOrder" to subtask.sortOrder,
            "updatedAtMillis" to updatedAtMillis,
            "deleted" to false,
            "createdAt" to (existingCreatedAt ?: FieldValue.serverTimestamp()),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        userDoc.collection("subtasks").document(syncKey).set(data).await()
    }

    private suspend fun pushQuickNote(
        userDoc: com.google.firebase.firestore.DocumentReference,
        syncKey: String,
        note: QuickNoteEntity,
        deleted: Boolean,
        updatedAtMillis: Long,
        existingCreatedAt: Timestamp?
    ) {
        val data = hashMapOf<String, Any>(
            "syncKey" to syncKey.take(140),
            "workspace" to note.workspaceEnum.name,
            "title" to note.title.take(500),
            "content" to note.content.take(20000),
            "isPinned" to note.isPinned,
            "createdAtMillis" to note.createdAt,
            "updatedAtMillis" to updatedAtMillis,
            "deleted" to deleted,
            "createdAt" to (existingCreatedAt ?: FieldValue.serverTimestamp()),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        userDoc.collection("quickNotes").document(syncKey).set(data).await()
    }

    private suspend fun pushTombstoneQuickNote(
        userDoc: com.google.firebase.firestore.DocumentReference,
        syncKey: String,
        remoteDoc: DocumentSnapshot,
        deletedAtMillis: Long
    ) {
        val data = hashMapOf<String, Any>(
            "syncKey" to syncKey.take(140),
            "workspace" to Workspace.fromString(remoteDoc.getString("workspace")).name,
            "title" to "",
            "content" to "",
            "isPinned" to false,
            "createdAtMillis" to ((remoteDoc.get("createdAtMillis") as? Number)?.toLong() ?: deletedAtMillis),
            "updatedAtMillis" to deletedAtMillis,
            "deleted" to true,
            "createdAt" to (remoteDoc.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        userDoc.collection("quickNotes").document(syncKey).set(data).await()
    }
}
