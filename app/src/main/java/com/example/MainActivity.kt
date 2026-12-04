package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.local.ContactEntity
import com.example.data.local.QuickNoteEntity
import com.example.data.model.Workspace
import com.example.data.remote.FirebaseProvider
import com.example.data.repository.TaskUndoRecord
import com.example.notifications.ReminderScheduler
import com.example.security.BiometricAuthHelper
import com.example.ui.DiaryViewModel
import com.example.ui.components.UserProfileDialog
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DirectoryScreen
import com.example.ui.screens.NotesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TaskDetailScreen
import com.example.ui.screens.TaskEditScreen
import com.example.ui.screens.TasksScreen
import com.example.ui.security.AppLockScreen
import com.example.ui.security.AppLockViewModel
import com.example.ui.security.VerifyCurrentPinDialog
import com.example.ui.theme.HospAdminTheme
import com.example.widget.MedDeskWidgetProvider
import com.example.widget.MedDeskWidgetUpdater
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object Routes {
    const val DASHBOARD = "dashboard"
    const val TASKS = "tasks"
    const val NOTES = "notes"
    const val DIRECTORY = "directory"
    const val SETTINGS = "settings"
    const val TASK_EDIT = "task_edit?taskId={taskId}"
    const val TASK_DETAIL = "task_detail/{taskId}"

    fun taskCreate(): String = "task_edit?taskId=-1"
    fun taskEdit(taskId: Long): String = "task_edit?taskId=$taskId"
    fun taskDetail(taskId: Long): String = "task_detail/$taskId"
}

data class PendingTaskPrefill(
    val title: String,
    val notes: String,
    val sourceNoteId: Long? = null
)

private sealed interface IncomingLaunchAction {
    data class OpenTaskDetail(val taskId: Long) : IncomingLaunchAction
    data object OpenAddTask : IncomingLaunchAction
    data object OpenDashboard : IncomingLaunchAction
    data class ShareToNewTask(val title: String, val notes: String) : IncomingLaunchAction
}

private class DualActionSnackbarVisuals(
    override val message: String,
    override val actionLabel: String?,
    override val withDismissAction: Boolean = false,
    override val duration: SnackbarDuration = SnackbarDuration.Long,
    val secondaryActionLabel: String? = null,
    val onPrimaryAction: () -> Unit = {},
    val onSecondaryAction: () -> Unit = {}
) : SnackbarVisuals

private data class BottomNavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val bottomTabs = listOf(
    BottomNavTab(
        route = Routes.DASHBOARD,
        label = "Dashboard",
        selectedIcon = Icons.Filled.Dashboard,
        unselectedIcon = Icons.Outlined.Dashboard,
        testTag = "nav_tab_dashboard"
    ),
    BottomNavTab(
        route = Routes.TASKS,
        label = "Tasks",
        selectedIcon = Icons.AutoMirrored.Filled.Assignment,
        unselectedIcon = Icons.AutoMirrored.Outlined.Assignment,
        testTag = "nav_tab_tasks"
    ),
    BottomNavTab(
        route = Routes.NOTES,
        label = "Notes",
        selectedIcon = Icons.Filled.StickyNote2,
        unselectedIcon = Icons.Outlined.StickyNote2,
        testTag = "nav_tab_notes"
    ),
    BottomNavTab(
        route = Routes.DIRECTORY,
        label = "Directory",
        selectedIcon = Icons.Filled.Contacts,
        unselectedIcon = Icons.Outlined.Contacts,
        testTag = "nav_tab_directory"
    ),
    BottomNavTab(
        route = Routes.SETTINGS,
        label = "Settings",
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_tab_settings"
    )
)

class MainActivity : FragmentActivity() {
    private val pendingLaunchAction = mutableStateOf<IncomingLaunchAction?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        extractIncomingIntent(intent)

