package com.example.widget

import android.content.Context
import android.content.Intent
import android.os.Binder
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.example.HospAdminApplication
import com.example.R
import com.example.data.local.TaskEntity
import com.example.notifications.ReminderScheduler
import com.example.util.DateTimeUtils
import kotlinx.coroutines.runBlocking

class MedDeskWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        return MedDeskWidgetFactory(applicationContext)
    }
}

private class MedDeskWidgetFactory(
    private val context: Context
) : RemoteViewsService.RemoteViewsFactory {

    private var widgetTasks: List<TaskEntity> = emptyList()
    private var accentColorInt: Int = 0xFF0F766E.toInt()

    override fun onCreate() = Unit

    override fun onDataSetChanged() {
        val token = Binder.clearCallingIdentity()
        try {
            val app = context.applicationContext as? HospAdminApplication ?: return
            val allTasks = runBlocking { app.container.database.taskDao().getAllTasksSync() }
            val appearance = runBlocking { app.container.settingsRepository.getAppearanceConfig() }
            accentColorInt = appearance.hospitalAccentColorArgb.toInt()
            val now = System.currentTimeMillis()
            widgetTasks = allTasks.filter { task ->
                task.statusEnum.isOpen && (
                    DateTimeUtils.isOverdue(task, now) ||
                        DateTimeUtils.isDueToday(task, now)
                    )
            }.sortedWith(
                compareBy<TaskEntity>(
                    { !DateTimeUtils.isOverdue(it, now) },
                    { it.priorityEnum.sortWeight },
                    { it.dueAtMillis ?: Long.MAX_VALUE }
                )
            )
        } finally {
            Binder.restoreCallingIdentity(token)
        }
    }

    override fun onDestroy() {
        widgetTasks = emptyList()
    }

    override fun getCount(): Int = widgetTasks.size

    override fun getViewAt(position: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_meddesk_item)
        if (position !in widgetTasks.indices) return views

        val task = widgetTasks[position]
        val isOverdue = DateTimeUtils.isOverdue(task)
        val meta = buildString {
            append(task.ticketId)
            append(" • ")
            append(task.department)
            if (isOverdue) {
                append(" • Overdue")
            } else if (task.dueAtMillis != null) {
                append(" • ")
                append(DateTimeUtils.formatTime(task.dueAtMillis))
            }
        }

        views.setTextViewText(R.id.widget_item_title, task.title)
        views.setTextViewText(R.id.widget_item_meta, meta)
        views.setInt(R.id.widget_item_check, "setColorFilter", accentColorInt)
        views.setTextColor(
            R.id.widget_item_meta,
            if (isOverdue) 0xFFC62828.toInt() else 0xFF475569.toInt()
        )

        val completeFillIn = Intent().apply {
            putExtra(MedDeskWidgetProvider.EXTRA_ITEM_ACTION, MedDeskWidgetProvider.ITEM_ACTION_COMPLETE)
            putExtra(ReminderScheduler.EXTRA_TASK_ID, task.id)
        }
        views.setOnClickFillInIntent(R.id.widget_item_check, completeFillIn)

        val openFillIn = Intent().apply {
            putExtra(MedDeskWidgetProvider.EXTRA_ITEM_ACTION, MedDeskWidgetProvider.ITEM_ACTION_OPEN)
            putExtra(ReminderScheduler.EXTRA_TASK_ID, task.id)
        }
        views.setOnClickFillInIntent(R.id.widget_item_content, openFillIn)

        return views
    }

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 1

    override fun getItemId(position: Int): Long =
        widgetTasks.getOrNull(position)?.id ?: position.toLong()

    override fun hasStableIds(): Boolean = true
}
