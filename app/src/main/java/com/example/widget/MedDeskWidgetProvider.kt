package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import com.example.HospAdminApplication
import com.example.MainActivity
import com.example.R
import com.example.data.model.TaskStatus
import com.example.notifications.ReminderScheduler
import com.example.ui.theme.AccentColorPalette
import com.example.util.DateTimeUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object MedDeskWidgetUpdater {
    fun refreshAll(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext) ?: return
        val component = ComponentName(appContext, MedDeskWidgetProvider::class.java)
        val ids = manager.getAppWidgetIds(component)
        if (ids.isEmpty()) return

        val intent = Intent(appContext, MedDeskWidgetProvider::class.java).apply {
            action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
        }
        appContext.sendBroadcast(intent)
    }
}

class MedDeskWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_WIDGET_ITEM_CLICK = "com.example.widget.ACTION_WIDGET_ITEM_CLICK"
        const val EXTRA_ITEM_ACTION = "extra_item_action"
        const val EXTRA_OPEN_ADD_TASK = "extra_open_add_task"
        const val ITEM_ACTION_COMPLETE = "complete"
        const val ITEM_ACTION_OPEN = "open"
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isEmpty()) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                updateAllWidgets(context, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_WIDGET_ITEM_CLICK) {
            val itemAction = intent.getStringExtra(EXTRA_ITEM_ACTION) ?: ITEM_ACTION_OPEN
            val taskId = intent.getLongExtra(ReminderScheduler.EXTRA_TASK_ID, -1L)
            if (taskId <= 0L) return

            if (itemAction == ITEM_ACTION_OPEN) {
                val openIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(ReminderScheduler.EXTRA_TASK_ID, taskId)
                }
                context.startActivity(openIntent)
                return
            }

            if (itemAction == ITEM_ACTION_COMPLETE) {
                val pendingResult = goAsync()
                val app = context.applicationContext as? HospAdminApplication
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        app?.container?.diaryRepository?.updateTaskStatus(taskId, TaskStatus.DONE)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    private suspend fun updateAllWidgets(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val app = context.applicationContext as? HospAdminApplication ?: return
        val container = app.container
        val tasks = container.database.taskDao().getAllTasksSync()
        val appearance = container.settingsRepository.getAppearanceConfig()
        val hideTitlesWhenLocked = container.settingsRepository.getHideWidgetTitlesWhenLocked()
        val pinEnabled = container.securityStore.configState.value.isPinEnabled

        val now = System.currentTimeMillis()
        val dueTodayCount = tasks.count { DateTimeUtils.isDueToday(it, now) }
        val overdueCount = tasks.count { DateTimeUtils.isOverdue(it, now) }
        val hideTitles = hideTitlesWhenLocked && pinEnabled

        val accentArgb: Long = if (
            appearance.useDynamicWallpaperColors &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        ) {
            val sysColor = context.getColor(android.R.color.system_accent1_600)
            (sysColor.toLong() and 0xFFFFFFFFL) or 0xFF000000L
        } else {
            appearance.hospitalAccentColorArgb
        }
        val accentInt = accentArgb.toInt()
        val onAccentInt = AccentColorPalette.contrastForeground(accentArgb).toInt()
        val countsText = "$dueTodayCount due today • $overdueCount overdue"

        appWidgetIds.forEach { widgetId ->
            val views = RemoteViews(context.packageName, R.layout.widget_meddesk)

            // Style header with user's chosen accent color & contrast-safe foreground
            views.setInt(R.id.widget_header, "setBackgroundColor", accentInt)
            views.setTextColor(R.id.widget_title, onAccentInt)
            views.setTextColor(R.id.widget_counts, onAccentInt)
            views.setInt(R.id.widget_brand_icon, "setColorFilter", onAccentInt)
            views.setInt(R.id.widget_add_button, "setColorFilter", onAccentInt)
            views.setTextViewText(R.id.widget_counts, countsText)

            // Header tap opens main app
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val openAppPending = PendingIntent.getActivity(
                context,
                1001 + widgetId,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_title, openAppPending)
            views.setOnClickPendingIntent(R.id.widget_counts, openAppPending)
            views.setOnClickPendingIntent(R.id.widget_unlock_button, openAppPending)

            // "+" Quick-Add button launches Add Task screen directly
            val addTaskIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_OPEN_ADD_TASK, true)
            }
            val addTaskPending = PendingIntent.getActivity(
                context,
                2001 + widgetId,
                addTaskIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_add_button, addTaskPending)

            if (hideTitles) {
                views.setViewVisibility(R.id.widget_privacy_container, View.VISIBLE)
                views.setViewVisibility(R.id.widget_list_container, View.GONE)
                views.setTextViewText(
                    R.id.widget_privacy_summary,
                    "$dueTodayCount due today, $overdueCount overdue.\nTask titles hidden while PIN lock is enabled."
                )
                views.setInt(R.id.widget_unlock_button, "setBackgroundColor", accentInt)
                views.setTextColor(R.id.widget_unlock_button, onAccentInt)
            } else {
                views.setViewVisibility(R.id.widget_privacy_container, View.GONE)
                views.setViewVisibility(R.id.widget_list_container, View.VISIBLE)

                val serviceIntent = Intent(context, MedDeskWidgetService::class.java).apply {
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                    data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
                }
                @Suppress("DEPRECATION")
                views.setRemoteAdapter(R.id.widget_task_list, serviceIntent)
                views.setEmptyView(R.id.widget_task_list, R.id.widget_empty_view)

                val clickTemplateIntent = Intent(context, MedDeskWidgetProvider::class.java).apply {
                    action = ACTION_WIDGET_ITEM_CLICK
                }
                val mutableFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PendingIntent.FLAG_MUTABLE
                } else {
                    0
                }
                val clickTemplatePending = PendingIntent.getBroadcast(
                    context,
                    3001 + widgetId,
                    clickTemplateIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or mutableFlag
                )
                views.setPendingIntentTemplate(R.id.widget_task_list, clickTemplatePending)
            }

            appWidgetManager.updateAppWidget(widgetId, views)
            if (!hideTitles) {
                @Suppress("DEPRECATION")
                appWidgetManager.notifyAppWidgetViewDataChanged(widgetId, R.id.widget_task_list)
            }
        }
    }
}