        val app = application as HospAdminApplication
        runCatching { FirebaseProvider.init(app) }
        setContent {
            val viewModel: DiaryViewModel = viewModel(
                factory = DiaryViewModel.Factory(
                    repository = app.container.diaryRepository,
                    cloudSyncRepository = runCatching { app.container.cloudSyncRepository }.getOrNull(),
                    settingsRepository = app.container.settingsRepository,
                    appContext = app
                )
            )
            val lockViewModel: AppLockViewModel = viewModel(
                factory = AppLockViewModel.Factory(app.container.securityStore) {
                    MedDeskWidgetUpdater.refreshAll(app)
                }
            )

            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_STOP -> lockViewModel.onAppStopped(isChangingConfigurations)
                        Lifecycle.Event.ON_START -> lockViewModel.onAppStarted()
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            MedDeskApp(
                viewModel = viewModel,
                lockViewModel = lockViewModel,
                pendingLaunchAction = pendingLaunchAction.value,
                onLaunchActionHandled = { pendingLaunchAction.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractIncomingIntent(intent)
    }

    private fun extractIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true) {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty().trim()
            val sharedSubject = intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty().trim()
            if (sharedText.isNotEmpty() || sharedSubject.isNotEmpty()) {
                val lines = sharedText.lines().filter { it.isNotBlank() }
                val firstLine = lines.firstOrNull().orEmpty()
                val title = sharedSubject.ifBlank { firstLine.take(100) }
                val notes = if (sharedSubject.isNotBlank() || lines.size > 1 || firstLine.length > 100) {
                    sharedText
                } else {
                    ""
                }
                pendingLaunchAction.value = IncomingLaunchAction.ShareToNewTask(title = title, notes = notes)
                return
            }
        }
        val taskId = intent.getLongExtra(ReminderScheduler.EXTRA_TASK_ID, -1L)
        if (taskId > 0L) {
            pendingLaunchAction.value = IncomingLaunchAction.OpenTaskDetail(taskId)
            return
        }
        if (intent.getBooleanExtra(MedDeskWidgetProvider.EXTRA_OPEN_ADD_TASK, false)) {
            pendingLaunchAction.value = IncomingLaunchAction.OpenAddTask
            return
        }
        if (intent.getBooleanExtra(ReminderScheduler.EXTRA_OPEN_DASHBOARD, false)) {
            pendingLaunchAction.value = IncomingLaunchAction.OpenDashboard
        }
    }
}

