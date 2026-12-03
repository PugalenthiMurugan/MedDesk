package com.example

import android.app.Application
import com.example.data.local.AppDatabase
import com.example.data.preferences.SettingsRepository
import com.example.data.remote.FirebaseProvider
import com.example.data.repository.DiaryRepository
import com.example.data.sync.CloudSyncRepository
import com.example.data.sync.CloudSyncWorker
import com.example.notifications.ReminderScheduler
import com.example.security.SecurityPreferencesStore
import com.example.widget.MedDeskWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(val application: Application) {
    val database: AppDatabase by lazy { AppDatabase.build(application) }
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(application) }
    val reminderScheduler: ReminderScheduler by lazy {
        ReminderScheduler(application).also { it.ensureNotificationChannel() }
    }
    val diaryRepository: DiaryRepository by lazy {
        DiaryRepository(
            database = database,
            settingsRepository = settingsRepository,
            reminderScheduler = reminderScheduler,
            appContext = application,
            onWidgetDataChanged = { MedDeskWidgetUpdater.refreshAll(application) }
        )
    }
    val cloudSyncRepository: CloudSyncRepository by lazy {
        CloudSyncRepository(
            context = application,
            database = database,
            settingsRepository = settingsRepository,
            reminderScheduler = reminderScheduler,
            onLocalDataMutated = { MedDeskWidgetUpdater.refreshAll(application) }
        )
    }
    val securityStore: SecurityPreferencesStore by lazy {
        SecurityPreferencesStore(application)
    }
}

class HospAdminApplication : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        runCatching {
            FirebaseProvider.crashlytics().isCrashlyticsCollectionEnabled = true
            FirebaseProvider.firestore(this)
        }
        container = AppContainer(this)
        container.reminderScheduler.ensureNotificationChannel()
        appScope.launch {
            val syncConfig = runCatching {
                container.settingsRepository.getCloudSyncConfig()
            }.getOrNull()
            if (syncConfig != null && FirebaseProvider.auth().currentUser != null) {
                CloudSyncWorker.schedulePeriodicSync(this@HospAdminApplication, syncConfig.autoSyncEnabled)
            }
        }
    }
}
