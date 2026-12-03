package com.example.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CalendarViewWeek
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.local.TaskEntity
import com.example.ui.theme.LocalHospColors
import com.example.util.DateTimeUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private data class DayKey(
    val year: Int,
    val month: Int,
    val dayOfMonth: Int
)

private fun dayKeyFromMillis(millis: Long): DayKey {
    val cal = Calendar.getInstance().apply { timeInMillis = millis }
    return DayKey(
        year = cal.get(Calendar.YEAR),
        month = cal.get(Calendar.MONTH),
        dayOfMonth = cal.get(Calendar.DAY_OF_MONTH)
    )
}

private fun dayKeyToCalendar(key: DayKey): Calendar {
    return Calendar.getInstance().apply {
        set(Calendar.YEAR, key.year)
        set(Calendar.MONTH, key.month)
        set(Calendar.DAY_OF_MONTH, key.dayOfMonth)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksCalendarView(
    tasks: List<TaskEntity>,
    onTaskClick: (Long) -> Unit,
    onRescheduleTask: (Long, Long) -> Unit,
    onAddTaskClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hospColors = LocalHospColors.current
    val todayKey = remember { dayKeyFromMillis(System.currentTimeMillis()) }

    var displayedYear by remember { mutableStateOf(todayKey.year) }
    var displayedMonth by remember { mutableStateOf(todayKey.month) }
    var selectedDay by remember { mutableStateOf(todayKey) }
    var isWeekCollapsed by rememberSaveable { mutableStateOf(false) }
    var taskPendingReschedule by remember { mutableStateOf<TaskEntity?>(null) }

    val tasksByDay = remember(tasks) {
        tasks.filter { it.dueAtMillis != null }
            .groupBy { dayKeyFromMillis(it.dueAtMillis!!) }
    }

    val headerTitle = remember(displayedYear, displayedMonth, selectedDay, isWeekCollapsed) {
        val cal = if (isWeekCollapsed) {
            dayKeyToCalendar(selectedDay)
        } else {
            Calendar.getInstance().apply {
                set(Calendar.YEAR, displayedYear)
                set(Calendar.MONTH, displayedMonth)
                set(Calendar.DAY_OF_MONTH, 1)
            }
        }
        SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(cal.time)
    }

    val monthCells = remember(displayedYear, displayedMonth) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, displayedYear)
            set(Calendar.MONTH, displayedMonth)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val firstDayOffset = cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val totalCells = ((firstDayOffset + daysInMonth + 6) / 7) * 7
        List(totalCells) { index ->
            val dayNum = index - firstDayOffset + 1
            if (dayNum in 1..daysInMonth) DayKey(displayedYear, displayedMonth, dayNum) else null
        }
    }

    val weekStripCells = remember(selectedDay) {
        val cal = dayKeyToCalendar(selectedDay)
        val offsetFromSunday = cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY
        cal.add(Calendar.DAY_OF_YEAR, -offsetFromSunday)
        List(7) {
            val key = DayKey(
                year = cal.get(Calendar.YEAR),
                month = cal.get(Calendar.MONTH),
                dayOfMonth = cal.get(Calendar.DAY_OF_MONTH)
            )
            cal.add(Calendar.DAY_OF_YEAR, 1)
            key
        }
    }

    val selectedDayTasks = remember(tasksByDay, selectedDay) {
        tasksByDay[selectedDay].orEmpty().sortedBy { it.dueAtMillis ?: Long.MAX_VALUE }
    }

    val selectedDayFormatted = remember(selectedDay) {
        SimpleDateFormat("EEE, dd MMM yyyy", Locale.getDefault()).format(dayKeyToCalendar(selectedDay).time)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("tasks_calendar_view"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    if (isWeekCollapsed) {
                                        val cal = dayKeyToCalendar(selectedDay).apply {
                                            add(Calendar.DAY_OF_YEAR, -7)
                                        }
                                        val shifted = dayKeyFromMillis(cal.timeInMillis)
                                        selectedDay = shifted
                                        displayedYear = shifted.year
                                        displayedMonth = shifted.month
                                    } else {
                                        if (displayedMonth == Calendar.JANUARY) {
                                            displayedMonth = Calendar.DECEMBER
                                            displayedYear -= 1
                                        } else {
                                            displayedMonth -= 1
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("calendar_prev_month")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                                    contentDescription = if (isWeekCollapsed) "Previous week" else "Previous month",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Text(
                                text = headerTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(
                                onClick = {
                                    if (isWeekCollapsed) {
                                        val cal = dayKeyToCalendar(selectedDay).apply {
                                            add(Calendar.DAY_OF_YEAR, 7)
                                        }
                                        val shifted = dayKeyFromMillis(cal.timeInMillis)
                                        selectedDay = shifted
                                        displayedYear = shifted.year
                                        displayedMonth = shifted.month
                                    } else {
                                        if (displayedMonth == Calendar.DECEMBER) {
                                            displayedMonth = Calendar.JANUARY
                                            displayedYear += 1
                                        } else {
                                            displayedMonth += 1
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("calendar_next_month")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                    contentDescription = if (isWeekCollapsed) "Next week" else "Next month",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (displayedYear != todayKey.year || displayedMonth != todayKey.month || selectedDay != todayKey) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            displayedYear = todayKey.year
                                            displayedMonth = todayKey.month
                                            selectedDay = todayKey
                                        }
                                        .testTag("calendar_today_button")
                                ) {
                                    Text(
                                        text = "Today",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        if (!isWeekCollapsed) {
                                            displayedYear = selectedDay.year
                                            displayedMonth = selectedDay.month
                                        }
                                        isWeekCollapsed = !isWeekCollapsed
                                    }
                                    .testTag("calendar_collapse_toggle")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isWeekCollapsed) {
                                            Icons.Outlined.CalendarMonth
                                        } else {
                                            Icons.Outlined.CalendarViewWeek
                                        },
                                        contentDescription = if (isWeekCollapsed) "Expand month view" else "Collapse to week view",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (isWeekCollapsed) "Month" else "Week",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Icon(
                                        imageVector = if (isWeekCollapsed) {
                                            Icons.Outlined.ExpandMore
                                        } else {
                                            Icons.Outlined.ExpandLess
                                        },
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth()) {
                        listOf("S", "M", "T", "W", "T", "F", "S").forEach { dayName ->
                            Text(
                                text = dayName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    val rows: List<List<DayKey?>> = if (isWeekCollapsed) {
                        listOf(weekStripCells)
                    } else {
                        monthCells.chunked(7)
                    }

                    rows.forEach { week ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            week.forEach { cellKey ->
                                if (cellKey == null) {
                                    Spacer(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(34.dp)
                                    )
                                } else {
                                    val dayTasks = tasksByDay[cellKey].orEmpty()
                                    val isSelected = selectedDay == cellKey
                                    val isToday = todayKey == cellKey
                                    val hasOverdue = dayTasks.any { DateTimeUtils.isOverdue(it) }

                                    val cellBg = when {
                                        isSelected -> MaterialTheme.colorScheme.primary
                                        isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                        else -> MaterialTheme.colorScheme.surface
                                    }
                                    val textColor = when {
                                        isSelected -> MaterialTheme.colorScheme.onPrimary
                                        isToday -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(34.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(cellBg)
                                            .then(
                                                if (isToday && !isSelected) {
                                                    Modifier.border(
                                                        1.5.dp,
                                                        MaterialTheme.colorScheme.primary,
                                                        RoundedCornerShape(8.dp)
                                                    )
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .clickable {
                                                selectedDay = cellKey
                                                displayedYear = cellKey.year
                                                displayedMonth = cellKey.month
                                            }
                                            .testTag("calendar_day_${cellKey.year}_${cellKey.month}_${cellKey.dayOfMonth}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(1.dp)
                                        ) {
                                            Text(
                                                text = cellKey.dayOfMonth.toString(),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                                                color = textColor
                                            )
                                            if (dayTasks.isNotEmpty()) {
                                                val dotCount = dayTasks.size.coerceAtMost(3)
                                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    repeat(dotCount) { idx ->
                                                        val dotColor = when {
                                                            isSelected -> MaterialTheme.colorScheme.onPrimary
                                                            hasOverdue && idx == 0 -> hospColors.urgentFg
                                                            else -> MaterialTheme.colorScheme.primary
                                                        }
                                                        Box(
                                                            modifier = Modifier
                                                                .size(4.dp)
                                                                .clip(CircleShape)
                                                                .background(dotColor)
                                                        )
                                                    }
                                                }
                                            } else {
                                                Spacer(modifier = Modifier.height(4.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Tasks on $selectedDayFormatted",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "${selectedDayTasks.size}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }
        }

        if (selectedDayTasks.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Outlined.CalendarMonth,
                    title = "No tasks scheduled",
                    subtitle = "No tasks are due on $selectedDayFormatted.",
                    actionLabel = "Add Task",
                    onAction = onAddTaskClick
                )
            }
        } else {
            items(
                items = selectedDayTasks,
                key = { it.id }
            ) { task ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TaskCard(
                        task = task,
                        onClick = { onTaskClick(task.id) }
                    )
                    OutlinedButton(
                        onClick = { taskPendingReschedule = task },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("calendar_reschedule_${task.ticketId}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.EventRepeat,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Reschedule Due Date")
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(76.dp)) }
    }

    taskPendingReschedule?.let { targetTask ->
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = targetTask.dueAtMillis ?: System.currentTimeMillis()
        )
        DatePickerDialog(
            onDismissRequest = { taskPendingReschedule = null },
            confirmButton = {
                TextButton(onClick = {
                    val selectedMillis = datePickerState.selectedDateMillis
                    if (selectedMillis != null) {
                        onRescheduleTask(targetTask.id, selectedMillis)
                    }
                    taskPendingReschedule = null
                }) {
                    Text("Reschedule")
                }
            },
            dismissButton = {
                TextButton(onClick = { taskPendingReschedule = null }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