@Composable
private fun MedDeskApp(
    viewModel: DiaryViewModel,
    lockViewModel: AppLockViewModel,
    pendingLaunchAction: IncomingLaunchAction? = null,
    onLaunchActionHandled: () -> Unit = {}
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val cloudAndUpdateState by viewModel.cloudAndUpdateState.collectAsStateWithLifecycle()
    val securityConfig by lockViewModel.securityConfig.collectAsStateWithLifecycle()
    val isLocked by lockViewModel.isLocked.collectAsStateWithLifecycle()
    val pinError by lockViewModel.pinError.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showContactEditor by remember { mutableStateOf(false) }
    var editingContact by remember { mutableStateOf<ContactEntity?>(null) }
    var showNoteEditor by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<QuickNoteEntity?>(null) }
    var pendingTaskPrefill by remember { mutableStateOf<PendingTaskPrefill?>(null) }
    var showSplash by rememberSaveable { mutableStateOf(pendingLaunchAction == null) }
    var showPersonalVaultPinDialog by remember { mutableStateOf(false) }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val isTopLevelTab = currentRoute in bottomTabs.map { it.route }

    fun showUndoSnackbar(record: TaskUndoRecord) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = record.message,
                actionLabel = "Undo",
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.undoTaskSwipe(record)
            }
        }
    }

    fun showSnackbarWithAction(message: String, actionLabel: String, onAction: () -> Unit) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = actionLabel,
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) {
                onAction()
            }
        }
    }

    fun showExcelSavedSnackbar(onOpen: () -> Unit, onShare: () -> Unit) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                DualActionSnackbarVisuals(
                    message = "Excel saved to Downloads",
                    actionLabel = "Open",
                    secondaryActionLabel = "Share",
                    duration = SnackbarDuration.Long,
                    onPrimaryAction = {
                        lockViewModel.suppressAutoLockForExternalFlow()
                        onOpen()
                    },
                    onSecondaryAction = {
                        lockViewModel.suppressAutoLockForExternalFlow()
                        onShare()
                    }
                )
            )
        }
    }

    fun handleWorkspaceSelected(target: Workspace) {
        if (target == uiState.activeWorkspace) return
        if (target == Workspace.HOSPITAL || !securityConfig.isPersonalVaultLockEnabled) {
            viewModel.setActiveWorkspace(target)
            return
        }

        // Switching from Hospital -> Personal with Personal Vault Lock enabled
        if (activity != null && BiometricAuthHelper.canAuthenticateBiometric(context)) {
            lockViewModel.suppressAutoLockForExternalFlow()
            BiometricAuthHelper.authenticateBiometric(
                activity = activity,
                title = "Unlock Personal Vault",
                subtitle = "Verify your identity to switch to Personal workspace",
                negativeButtonText = if (securityConfig.isPinConfigured) "Use MedDesk PIN" else "Cancel",
                onSuccess = {
                    viewModel.setActiveWorkspace(Workspace.PERSONAL)
                },
                onError = { msg ->
                    if (securityConfig.isPinConfigured) {
                        showPersonalVaultPinDialog = true
                    } else {
                        scope.launch { snackbarHostState.showSnackbar(msg) }
                    }
                },
                onNegativeClick = {
                    if (securityConfig.isPinConfigured) {
                        showPersonalVaultPinDialog = true
                    }
                }
            )
        } else if (securityConfig.isPinConfigured) {
            showPersonalVaultPinDialog = true
        } else if (activity != null && BiometricAuthHelper.canAuthenticateDeviceCredential(context)) {
            lockViewModel.suppressAutoLockForExternalFlow()
            BiometricAuthHelper.authenticateWithDeviceCredential(
                activity = activity,
                title = "Unlock Personal Vault",
                subtitle = "Confirm device screen lock to open Personal workspace",
                onSuccess = {
                    viewModel.setActiveWorkspace(Workspace.PERSONAL)
                },
                onError = { msg ->
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                }
            )
        } else {
            viewModel.setActiveWorkspace(Workspace.PERSONAL)
        }
    }

    LaunchedEffect(showSplash) {
        if (showSplash) {
            delay(850L)
            showSplash = false
        }
    }

    LaunchedEffect(Unit) {
        viewModel.checkForUpdateSilentlyOnWifiStartup()
    }

    LaunchedEffect(pendingLaunchAction) {
        val action = pendingLaunchAction ?: return@LaunchedEffect
        showSplash = false
        when (action) {
            is IncomingLaunchAction.OpenTaskDetail -> {
                navController.navigate(Routes.taskDetail(action.taskId)) {
                    launchSingleTop = true
                }
            }
            IncomingLaunchAction.OpenAddTask -> {
                pendingTaskPrefill = null
                navController.navigate(Routes.taskCreate()) {
                    launchSingleTop = true
                }
            }
            IncomingLaunchAction.OpenDashboard -> {
                navController.navigate(Routes.DASHBOARD) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }
            is IncomingLaunchAction.ShareToNewTask -> {
                pendingTaskPrefill = PendingTaskPrefill(
                    title = action.title,
                    notes = action.notes,
                    sourceNoteId = null
                )
                navController.navigate(Routes.taskCreate()) {
                    launchSingleTop = true
                }
            }
        }
        onLaunchActionHandled()
    }

    HospAdminTheme(
        themePreference = uiState.themePreference,
        workspace = uiState.activeWorkspace,
        hospitalAccentArgb = uiState.appearanceConfig.hospitalAccentColorArgb,
        personalAccentArgb = uiState.appearanceConfig.personalAccentColorArgb,
        useDynamicWallpaperColors = uiState.appearanceConfig.useDynamicWallpaperColors,
        fontScale = uiState.appearanceConfig.fontScale
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = {
                    SnackbarHost(hostState = snackbarHostState) { data ->
                        val visuals = data.visuals
                        if (visuals is DualActionSnackbarVisuals) {
                            Snackbar(
                                modifier = Modifier.padding(12.dp),
                                action = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        TextButton(
                                            onClick = {
                                                data.dismiss()
                                                visuals.onPrimaryAction()
                                            }
                                        ) {
                                            Text(
                                                text = visuals.actionLabel ?: "Open",
                                                color = SnackbarDefaults.actionColor,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                        visuals.secondaryActionLabel?.let { secLabel ->
                                            TextButton(
                                                onClick = {
                                                    data.dismiss()
                                                    visuals.onSecondaryAction()
                                                }
                                            ) {
                                                Text(
                                                    text = secLabel,
                                                    color = SnackbarDefaults.actionColor,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                    }
                                }
                            ) {
                                Text(
                                    text = visuals.message,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Snackbar(snackbarData = data)
                        }
                    }
                },
                bottomBar = {
                    if (isTopLevelTab) {
                        val currentDensity = LocalDensity.current
                        val cappedNavDensity = Density(
                            density = currentDensity.density,
                            fontScale = minOf(currentDensity.fontScale, 1.0f)
                        )
                        CompositionLocalProvider(LocalDensity provides cappedNavDensity) {
                            NavigationBar {
                                bottomTabs.forEach { tab ->
                                    val selected = currentRoute == tab.route
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            navController.navigate(tab.route) {
                                                popUpTo(navController.graph.findStartDestination().id) {
                                                    saveState = true
                                                }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        icon = {
                                            val hasAvailableUpdate =
                                                cloudAndUpdateState.availableUpdateManifest != null ||
                                                    cloudAndUpdateState.availableUpdateCode > BuildConfig.VERSION_CODE
                                            val iconGraphic: @Composable () -> Unit = {
                                                Icon(
                                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = tab.label
                                                )
                                            }
                                            if (tab.route == Routes.SETTINGS && hasAvailableUpdate) {
                                                BadgedBox(badge = { Badge() }) {
                                                    iconGraphic()
                                                }
                                            } else {
                                                iconGraphic()
                                            }
                                        },
                                        label = {
                                            Text(
                                                text = tab.label,
                                                fontSize = 10.5.sp,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        modifier = Modifier.testTag(tab.testTag)
                                    )
                                }
                            }
                        }
                    }
                },
                floatingActionButton = {
                    when (currentRoute) {
                        Routes.DASHBOARD, Routes.TASKS -> {
                            FloatingActionButton(
                                onClick = {
                                    pendingTaskPrefill = null
                                    navController.navigate(Routes.taskCreate())
                                },
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.testTag("add_task_fab")
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = "Add Diary Task")
                            }
                        }
                        Routes.NOTES -> {
                            FloatingActionButton(
                                onClick = {
                                    editingNote = null
                                    showNoteEditor = true
                                },
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.testTag("add_note_fab")
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.NoteAdd, contentDescription = "New Quick Note")
                            }
                        }
                        Routes.DIRECTORY -> {
                            FloatingActionButton(
                                onClick = {
                                    editingContact = null
                                    showContactEditor = true
                                },
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.testTag("add_contact_fab")
                            ) {
                                Icon(Icons.Outlined.PersonAdd, contentDescription = "Add Contact")
                            }
                        }
                    }
                }
            ) { innerPadding ->
                NavHost(
                    navController = navController,
                    startDestination = Routes.DASHBOARD,
                    modifier = Modifier.padding(innerPadding)
                ) {
                    composable(Routes.DASHBOARD) {
                        DashboardScreen(
                            uiState = uiState,
                            onWorkspaceSelected = ::handleWorkspaceSelected,
                            onToggleAllTodayWorkspaces = viewModel::toggleShowAllTodayWorkspaces,
                            onSummaryCardClick = { filter ->
                                viewModel.applyDashboardFilter(filter)
                                navController.navigate(Routes.TASKS) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onTaskClick = { taskId ->
                                navController.navigate(Routes.taskDetail(taskId))
                            },
                            onAddTaskClick = {
                                pendingTaskPrefill = null
                                navController.navigate(Routes.taskCreate())
                            },
                            personalVaultLocked = securityConfig.isPersonalVaultLockEnabled,
                            onRefresh = viewModel::refreshData,
                            onSuppressNextAutoLock = lockViewModel::suppressAutoLockForExternalFlow,
                            onShowMessage = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            },
                            onShowActionMessage = ::showSnackbarWithAction
                        )
                    }

                    composable(Routes.TASKS) {
                        TasksScreen(
                            uiState = uiState,
                            onWorkspaceSelected = ::handleWorkspaceSelected,
                            onSegmentChange = viewModel::setSegmentFilter,
                            onDepartmentChange = viewModel::setDepartmentFilter,
                            onStatusChange = viewModel::setStatusFilter,
                            onToggleArchive = viewModel::toggleArchiveFilter,
                            onAssigneeChange = viewModel::setAssigneeFilter,
                            onSearchChange = viewModel::setSearchQuery,
                            onClearDashboardFilter = viewModel::clearDashboardFilter,
                            onResetAllFilters = viewModel::resetAllTaskFilters,
                            onAddDepartment = { dept ->
                                viewModel.addCustomDepartment(dept, uiState.activeWorkspace)
                            },
                            onTaskClick = { taskId ->
                                navController.navigate(Routes.taskDetail(taskId))
                            },
                            onAddTaskClick = {
                                pendingTaskPrefill = null
                                navController.navigate(Routes.taskCreate())
                            },
                            onSwipeMarkDone = { taskId ->
                                viewModel.completeTaskWithUndo(taskId, ::showUndoSnackbar)
                            },
                            onSwipeSnoozeTomorrow = { taskId ->
                                viewModel.snoozeTaskTomorrowWithUndo(taskId, ::showUndoSnackbar)
                            },
                            onRescheduleTask = viewModel::rescheduleTaskDueDate,
                            personalVaultLocked = securityConfig.isPersonalVaultLockEnabled,
                            onRefresh = viewModel::refreshData,
                            onLoadFollowUpNotesMap = viewModel::getFollowUpNotesMap,
                            onSuppressNextAutoLock = lockViewModel::suppressAutoLockForExternalFlow,
                            onShowMessage = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            },
                            onShowExcelSavedSnackbar = ::showExcelSavedSnackbar
                        )
                    }

                    composable(Routes.NOTES) {
                        NotesScreen(
                            uiState = uiState,
                            onWorkspaceSelected = ::handleWorkspaceSelected,
                            onSearchChange = viewModel::setNoteSearchQuery,
                            onSaveNote = { note -> viewModel.saveQuickNote(note) },
                            onTogglePin = viewModel::togglePinQuickNote,
                            onDeleteNote = viewModel::deleteQuickNote,
                            onConvertToTask = { note ->
                                val fallbackTitle = note.title.ifBlank {
                                    note.content.lineSequence().firstOrNull()?.take(80).orEmpty()
                                }
                                pendingTaskPrefill = PendingTaskPrefill(
                                    title = fallbackTitle,
                                    notes = note.content,
                                    sourceNoteId = note.id
                                )
                                navController.navigate(Routes.taskCreate())
                            },
                            showEditorDialog = showNoteEditor,
                            editingNote = editingNote,
                            onOpenEditor = { note ->
                                editingNote = note
                                showNoteEditor = true
                            },
                            onDismissEditor = {
                                showNoteEditor = false
                                editingNote = null
                            },
                            personalVaultLocked = securityConfig.isPersonalVaultLockEnabled,
                            onRefresh = viewModel::refreshData,
                            onSuppressNextAutoLock = lockViewModel::suppressAutoLockForExternalFlow,
                            onShowMessage = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        )
                    }

                    composable(Routes.DIRECTORY) {
                        DirectoryScreen(
                            uiState = uiState,
                            onWorkspaceSelected = ::handleWorkspaceSelected,
                            onSearchChange = viewModel::setContactSearchQuery,
                            onSaveContact = { contact ->
                                viewModel.saveContact(contact)
                            },
                            onDeleteContact = viewModel::deleteContact,
                            showEditorDialog = showContactEditor,
                            editingContact = editingContact,
                            onOpenEditor = { contact ->
                                editingContact = contact
                                showContactEditor = true
                            },
                            onDismissEditor = {
                                showContactEditor = false
                                editingContact = null
                            },
                            personalVaultLocked = securityConfig.isPersonalVaultLockEnabled,
                            onRefresh = viewModel::refreshData
                        )
                    }

                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            uiState = uiState,
                            securityConfig = securityConfig,
                            onSetupInitialPin = lockViewModel::setupInitialPin,
                            onVerifyCurrentPin = lockViewModel::verifyCurrentPin,
                            onSetPinEnabled = lockViewModel::setPinEnabled,
                            onChangePin = lockViewModel::changePin,
                            onSetBiometricEnabled = lockViewModel::setBiometricEnabled,
                            onSetPersonalVaultLockEnabled = lockViewModel::setPersonalVaultLockEnabled,
                            onUpdateSecurityQuestions = lockViewModel::updateSecurityQuestions,
                            onAutoLockTimingChange = lockViewModel::setAutoLockTiming,
                            onSuppressNextAutoLock = lockViewModel::suppressAutoLockForExternalFlow,
                            onPreReminderChange = viewModel::setPreReminderTiming,
                            onQuietHoursChange = viewModel::setQuietHoursConfig,
                            onMorningBriefingChange = viewModel::setMorningBriefingConfig,
                            onHideWidgetTitlesWhenLockedChange = viewModel::setHideWidgetTitlesWhenLocked,
                            onThemeChange = viewModel::setThemePreference,
                            onPersonalWorkspaceNameChange = viewModel::setPersonalWorkspaceName,
                            onWorkspaceAccentColorChange = viewModel::setWorkspaceAccentColor,
                            onUseDynamicWallpaperColorsChange = viewModel::setUseDynamicWallpaperColors,
                            onFontScaleChange = viewModel::setFontScale,
                            onResetAccentColors = viewModel::resetAccentColorsToDefaults,
                            onCountryCodeChange = viewModel::setDefaultCountryCode,
                            onSaveUserProfile = viewModel::saveUserProfile,
                            onScheduleTestReminder = viewModel::scheduleTestReminder,
                            onAddDepartment = { name, ws, cb ->
                                viewModel.addCustomDepartment(name, ws, cb)
                            },
                            onDeleteDepartment = { name, ws ->
                                viewModel.deleteCustomDepartment(name, ws)
                            },
                            onExportBackupJson = viewModel::exportBackupJson,
                            onImportBackupJson = viewModel::importBackupJson,
                            cloudAndUpdateState = cloudAndUpdateState,
                            onSignInWithGoogle = { activityCtx ->
                                viewModel.signInWithGoogle(activityCtx) { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                }
                            },
                            onSignOutGoogle = {
                                viewModel.signOutGoogle { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                }
                            },
                            onSyncCloudNow = {
                                viewModel.syncCloudNow { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                }
                            },
                            onSetCloudAutoSync = viewModel::setCloudAutoSyncEnabled,
                            onExportBackupZipToUri = viewModel::exportBackupZipToUri,
                            onReadBackupBundleFromUri = viewModel::readBackupBundleFromUri,
                            onImportBackupBundle = viewModel::importBackupBundle,
                            onSaveUpdateManifestUrl = viewModel::saveUpdateManifestUrl,
                            onCheckForUpdatesManual = viewModel::checkForUpdatesManual,
                            onDownloadAndInstallUpdate = viewModel::downloadAndInstallUpdate,
                            onResetUpdateDownloadState = viewModel::resetUpdateDownloadState,
                            onShowMessage = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            },
                            modifier = Modifier.statusBarsPadding()
                        )
                    }

                    composable(
                        route = Routes.TASK_EDIT,
                        arguments = listOf(
                            navArgument("taskId") {
                                type = NavType.LongType
                                defaultValue = -1L
                            }
                        )
                    ) { entry ->
                        val argId = entry.arguments?.getLong("taskId") ?: -1L
                        val existingId = if (argId > 0L) argId else null
                        val prefill = if (existingId == null) pendingTaskPrefill else null
                        TaskEditScreen(
                            existingTaskId = existingId,
                            activeWorkspace = uiState.activeWorkspace,
                            loadTask = viewModel::getTaskById,
                            generateTicketId = viewModel::generateNextTicketId,
                            allDepartments = uiState.allDepartments,
                            allContacts = uiState.allContacts,
                            preReminderTiming = uiState.preReminderTiming,
                            onAddCustomDepartment = { name, ws, cb ->
                                viewModel.addCustomDepartment(name, ws, cb)
                            },
                            onSaveTask = { task, onSavedDone ->
                                viewModel.saveTask(task, subtasks = null) {
                                    onSavedDone()
                                }
                            },
                            onBack = {
                                pendingTaskPrefill = null
                                navController.popBackStack()
                            },
                            initialPrefillTitle = prefill?.title,
                            initialPrefillNotes = prefill?.notes,
                            sourceNoteId = prefill?.sourceNoteId,
                            onDeleteOriginalNote = { noteId ->
                                viewModel.deleteQuickNote(noteId)
                            },
                            onSuppressNextAutoLock = lockViewModel::suppressAutoLockForExternalFlow,
                            onShowMessage = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        )
                    }

                    composable(
                        route = Routes.TASK_DETAIL,
                        arguments = listOf(
                            navArgument("taskId") {
                                type = NavType.LongType
                            }
                        )
                    ) { entry ->
                        val taskId = entry.arguments?.getLong("taskId") ?: -1L
                        TaskDetailScreen(
                            taskFlow = viewModel.getTaskByIdFlow(taskId),
                            notesFlow = viewModel.getNotesForTaskFlow(taskId),
                            defaultCountryCode = uiState.defaultCountryCode,
                            personalWorkspaceName = uiState.appearanceConfig.personalWorkspaceName,
                            userProfile = uiState.userProfile,
                            onStatusChange = { status ->
                                viewModel.updateTaskStatus(taskId, status)
                            },
                            onAddFollowUpNote = { note ->
                                viewModel.addFollowUpNote(taskId, note)
                            },
                            onEditClick = {
                                pendingTaskPrefill = null
                                navController.navigate(Routes.taskEdit(taskId))
                            },
                            onDeleteTask = {
                                viewModel.deleteTask(taskId) {
                                    navController.popBackStack()
                                }
                            },
                            onBack = { navController.popBackStack() },
                            onSuppressNextAutoLock = lockViewModel::suppressAutoLockForExternalFlow,
                            onShowMessage = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            },
                            onShowExcelSavedSnackbar = ::showExcelSavedSnackbar
                        )
                    }
                }
            }

            if (showPersonalVaultPinDialog) {
                VerifyCurrentPinDialog(
                    title = "Unlock Personal Vault",
                    pinLength = securityConfig.pinLength,
                    onVerifyPin = lockViewModel::verifyCurrentPin,
                    onVerified = {
                        showPersonalVaultPinDialog = false
                        viewModel.setActiveWorkspace(Workspace.PERSONAL)
                    },
                    onDismiss = { showPersonalVaultPinDialog = false }
                )
            }

            val lockBlocking = isLocked && securityConfig.isPinEnabled && securityConfig.isPinConfigured
            if (!showSplash && !lockBlocking && !uiState.isLoading && !uiState.profileOnboardingCompleted) {
                UserProfileDialog(
                    initialProfile = uiState.userProfile,
                    isOnboarding = true,
                    onSave = { profile ->
                        viewModel.saveUserProfile(profile)
                    },
                    onDismiss = {
                        viewModel.dismissProfileOnboarding()
                    }
                )
            }

            if (lockBlocking) {
                AppLockScreen(
                    config = securityConfig,
                    pinError = pinError,
                    canAutoTriggerBiometric = !showSplash,
                    onClearError = lockViewModel::clearPinError,
                    onAttemptPin = lockViewModel::attemptUnlockWithPin,
                    onBiometricSuccess = lockViewModel::unlockFromBiometric,
                    onVerifySecurityAnswers = lockViewModel::verifySecurityAnswers,
                    onCompleteOfflinePinReset = lockViewModel::completeOfflinePinReset,
                    onSuppressNextAutoLock = lockViewModel::suppressAutoLockForExternalFlow
                )
            }

            AnimatedVisibility(
                visible = showSplash,
                exit = fadeOut()
            ) {
                MedDeskSplashOverlay()
            }
        }
    }
}

@Composable
private fun MedDeskSplashOverlay() {
    val logoScale = remember { Animatable(0.86f) }
    LaunchedEffect(Unit) {
        logoScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surfaceVariant
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.scale(logoScale.value)
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.primary,
                shadowElevation = 8.dp,
                modifier = Modifier.size(104.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_launcher_foreground),
                        contentDescription = "MedDesk Logo",
                        modifier = Modifier.size(104.dp)
                    )
                }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "MedDesk",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Hospital Operations Diary",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
