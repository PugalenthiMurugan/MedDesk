package com.example.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppConfig
import com.example.data.backup.BackupSerializer
import com.example.data.backup.BackupZipHelper
import com.example.data.backup.ExtractedBackupBundle
import com.example.data.backup.RestoreMode
import com.example.data.backup.RestoreSummary
import com.example.data.local.ContactEntity
import com.example.data.local.DepartmentEntity
import com.example.data.local.FollowUpNoteEntity
import com.example.data.local.QuickNoteEntity
import com.example.data.local.SubtaskEntity
import com.example.data.local.TaskEntity
import com.example.data.model.DashboardCardFilter
import com.example.data.model.PreReminderTiming
import com.example.data.model.TaskOwnership
import com.example.data.model.TaskPriority
import com.example.data.model.TaskSegmentFilter
import com.example.data.model.TaskStatus
import com.example.data.model.ThemePreference
import com.example.data.model.Workspace
import com.example.data.preferences.AppearanceConfig
import com.example.data.preferences.CloudSyncConfig
import com.example.data.preferences.MorningBriefingConfig
import com.example.data.preferences.QuietHoursConfig
import com.example.data.preferences.SettingsRepository
import com.example.data.preferences.UserProfile
import com.example.data.remote.GoogleAuthHelper
import com.example.data.remote.SignedInAccountSummary
import com.example.data.repository.DiaryRepository
import com.example.data.repository.TaskUndoRecord
import com.example.data.sync.CloudSyncRepository
import com.example.data.sync.CloudSyncWorker
import com.example.updater.AppUpdater
import com.example.updater.UpdateManifest
import com.example.util.DateTimeUtils
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DashboardMetrics(
    val overdueCount: Int = 0,
    val dueTodayCount: Int = 0,
    val pendingFollowUpsCount: Int = 0,
    val completedTodayCount: Int = 0
)

data class TaskFilterState(
    val segment: TaskSegmentFilter = TaskSegmentFilter.ALL,
    val department: String = "All",
    val status: TaskStatus? = null,
    val assigneeFilter: String = "All",
    val dashboardFilter: DashboardCardFilter = DashboardCardFilter.NONE,
    val searchQuery: String = "",
    val showArchive: Boolean = false
)

private data class PreferencesBundle(
    val preReminder: PreReminderTiming = PreReminderTiming.THIRTY_MIN,
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val defaultCountryCode: String = "+91",
    val quietHoursConfig: QuietHoursConfig = QuietHoursConfig(),
    val appearanceConfig: AppearanceConfig = AppearanceConfig(),
    val morningBriefingConfig: MorningBriefingConfig = MorningBriefingConfig(),
    val hideWidgetTitlesWhenLocked: Boolean = false,
    val userProfile: UserProfile = UserProfile(),
    val profileOnboardingCompleted: Boolean = true
)

data class DiaryUiState(
    val activeWorkspace: Workspace = Workspace.HOSPITAL,
    val showAllTodayWorkspaces: Boolean = false,
    val allTasks: List<TaskEntity> = emptyList(),
    val workspaceTasks: List<TaskEntity> = emptyList(),
    val filteredTasks: List<TaskEntity> = emptyList(),
    val archivedCount: Int = 0,
    val dashboardFocusTasks: List<TaskEntity> = emptyList(),
    val metrics: DashboardMetrics = DashboardMetrics(),
    val subtasksByTaskId: Map<Long, List<SubtaskEntity>> = emptyMap(),
    val allQuickNotes: List<QuickNoteEntity> = emptyList(),
    val filteredQuickNotes: List<QuickNoteEntity> = emptyList(),
    val noteSearchQuery: String = "",
    val allContacts: List<ContactEntity> = emptyList(),
    val contacts: List<ContactEntity> = emptyList(),
    val filteredContacts: List<ContactEntity> = emptyList(),
    val contactSearchQuery: String = "",
    val allDepartments: List<DepartmentEntity> = emptyList(),
    val departments: List<DepartmentEntity> = emptyList(),
    val availableAssignees: List<String> = emptyList(),
    val filterState: TaskFilterState = TaskFilterState(),
    val preReminderTiming: PreReminderTiming = PreReminderTiming.THIRTY_MIN,
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val defaultCountryCode: String = "+91",
    val quietHoursConfig: QuietHoursConfig = QuietHoursConfig(),
    val appearanceConfig: AppearanceConfig = AppearanceConfig(),
    val morningBriefingConfig: MorningBriefingConfig = MorningBriefingConfig(),
    val hideWidgetTitlesWhenLocked: Boolean = false,
    val userProfile: UserProfile = UserProfile(),
    val profileOnboardingCompleted: Boolean = true,
    val isRefreshing: Boolean = false,
    val isLoading: Boolean = true
) {
    val activeWorkspaceBrandName: String
        get() = if (activeWorkspace == Workspace.PERSONAL) {
            appearanceConfig.personalWorkspaceName
        } else {
            "MedDesk"
        }
}

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(val progressPercent: Int) : UpdateDownloadState
    data class Downloaded(val apkFile: File) : UpdateDownloadState
    data class Error(val message: String) : UpdateDownloadState
}

