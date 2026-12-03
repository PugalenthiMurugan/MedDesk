package com.example.notifications

import com.example.data.local.TaskEntity
import com.example.data.model.Workspace
import com.example.util.DateTimeUtils
import java.util.Calendar

data class MorningBriefingCounts(
    val hospitalDueToday: Int,
    val personalDueToday: Int,
    val totalOverdue: Int
)

object MorningBriefingFormatter {

    fun computeCounts(
        tasks: List<TaskEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): MorningBriefingCounts {
        val hospitalDue = tasks.count {
            it.workspaceEnum == Workspace.HOSPITAL && DateTimeUtils.isDueToday(it, nowMillis)
        }
        val personalDue = tasks.count {
            it.workspaceEnum == Workspace.PERSONAL && DateTimeUtils.isDueToday(it, nowMillis)
        }
        val overdue = tasks.count { DateTimeUtils.isOverdue(it, nowMillis) }
        return MorningBriefingCounts(
            hospitalDueToday = hospitalDue,
            personalDueToday = personalDue,
            totalOverdue = overdue
        )
    }

    fun buildSummaryMessage(
        tasks: List<TaskEntity>,
        personalWorkspaceName: String = "Personal",
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val counts = computeCounts(tasks, nowMillis)
        val totalDueToday = counts.hospitalDueToday + counts.personalDueToday
        if (totalDueToday == 0 && counts.totalOverdue == 0) {
            return "Morning Briefing: All clear — 0 tasks due today!"
        }
        val overdueSuffix = if (counts.totalOverdue > 0) {
            " (${counts.totalOverdue} overdue)"
        } else {
            ""
        }
        return "Morning Briefing: ${counts.hospitalDueToday} Hospital & ${counts.personalDueToday} $personalWorkspaceName tasks due today$overdueSuffix"
    }

    fun computeNextTriggerMillis(
        minuteOfDay: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        val clamped = minuteOfDay.coerceIn(0, 1439)
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, clamped / 60)
            set(Calendar.MINUTE, clamped % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= nowMillis) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return cal.timeInMillis
    }
}
