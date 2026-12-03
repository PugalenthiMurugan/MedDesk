package com.example.ui.screens

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.NotificationImportant
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.FollowUpNoteEntity
import com.example.data.local.TaskEntity
import com.example.data.model.TaskRecurrence
import com.example.data.model.TaskStatus
import com.example.data.model.Workspace
import com.example.data.preferences.UserProfile
import com.example.ui.components.OverdueAgingBadge
import com.example.ui.components.PhotoAttachmentList
import com.example.ui.components.PhotoZoomViewerDialog
import com.example.ui.components.PriorityBadge
import com.example.ui.components.StatusBadge
import com.example.ui.components.TicketBadge
import com.example.ui.components.WorkspaceBadge
import com.example.ui.theme.LocalHospColors
import com.example.util.CommunicationUtils
import com.example.util.DateTimeUtils
import com.example.util.ExcelExporter
import com.example.util.PhotoAttachment
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskDetailScreen(
    taskFlow: Flow<TaskEntity?>,
    notesFlow: Flow<List<FollowUpNoteEntity>>,
    defaultCountryCode: String = "+91",
    personalWorkspaceName: String = "MyDesk",
    userProfile: UserProfile = UserProfile(),
    onStatusChange: (TaskStatus) -> Unit,
    onAddFollowUpNote: (String) -> Unit,
    onEditClick: () -> Unit,
    onDeleteTask: () -> Unit,
    onBack: () -> Unit,
    onSuppressNextAutoLock: () -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    onShowExcelSavedSnackbar: (onOpen: () -> Unit, onShare: () -> Unit) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hospColors = LocalHospColors.current
    val task by taskFlow.collectAsStateWithLifecycle(initialValue = null)
    val notes by notesFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    var followUpInput by remember { mutableStateOf("") }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showEscalateSheet by remember { mutableStateOf(false) }
    var previewPhoto by remember { mutableStateOf<PhotoAttachment?>(null) }
    var isExportingExcel by remember { mutableStateOf(false) }
    var pendingLegacyExport by remember { mutableStateOf<Pair<TaskEntity, List<FollowUpNoteEntity>>?>(null) }

    val createExcelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ExcelExporter.XLSX_MIME_TYPE)
    ) { uri ->
        val pending = pendingLegacyExport
        pendingLegacyExport = null
        if (uri != null && pending != null) {
            scope.launch {
                isExportingExcel = true
                val (exportTask, exportNotes) = pending
                val result = ExcelExporter.writeXlsxToUri(
                    context = context,
                    uri = uri,
                    tasks = listOf(exportTask),
                    notesByTaskId = mapOf(exportTask.id to exportNotes.sortedBy { it.createdAtMillis }),
                    personalWorkspaceName = personalWorkspaceName
                )
                isExportingExcel = false
                result.onSuccess {
                    onShowExcelSavedSnackbar(
                        { ExcelExporter.openXlsxUri(context, uri) },
                        { ExcelExporter.shareXlsxUri(context, uri, "MedDesk Task ${exportTask.ticketId}") }
                    )
                }.onFailure { err ->
                    onShowMessage(err.message ?: "Failed to export Excel file.")
                }
            }
        }
    }

    fun exportTaskToExcel(currentTask: TaskEntity, currentNotes: List<FollowUpNoteEntity>) {
        if (isExportingExcel) return
        val sortedNotes = currentNotes.sortedBy { it.createdAtMillis }
        val fileName = ExcelExporter.defaultSingleTaskFileName(currentTask)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            scope.launch {
                isExportingExcel = true
                val result = ExcelExporter.saveXlsxToDownloads(
                    context = context,
                    tasks = listOf(currentTask),
                    notesByTaskId = mapOf(currentTask.id to sortedNotes),
                    personalWorkspaceName = personalWorkspaceName,
                    fileName = fileName
                )
                isExportingExcel = false
                result.onSuccess { saved ->
                    onShowExcelSavedSnackbar(
                        { ExcelExporter.openXlsxUri(context, saved.uri) },
                        { ExcelExporter.shareXlsxUri(context, saved.uri, "MedDesk Task ${currentTask.ticketId}") }
                    )
                }.onFailure { err ->
                    onShowMessage(err.message ?: "Failed to export Excel file.")
                }
            }
        } else {
            pendingLegacyExport = currentTask to sortedNotes
            onSuppressNextAutoLock()
            try {
                createExcelLauncher.launch(fileName)
            } catch (e: Exception) {
                pendingLegacyExport = null
                onShowMessage("Could not open file saver: ${e.message ?: "Unavailable"}")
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
                        Text(
                            text = "Task Detail",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        task?.let { TicketBadge(ticketId = it.ticketId) }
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
                    if (task != null) {
                        IconButton(
                            onClick = onEditClick,
                            modifier = Modifier.testTag("edit_task_button")
                        ) {
                            Icon(Icons.Outlined.Edit, contentDescription = "Edit Task")
                        }
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.testTag("delete_task_button")
                        ) {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete Task",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        val currentTask = task
        if (currentTask == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Task not found or deleted.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return@Scaffold
        }

        val isOverdue = DateTimeUtils.isOverdue(currentTask)
        val overdueAging = DateTimeUtils.formatOverdueAging(currentTask)
        val attachedPhotos = currentTask.photoAttachments

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header Summary Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(
                            containerColor = if (isOverdue) hospColors.overdueBg else MaterialTheme.colorScheme.surface
                        ),
                        border = BorderStroke(
                            width = if (isOverdue) 1.2.dp else 1.dp,
                            color = if (isOverdue) hospColors.overdueBorder else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                FlowRow(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    WorkspaceBadge(workspace = currentTask.workspaceEnum)
                                    PriorityBadge(priority = currentTask.priorityEnum)
                                    Surface(
                                        shape = MaterialTheme.shapes.extraSmall,
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Text(
                                            text = currentTask.ownershipEnum.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                StatusBadge(status = currentTask.statusEnum)
                            }

                            if (overdueAging != null) {
                                OverdueAgingBadge(
                                    agingText = overdueAging,
                                    modifier = Modifier.testTag("detail_overdue_aging_badge")
                                )
                            }

                            Text(
                                text = currentTask.title,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            if (currentTask.notes.isNotBlank()) {
                                Text(
                                    text = currentTask.notes,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                val unitLabel = if (currentTask.workspaceEnum == Workspace.PERSONAL) {
                                    "Category"
                                } else {
                                    "Department"
                                }
                                DetailRow(
                                    icon = Icons.Outlined.Business,
                                    label = "$unitLabel: ${currentTask.department}",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                                if (currentTask.dueAtMillis != null) {
                                    DetailRow(
                                        icon = if (isOverdue) Icons.Outlined.WarningAmber else Icons.Outlined.AccessTime,
                                        label = DateTimeUtils.formatDueSummary(currentTask) +
                                            " (${DateTimeUtils.formatDateTime(currentTask.dueAtMillis)})",
                                        tint = if (isOverdue) hospColors.urgentFg else MaterialTheme.colorScheme.onSurface,
                                        bold = isOverdue
                                    )
                                }
                                DetailRow(
                                    icon = Icons.Outlined.CalendarToday,
                                    label = "Created: ${DateTimeUtils.formatDateTime(currentTask.createdAtMillis)}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("detail_created_at")
                                )
                                currentTask.completedAtMillis?.let { completedAt ->
                                    DetailRow(
                                        icon = Icons.Outlined.CheckCircleOutline,
                                        label = "Completed: ${DateTimeUtils.formatDateTime(completedAt)}",
                                        tint = hospColors.doneFg,
                                        bold = true,
                                        modifier = Modifier.testTag("detail_completed_at")
                                    )
                                }
                                if (currentTask.recurrenceEnum != TaskRecurrence.NONE) {
                                    DetailRow(
                                        icon = Icons.Outlined.Repeat,
                                        label = "Repeats: ${currentTask.recurrenceEnum.label}",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (currentTask.reminderEnabled && currentTask.dueAtMillis != null && currentTask.statusEnum.isOpen) {
                                    DetailRow(
                                        icon = Icons.Outlined.NotificationsActive,
                                        label = "Auto-Reminder Active",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (currentTask.assigneeName.isNotBlank()) {
                                    val contactMeta = listOf(
                                        currentTask.assigneeName,
                                        currentTask.assigneePhone,
                                        currentTask.assigneeEmail
                                    ).filter { it.isNotBlank() }.joinToString(" • ")
                                    DetailRow(
                                        icon = Icons.Outlined.PersonOutline,
                                        label = contactMeta,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (isOverdue) {
                                Button(
                                    onClick = { showEscalateSheet = true },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = hospColors.urgentFg,
                                        contentColor = androidx.compose.ui.graphics.Color.White
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("escalate_task_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.NotificationImportant,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("Escalate Overdue Task")
                                }
                            }

                            OutlinedButton(
                                onClick = { exportTaskToExcel(currentTask, notes) },
                                enabled = !isExportingExcel,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("export_task_excel_button")
                            ) {
                                if (isExportingExcel) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.size(8.dp))
                                    Text("Exporting Excel...", maxLines = 1, softWrap = false)
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.size(8.dp))
                                    Text(
                                        text = "Export Excel (.xlsx)",
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Photo Attachments Viewer Card (with per-photo captions)
                if (attachedPhotos.isNotEmpty()) {
                    item {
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
                                Text(
                                    text = "Photo Attachments (${attachedPhotos.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                PhotoAttachmentList(
                                    attachments = attachedPhotos,
                                    editable = false,
                                    onPhotoClick = { item -> previewPhoto = item }
                                )
                            }
                        }
                    }
                }

                // One-Tap Status Switcher Pills
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Quick Status Switch",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                TaskStatus.entries.forEach { statusOption ->
                                    val selected = currentTask.statusEnum == statusOption
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onStatusChange(statusOption) },
                                        label = { Text(statusOption.label) },
                                        colors = if (statusOption == TaskStatus.DONE && selected) {
                                            FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = hospColors.doneBg,
                                                selectedLabelColor = hospColors.doneFg
                                            )
                                        } else {
                                            FilterChipDefaults.filterChipColors()
                                        },
                                        modifier = Modifier.testTag("status_pill_${statusOption.name}")
                                    )
                                }
                            }
                        }
                    }
                }

                // Direct Communication Bar
                item {
                    val hasPhone = currentTask.assigneePhone.isNotBlank()
                    val hasEmail = currentTask.assigneeEmail.isNotBlank()
                    val reminderMsg = CommunicationUtils.buildTaskReminderMessage(
                        task = currentTask,
                        userProfile = userProfile
                    )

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
                            Text(
                                text = "Direct Follow-Up Actions",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        onSuppressNextAutoLock()
                                        CommunicationUtils.dialNumber(context, currentTask.assigneePhone)
                                    },
                                    enabled = hasPhone,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("comm_call_button")
                                ) {
                                    Icon(Icons.Outlined.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("Call", maxLines = 1)
                                }

                                Button(
                                    onClick = {
                                        onSuppressNextAutoLock()
                                        CommunicationUtils.openWhatsApp(
                                            context = context,
                                            phone = currentTask.assigneePhone,
                                            message = reminderMsg,
                                            defaultCountryCode = defaultCountryCode
                                        )
                                    },
                                    enabled = hasPhone,
                                    colors = ButtonDefaults.buttonColors(containerColor = hospColors.whatsappGreen),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("comm_whatsapp_button")
                                ) {
                                    Icon(Icons.Outlined.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("WhatsApp", maxLines = 1)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        onSuppressNextAutoLock()
                                        CommunicationUtils.sendSms(
                                            context,
                                            currentTask.assigneePhone,
                                            reminderMsg
                                        )
                                    },
                                    enabled = hasPhone,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("comm_sms_button")
                                ) {
                                    Icon(Icons.Outlined.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("SMS", maxLines = 1)
                                }

                                FilledTonalButton(
                                    onClick = {
                                        onSuppressNextAutoLock()
                                        CommunicationUtils.sendEmail(
                                            context = context,
                                            email = currentTask.assigneeEmail,
                                            subject = CommunicationUtils.buildEmailSubject(currentTask),
                                            body = reminderMsg
                                        )
                                    },
                                    enabled = hasEmail,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("comm_email_button")
                                ) {
                                    Icon(Icons.Outlined.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("Email", maxLines = 1)
                                }
                            }

                            if (!hasPhone && !hasEmail) {
                                Text(
                                    text = "No phone number or email linked yet. Edit task to attach a contact.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Follow-Up Log Input
                item {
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
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.History,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Timestamped Follow-Up Log (${notes.size})",
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = followUpInput,
                                    onValueChange = { followUpInput = it },
                                    placeholder = { Text("Add dated progress note...") },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("followup_note_input"),
                                    maxLines = 3
                                )
                                FilledIconButton(
                                    onClick = {
                                        val trimmed = followUpInput.trim()
                                        if (trimmed.isNotEmpty()) {
                                            onAddFollowUpNote(trimmed)
                                            followUpInput = ""
                                        }
                                    },
                                    enabled = followUpInput.isNotBlank(),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("add_followup_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.Send,
                                        contentDescription = "Add follow-up note"
                                    )
                                }
                            }
                        }
                    }
                }

                // Follow-Up Timeline Notes
                if (notes.isEmpty()) {
                    item {
                        Text(
                            text = "No follow-up entries logged yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                } else {
                    items(
                        items = notes,
                        key = { it.id }
                    ) { entry ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = DateTimeUtils.formatLogTimestamp(entry.createdAtMillis),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = entry.note,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(24.dp)) }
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

    if (showEscalateSheet) {
        val currentTask = task
        if (currentTask != null) {
            val escalationMsg = CommunicationUtils.buildEscalationMessage(
                task = currentTask,
                userProfile = userProfile
            )
            val escalationSubject = CommunicationUtils.buildEscalationEmailSubject(currentTask)
            val hasPhone = currentTask.assigneePhone.isNotBlank()
            val hasEmail = currentTask.assigneeEmail.isNotBlank()

            ModalBottomSheet(onDismissRequest = { showEscalateSheet = false }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Escalate Overdue Task",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f)
                        )
                        DateTimeUtils.formatOverdueAging(currentTask)?.let { aging ->
                            OverdueAgingBadge(agingText = aging)
                        }
                    }

                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                    ) {
                        Text(
                            text = escalationMsg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                onSuppressNextAutoLock()
                                CommunicationUtils.openWhatsApp(
                                    context = context,
                                    phone = currentTask.assigneePhone,
                                    message = escalationMsg,
                                    defaultCountryCode = defaultCountryCode
                                )
                                showEscalateSheet = false
                            },
                            enabled = hasPhone,
                            colors = ButtonDefaults.buttonColors(containerColor = hospColors.whatsappGreen),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("escalate_whatsapp_button")
                        ) {
                            Icon(Icons.Outlined.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("WhatsApp", maxLines = 1)
                        }

                        FilledTonalButton(
                            onClick = {
                                onSuppressNextAutoLock()
                                CommunicationUtils.sendEmail(
                                    context = context,
                                    email = currentTask.assigneeEmail,
                                    subject = escalationSubject,
                                    body = escalationMsg
                                )
                                showEscalateSheet = false
                            },
                            enabled = hasEmail,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("escalate_email_button")
                        ) {
                            Icon(Icons.Outlined.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("Email", maxLines = 1)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                onSuppressNextAutoLock()
                                CommunicationUtils.sendSms(
                                    context = context,
                                    phone = currentTask.assigneePhone,
                                    message = escalationMsg
                                )
                                showEscalateSheet = false
                            },
                            enabled = hasPhone,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("escalate_sms_button")
                        ) {
                            Icon(Icons.Outlined.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("SMS", maxLines = 1)
                        }

                        OutlinedButton(
                            onClick = {
                                onSuppressNextAutoLock()
                                CommunicationUtils.shareText(
                                    context = context,
                                    subject = escalationSubject,
                                    text = escalationMsg
                                )
                                showEscalateSheet = false
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("escalate_share_button")
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Share", maxLines = 1)
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Task?") },
            text = { Text("This will permanently remove the task, its follow-up log, and any scheduled notifications.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteTask()
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun DetailRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: androidx.compose.ui.graphics.Color,
    bold: Boolean = false,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(17.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
            color = tint
        )
    }
}
