package com.example

import android.app.Application
import android.util.Log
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
        installSafeGlobalExceptionHandler()
        super.onCreate()
        runCatching {
            FirebaseProvider.init(this)
            if (FirebaseProvider.isAvailable(this)) {
                FirebaseProvider.crashlyticsOrNull(this)?.isCrashlyticsCollectionEnabled = true
                FirebaseProvider.firestoreOrNull(this)
            }
        }.onFailure { err ->
            Log.w(TAG, "Firebase initialization skipped; continuing offline with Room.", err)
        }
        container = AppContainer(this)
        runCatching { container.reminderScheduler.ensureNotificationChannel() }
        appScope.launch {
            val syncConfig = runCatching {
                container.settingsRepository.getCloudSyncConfig()
            }.getOrNull()
            if (syncConfig != null && FirebaseProvider.authOrNull(this@HospAdminApplication)?.currentUser != null) {
                runCatching {
                    CloudSyncWorker.schedulePeriodicSync(this@HospAdminApplication, syncConfig.autoSyncEnabled)
                }
            }
        }
    }

    private fun installSafeGlobalExceptionHandler() {
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            if (isMissingFirebaseConfigError(throwable)) {
                Log.w(TAG, "Suppressed missing Firebase/Crashlytics config exception on ${thread.name}", throwable)
                return@setDefaultUncaughtExceptionHandler
            }
            runCatching {
                FirebaseProvider.crashlyticsOrNull(this)?.recordException(throwable)
            }
            previousHandler?.uncaughtException(thread, throwable)
        }
    }

    companion object {
        private const val TAG = "HospAdminApplication"

        fun isMissingFirebaseConfigError(throwable: Throwable): Boolean {
            return generateSequence(throwable) { it.cause }.any { err ->
                val msg = err.message.orEmpty()
                msg.contains("FirebaseApp is not initialized", ignoreCase = true) ||
                    msg.contains("Crashlytics build ID is missing", ignoreCase = true) ||
                    msg.contains("Default FirebaseApp failed to initialize", ignoreCase = true) ||
                    msg.contains("google_app_id", ignoreCase = true)
            }
        }
    }
}
