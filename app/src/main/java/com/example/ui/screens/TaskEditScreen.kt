package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.local.ContactEntity
import com.example.data.local.DepartmentEntity
import com.example.data.local.TaskEntity
import com.example.data.model.PreReminderTiming
import com.example.data.model.TaskOwnership
import com.example.data.model.TaskPriority
import com.example.data.model.TaskRecurrence
import com.example.data.model.TaskStatus
import com.example.data.model.Workspace
import com.example.ui.components.PhotoAttachmentList
import com.example.ui.components.PhotoZoomViewerDialog
import com.example.ui.components.PriorityBadge
import com.example.ui.components.TicketBadge
import com.example.ui.components.WorkspaceBadge
import com.example.util.DateTimeUtils
import com.example.util.PhotoAttachment
import com.example.util.PhotoAttachmentUtils
import kotlinx.coroutines.launch
import java.io.File
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskEditScreen(
    existingTaskId: Long?,
    activeWorkspace: Workspace,
    loadTask: suspend (Long) -> TaskEntity?,
    generateTicketId: suspend (Workspace) -> String,
    allDepartments: List<DepartmentEntity>,
    allContacts: List<ContactEntity>,
    preReminderTiming: PreReminderTiming,
    onAddCustomDepartment: (String, Workspace, (Boolean) -> Unit) -> Unit,
    onSaveTask: (TaskEntity, () -> Unit) -> Unit,
    onBack: () -> Unit,
    initialPrefillTitle: String? = null,
    initialPrefillNotes: String? = null,
    sourceNoteId: Long? = null,
    onDeleteOriginalNote: (Long) -> Unit = {},
    onSuppressNextAutoLock: () -> Unit = {},
    onShowMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isLoaded by remember { mutableStateOf(existingTaskId == null) }
    var loadedTask by remember { mutableStateOf<TaskEntity?>(null) }
    var selectedWorkspace by remember { mutableStateOf(activeWorkspace) }

    val taskWorkspace = loadedTask?.workspaceEnum ?: selectedWorkspace
    val departments = remember(allDepartments, taskWorkspace) {
        allDepartments.filter { it.workspaceEnum == taskWorkspace }
    }
    val contacts = remember(allContacts, taskWorkspace) {
        allContacts.filter { it.workspaceEnum == taskWorkspace }
    }
    val isPersonal = taskWorkspace == Workspace.PERSONAL
    val unitNoun = if (isPersonal) "Category" else "Department"

    var ticketId by remember { mutableStateOf("${activeWorkspace.ticketPrefix}-...") }
    var title by remember { mutableStateOf(initialPrefillTitle.orEmpty()) }
    var notes by remember { mutableStateOf(initialPrefillNotes.orEmpty()) }
    var ownership by remember { mutableStateOf(TaskOwnership.MY_TASK) }
    var department by remember {
        mutableStateOf(
            departments.firstOrNull()?.name
                ?: if (isPersonal) "Home" else "ICU"
        )
    }
    var priority by remember { mutableStateOf(TaskPriority.NORMAL) }
    var status by remember { mutableStateOf(TaskStatus.TO_DO) }
    var recurrence by remember { mutableStateOf(TaskRecurrence.NONE) }
    var photoAttachments by remember { mutableStateOf<List<PhotoAttachment>>(emptyList()) }

    var dueAtMillis by remember { mutableStateOf<Long?>(null) }
    var reminderEnabled by remember { mutableStateOf(false) }

    var assigneeContactId by remember { mutableStateOf<Long?>(null) }
    var assigneeName by remember { mutableStateOf("") }
    var assigneePhone by remember { mutableStateOf("") }
    var assigneeEmail by remember { mutableStateOf("") }

    var titleError by remember { mutableStateOf(false) }
    var deptDropdownExpanded by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showContactPicker by remember { mutableStateOf(false) }
    var showAddDeptDialog by remember { mutableStateOf(false) }
    var customDeptInput by remember { mutableStateOf("") }
    var showNoteConvertedDialog by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    var pendingVoiceTarget by remember { mutableStateOf<String?>(null) }
    var isProcessingPhoto by remember { mutableStateOf(false) }
    var previewPhoto by remember { mutableStateOf<PhotoAttachment?>(null) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    var notificationPermissionDenied by remember { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationPermissionDenied = !granted
    }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val target = pendingVoiceTarget
        pendingVoiceTarget = null
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (spoken.isNotEmpty()) {
                when (target) {
                    "title" -> {
                        title = if (title.isBlank()) spoken else "${title.trimEnd()} $spoken"
                        titleError = false
                    }
                    "notes" -> {
                        notes = if (notes.isBlank()) spoken else "${notes.trimEnd()}\n$spoken"
                    }
                }
            }
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val rawFile = pendingCameraFile
        val rawUri = pendingCameraUri
        pendingCameraFile = null
        pendingCameraUri = null
        if (success && rawUri != null) {
            scope.launch {
                isProcessingPhoto = true
                val result = PhotoAttachmentUtils.compressAndSavePhoto(context, rawUri)
                rawFile?.let { PhotoAttachmentUtils.deleteInternalFileSafely(context, it) }
                result.onSuccess { savedPath ->
                    if (photoAttachments.size < PhotoAttachmentUtils.MAX_PHOTOS_PER_TASK) {
                        photoAttachments = photoAttachments + PhotoAttachment(path = savedPath, caption = "")
                    } else {
                        PhotoAttachmentUtils.deleteInternalPhotoPathSafely(context, savedPath)
                    }
                }.onFailure { err ->
                    onShowMessage(err.message ?: "Failed to save captured photo.")
                }
                isProcessingPhoto = false
            }
        } else {
            rawFile?.let { PhotoAttachmentUtils.deleteInternalFileSafely(context, it) }
        }
    }

    val pickGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isProcessingPhoto = true
                val result = PhotoAttachmentUtils.compressAndSavePhoto(context, uri)
                result.onSuccess { savedPath ->
                    if (photoAttachments.size < PhotoAttachmentUtils.MAX_PHOTOS_PER_TASK) {
                        photoAttachments = photoAttachments + PhotoAttachment(path = savedPath, caption = "")
                    } else {
                        PhotoAttachmentUtils.deleteInternalPhotoPathSafely(context, savedPath)
                    }
                }.onFailure { err ->
                    onShowMessage(err.message ?: "Failed to process selected image.")
                }
                isProcessingPhoto = false
            }
        }
    }

    fun startVoiceInput(target: String) {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(
                RecognizerIntent.EXTRA_PROMPT,
                if (target == "title") "Speak task title" else "Speak detailed notes"
            )
        }
        onSuppressNextAutoLock()
        try {
            pendingVoiceTarget = target
            speechLauncher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            pendingVoiceTarget = null
            onShowMessage("Offline/device speech recognition is not installed on this device.")
        } catch (_: SecurityException) {
            pendingVoiceTarget = null
            onShowMessage("Speech recognition permission unavailable.")
        } catch (_: Exception) {
            pendingVoiceTarget = null
            onShowMessage("Could not launch voice input.")
        }
    }

    fun launchCameraCapture() {
        if (photoAttachments.size >= PhotoAttachmentUtils.MAX_PHOTOS_PER_TASK) return
        try {
            val (file, uri) = PhotoAttachmentUtils.createTempCameraFileAndUri(context)
            pendingCameraFile = file
            pendingCameraUri = uri
            onSuppressNextAutoLock()
            takePictureLauncher.launch(uri)
        } catch (_: ActivityNotFoundException) {
            pendingCameraFile?.let { PhotoAttachmentUtils.deleteInternalFileSafely(context, it) }
            pendingCameraFile = null
            pendingCameraUri = null
            onShowMessage("No camera app available on this device.")
        } catch (_: Exception) {
            pendingCameraFile?.let { PhotoAttachmentUtils.deleteInternalFileSafely(context, it) }
            pendingCameraFile = null
            pendingCameraUri = null
            onShowMessage("Could not open camera.")
        }
    }

    fun launchGalleryPicker() {
        if (photoAttachments.size >= PhotoAttachmentUtils.MAX_PHOTOS_PER_TASK) return
        try {
            onSuppressNextAutoLock()
            pickGalleryLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        } catch (_: Exception) {
            onShowMessage("Could not open photo picker.")
        }
    }

    fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    fun submitTask() {
        if (isSaving) return
        if (title.trim().isEmpty()) {
            titleError = true
            return
        }
        if (reminderEnabled && dueAtMillis != null && status != TaskStatus.DONE) {
            requestNotificationPermissionIfNeeded()
        }
        val normalizedDueAtMillis = dueAtMillis?.let { DateTimeUtils.normalizeToMinuteMillis(it) }
        isSaving = true
        val entity = TaskEntity(
            id = loadedTask?.id ?: 0L,
            ticketId = ticketId,
            title = title.trim(),
            notes = notes.trim(),
            ownership = ownership.name,
            department = department,
            priority = priority.name,
            status = status.name,
            dueAtMillis = normalizedDueAtMillis,
            assigneeContactId = assigneeContactId,
            contactId = assigneeContactId,
            assigneeName = assigneeName.trim(),
            assigneePhone = assigneePhone.trim(),
            assigneeEmail = assigneeEmail.trim(),
            reminderEnabled = reminderEnabled && normalizedDueAtMillis != null,
            recurrence = recurrence.name,
            photoPaths = PhotoAttachmentUtils.serializePhotoAttachments(photoAttachments),
            workspace = taskWorkspace.name,
            createdAtMillis = loadedTask?.createdAtMillis ?: System.currentTimeMillis(),
            updatedAtMillis = System.currentTimeMillis(),
            completedAtMillis = loadedTask?.completedAtMillis
        )
        onSaveTask(entity) {
            isSaving = false
            if (sourceNoteId != null && sourceNoteId > 0L) {
                showNoteConvertedDialog = true
            } else {
                onBack()
            }
        }
    }

    LaunchedEffect(existingTaskId) {
        if (existingTaskId != null) {
            val task = loadTask(existingTaskId)
            if (task != null) {
                loadedTask = task
                selectedWorkspace = task.workspaceEnum
                ticketId = task.ticketId
                title = task.title
                notes = task.notes
                ownership = task.ownershipEnum
                department = task.department
                priority = task.priorityEnum
                status = task.statusEnum
                recurrence = task.recurrenceEnum
                photoAttachments = task.photoAttachments
                dueAtMillis = task.dueAtMillis
                reminderEnabled = task.reminderEnabled
                assigneeContactId = task.contactId ?: task.assigneeContactId
                assigneeName = task.assigneeName
                assigneePhone = task.assigneePhone
                assigneeEmail = task.assigneeEmail
            }
            isLoaded = true
        } else {
            selectedWorkspace = activeWorkspace
            ticketId = generateTicketId(activeWorkspace)
            department = allDepartments
                .filter { it.workspaceEnum == activeWorkspace }
                .firstOrNull()?.name
                ?: if (activeWorkspace == Workspace.PERSONAL) "Home" else "ICU"
            isLoaded = true
        }
    }

    LaunchedEffect(initialPrefillTitle, initialPrefillNotes) {
        if (existingTaskId == null) {
            if (!initialPrefillTitle.isNullOrBlank() && title.isBlank()) {
                title = initialPrefillTitle
            }
            if (!initialPrefillNotes.isNullOrBlank() && notes.isBlank()) {
                notes = initialPrefillNotes
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(if (existingTaskId == null) "New Task" else "Edit Task")
                        TicketBadge(ticketId = ticketId)
                        WorkspaceBadge(workspace = taskWorkspace)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    TextButton(
                        onClick = { submitTask() },
                        modifier = Modifier.testTag("save_task_button")
                    ) {
                        Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Save")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            if (!isLoaded) return@Box

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (existingTaskId == null) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Workspace", style = MaterialTheme.typography.labelLarge)
                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("edit_task_workspace_toggle")
                        ) {
                            Workspace.entries.forEachIndexed { index, ws ->
                                SegmentedButton(
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = index,
                                        count = Workspace.entries.size
                                    ),
                                    selected = selectedWorkspace == ws,
                                    onClick = {
                                        if (selectedWorkspace != ws) {
                                            selectedWorkspace = ws
                                            val wsDepts = allDepartments.filter { it.workspaceEnum == ws }
                                            department = wsDepts.firstOrNull()?.name
                                                ?: if (ws == Workspace.PERSONAL) "Home" else "ICU"
                                            scope.launch {
                                                ticketId = generateTicketId(ws)
                                            }
                                        }
                                    },
                                    label = { Text(ws.label) }
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        titleError = false
                    },
                    label = { Text("Task Title *") },
                    placeholder = { Text("e.g., Inspect Backup Generator Fuel Level") },
                    trailingIcon = {
                        IconButton(
                            onClick = { startVoiceInput("title") },
                            modifier = Modifier.testTag("voice_title_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Mic,
                                contentDescription = "Dictate task title"
                            )
                        }
                    },
                    isError = titleError,
                    supportingText = if (titleError) {
                        { Text("Please enter a task title") }
                    } else null,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("task_title_input")
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Detailed Notes") },
                    placeholder = { Text("Operational instructions, PO reference, or room details...") },
                    trailingIcon = {
                        IconButton(
                            onClick = { startVoiceInput("notes") },
                            modifier = Modifier.testTag("voice_notes_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Mic,
                                contentDescription = "Dictate task notes"
                            )
                        }
                    },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("task_notes_input")
                )

                // Due Date & Time Card (positioned immediately below Title & Description)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("due_schedule_card"),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Due Schedule", style = MaterialTheme.typography.titleMedium)
                            if (dueAtMillis != null) {
                                TextButton(onClick = {
                                    dueAtMillis = null
                                    reminderEnabled = false
                                }) {
                                    Text("Clear")
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showDatePicker = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("pick_due_date_button")
                            ) {
                                Icon(Icons.Outlined.CalendarToday, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(
                                    text = dueAtMillis?.let { DateTimeUtils.formatShortDate(it) } ?: "Due Date"
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    if (dueAtMillis == null) {
                                        val cal = Calendar.getInstance().apply {
                                            add(Calendar.HOUR_OF_DAY, 1)
                                            set(Calendar.MINUTE, 0)
                                            set(Calendar.SECOND, 0)
                                            set(Calendar.MILLISECOND, 0)
                                        }
                                        dueAtMillis = cal.timeInMillis
                                        reminderEnabled = true
                                    }
                                    showTimePicker = true
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("pick_due_time_button")
                            ) {
                                Icon(Icons.Outlined.AccessTime, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(
                                    text = dueAtMillis?.let { DateTimeUtils.formatTime(it) } ?: "Due Time"
                                )
                            }
                        }

                        // Quick schedule presets for fast diary entry
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AssistChip(
                                onClick = {
                                    dueAtMillis = DateTimeUtils.normalizeToMinuteMillis(
                                        System.currentTimeMillis() + (2 * 60 * 60 * 1000L)
                                    )
                                    reminderEnabled = true
                                    requestNotificationPermissionIfNeeded()
                                },
                                label = { Text("+2 Hours") }
                            )
                            AssistChip(
                                onClick = {
                                    val cal = Calendar.getInstance().apply {
                                        set(Calendar.HOUR_OF_DAY, 17)
                                        set(Calendar.MINUTE, 0)
                                        set(Calendar.SECOND, 0)
                                        set(Calendar.MILLISECOND, 0)
                                        if (timeInMillis <= System.currentTimeMillis()) {
                                            add(Calendar.DAY_OF_YEAR, 1)
                                        }
                                    }
                                    dueAtMillis = cal.timeInMillis
                                    reminderEnabled = true
                                    requestNotificationPermissionIfNeeded()
                                },
                                label = { Text("5:00 PM") }
                            )
                            AssistChip(
                                onClick = {
                                    val cal = Calendar.getInstance().apply {
                                        add(Calendar.DAY_OF_YEAR, 1)
                                        set(Calendar.HOUR_OF_DAY, 10)
                                        set(Calendar.MINUTE, 0)
                                        set(Calendar.SECOND, 0)
                                        set(Calendar.MILLISECOND, 0)
                                    }
                                    dueAtMillis = cal.timeInMillis
                                    reminderEnabled = true
                                    requestNotificationPermissionIfNeeded()
                                },
                                label = { Text("Tomorrow 10 AM") }
                            )
                        }

                        // Auto-Reminder Toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.NotificationsActive,
                                    contentDescription = null,
                                    tint = if (reminderEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Column {
                                    Text("Auto-Reminder Alerts", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = if (dueAtMillis == null) {
                                            "Select a due date & time to enable alerts"
                                        } else {
                                            "Notifies ${preReminderTiming.label} & at due time"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = reminderEnabled && dueAtMillis != null,
                                enabled = dueAtMillis != null,
                                onCheckedChange = { checked ->
                                    reminderEnabled = checked
                                    if (checked) {
                                        requestNotificationPermissionIfNeeded()
                                    }
                                },
                                modifier = Modifier.testTag("auto_reminder_switch")
                            )
                        }

                        if (notificationPermissionDenied) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.errorContainer
                            ) {
                                Text(
                                    text = "Notification permission was denied. Enable notifications in Android Settings to receive alerts.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        // Recurrence Selector
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Repeat,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text("Recurrence", style = MaterialTheme.typography.titleSmall)
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                TaskRecurrence.entries.forEach { item ->
                                    FilterChip(
                                        selected = recurrence == item,
                                        onClick = { recurrence = item },
                                        label = { Text(item.label) },
                                        modifier = Modifier.testTag("recurrence_chip_${item.name}")
                                    )
                                }
                            }
                            if (recurrence != TaskRecurrence.NONE) {
                                Text(
                                    text = "Marking this task Done automatically schedules the next ${recurrence.label.lowercase()} occurrence.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                // Ownership Toggle
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Ownership", style = MaterialTheme.typography.labelLarge)
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        TaskOwnership.entries.forEachIndexed { index, item ->
                            val label = if (item == TaskOwnership.ASSIGNED) {
                                "Assigned to Someone"
                            } else {
                                "My Task"
                            }
                            SegmentedButton(
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = TaskOwnership.entries.size
                                ),
                                selected = ownership == item,
                                onClick = { ownership = item },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                // Department / Category Dropdown
                ExposedDropdownMenuBox(
                    expanded = deptDropdownExpanded,
                    onExpandedChange = { deptDropdownExpanded = it }
                ) {
                    OutlinedTextField(
                        value = department,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(unitNoun) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = deptDropdownExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = deptDropdownExpanded,
                        onDismissRequest = { deptDropdownExpanded = false }
                    ) {
                        departments.forEach { dept ->
                            DropdownMenuItem(
                                text = { Text(dept.name) },
                                onClick = {
                                    department = dept.name
                                    deptDropdownExpanded = false
                                }
                            )
                        }
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                            text = { Text("Add Custom $unitNoun...") },
                            onClick = {
                                deptDropdownExpanded = false
                                showAddDeptDialog = true
                            }
                        )
                    }
                }

                // Priority Selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Priority", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TaskPriority.entries.forEach { item ->
                            FilterChip(
                                selected = priority == item,
                                onClick = { priority = item },
                                label = { PriorityBadge(priority = item) }
                            )
                        }
                    }
                }

                // Status Selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Status", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TaskStatus.entries.forEach { item ->
                            FilterChip(
                                selected = status == item,
                                onClick = { status = item },
                                label = { Text(item.label) }
                            )
                        }
                    }
                }

                // Photo Attachments Card (with per-image descriptions)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Photo Attachments (${photoAttachments.size}/${PhotoAttachmentUtils.MAX_PHOTOS_PER_TASK})",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Max 1280px",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { launchCameraCapture() },
                                enabled = photoAttachments.size < PhotoAttachmentUtils.MAX_PHOTOS_PER_TASK && !isProcessingPhoto,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("attach_camera_button")
                            ) {
                                Icon(Icons.Outlined.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Camera")
                            }
                            OutlinedButton(
                                onClick = { launchGalleryPicker() },
                                enabled = photoAttachments.size < PhotoAttachmentUtils.MAX_PHOTOS_PER_TASK && !isProcessingPhoto,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("attach_gallery_button")
                            ) {
                                Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Gallery")
                            }
                        }

                        if (isProcessingPhoto) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }

                        if (photoAttachments.isNotEmpty()) {
                            PhotoAttachmentList(
                                attachments = photoAttachments,
                                editable = true,
                                onPhotoClick = { item -> previewPhoto = item },
                                onCaptionChange = { index, updatedCaption ->
                                    photoAttachments = photoAttachments.mapIndexed { i, item ->
                                        if (i == index) item.copy(caption = updatedCaption) else item
                                    }
                                },
                                onRemovePhoto = { index ->
                                    val removedPath = photoAttachments.getOrNull(index)?.path
                                    photoAttachments = photoAttachments.filterIndexed { i, _ -> i != index }
                                    if (removedPath != null &&
                                        loadedTask?.photoPathList?.contains(removedPath) != true
                                    ) {
                                        PhotoAttachmentUtils.deleteInternalPhotoPathSafely(context, removedPath)
                                    }
                                }
                            )
                        } else {
                            Text(
                                text = "Attach equipment gauges, log sheets, or facility photos (up to 3) with optional descriptions.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Contact Linking / Assignee Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Contact / Assignee",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = { showContactPicker = true },
                                modifier = Modifier.testTag("pick_directory_contact_button"),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Outlined.Contacts, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Pick from Directory")
                            }
                        }

                        OutlinedTextField(
                            value = assigneeName,
                            onValueChange = {
                                assigneeName = it
                                assigneeContactId = null
                            },
                            label = { Text("Assignee / Vendor Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = assigneePhone,
                            onValueChange = { assigneePhone = it },
                            label = { Text("Phone Number") },
                            placeholder = { Text("+919845012345") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = assigneeEmail,
                            onValueChange = { assigneeEmail = it },
                            label = { Text("Email ID") },
                            placeholder = { Text("contact@hospitalops.org") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Button(
                    onClick = { submitTask() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text(if (existingTaskId == null) "Save Diary Task" else "Update Task")
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    previewPhoto?.let { selected ->
        PhotoZoomViewerDialog(
            photoPath = selected.path,
            caption = selected.caption,
            onDismiss = { previewPhoto = null }
        )
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = dueAtMillis ?: System.currentTimeMillis()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val selectedDate = datePickerState.selectedDateMillis
                    if (selectedDate != null) {
                        val currentCal = Calendar.getInstance().apply {
                            timeInMillis = dueAtMillis ?: System.currentTimeMillis()
                        }
                        val hour = if (dueAtMillis != null) currentCal.get(Calendar.HOUR_OF_DAY) else 17
                        val min = if (dueAtMillis != null) currentCal.get(Calendar.MINUTE) else 0
                        dueAtMillis = DateTimeUtils.combineDateAndTime(selectedDate, hour, min)
                        reminderEnabled = true
                        requestNotificationPermissionIfNeeded()
                    }
                    showDatePicker = false
                }) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val cal = Calendar.getInstance().apply {
            timeInMillis = dueAtMillis ?: System.currentTimeMillis()
        }
        val timePickerState = rememberTimePickerState(
            initialHour = cal.get(Calendar.HOUR_OF_DAY),
            initialMinute = cal.get(Calendar.MINUTE),
            is24Hour = false
        )
        var useDialPicker by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (useDialPicker) "Select Due Time" else "Enter Due Time",
                        style = MaterialTheme.typography.titleLarge
                    )
                    IconButton(
                        onClick = { useDialPicker = !useDialPicker },
                        modifier = Modifier.testTag("toggle_time_picker_mode")
                    ) {
                        Icon(
                            imageVector = if (useDialPicker) Icons.Outlined.Keyboard else Icons.Outlined.Schedule,
                            contentDescription = if (useDialPicker) "Switch to keyboard time entry" else "Switch to clock dial"
                        )
                    }
                }
            },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.Center
                ) {
                    if (useDialPicker) {
                        TimePicker(state = timePickerState)
                    } else {
                        TimeInput(state = timePickerState)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val baseDate = dueAtMillis ?: System.currentTimeMillis()
                    dueAtMillis = DateTimeUtils.combineDateAndTime(
                        baseDate,
                        timePickerState.hour,
                        timePickerState.minute
                    )
                    reminderEnabled = true
                    requestNotificationPermissionIfNeeded()
                    showTimePicker = false
                }) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showContactPicker) {
        var contactQuery by remember { mutableStateOf("") }
        val matches = remember(contacts, contactQuery) {
            val q = contactQuery.trim()
            if (q.isEmpty()) contacts else contacts.filter {
                it.name.contains(q, ignoreCase = true) ||
                    it.roleOrDepartment.contains(q, ignoreCase = true) ||
                    it.phone.contains(q, ignoreCase = true)
            }
        }
        ModalBottomSheet(onDismissRequest = { showContactPicker = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Select Contact from Directory", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = contactQuery,
                    onValueChange = { contactQuery = it },
                    placeholder = { Text("Filter saved contacts...") },
                    trailingIcon = {
                        if (contactQuery.isNotEmpty()) {
                            IconButton(onClick = { contactQuery = "" }) {
                                Icon(Icons.Outlined.Close, contentDescription = "Clear")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (matches.isEmpty()) {
                    Text(
                        text = "No saved contacts match your search.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    ) {
                        matches.forEach { contact ->
                            ListItem(
                                headlineContent = { Text(contact.name) },
                                supportingContent = {
                                    Text(
                                        listOf(contact.roleOrDepartment, contact.phone, contact.email)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" • ")
                                    )
                                },
                                modifier = Modifier.clickable {
                                    assigneeContactId = contact.id
                                    assigneeName = contact.name
                                    assigneePhone = contact.phone
                                    assigneeEmail = contact.email
                                    ownership = TaskOwnership.ASSIGNED
                                    showContactPicker = false
                                }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    if (showAddDeptDialog) {
        AlertDialog(
            onDismissRequest = { showAddDeptDialog = false },
            title = { Text("Add Custom $unitNoun") },
            text = {
                OutlinedTextField(
                    value = customDeptInput,
                    onValueChange = { customDeptInput = it },
                    label = { Text("$unitNoun Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val trimmed = customDeptInput.trim()
                    if (trimmed.isNotEmpty()) {
                        onAddCustomDepartment(trimmed, taskWorkspace) { _ ->
                            department = trimmed
                            customDeptInput = ""
                            showAddDeptDialog = false
                        }
                    }
                }) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDeptDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showNoteConvertedDialog && sourceNoteId != null && sourceNoteId > 0L) {
        AlertDialog(
            onDismissRequest = {
                showNoteConvertedDialog = false
                onBack()
            },
            title = { Text("Task Created from Note") },
            text = {
                Text("Do you want to keep the original quick note in Notes or delete it?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showNoteConvertedDialog = false
                        onDeleteOriginalNote(sourceNoteId)
                        onBack()
                    }
                ) {
                    Text("Delete Original Note")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showNoteConvertedDialog = false
                        onBack()
                    }
                ) {
                    Text("Keep Note")
                }
            }
        )
    }
}
