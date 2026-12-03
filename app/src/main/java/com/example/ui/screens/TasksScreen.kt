package com.example.ui.screens

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Snooze
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.FollowUpNoteEntity
import com.example.data.local.TaskEntity
import com.example.data.model.DashboardCardFilter
import com.example.data.model.TaskSegmentFilter
import com.example.data.model.TaskStatus
import com.example.data.model.Workspace
import com.example.ui.DiaryUiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.TaskCard
import com.example.ui.components.TasksCalendarView
import com.example.ui.components.WorkspaceTopBar
import com.example.ui.theme.LocalHospColors
import com.example.util.CommunicationUtils
import com.example.util.ExcelExporter
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksScreen(
    uiState: DiaryUiState,
    onWorkspaceSelected: (Workspace) -> Unit,
    onSegmentChange: (TaskSegmentFilter) -> Unit,
    onDepartmentChange: (String) -> Unit,
    onStatusChange: (TaskStatus?) -> Unit,
    onToggleArchive: () -> Unit = {},
    onAssigneeChange: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onClearDashboardFilter: () -> Unit,
    onResetAllFilters: () -> Unit,
    onAddDepartment: (String) -> Unit,
    onTaskClick: (Long) -> Unit,
    onAddTaskClick: () -> Unit,
    onSwipeMarkDone: (Long) -> Unit = {},
    onSwipeSnoozeTomorrow: (Long) -> Unit = {},
    onRescheduleTask: (Long, Long) -> Unit = { _, _ -> },
    onRefresh: () -> Unit = {},
    personalVaultLocked: Boolean = false,
    onLoadFollowUpNotesMap: suspend (List<Long>) -> Map<Long, List<FollowUpNoteEntity>> = { emptyMap() },
    onSuppressNextAutoLock: () -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    onShowExcelSavedSnackbar: (onOpen: () -> Unit, onShare: () -> Unit) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hospColors = LocalHospColors.current
    val filters = uiState.filterState
    val isPersonal = uiState.activeWorkspace == Workspace.PERSONAL
    val unitNoun = if (isPersonal) "Category" else "Department"
    val unitShortPlural = if (isPersonal) "Categories" else "Depts"

    var isCalendarView by rememberSaveable { mutableStateOf(false) }
    var showAddDeptDialog by remember { mutableStateOf(false) }
    var newDeptText by remember { mutableStateOf("") }
    var showAssigneeDropdown by remember { mutableStateOf(false) }
    var showShareSheet by remember { mutableStateOf(false) }
    var showHeaderOverflowMenu by remember { mutableStateOf(false) }
    var isExportingExcel by remember { mutableStateOf(false) }
    var pendingLegacyExportTasks by remember { mutableStateOf<List<TaskEntity>>(emptyList()) }

    val createExcelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ExcelExporter.XLSX_MIME_TYPE)
    ) { uri ->
        val tasksToExport = pendingLegacyExportTasks
        pendingLegacyExportTasks = emptyList()
        if (uri != null && tasksToExport.isNotEmpty()) {
            scope.launch {
                isExportingExcel = true
                val notesMap = runCatching {
                    onLoadFollowUpNotesMap(tasksToExport.map { it.id })
                }.getOrDefault(emptyMap())
                val result = ExcelExporter.writeXlsxToUri(
                    context = context,
                    uri = uri,
                    tasks = tasksToExport,
                    notesByTaskId = notesMap,
                    personalWorkspaceName = uiState.appearanceConfig.personalWorkspaceName
                )
                isExportingExcel = false
                result.onSuccess {
                    onShowExcelSavedSnackbar(
                        { ExcelExporter.openXlsxUri(context, uri) },
                        {
                            ExcelExporter.shareXlsxUri(
                                context,
                                uri,
                                "MedDesk Tasks Export (${tasksToExport.size})"
                            )
                        }
                    )
                }.onFailure { err ->
                    onShowMessage(err.message ?: "Failed to export Excel file.")
                }
            }
        }
    }

    fun triggerFilteredExcelExport() {
        val tasksToExport = uiState.filteredTasks
        if (tasksToExport.isEmpty()) {
            onShowMessage("No visible tasks to export.")
            return
        }
        if (isExportingExcel) return
        val fileName = ExcelExporter.defaultMultiTaskFileName()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            scope.launch {
                isExportingExcel = true
                val notesMap = runCatching {
                    onLoadFollowUpNotesMap(tasksToExport.map { it.id })
                }.getOrDefault(emptyMap())
                val result = ExcelExporter.saveXlsxToDownloads(
                    context = context,
                    tasks = tasksToExport,
                    notesByTaskId = notesMap,
                    personalWorkspaceName = uiState.appearanceConfig.personalWorkspaceName,
                    fileName = fileName
                )
                isExportingExcel = false
                result.onSuccess { saved ->
                    onShowExcelSavedSnackbar(
                        { ExcelExporter.openXlsxUri(context, saved.uri) },
                        {
                            ExcelExporter.shareXlsxUri(
                                context,
                                saved.uri,
                                "MedDesk Tasks Export (${tasksToExport.size})"
                            )
                        }
                    )
                }.onFailure { err ->
                    onShowMessage(err.message ?: "Failed to export Excel file.")
                }
            }
        } else {
            pendingLegacyExportTasks = tasksToExport
            onSuppressNextAutoLock()
            try {
                createExcelLauncher.launch(fileName)
            } catch (e: Exception) {
                pendingLegacyExportTasks = emptyList()
                onShowMessage("Could not open file saver: ${e.message ?: "Unavailable"}")
            }
        }
    }

    val isFilteredByDeptOrAssignee =
        filters.department != "All" || filters.assigneeFilter != "All"
    val openTasksInCurrentFilter = uiState.filteredTasks.filter { it.statusEnum.isOpen }

    Column(modifier = modifier.fillMaxSize()) {
        WorkspaceTopBar(
            title = "Tasks",
            subtitle = if (isPersonal) {
                "${uiState.activeWorkspaceBrandName} • Checklist"
            } else {
                "${uiState.activeWorkspaceBrandName} • Operations"
            },
            activeWorkspace = uiState.activeWorkspace,
            onWorkspaceSelected = onWorkspaceSelected,
            personalVaultLocked = personalVaultLocked,
            headerAction = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { isCalendarView = !isCalendarView },
                        modifier = Modifier.testTag("tasks_view_mode_toggle")
                    ) {
                        Icon(
                            imageVector = if (isCalendarView) {
                                Icons.AutoMirrored.Outlined.FormatListBulleted
                            } else {
                                Icons.Outlined.CalendarMonth
                            },
                            contentDescription = if (isCalendarView) {
                                "Switch to List View"
                            } else {
                                "Switch to Calendar View"
                            },
                            tint = hospColors.onTopBarColor
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { showHeaderOverflowMenu = true },
                            enabled = !isExportingExcel,
                            modifier = Modifier.testTag("tasks_overflow_menu")
                        ) {
                            if (isExportingExcel) {
                                CircularProgressIndicator(
                                    color = hospColors.onTopBarColor,
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.MoreVert,
                                    contentDescription = "Tasks Options",
                                    tint = hospColors.onTopBarColor
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showHeaderOverflowMenu,
                            onDismissRequest = { showHeaderOverflowMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text("Export Excel (.xlsx)")
                                        Text(
                                            text = "${uiState.filteredTasks.size} visible task(s)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Download, contentDescription = null)
                                },
                                onClick = {
                                    showHeaderOverflowMenu = false
                                    triggerFilteredExcelExport()
                                },
                                modifier = Modifier.testTag("tasks_export_excel_menu_item")
                            )
                        }
                    }
                }
            }
        )

        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
            ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Segmented Toggle: All / My Tasks / Assigned
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tasks_segment_toggle")
                ) {
                    TaskSegmentFilter.entries.forEachIndexed { index, segment ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = TaskSegmentFilter.entries.size
                            ),
                            selected = filters.segment == segment,
                            onClick = { onSegmentChange(segment) },
                            label = {
                                Text(
                                    text = segment.label,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }

                // Active Dashboard Card Filter Banner (if set)
                if (filters.dashboardFilter != DashboardCardFilter.NONE) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FilterAlt,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Dashboard Filter: ${filters.dashboardFilter.label}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            TextButton(onClick = onClearDashboardFilter) {
                                Text("Clear")
                            }
                        }
                    }
                }

                // Search bar
                OutlinedTextField(
                    value = filters.searchQuery,
                    onValueChange = onSearchChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tasks_search_input"),
                    placeholder = { Text("Search Ticket ID, title, ${unitNoun.lowercase()}, or contact") },
                    leadingIcon = {
                        Icon(imageVector = Icons.Outlined.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (filters.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(imageVector = Icons.Outlined.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium
                )
            }

            // Department / Category horizontal filter chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = filters.department == "All",
                        onClick = { onDepartmentChange("All") },
                        label = { Text("All $unitShortPlural") }
                    )
                }
                items(
                    items = uiState.departments,
                    key = { it.name }
                ) { dept ->
                    FilterChip(
                        selected = filters.department.equals(dept.name, ignoreCase = true),
                        onClick = {
                            onDepartmentChange(
                                if (filters.department.equals(dept.name, ignoreCase = true)) {
                                    "All"
                                } else {
                                    dept.name
                                }
                            )
                        },
                        label = { Text(dept.name) }
                    )
                }
                item {
                    InputChip(
                        selected = false,
                        onClick = { showAddDeptDialog = true },
                        label = { Text("Add ${if (isPersonal) "Category" else "Dept"}") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Add,
                                contentDescription = "Add Custom $unitNoun",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Status & Assignee filter chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = filters.status == null && !filters.showArchive,
                        onClick = {
                            if (filters.showArchive) {
                                onToggleArchive()
                            } else {
                                onStatusChange(null)
                            }
                        },
                        label = { Text("All Status") }
                    )
                }
                items(
                    items = TaskStatus.entries,
                    key = { it.name }
                ) { status ->
                    FilterChip(
                        selected = !filters.showArchive && filters.status == status,
                        onClick = {
                            onStatusChange(if (!filters.showArchive && filters.status == status) null else status)
                        },
                        label = { Text(status.label) }
                    )
                }
                item {
                    val archiveLabel = if (uiState.archivedCount > 0) {
                        "Archive (${uiState.archivedCount})"
                    } else {
                        "Archive"
                    }
                    FilterChip(
                        selected = filters.showArchive,
                        onClick = onToggleArchive,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Archive,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(archiveLabel) },
                        modifier = Modifier.testTag("tasks_archive_chip")
                    )
                }
                if (uiState.availableAssignees.isNotEmpty()) {
                    item {
                        Box {
                            FilterChip(
                                selected = filters.assigneeFilter != "All",
                                onClick = { showAssigneeDropdown = true },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.PersonOutline,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        if (filters.assigneeFilter == "All") {
                                            "Assignee"
                                        } else {
                                            filters.assigneeFilter
                                        }
                                    )
                                }
                            )
                            DropdownMenu(
                                expanded = showAssigneeDropdown,
                                onDismissRequest = { showAssigneeDropdown = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("All Assignees") },
                                    onClick = {
                                        onAssigneeChange("All")
                                        showAssigneeDropdown = false
                                    }
                                )
                                uiState.availableAssignees.forEach { assignee ->
                                    DropdownMenuItem(
                                        text = { Text(assignee) },
                                        onClick = {
                                            onAssigneeChange(assignee)
                                            showAssigneeDropdown = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Share Pending List bar when filtered by a Department or Assignee
            if (isFilteredByDeptOrAssignee && openTasksInCurrentFilter.isNotEmpty()) {
                val filterLabel = buildList {
                    if (filters.department != "All") add(filters.department)
                    if (filters.assigneeFilter != "All") add(filters.assigneeFilter)
                }.joinToString(" • ")

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${openTasksInCurrentFilter.size} open task(s) in $filterLabel",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    Button(
                        onClick = { showShareSheet = true },
                        modifier = Modifier.testTag("share_pending_list_button"),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            text = "Share Pending List",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(6.dp))
            }

            if (isCalendarView) {
                TasksCalendarView(
                    tasks = uiState.filteredTasks,
                    onTaskClick = onTaskClick,
                    onRescheduleTask = onRescheduleTask,
                    onAddTaskClick = onAddTaskClick,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                // Task List with Swipe Actions (Right = Done, Left = Snooze Tomorrow)
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (uiState.filteredTasks.isEmpty()) {
                        item {
                            val hasActiveFilter = filters != com.example.ui.TaskFilterState()
                            EmptyStateCard(
                                icon = Icons.Outlined.Assignment,
                                title = if (hasActiveFilter) "No matching tasks" else "${uiState.activeWorkspace.label} diary is empty",
                                subtitle = if (hasActiveFilter) {
                                    "Adjust your search or ${unitNoun.lowercase()}/status filters to view tasks."
                                } else if (isPersonal) {
                                    "Tap the + button to log your first personal task or reminder."
                                } else {
                                    "Tap the + button to log your first hospital operations task."
                                },
                                actionLabel = if (hasActiveFilter) "Reset Filters" else "Add Task",
                                onAction = if (hasActiveFilter) onResetAllFilters else onAddTaskClick
                            )
                        }
                    } else {
                        items(
                            items = uiState.filteredTasks,
                            key = { it.id }
                        ) { task ->
                            val currentTask by rememberUpdatedState(task)
                            val dismissState = rememberSwipeToDismissBoxState(
                                confirmValueChange = { targetValue ->
                                    when (targetValue) {
                                        SwipeToDismissBoxValue.StartToEnd -> {
                                            if (currentTask.statusEnum != TaskStatus.DONE) {
                                                onSwipeMarkDone(currentTask.id)
                                            }
                                            false
                                        }
                                        SwipeToDismissBoxValue.EndToStart -> {
                                            onSwipeSnoozeTomorrow(currentTask.id)
                                            false
                                        }
                                        SwipeToDismissBoxValue.Settled -> false
                                    }
                                }
                            )

                            SwipeToDismissBox(
                                state = dismissState,
                                enableDismissFromStartToEnd = task.statusEnum != TaskStatus.DONE,
                                enableDismissFromEndToStart = true,
                                backgroundContent = {
                                    val dir = dismissState.dismissDirection
                                    val bgColor = when (dir) {
                                        SwipeToDismissBoxValue.StartToEnd -> hospColors.doneFg
                                        SwipeToDismissBoxValue.EndToStart -> hospColors.highFg
                                        SwipeToDismissBoxValue.Settled -> Color.Transparent
                                    }
                                    val align = when (dir) {
                                        SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                                        SwipeToDismissBoxValue.EndToStart -> Alignment.CenterEnd
                                        SwipeToDismissBoxValue.Settled -> Alignment.Center
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(MaterialTheme.shapes.medium)
                                            .background(bgColor)
                                            .padding(horizontal = 20.dp),
                                        contentAlignment = align
                                    ) {
                                        if (dir == SwipeToDismissBoxValue.StartToEnd) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Check,
                                                    contentDescription = "Mark Done",
                                                    tint = Color.White
                                                )
                                                Text(
                                                    text = "Mark Done",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White
                                                )
                                            }
                                        } else if (dir == SwipeToDismissBoxValue.EndToStart) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = "Snooze Tomorrow",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White
                                                )
                                                Icon(
                                                    imageVector = Icons.Outlined.Snooze,
                                                    contentDescription = "Snooze to Tomorrow",
                                                    tint = Color.White
                                                )
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("swipe_task_${task.ticketId}")
                            ) {
                                TaskCard(
                                    task = task,
                                    onClick = { onTaskClick(task.id) }
                                )
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(76.dp)) }
                }
            }
        }
        }
    }
    }

    if (showAddDeptDialog) {
        AlertDialog(
            onDismissRequest = { showAddDeptDialog = false },
            title = { Text("Add Custom $unitNoun") },
            text = {
                OutlinedTextField(
                    value = newDeptText,
                    onValueChange = { newDeptText = it },
                    label = { Text("$unitNoun Name") },
                    placeholder = {
                        Text(if (isPersonal) "e.g., Travel, Fitness, Repairs" else "e.g., Radiology, OT, Security")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleaned = newDeptText.trim()
                        if (cleaned.isNotEmpty()) {
                            onAddDepartment(cleaned)
                            onDepartmentChange(cleaned)
                            newDeptText = ""
                            showAddDeptDialog = false
                        }
                    }
                ) {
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

    if (showShareSheet) {
        val filterLabel = buildList {
            if (filters.department != "All") add(filters.department)
            if (filters.assigneeFilter != "All") add(filters.assigneeFilter)
        }.joinToString(" - ").ifBlank { "Filtered" }

        val compiledMessage = CommunicationUtils.buildPendingListMessage(
            tasks = openTasksInCurrentFilter,
            filterLabel = filterLabel,
            userProfile = uiState.userProfile
        )
        val matchedContact = if (filters.assigneeFilter != "All") {
            openTasksInCurrentFilter.firstOrNull { it.assigneePhone.isNotBlank() || it.assigneeEmail.isNotBlank() }
        } else {
            null
        }

        ModalBottomSheet(onDismissRequest = { showShareSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Share Pending List ($filterLabel)",
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "Includes ${openTasksInCurrentFilter.size} open/pending task(s) with Ticket IDs and deadlines.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                ListItem(
                    headlineContent = { Text("Open Android Share Sheet") },
                    supportingContent = { Text("Send to any messaging or notes app") },
                    leadingContent = {
                        Icon(Icons.Outlined.Share, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .let { m ->
                            m.padding(vertical = 2.dp)
                        },
                    trailingContent = {
                        OutlinedButton(onClick = {
                            showShareSheet = false
                            CommunicationUtils.shareText(
                                context = context,
                                subject = "MedDesk Pending Tasks - $filterLabel",
                                text = compiledMessage
                            )
                        }) {
                            Text("Share")
                        }
                    }
                )

                ListItem(
                    headlineContent = { Text("Send via WhatsApp") },
                    supportingContent = {
                        Text(
                            matchedContact?.assigneePhone?.takeIf { it.isNotBlank() }
                                ?: "Choose recipient in WhatsApp"
                        )
                    },
                    leadingContent = {
                        Icon(Icons.Outlined.Chat, contentDescription = null, tint = hospColors.whatsappGreen)
                    },
                    trailingContent = {
                        Button(
                            colors = ButtonDefaults.buttonColors(containerColor = hospColors.whatsappGreen),
                            onClick = {
                                showShareSheet = false
                                val phone = matchedContact?.assigneePhone.orEmpty()
                                if (phone.isNotBlank()) {
                                    CommunicationUtils.openWhatsApp(
                                        context = context,
                                        phone = phone,
                                        message = compiledMessage,
                                        defaultCountryCode = uiState.defaultCountryCode
                                    )
                                } else {
                                    val encoded = java.net.URLEncoder.encode(compiledMessage, "UTF-8")
                                    val intent = android.content.Intent(
                                        android.content.Intent.ACTION_VIEW,
                                        android.net.Uri.parse("https://wa.me/?text=$encoded")
                                    )
                                    try {
                                        context.startActivity(intent)
                                    } catch (_: Exception) {
                                        CommunicationUtils.shareText(context, "Pending Tasks", compiledMessage)
                                    }
                                }
                            }
                        ) {
                            Text("WhatsApp")
                        }
                    }
                )

                ListItem(
                    headlineContent = { Text("Send via Email") },
                    supportingContent = {
                        Text(
                            matchedContact?.assigneeEmail?.takeIf { it.isNotBlank() }
                                ?: "Compose email with task summary"
                        )
                    },
                    leadingContent = {
                        Icon(Icons.Outlined.Email, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    },
                    trailingContent = {
                        OutlinedButton(onClick = {
                            showShareSheet = false
                            val email = matchedContact?.assigneeEmail.orEmpty()
                            if (email.isNotBlank()) {
                                CommunicationUtils.sendEmail(
                                    context = context,
                                    email = email,
                                    subject = "[MedDesk] Pending Tasks - $filterLabel",
                                    body = compiledMessage
                                )
                            } else {
                                val intent = android.content.Intent(android.content.Intent.ACTION_SENDTO).apply {
                                    data = android.net.Uri.parse("mailto:")
                                    putExtra(android.content.Intent.EXTRA_SUBJECT, "[MedDesk] Pending Tasks - $filterLabel")
                                    putExtra(android.content.Intent.EXTRA_TEXT, compiledMessage)
                                }
                                try {
                                    context.startActivity(intent)
                                } catch (_: Exception) {
                                    CommunicationUtils.shareText(context, "Pending Tasks", compiledMessage)
                                }
                            }
                        }) {
                            Text("Email")
                        }
                    }
                )
                Spacer(modifier = Modifier.height(18.dp))
            }
        }
    }
}