data class CloudAndUpdateUiState(
    val signedInAccount: SignedInAccountSummary? = null,
    val cloudSyncConfig: CloudSyncConfig = CloudSyncConfig(),
    val isSigningIn: Boolean = false,
    val isSyncing: Boolean = false,
    val manifestUrlOverride: String = "",
    val availableUpdateCode: Int = 0,
    val availableUpdateManifest: UpdateManifest? = null,
    val isCheckingUpdate: Boolean = false,
    val updateDownloadState: UpdateDownloadState = UpdateDownloadState.Idle
)

class DiaryViewModel(
    private val repository: DiaryRepository,
    private val cloudSyncRepository: CloudSyncRepository? = null,
    private val settingsRepository: SettingsRepository? = null,
    private val appContext: Context? = null
) : ViewModel() {

    private val activeWorkspace = MutableStateFlow(Workspace.HOSPITAL)
    private val showAllTodayWorkspaces = MutableStateFlow(false)
    private val filterState = MutableStateFlow(TaskFilterState())
    private val contactSearchQuery = MutableStateFlow("")
    private val noteSearchQuery = MutableStateFlow("")
    private val refreshTick = MutableStateFlow(0L)
    private val isRefreshingState = MutableStateFlow(false)

    private val isSigningInState = MutableStateFlow(false)
    private val isSyncingState = MutableStateFlow(false)
    private val availableUpdateManifestState = MutableStateFlow<UpdateManifest?>(null)
    private val isCheckingUpdateState = MutableStateFlow(false)
    private val updateDownloadState = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)

    val cloudAndUpdateState: StateFlow<CloudAndUpdateUiState> = combine(
        GoogleAuthHelper.observeAuthState(context = appContext),
        settingsRepository?.cloudSyncConfigFlow ?: MutableStateFlow(CloudSyncConfig()),
        isSigningInState,
        isSyncingState,
        settingsRepository?.updateManifestUrlOverrideFlow ?: MutableStateFlow(""),
        settingsRepository?.availableUpdateCodeFlow ?: MutableStateFlow(0),
        availableUpdateManifestState,
        isCheckingUpdateState,
        updateDownloadState
    ) { values ->
        val account = values[0] as SignedInAccountSummary?
        val syncCfg = values[1] as CloudSyncConfig
        val signingIn = values[2] as Boolean
        val syncing = values[3] as Boolean
        val manifestOverride = values[4] as String
        val cachedCode = values[5] as Int
        val manifest = values[6] as UpdateManifest?
        val checking = values[7] as Boolean
        val dlState = values[8] as UpdateDownloadState
        CloudAndUpdateUiState(
            signedInAccount = account,
            cloudSyncConfig = syncCfg,
            isSigningIn = signingIn,
            isSyncing = syncing,
            manifestUrlOverride = manifestOverride,
            availableUpdateCode = cachedCode,
            availableUpdateManifest = manifest,
            isCheckingUpdate = checking,
            updateDownloadState = dlState
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = CloudAndUpdateUiState()
    )

    private val preferencesBundleFlow: Flow<PreferencesBundle> = combine(
        repository.preReminderTimingFlow,
        repository.themePreferenceFlow,
        repository.defaultCountryCodeFlow,
        repository.quietHoursConfigFlow,
        repository.appearanceConfigFlow,
        repository.morningBriefingConfigFlow,
        repository.hideWidgetTitlesWhenLockedFlow,
        repository.userProfileFlow,
        repository.profileOnboardingCompletedFlow
    ) { values ->
        PreferencesBundle(
            preReminder = values[0] as PreReminderTiming,
            themePreference = values[1] as ThemePreference,
            defaultCountryCode = values[2] as String,
            quietHoursConfig = values[3] as QuietHoursConfig,
            appearanceConfig = values[4] as AppearanceConfig,
            morningBriefingConfig = values[5] as MorningBriefingConfig,
            hideWidgetTitlesWhenLocked = values[6] as Boolean,
            userProfile = values[7] as UserProfile,
            profileOnboardingCompleted = values[8] as Boolean
        )
    }

    private data class CoreDataBundle(
        val tasks: List<TaskEntity>,
        val subtasks: List<SubtaskEntity>,
        val quickNotes: List<QuickNoteEntity>,
        val contacts: List<ContactEntity>,
        val departments: List<DepartmentEntity>
    )

    private val coreDataFlow: Flow<CoreDataBundle> = combine(
        repository.allTasksFlow,
        repository.allSubtasksFlow,
        repository.allQuickNotesFlow,
        repository.allContactsFlow,
        repository.allDepartmentsFlow
    ) { tasks, subtasks, quickNotes, contacts, departments ->
        CoreDataBundle(
            tasks = tasks,
            subtasks = subtasks,
            quickNotes = quickNotes,
            contacts = contacts,
            departments = departments
        )
    }

    private data class UiMetaBundle(
        val workspace: Workspace,
        val allToday: Boolean,
        val isRefreshing: Boolean,
        val refreshTick: Long
    )

    private val uiMetaFlow: Flow<UiMetaBundle> = combine(
        activeWorkspace,
        showAllTodayWorkspaces,
        isRefreshingState,
        refreshTick
    ) { workspace, allToday, refreshing, tick ->
        UiMetaBundle(
            workspace = workspace,
            allToday = allToday,
            isRefreshing = refreshing,
            refreshTick = tick
        )
    }

    val uiState: StateFlow<DiaryUiState> = combine(
        coreDataFlow,
        preferencesBundleFlow,
        filterState,
        contactSearchQuery,
        noteSearchQuery,
        uiMetaFlow
    ) { values ->
        val core = values[0] as CoreDataBundle
        val prefs = values[1] as PreferencesBundle
        val filters = values[2] as TaskFilterState
        val contactQuery = values[3] as String
        val noteQuery = values[4] as String
        val meta = values[5] as UiMetaBundle
        val currentWorkspace = meta.workspace
        val allToday = meta.allToday

        val now = maxOf(System.currentTimeMillis(), meta.refreshTick)
        val workspaceTasks = core.tasks.filter { it.workspaceEnum == currentWorkspace }
        val workspaceContacts = core.contacts.filter { it.workspaceEnum == currentWorkspace }
        val workspaceDepartments = core.departments.filter { it.workspaceEnum == currentWorkspace }
        val workspaceNotes = core.quickNotes.filter { it.workspaceEnum == currentWorkspace }
        val subtasksByTaskId = core.subtasks.groupBy { it.taskId }

        val overdueTasks = workspaceTasks.filter { DateTimeUtils.isOverdue(it, now) }
        val dueTodayTasks = workspaceTasks.filter { DateTimeUtils.isDueToday(it, now) }
        val pendingTasks = workspaceTasks.filter { it.statusEnum == TaskStatus.PENDING }
        val completedTodayTasks = workspaceTasks.filter { DateTimeUtils.isCompletedToday(it, now) }

        val metrics = DashboardMetrics(
            overdueCount = overdueTasks.size,
            dueTodayCount = dueTodayTasks.size,
            pendingFollowUpsCount = pendingTasks.size,
            completedTodayCount = completedTodayTasks.size
        )

        val focusTasks = if (allToday) {
            core.tasks.filter { task ->
                DateTimeUtils.isDueToday(task, now)
            }.sortedWith(
                compareBy<TaskEntity>(
                    { it.statusEnum == TaskStatus.DONE },
                    { !DateTimeUtils.isOverdue(it, now) },
                    { it.priorityEnum.sortWeight },
                    { it.dueAtMillis ?: Long.MAX_VALUE }
                )
            )
        } else {
            workspaceTasks.filter { task ->
                task.statusEnum.isOpen && (
                    DateTimeUtils.isOverdue(task, now) ||
                        DateTimeUtils.isDueToday(task, now) ||
                        task.priorityEnum == TaskPriority.URGENT
                    )
            }.sortedWith(
                compareBy<TaskEntity>(
                    { !DateTimeUtils.isOverdue(it, now) },
                    { it.priorityEnum.sortWeight },
                    { it.dueAtMillis ?: Long.MAX_VALUE }
                )
            )
        }

        val assignees = workspaceTasks
            .map { it.assigneeName.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sortedBy { it.lowercase() }

        val archivedCount = workspaceTasks.count { DateTimeUtils.isArchivedCompletedTask(it, now) }
        val filteredTasks = applyTaskFilters(workspaceTasks, filters, now)

        val trimmedContactQuery = contactQuery.trim()
        val filteredContacts = if (trimmedContactQuery.isEmpty()) {
            workspaceContacts
        } else {
            workspaceContacts.filter { c ->
                c.name.contains(trimmedContactQuery, ignoreCase = true) ||
                    c.roleOrDepartment.contains(trimmedContactQuery, ignoreCase = true) ||
                    c.phone.contains(trimmedContactQuery, ignoreCase = true) ||
                    c.email.contains(trimmedContactQuery, ignoreCase = true)
            }
        }

        val trimmedNoteQuery = noteQuery.trim()
        val filteredNotes = if (trimmedNoteQuery.isEmpty()) {
            workspaceNotes
        } else {
            workspaceNotes.filter { n ->
                n.title.contains(trimmedNoteQuery, ignoreCase = true) ||
                    n.content.contains(trimmedNoteQuery, ignoreCase = true)
            }
        }

        DiaryUiState(
            activeWorkspace = currentWorkspace,
            showAllTodayWorkspaces = allToday,
            allTasks = core.tasks,
            workspaceTasks = workspaceTasks,
            filteredTasks = filteredTasks,
            archivedCount = archivedCount,
            dashboardFocusTasks = focusTasks,
            metrics = metrics,
            subtasksByTaskId = subtasksByTaskId,
            allQuickNotes = core.quickNotes,
            filteredQuickNotes = filteredNotes,
            noteSearchQuery = noteQuery,
            allContacts = core.contacts,
            contacts = workspaceContacts,
            filteredContacts = filteredContacts,
            contactSearchQuery = contactQuery,
            allDepartments = core.departments,
            departments = workspaceDepartments,
            availableAssignees = assignees,
            filterState = filters,
            preReminderTiming = prefs.preReminder,
            themePreference = prefs.themePreference,
            defaultCountryCode = prefs.defaultCountryCode,
            quietHoursConfig = prefs.quietHoursConfig,
            appearanceConfig = prefs.appearanceConfig,
            morningBriefingConfig = prefs.morningBriefingConfig,
            hideWidgetTitlesWhenLocked = prefs.hideWidgetTitlesWhenLocked,
            userProfile = prefs.userProfile,
            profileOnboardingCompleted = prefs.profileOnboardingCompleted,
            isRefreshing = meta.isRefreshing,
            isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DiaryUiState()
    )

    private fun applyTaskFilters(
        tasks: List<TaskEntity>,
        filters: TaskFilterState,
        now: Long
    ): List<TaskEntity> {
        val query = filters.searchQuery.trim()
        return tasks.filter { task ->
            val isArchived = DateTimeUtils.isArchivedCompletedTask(task, now)
            val matchesArchive = if (filters.showArchive) {
                isArchived
            } else {
                !isArchived
            }

            val matchesDashboard = when (filters.dashboardFilter) {
                DashboardCardFilter.NONE -> true
                DashboardCardFilter.OVERDUE -> DateTimeUtils.isOverdue(task, now)
                DashboardCardFilter.DUE_TODAY -> DateTimeUtils.isDueToday(task, now)
                DashboardCardFilter.PENDING_FOLLOW_UPS -> task.statusEnum == TaskStatus.PENDING
                DashboardCardFilter.COMPLETED_TODAY -> DateTimeUtils.isCompletedToday(task, now)
            }

            val matchesSegment = when (filters.segment) {
                TaskSegmentFilter.ALL -> true
                TaskSegmentFilter.MY_TASKS -> task.ownershipEnum == TaskOwnership.MY_TASK
                TaskSegmentFilter.ASSIGNED -> task.ownershipEnum == TaskOwnership.ASSIGNED
            }

            val matchesDept = filters.department == "All" ||
                task.department.equals(filters.department, ignoreCase = true)

            val matchesStatus = if (filters.showArchive) {
                task.statusEnum == TaskStatus.DONE
            } else {
                filters.status == null || task.statusEnum == filters.status
            }

            val matchesAssignee = filters.assigneeFilter == "All" ||
                task.assigneeName.equals(filters.assigneeFilter, ignoreCase = true)

            val matchesSearch = query.isEmpty() ||
                task.ticketId.contains(query, ignoreCase = true) ||
                task.title.contains(query, ignoreCase = true) ||
                task.notes.contains(query, ignoreCase = true) ||
                task.department.contains(query, ignoreCase = true) ||
                task.assigneeName.contains(query, ignoreCase = true)

            matchesArchive && matchesDashboard && matchesSegment && matchesDept &&
                matchesStatus && matchesAssignee && matchesSearch
        }
    }

    fun setActiveWorkspace(workspace: Workspace) {
        if (activeWorkspace.value != workspace) {
            activeWorkspace.value = workspace
            filterState.update {
                it.copy(
                    department = "All",
                    assigneeFilter = "All",
                    dashboardFilter = DashboardCardFilter.NONE
                )
            }
        }
    }

    fun toggleShowAllTodayWorkspaces() {
        showAllTodayWorkspaces.update { !it }
    }

    fun getTaskByIdFlow(taskId: Long): Flow<TaskEntity?> = repository.getTaskByIdFlow(taskId)

    fun getNotesForTaskFlow(taskId: Long): Flow<List<FollowUpNoteEntity>> =
        repository.getNotesForTaskFlow(taskId)

    fun getSubtasksForTaskFlow(taskId: Long): Flow<List<SubtaskEntity>> =
        repository.getSubtasksForTaskFlow(taskId)

    suspend fun getTaskById(taskId: Long): TaskEntity? = repository.getTaskById(taskId)

    suspend fun getSubtasksForTaskSync(taskId: Long): List<SubtaskEntity> =
        repository.getSubtasksForTaskSync(taskId)

    suspend fun generateNextTicketId(workspace: Workspace = activeWorkspace.value): String =
        repository.generateNextTicketId(workspace)

    fun setSegmentFilter(segment: TaskSegmentFilter) {
        filterState.update { it.copy(segment = segment) }
    }

    fun setDepartmentFilter(department: String) {
        filterState.update { it.copy(department = department) }
    }

    fun setStatusFilter(status: TaskStatus?) {
        filterState.update { it.copy(status = status, showArchive = false) }
    }

    fun toggleArchiveFilter() {
        filterState.update { current ->
            val nextArchive = !current.showArchive
            current.copy(
                showArchive = nextArchive,
                status = if (nextArchive) null else current.status,
                dashboardFilter = if (nextArchive) DashboardCardFilter.NONE else current.dashboardFilter
            )
        }
    }

    fun setAssigneeFilter(assignee: String) {
        filterState.update { it.copy(assigneeFilter = assignee) }
    }

    fun setSearchQuery(query: String) {
        filterState.update { it.copy(searchQuery = query) }
    }

    fun applyDashboardFilter(filter: DashboardCardFilter) {
        filterState.update {
            TaskFilterState(dashboardFilter = filter)
        }
    }

    fun clearDashboardFilter() {
        filterState.update { it.copy(dashboardFilter = DashboardCardFilter.NONE) }
    }

    fun resetAllTaskFilters() {
        filterState.value = TaskFilterState()
    }

    fun setContactSearchQuery(query: String) {
        contactSearchQuery.value = query
    }

    fun setNoteSearchQuery(query: String) {
        noteSearchQuery.value = query
    }

    fun saveTask(
        task: TaskEntity,
        subtasks: List<SubtaskEntity>? = null,
        onSaved: (Long) -> Unit = {}
    ) {
        viewModelScope.launch {
            val savedId = repository.saveTask(task, subtasks)
            onSaved(savedId)
        }
    }

    fun updateTaskStatus(taskId: Long, status: TaskStatus) {
        viewModelScope.launch {
            repository.updateTaskStatus(taskId, status)
        }
    }

    fun completeTaskWithUndo(taskId: Long, onUndoReady: (TaskUndoRecord) -> Unit) {
        viewModelScope.launch {
            repository.completeTaskWithUndo(taskId)?.let(onUndoReady)
        }
    }

    fun snoozeTaskTomorrowWithUndo(taskId: Long, onUndoReady: (TaskUndoRecord) -> Unit) {
        viewModelScope.launch {
            repository.snoozeTaskTomorrowWithUndo(taskId)?.let(onUndoReady)
        }
    }

    fun undoTaskSwipe(record: TaskUndoRecord) {
        viewModelScope.launch {
            repository.undoTaskSwipe(record)
        }
    }

    fun rescheduleTaskDueDate(taskId: Long, newDateMillis: Long) {
        viewModelScope.launch {
            repository.rescheduleTaskDueDate(taskId, newDateMillis)
        }
    }

    fun deleteTask(taskId: Long, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteTask(taskId)
            onDeleted()
        }
    }

    fun addFollowUpNote(taskId: Long, note: String) {
        viewModelScope.launch {
            repository.addFollowUpNote(taskId, note)
        }
    }

    fun addSubtask(taskId: Long, title: String) {
        viewModelScope.launch {
            repository.addSubtask(taskId, title)
        }
    }

    fun toggleSubtask(subtaskId: Long, isCompleted: Boolean) {
        viewModelScope.launch {
            repository.toggleSubtask(subtaskId, isCompleted)
        }
    }

    fun deleteSubtask(subtaskId: Long) {
        viewModelScope.launch {
            repository.deleteSubtask(subtaskId)
        }
    }

    fun saveQuickNote(note: QuickNoteEntity, onSaved: (Long) -> Unit = {}) {
        viewModelScope.launch {
            val id = repository.saveQuickNote(note)
            onSaved(id)
        }
    }

    fun togglePinQuickNote(noteId: Long, pinned: Boolean) {
        viewModelScope.launch {
            repository.togglePinQuickNote(noteId, pinned)
        }
    }

    fun deleteQuickNote(noteId: Long) {
        viewModelScope.launch {
            repository.deleteQuickNote(noteId)
        }
    }

    fun saveContact(contact: ContactEntity, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            repository.saveContact(contact)
            onSaved()
        }
    }

    fun deleteContact(contactId: Long) {
        viewModelScope.launch {
            repository.deleteContact(contactId)
        }
    }

    fun addCustomDepartment(
        name: String,
        workspace: Workspace = activeWorkspace.value,
        onResult: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            val added = repository.addCustomDepartment(name, workspace)
            onResult(added)
        }
    }

    fun deleteCustomDepartment(
        name: String,
        workspace: Workspace = activeWorkspace.value
    ) {
        viewModelScope.launch {
            repository.deleteCustomDepartment(name, workspace)
            if (filterState.value.department.equals(name, ignoreCase = true)) {
                filterState.update { it.copy(department = "All") }
            }
        }
    }

    fun setPreReminderTiming(timing: PreReminderTiming) {
        viewModelScope.launch {
            repository.setPreReminderTiming(timing)
        }
    }

    fun setThemePreference(theme: ThemePreference) {
        viewModelScope.launch {
            repository.setThemePreference(theme)
        }
    }

    fun setDefaultCountryCode(code: String) {
        viewModelScope.launch {
            repository.setDefaultCountryCode(code)
        }
    }

    fun setQuietHoursConfig(config: QuietHoursConfig) {
        viewModelScope.launch {
            repository.setQuietHoursConfig(config)
        }
    }

    fun setPersonalWorkspaceName(name: String) {
        viewModelScope.launch {
            repository.setPersonalWorkspaceName(name)
        }
    }

    fun setWorkspaceAccentColor(workspace: Workspace, argb: Long) {
        viewModelScope.launch {
            repository.setWorkspaceAccentColor(workspace, argb)
        }
    }

    fun setUseDynamicWallpaperColors(enabled: Boolean) {
        viewModelScope.launch {
            repository.setUseDynamicWallpaperColors(enabled)
        }
    }

    fun setFontScale(scale: Float) {
        viewModelScope.launch {
            repository.setFontScale(scale)
        }
    }

    fun resetAccentColorsToDefaults() {
        viewModelScope.launch {
            repository.resetAccentColorsToDefaults()
        }
    }

    fun setMorningBriefingConfig(config: MorningBriefingConfig) {
        viewModelScope.launch {
            repository.setMorningBriefingConfig(config)
        }
    }

    fun setHideWidgetTitlesWhenLocked(hide: Boolean) {
        viewModelScope.launch {
            repository.setHideWidgetTitlesWhenLocked(hide)
        }
    }

    fun saveUserProfile(profile: UserProfile, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            repository.setUserProfile(profile)
            onSaved()
        }
    }

    fun dismissProfileOnboarding() {
        viewModelScope.launch {
            repository.dismissProfileOnboarding()
        }
    }

    fun refreshData() {
        if (isRefreshingState.value) return
        viewModelScope.launch {
            isRefreshingState.value = true
            try {
                repository.syncAllContactsToTasks()
                refreshTick.value = System.currentTimeMillis()
            } finally {
                delay(280L)
                isRefreshingState.value = false
            }
        }
    }

    fun canScheduleExactAlarms(): Boolean = repository.canScheduleExactAlarms()

    fun scheduleTestReminder() {
        repository.scheduleTestReminderIn5Seconds()
    }

    suspend fun getFollowUpNotesMap(taskIds: Collection<Long>): Map<Long, List<FollowUpNoteEntity>> =
        repository.getFollowUpNotesMapSync(taskIds)

    suspend fun exportBackupJson(): String = repository.exportBackupJson()

    suspend fun importBackupJson(json: String, mode: RestoreMode): Result<RestoreSummary> =
        repository.importBackupJson(json, mode)

    suspend fun exportBackupZipToUri(uri: Uri): Result<Int> {
        val ctx = appContext ?: return Result.failure(IllegalStateException("Context unavailable"))
        val json = repository.exportBackupJson()
        return BackupZipHelper.exportZipToUri(ctx, uri, json)
    }

    suspend fun readBackupBundleFromUri(uri: Uri): Result<ExtractedBackupBundle> {
        val ctx = appContext ?: return Result.failure(IllegalStateException("Context unavailable"))
        return BackupZipHelper.readBackupFromUri(ctx, uri, BackupSerializer())
    }

    suspend fun importBackupBundle(
        bundle: ExtractedBackupBundle,
        mode: RestoreMode
    ): Result<RestoreSummary> {
        return repository.importBackupJson(bundle.payloadJson, mode).map { summary ->
            summary.copy(photosRestored = bundle.photosRestored)
        }
    }

    fun signInWithGoogle(activityContext: Context, onMessage: (String) -> Unit) {
        if (isSigningInState.value) return
        viewModelScope.launch {
            isSigningInState.value = true
            val result = GoogleAuthHelper.signInWithGoogle(activityContext)
            isSigningInState.value = false
            result.onSuccess { account ->
                appContext?.let { ctx ->
                    val autoSync = settingsRepository?.getCloudSyncConfig()?.autoSyncEnabled ?: true
                    CloudSyncWorker.schedulePeriodicSync(ctx, autoSync)
                }
                onMessage("Signed in as ${account.email.ifBlank { account.displayName }}. Starting sync...")
                syncCloudNow(onMessage)
            }.onFailure { err ->
                onMessage(err.message ?: "Google Sign-In failed.")
            }
        }
    }

    fun signOutGoogle(onMessage: (String) -> Unit) {
        val ctx = appContext ?: return
        viewModelScope.launch {
            GoogleAuthHelper.signOut(ctx) {
                CloudSyncWorker.schedulePeriodicSync(ctx, false)
            }
            onMessage("Signed out. MedDesk remains 100% functional offline.")
        }
    }

    fun setCloudAutoSyncEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository?.setCloudAutoSyncEnabled(enabled)
            appContext?.let { ctx ->
                CloudSyncWorker.schedulePeriodicSync(ctx, enabled)
            }
        }
    }

    fun syncCloudNow(onMessage: (String) -> Unit = {}) {
        val syncRepo = cloudSyncRepository ?: return
        if (isSyncingState.value) return
        viewModelScope.launch {
            isSyncingState.value = true
            val result = syncRepo.syncNow()
            isSyncingState.value = false
            result.onSuccess { res ->
                onMessage("Cloud sync complete (${res.pushedCount} pushed, ${res.pulledCount} pulled).")
            }.onFailure { err ->
                onMessage("Cloud sync failed: ${err.message ?: "Check internet connection"}")
            }
        }
    }

    fun saveUpdateManifestUrl(url: String) {
        viewModelScope.launch {
            settingsRepository?.setUpdateManifestUrlOverride(url)
        }
    }

    fun checkForUpdateSilentlyOnWifiStartup() {
        val ctx = appContext ?: return
        if (!AppUpdater.isOnWifi(ctx)) return
        viewModelScope.launch {
            val overrideUrl = settingsRepository?.getUpdateManifestUrlOverride().orEmpty()
            val url = overrideUrl.ifBlank { AppConfig.UPDATE_MANIFEST_URL }
            if (url.contains("YOUR_GITHUB_USERNAME", ignoreCase = true)) return@launch
            val result = AppUpdater.checkForUpdate(url)
            val manifest = result.getOrNull()
            if (manifest != null) {
                availableUpdateManifestState.value = manifest
                settingsRepository?.saveCachedAvailableUpdate(
                    versionCode = manifest.versionCode,
                    versionName = manifest.versionName,
                    changelog = manifest.changelog,
                    apkUrl = manifest.apkUrl
                )
            } else if (result.isSuccess) {
                settingsRepository?.clearCachedAvailableUpdate()
            }
        }
    }

    fun checkForUpdatesManual(
        onUpdateFound: (UpdateManifest) -> Unit,
        onUpToDateOrError: (String) -> Unit
    ) {
        if (isCheckingUpdateState.value) return
        viewModelScope.launch {
            isCheckingUpdateState.value = true
            val overrideUrl = settingsRepository?.getUpdateManifestUrlOverride().orEmpty()
            val url = overrideUrl.ifBlank { AppConfig.UPDATE_MANIFEST_URL }
            val result = AppUpdater.checkForUpdate(url)
            isCheckingUpdateState.value = false
            result.onSuccess { manifest ->
                if (manifest != null) {
                    availableUpdateManifestState.value = manifest
                    settingsRepository?.saveCachedAvailableUpdate(
                        versionCode = manifest.versionCode,
                        versionName = manifest.versionName,
                        changelog = manifest.changelog,
                        apkUrl = manifest.apkUrl
                    )
                    onUpdateFound(manifest)
                } else {
                    settingsRepository?.clearCachedAvailableUpdate()
                    onUpToDateOrError("MedDesk is up to date.")
                }
            }.onFailure { err ->
                onUpToDateOrError(err.message ?: "Unable to check for updates.")
            }
        }
    }

    fun downloadAndInstallUpdate(
        manifest: UpdateManifest,
        onReadyToInstall: (File) -> Unit
    ) {
        val ctx = appContext ?: return
        if (updateDownloadState.value is UpdateDownloadState.Downloading) return
        viewModelScope.launch {
            updateDownloadState.value = UpdateDownloadState.Downloading(0)
            val result = AppUpdater.downloadApk(ctx, manifest.apkUrl) { pct ->
                updateDownloadState.value = UpdateDownloadState.Downloading(pct)
            }
            result.onSuccess { apkFile ->
                updateDownloadState.value = UpdateDownloadState.Downloaded(apkFile)
                onReadyToInstall(apkFile)
            }.onFailure { err ->
                updateDownloadState.value = UpdateDownloadState.Error(
                    err.message ?: "Failed to download APK update."
                )
            }
        }
    }

    fun resetUpdateDownloadState() {
        if (updateDownloadState.value !is UpdateDownloadState.Downloading) {
            updateDownloadState.value = UpdateDownloadState.Idle
        }
    }

    class Factory(
        private val repository: DiaryRepository,
        private val cloudSyncRepository: CloudSyncRepository? = null,
        private val settingsRepository: SettingsRepository? = null,
        private val appContext: Context? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DiaryViewModel(
                repository = repository,
                cloudSyncRepository = cloudSyncRepository,
                settingsRepository = settingsRepository,
                appContext = appContext
            ) as T
        }
    }
}
