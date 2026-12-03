package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.TaskEntity
import com.example.data.model.TaskOwnership
import com.example.data.model.TaskPriority
import com.example.data.model.TaskRecurrence
import com.example.data.model.TaskStatus
import com.example.data.model.Workspace
import com.example.ui.theme.LocalHospColors
import com.example.util.DateTimeUtils

@Composable
fun PriorityBadge(
    priority: TaskPriority,
    modifier: Modifier = Modifier
) {
    val hospColors = LocalHospColors.current
    val (fg, bg) = when (priority) {
        TaskPriority.URGENT -> hospColors.urgentFg to hospColors.urgentBg
        TaskPriority.HIGH -> hospColors.highFg to hospColors.highBg
        TaskPriority.NORMAL -> hospColors.normalFg to hospColors.normalBg
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(fg)
            )
            Text(
                text = priority.label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = fg
            )
        }
    }
}

@Composable
fun StatusBadge(
    status: TaskStatus,
    modifier: Modifier = Modifier
) {
    val hospColors = LocalHospColors.current
    val (fg, bg) = when (status) {
        TaskStatus.TO_DO -> MaterialTheme.colorScheme.secondary to MaterialTheme.colorScheme.secondaryContainer
        TaskStatus.IN_PROGRESS -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.primaryContainer
        TaskStatus.PENDING -> hospColors.highFg to hospColors.highBg
        TaskStatus.DONE -> hospColors.doneFg to hospColors.doneBg
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = bg
    ) {
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun TicketBadge(
    ticketId: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text = ticketId,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun OverdueAgingBadge(
    agingText: String,
    modifier: Modifier = Modifier
) {
    val hospColors = LocalHospColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = hospColors.urgentBg,
        border = BorderStroke(1.dp, hospColors.overdueBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = hospColors.urgentFg,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = agingText,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = hospColors.urgentFg
            )
        }
    }
}

@Composable
fun RecurrenceBadge(
    recurrence: TaskRecurrence,
    modifier: Modifier = Modifier
) {
    if (recurrence == TaskRecurrence.NONE) return
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Repeat,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = recurrence.label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
fun WorkspaceBadge(
    workspace: Workspace,
    modifier: Modifier = Modifier
) {
    val hospColors = LocalHospColors.current
    val (fg, bg) = if (workspace == Workspace.HOSPITAL) {
        hospColors.hospitalAccent to hospColors.hospitalBg
    } else {
        hospColors.personalAccent to hospColors.personalBg
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = bg
    ) {
        Text(
            text = workspace.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskCard(
    task: TaskEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showWorkspaceBadge: Boolean = false
) {
    val hospColors = LocalHospColors.current
    val isOverdue = DateTimeUtils.isOverdue(task)
    val overdueAging = DateTimeUtils.formatOverdueAging(task)
    val isDone = task.statusEnum == TaskStatus.DONE
    val photoCount = task.photoPathList.size

    val containerColor = when {
        isOverdue -> hospColors.overdueBg
        else -> MaterialTheme.colorScheme.surface
    }
    val borderStroke = when {
        isOverdue -> BorderStroke(1.2.dp, hospColors.overdueBorder)
        else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("task_card_${task.ticketId}")
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = borderStroke,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                    TicketBadge(ticketId = task.ticketId)
                    if (showWorkspaceBadge) {
                        WorkspaceBadge(workspace = task.workspaceEnum)
                    }
                    PriorityBadge(priority = task.priorityEnum)
                    if (task.recurrenceEnum != TaskRecurrence.NONE) {
                        RecurrenceBadge(recurrence = task.recurrenceEnum)
                    }
                }
                StatusBadge(status = task.statusEnum)
            }

            if (overdueAging != null) {
                OverdueAgingBadge(
                    agingText = overdueAging,
                    modifier = Modifier.testTag("overdue_aging_badge_${task.ticketId}")
                )
            }

            Text(
                text = task.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (isDone) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MetaItem(
                    icon = Icons.Outlined.Business,
                    text = task.department,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )

                val ownerText = when {
                    task.ownershipEnum == TaskOwnership.MY_TASK && task.assigneeName.isBlank() -> "My Task"
                    task.assigneeName.isNotBlank() -> task.assigneeName
                    else -> task.ownershipEnum.label
                }
                MetaItem(
                    icon = Icons.Outlined.PersonOutline,
                    text = ownerText,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (task.dueAtMillis != null) {
                    val dueColor = if (isOverdue) {
                        hospColors.urgentFg
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    MetaItem(
                        icon = if (isOverdue) Icons.Outlined.WarningAmber else Icons.Outlined.AccessTime,
                        text = DateTimeUtils.formatDueSummary(task),
                        tint = dueColor,
                        bold = isOverdue
                    )
                }

                if (task.reminderEnabled && !isDone && task.dueAtMillis != null) {
                    MetaItem(
                        icon = Icons.Outlined.NotificationsActive,
                        text = "Alert ON",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                if (photoCount > 0) {
                    MetaItem(
                        icon = Icons.Outlined.PhotoCamera,
                        text = if (photoCount == 1) "1 photo" else "$photoCount photos",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun MetaItem(
    icon: ImageVector,
    text: String,
    tint: Color,
    bold: Boolean = false
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
            color = tint,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(52.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Button(onClick = onAction) {
                    Text(actionLabel)
                }
            }
        }
    }
}
