package com.example.ui.screens

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.AssignmentTurnedIn
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Summarize
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DashboardCardFilter
import com.example.data.model.Workspace
import com.example.ui.DiaryUiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.TaskCard
import com.example.ui.components.WorkspaceTopBar
import com.example.ui.theme.LocalHospColors
import com.example.util.CommunicationUtils
import com.example.util.DateTimeUtils
import com.example.util.HandoverReportGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    uiState: DiaryUiState,
    onWorkspaceSelected: (Workspace) -> Unit,
    onToggleAllTodayWorkspaces: () -> Unit,
    onSummaryCardClick: (DashboardCardFilter) -> Unit,
    onTaskClick: (Long) -> Unit,
    onAddTaskClick: () -> Unit,
    onRefresh: () -> Unit = {},
    personalVaultLocked: Boolean = false,
    onSuppressNextAutoLock: () -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    onShowActionMessage: (String, String, () -> Unit) -> Unit = { msg, _, _ -> onShowMessage(msg) },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val hospColors = LocalHospColors.current
    val todayFormatted = DateTimeUtils.formatDate(System.currentTimeMillis())
    val alarmManager = remember(context) {
        context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    }

    var canScheduleExactAlarms by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else {
                true
            }
        )
    }
    var dismissedExactAlarmBanner by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, alarmManager) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                canScheduleExactAlarms = alarmManager.canScheduleExactAlarms()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var showHandoverSheet by remember { mutableStateOf(false) }
    var isGeneratingPdf by remember { mutableStateOf(false) }
    var pendingLegacyFileName by remember { mutableStateOf(HandoverReportGenerator.defaultTimestampedPdfFileName()) }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isGeneratingPdf = true
                val saveResult = withContext(Dispatchers.IO) {
                    runCatching {
                        val output = context.contentResolver.openOutputStream(uri)
                            ?: throw IllegalStateException("Unable to open destination file.")
                        output.use { stream ->
                            HandoverReportGenerator.writeHandoverPdfToStream(
                                tasks = uiState.allTasks,
                                outputStream = stream,
                                userProfile = uiState.userProfile
                            )
                        }
                    }
                }
                isGeneratingPdf = false
                saveResult.onSuccess {
                    val savedName = pendingLegacyFileName
                    showHandoverSheet = false
                    onShowActionMessage("Saved to Downloads: $savedName", "Open") {
                        HandoverReportGenerator.openPdfUri(context, uri)
                    }
                }.onFailure { err ->
                    onShowMessage(err.message ?: "Failed to save PDF report.")
                }
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        WorkspaceTopBar(
            title = uiState.activeWorkspaceBrandName,
            subtitle = if (uiState.activeWorkspace == Workspace.HOSPITAL) {
                "$todayFormatted • Hospital Operations"
            } else {
                "$todayFormatted • Personal Diary"
            },
            activeWorkspace = uiState.activeWorkspace,
            onWorkspaceSelected = onWorkspaceSelected,
            personalVaultLocked = personalVaultLocked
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
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (uiState.userProfile.fullName.isNotBlank()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Hello, ${uiState.userProfile.fullName}",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.testTag("dashboard_user_greeting")
                                )
                                val subtitleParts = listOf(
                                    uiState.userProfile.designation,
                                    uiState.userProfile.organization
                                ).filter { it.isNotBlank() }
                                if (subtitleParts.isNotEmpty()) {
                                    Text(
                                        text = subtitleParts.joinToString(" • "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        !canScheduleExactAlarms &&
                        !dismissedExactAlarmBanner
                    ) {
                        item {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("dashboard_exact_alarm_banner"),
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Alarm,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        Text(
                                            text = "Enable Exact Reminder Timing",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                    Text(
                                        text = "Grant Alarms & reminders access so due alerts ring sharply on the exact second.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        FilledTonalButton(
                                            onClick = {
                                                onSuppressNextAutoLock()
                                                try {
                                                    val intent = Intent(
                                                        Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM
                                                    ).apply {
                                                        data = Uri.parse("package:${context.packageName}")
                                                    }
                                                    context.startActivity(intent)
                                                } catch (_: Exception) {
                                                    onShowMessage("Open Android Settings -> Apps -> MedDesk -> Alarms & reminders.")
                                                }
                                            },
                                            modifier = Modifier.testTag("dashboard_enable_exact_timing_button")
                                        ) {
                                            Text("Enable Exact Timing")
                                        }
                                        TextButton(
                                            onClick = { dismissedExactAlarmBanner = true },
                                            modifier = Modifier.testTag("dashboard_dismiss_exact_timing_banner")
                                        ) {
                                            Text("Later")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SummaryMetricCard(
                                title = "Overdue",
                                count = uiState.metrics.overdueCount,
                                icon = Icons.Outlined.WarningAmber,
                                accentColor = hospColors.urgentFg,
                                badgeBg = hospColors.urgentBg,
                                onClick = { onSummaryCardClick(DashboardCardFilter.OVERDUE) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("dashboard_card_overdue")
                            )
                            SummaryMetricCard(
                                title = "Due Today",
                                count = uiState.metrics.dueTodayCount,
                                icon = Icons.Outlined.EventAvailable,
                                accentColor = MaterialTheme.colorScheme.primary,
                                badgeBg = MaterialTheme.colorScheme.primaryContainer,
                                onClick = { onSummaryCardClick(DashboardCardFilter.DUE_TODAY) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("dashboard_card_due_today")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SummaryMetricCard(
                                title = "Pending Follow-Ups",
                                count = uiState.metrics.pendingFollowUpsCount,
                                icon = Icons.Outlined.HourglassTop,
                                accentColor = hospColors.highFg,
                                badgeBg = hospColors.highBg,
                                onClick = { onSummaryCardClick(DashboardCardFilter.PENDING_FOLLOW_UPS) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("dashboard_card_pending")
                            )
                            SummaryMetricCard(
                                title = "Completed Today",
                                count = uiState.metrics.completedTodayCount,
                                icon = Icons.Outlined.AssignmentTurnedIn,
                                accentColor = hospColors.doneFg,
                                badgeBg = hospColors.doneBg,
                                onClick = { onSummaryCardClick(DashboardCardFilter.COMPLETED_TODAY) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("dashboard_card_completed_today")
                            )
                        }
                    }
                }

                // End-of-Day Handover is strictly for Hospital shift operations
                if (uiState.activeWorkspace == Workspace.HOSPITAL) {
                    item {
                        FilledTonalButton(
                            onClick = { showHandoverSheet = true },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("eod_handover_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Summarize,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(
                                text = "End-of-Day Handover (Hospital PDF & Text)",
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = if (uiState.showAllTodayWorkspaces) {
                                    "Due Today (All Workspaces)"
                                } else {
                                    "Today's Urgent & Overdue"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = if (uiState.showAllTodayWorkspaces) {
                                    "${uiState.dashboardFocusTasks.size} due today across Hospital & Personal"
                                } else {
                                    "${uiState.dashboardFocusTasks.size} active in ${uiState.activeWorkspace.label}"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilterChip(
                            selected = uiState.showAllTodayWorkspaces,
                            onClick = onToggleAllTodayWorkspaces,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.ViewAgenda,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = "All Today",
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.testTag("dashboard_all_today_chip")
                        )
                    }
                }

                if (uiState.dashboardFocusTasks.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Outlined.CheckCircleOutline,
                            title = if (uiState.showAllTodayWorkspaces) {
                                "No tasks due today"
                            } else {
                                "No urgent or overdue items"
                            },
                            subtitle = when {
                                uiState.showAllTodayWorkspaces ->
                                    "Nothing due today in either Hospital or Personal."
                                uiState.activeWorkspace == Workspace.HOSPITAL ->
                                    "All immediate hospital admin follow-ups are clear for now."
                                else ->
                                    "All urgent or today's personal reminders are clear."
                            },
                            actionLabel = "Log New Task",
                            onAction = onAddTaskClick
                        )
                    }
                } else {
                    items(
                        items = uiState.dashboardFocusTasks,
                        key = { it.id }
                    ) { task ->
                        TaskCard(
                            task = task,
                            onClick = { onTaskClick(task.id) },
                            showWorkspaceBadge = uiState.showAllTodayWorkspaces
                        )
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(72.dp))
                }
            }
            }
        }
    }

    if (showHandoverSheet) {
        val snapshot = remember(uiState.allTasks) {
            HandoverReportGenerator.buildSnapshot(uiState.allTasks)
        }
        val summaryText = remember(uiState.allTasks, uiState.userProfile) {
            HandoverReportGenerator.buildHandoverTextSummary(
                tasks = uiState.allTasks,
                userProfile = uiState.userProfile
            )
        }

        ModalBottomSheet(onDismissRequest = { showHandoverSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "End-of-Day Handover",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Scoped strictly to Hospital tasks — personal items are excluded.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HandoverCountChip(
                        label = "Completed",
                        count = snapshot.completedToday.size,
                        color = hospColors.doneFg,
                        bg = hospColors.doneBg,
                        modifier = Modifier.weight(1f)
                    )
                    HandoverCountChip(
                        label = "In Progress",
                        count = snapshot.inProgress.size,
                        color = MaterialTheme.colorScheme.primary,
                        bg = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    HandoverCountChip(
                        label = "Pending",
                        count = snapshot.pendingOrToDo.size,
                        color = hospColors.highFg,
                        bg = hospColors.highBg,
                        modifier = Modifier.weight(1f)
                    )
                }

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp)
                ) {
                    Text(
                        text = summaryText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp)
                    )
                }

                if (isGeneratingPdf) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onSuppressNextAutoLock()
                            CommunicationUtils.shareText(
                                context = context,
                                subject = "MedDesk End-of-Day Handover",
                                text = summaryText
                            )
                        },
                        enabled = !isGeneratingPdf,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("handover_share_text_button")
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Share Text", maxLines = 1)
                    }

                    Button(
                        onClick = {
                            scope.launch {
                                isGeneratingPdf = true
                                val result = HandoverReportGenerator.generateShareableHandoverPdf(
                                    context = context,
                                    tasks = uiState.allTasks,
                                    userProfile = uiState.userProfile
                                )
                                isGeneratingPdf = false
                                result.onSuccess { uri ->
                                    onSuppressNextAutoLock()
                                    HandoverReportGenerator.sharePdfReport(
                                        context = context,
                                        pdfUri = uri,
                                        subject = "MedDesk End-of-Day Handover PDF"
                                    )
                                }.onFailure { err ->
                                    onShowMessage(err.message ?: "Could not generate handover PDF.")
                                }
                            }
                        },
                        enabled = !isGeneratingPdf,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("handover_share_pdf_button")
                    ) {
                        Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Share PDF", maxLines = 1)
                    }
                }

                FilledTonalButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            scope.launch {
                                isGeneratingPdf = true
                                val saveResult = HandoverReportGenerator.saveHandoverPdfToDownloads(
                                    context = context,
                                    tasks = uiState.allTasks,
                                    userProfile = uiState.userProfile
                                )
                                isGeneratingPdf = false
                                saveResult.onSuccess { saved ->
                                    showHandoverSheet = false
                                    onShowActionMessage(
                                        "Saved to Downloads: ${saved.displayName}",
                                        "Open"
                                    ) {
                                        onSuppressNextAutoLock()
                                        HandoverReportGenerator.openPdfUri(context, saved.uri)
                                    }
                                }.onFailure { err ->
                                    onShowMessage(err.message ?: "Could not save handover PDF.")
                                }
                            }
                        } else {
                            onSuppressNextAutoLock()
                            val fileName = HandoverReportGenerator.defaultTimestampedPdfFileName()
                            pendingLegacyFileName = fileName
                            try {
                                savePdfLauncher.launch(fileName)
                            } catch (e: Exception) {
                                onShowMessage("Could not open file saver: ${e.message ?: "Unavailable"}")
                            }
                        }
                    },
                    enabled = !isGeneratingPdf,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("handover_save_pdf_button")
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Save PDF Report to Downloads")
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun HandoverCountChip(
    label: String,
    count: Int,
    color: Color,
    bg: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = bg
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = color
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = color
            )
        }
    }
}

@Composable
private fun SummaryMetricCard(
    title: String,
    count: Int,
    icon: ImageVector,
    accentColor: Color,
    badgeBg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = badgeBg,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = title,
                            tint = accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    color = accentColor
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 13.sp,
                    lineHeight = 16.sp
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
