package com.example.ui.screens

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.EnhancedEncryption
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Password
import androidx.compose.material.icons.outlined.QuestionAnswer
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BuildConfig
import com.example.data.backup.BackupZipHelper
import com.example.data.backup.ExtractedBackupBundle
import com.example.data.backup.RestoreMode
import com.example.data.backup.RestoreSummary
import com.example.data.model.AppFontScale
import com.example.data.model.PreReminderTiming
import com.example.data.model.ThemePreference
import com.example.data.model.Workspace
import com.example.data.preferences.MorningBriefingConfig
import com.example.data.preferences.QuietHoursConfig
import com.example.data.preferences.UserProfile
import com.example.notifications.ReminderScheduler
import com.example.security.AutoLockTiming
import com.example.security.BiometricAuthHelper
import com.example.security.SecurityConfigState
import com.example.ui.CloudAndUpdateUiState
import com.example.ui.DiaryUiState
import com.example.ui.UpdateDownloadState
import com.example.ui.components.AboutAndUpdatesSettingsCard
import com.example.ui.components.AppUpdateDialog
import com.example.ui.components.CloudSyncSettingsCard
import com.example.ui.components.UserProfileDialog
import com.example.ui.security.ChangePinDialog
import com.example.ui.security.FirstTimeSecuritySetupDialog
import com.example.ui.security.UpdateSecurityQuestionsDialog
import com.example.ui.security.VerifyCurrentPinDialog
import com.example.ui.theme.AccentColorPalette
import com.example.updater.AppUpdater
import com.example.updater.UpdateManifest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class PendingSecurityAction {
    DISABLE_PIN,
    CHANGE_PIN,
    UPDATE_QUESTIONS,
    DISABLE_PERSONAL_VAULT
}

private enum class QuietTimeTarget {
    START,
    END
}

private val dayChipItems = listOf(
    Calendar.SUNDAY to "Sun",
    Calendar.MONDAY to "Mon",
    Calendar.TUESDAY to "Tue",
    Calendar.WEDNESDAY to "Wed",
    Calendar.THURSDAY to "Thu",
    Calendar.FRIDAY to "Fri",
    Calendar.SATURDAY to "Sat"
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: DiaryUiState,
    securityConfig: SecurityConfigState,
    onSetupInitialPin: (
        pin: String,
        question1: String,
        answer1: String,
        question2: String,
        answer2: String,
        enableBiometric: Boolean
    ) -> Unit,
    onVerifyCurrentPin: (String) -> Boolean,
    onSetPinEnabled: (Boolean) -> Unit,
    onChangePin: (String) -> Unit,
    onSetBiometricEnabled: (Boolean) -> Unit,
    onSetPersonalVaultLockEnabled: (Boolean) -> Unit,
    onUpdateSecurityQuestions: (String, String, String, String) -> Unit,
    onAutoLockTimingChange: (AutoLockTiming) -> Unit,
    onSuppressNextAutoLock: () -> Unit,
    onPreReminderChange: (PreReminderTiming) -> Unit,
    onQuietHoursChange: (QuietHoursConfig) -> Unit,
    onMorningBriefingChange: (MorningBriefingConfig) -> Unit,
    onHideWidgetTitlesWhenLockedChange: (Boolean) -> Unit,
    onThemeChange: (ThemePreference) -> Unit,
    onPersonalWorkspaceNameChange: (String) -> Unit,
    onWorkspaceAccentColorChange: (Workspace, Long) -> Unit,
    onUseDynamicWallpaperColorsChange: (Boolean) -> Unit,
    onFontScaleChange: (Float) -> Unit = {},
    onResetAccentColors: () -> Unit,
    onCountryCodeChange: (String) -> Unit,
    onSaveUserProfile: (UserProfile) -> Unit,
    onScheduleTestReminder: () -> Unit = {},
    onAddDepartment: (String, Workspace, (Boolean) -> Unit) -> Unit,
    onDeleteDepartment: (String, Workspace) -> Unit,
    onExportBackupJson: suspend () -> String,
    onImportBackupJson: suspend (String, RestoreMode) -> Result<RestoreSummary>,
    cloudAndUpdateState: CloudAndUpdateUiState = CloudAndUpdateUiState(),
    onSignInWithGoogle: (Context) -> Unit = {},
    onSignOutGoogle: () -> Unit = {},
    onSyncCloudNow: () -> Unit = {},
    onSetCloudAutoSync: (Boolean) -> Unit = {},
    onExportBackupZipToUri: suspend (Uri) -> Result<Int> = {
        Result.failure(IllegalStateException("ZIP export unavailable"))
    },
    onReadBackupBundleFromUri: suspend (Uri) -> Result<ExtractedBackupBundle> = {
        Result.failure(IllegalStateException("Backup reader unavailable"))
    },
    onImportBackupBundle: suspend (ExtractedBackupBundle, RestoreMode) -> Result<RestoreSummary> = { bundle, mode ->
        onImportBackupJson(bundle.payloadJson, mode)
    },
    onSaveUpdateManifestUrl: (String) -> Unit = {},
    onCheckForUpdatesManual: ((UpdateManifest) -> Unit, (String) -> Unit) -> Unit = { _, _ -> },
    onDownloadAndInstallUpdate: (UpdateManifest, (File) -> Unit) -> Unit = { _, _ -> },
    onResetUpdateDownloadState: () -> Unit = {},
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val biometricAvailable = remember(context) { BiometricAuthHelper.canAuthenticateBiometric(context) }
    val deviceCredentialAvailable = remember(context) { BiometricAuthHelper.canAuthenticateDeviceCredential(context) }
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
    var canInstallUnknownApps by remember {
        mutableStateOf(AppUpdater.canInstallUnknownApps(context))
    }

    DisposableEffect(lifecycleOwner, alarmManager) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    canScheduleExactAlarms = alarmManager.canScheduleExactAlarms()
                }
                canInstallUnknownApps = AppUpdater.canInstallUnknownApps(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var managedWorkspace by remember(uiState.activeWorkspace) { mutableStateOf(uiState.activeWorkspace) }
    var newDepartmentName by remember { mutableStateOf("") }
    var countryCodeInput by remember { mutableStateOf(uiState.defaultCountryCode) }
    var personalNameInput by remember { mutableStateOf(uiState.appearanceConfig.personalWorkspaceName) }
    var pendingImportBundle by remember { mutableStateOf<ExtractedBackupBundle?>(null) }
    var selectedRestoreMode by remember { mutableStateOf(RestoreMode.MERGE) }
    var isBackupBusy by remember { mutableStateOf(false) }
    var activeUpdateDialogManifest by remember { mutableStateOf<UpdateManifest?>(null) }

    var showFirstTimeSetupDialog by remember { mutableStateOf(false) }
    var pendingEnablePersonalVaultAfterSetup by remember { mutableStateOf(false) }
    var pendingSecurityAction by remember { mutableStateOf<PendingSecurityAction?>(null) }
    var showChangePinDialog by remember { mutableStateOf(false) }
    var showUpdateQuestionsDialog by remember { mutableStateOf(false) }
    var quietTimePickerTarget by remember { mutableStateOf<QuietTimeTarget?>(null) }
    var showBriefingTimePicker by remember { mutableStateOf(false) }
    var customColorPickerWorkspace by remember { mutableStateOf<Workspace?>(null) }
    var showProfileEditor by remember { mutableStateOf(false) }
    var pendingTestAlertAfterPermission by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (pendingTestAlertAfterPermission) {
            pendingTestAlertAfterPermission = false
            if (granted) {
                onScheduleTestReminder()
                onShowMessage("Test reminder scheduled in 5 seconds. Keep device volume up.")
            } else {
                onShowMessage("Notification permission denied. Enable notifications in Android Settings to test alerts.")
            }
        } else if (!granted) {
            onShowMessage("Notification permission denied. Enable notifications in system settings to receive Morning Briefing.")
        }
    }

    fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            onSuppressNextAutoLock()
            try {
                val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
                context.startActivity(intent)
            } catch (_: Exception) {
                onShowMessage("Open Android Settings -> Apps -> MedDesk -> Alarms & reminders.")
            }
        }
    }

    fun openChannelToneSettings() {
        onSuppressNextAutoLock()
        try {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    putExtra(Settings.EXTRA_CHANNEL_ID, ReminderScheduler.CHANNEL_ID)
                }
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                val fallback = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
                context.startActivity(fallback)
            } catch (_: Exception) {
                onShowMessage("Open Android Settings -> Apps -> MedDesk -> Notifications.")
            }
        }
    }

    LaunchedEffect(uiState.defaultCountryCode) {
        countryCodeInput = uiState.defaultCountryCode
    }
    LaunchedEffect(uiState.appearanceConfig.personalWorkspaceName) {
        personalNameInput = uiState.appearanceConfig.personalWorkspaceName
    }

    val exportZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(BackupZipHelper.ZIP_MIME_TYPE)
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                isBackupBusy = true
                val result = onExportBackupZipToUri(uri)
                isBackupBusy = false
                result.onSuccess { photoCount ->
                    onShowMessage(
                        "Full ZIP backup saved (${uiState.allTasks.size} tasks, ${uiState.allContacts.size} contacts, $photoCount photo(s))."
                    )
                }.onFailure { err ->
                    onShowMessage("ZIP export failed: ${err.message ?: "Unknown error"}")
                }
            }
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                isBackupBusy = true
                try {
                    val json = onExportBackupJson()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            stream.write(json.toByteArray(Charsets.UTF_8))
                        } ?: throw IllegalStateException("Unable to open output stream")
                    }
                    onShowMessage("JSON backup exported (${uiState.allTasks.size} tasks, ${uiState.allContacts.size} contacts).")
                } catch (e: Exception) {
                    onShowMessage("Export failed: ${e.message ?: "Unknown error"}")
                } finally {
                    isBackupBusy = false
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                isBackupBusy = true
                val result = onReadBackupBundleFromUri(uri)
                isBackupBusy = false
                result.onSuccess { bundle ->
                    selectedRestoreMode = RestoreMode.MERGE
                    pendingImportBundle = bundle
                }.onFailure { err ->
                    onShowMessage("Could not read backup file: ${err.message ?: "Unknown error"}")
                }
            }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text(
                    text = "Settings & Data",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            // My Profile Section
            item {
                val profile = uiState.userProfile
                SettingsSectionCard(
                    icon = Icons.Outlined.AccountCircle,
                    title = "My Profile",
                    subtitle = "Used for Dashboard greetings, message signatures, and Handover PDF headers"
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (profile.isConfigured) {
                            Text(
                                text = profile.fullName.ifBlank { "Profile configured" },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val roleOrg = listOf(profile.designation, profile.organization)
                                .filter { it.isNotBlank() }
                                .joinToString(" • ")
                            if (roleOrg.isNotBlank()) {
                                Text(
                                    text = roleOrg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            val contactLine = listOf(profile.phone, profile.email)
                                .filter { it.isNotBlank() }
                                .joinToString(" • ")
                            if (contactLine.isNotBlank()) {
                                Text(
                                    text = contactLine,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            Text(
                                text = "No profile saved yet. Add your name, role, and official contact details.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = { showProfileEditor = true },
                            modifier = Modifier.testTag("edit_user_profile_button")
                        ) {
                            Text(if (profile.isConfigured) "Edit Profile" else "Set Up My Profile")
                        }
                    }
                }
            }

            // Security & App Lock Section
            item {
                SettingsSectionCard(
                    icon = Icons.Outlined.Lock,
                    title = "Security & App Lock",
                    subtitle = "Encrypt PIN & recovery answers on-device with Android Keystore"
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "PIN Lock",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (securityConfig.isPinEnabled) {
                                        "${securityConfig.pinLength}-digit PIN active"
                                    } else if (securityConfig.isPinConfigured) {
                                        "PIN configured (currently off)"
                                    } else {
                                        "Set up a 4- or 6-digit PIN + 2 recovery questions"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = securityConfig.isPinEnabled,
                                onCheckedChange = { enable ->
                                    if (enable) {
                                        if (securityConfig.isPinConfigured) {
                                            onSetPinEnabled(true)
                                            onShowMessage("PIN lock enabled.")
                                        } else {
                                            pendingEnablePersonalVaultAfterSetup = false
                                            showFirstTimeSetupDialog = true
                                        }
                                    } else {
                                        pendingSecurityAction = PendingSecurityAction.DISABLE_PIN
                                    }
                                },
                                modifier = Modifier.testTag("pin_lock_switch")
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        // Personal Vault Lock Switch
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.EnhancedEncryption,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column {
                                    Text(
                                        text = "Personal Vault Lock",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Require Biometric or PIN check when switching from Hospital to Personal",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = securityConfig.isPersonalVaultLockEnabled,
                                onCheckedChange = { enable ->
                                    if (enable) {
                                        if (securityConfig.isPinConfigured || biometricAvailable || deviceCredentialAvailable) {
                                            onSetPersonalVaultLockEnabled(true)
                                            onShowMessage("Personal Vault Lock enabled.")
                                        } else {
                                            pendingEnablePersonalVaultAfterSetup = true
                                            showFirstTimeSetupDialog = true
                                        }
                                    } else {
                                        if (securityConfig.isPinConfigured) {
                                            pendingSecurityAction = PendingSecurityAction.DISABLE_PERSONAL_VAULT
                                        } else {
                                            onSetPersonalVaultLockEnabled(false)
                                            onShowMessage("Personal Vault Lock disabled.")
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("personal_vault_lock_switch")
                            )
                        }

                        if (securityConfig.isPinConfigured) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            if (securityConfig.isPinEnabled) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Fingerprint,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Column {
                                            Text(
                                                text = "Fingerprint / Face Unlock",
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            Text(
                                                text = if (biometricAvailable) {
                                                    "Use device biometrics on lock screen"
                                                } else {
                                                    "No biometrics enrolled on this device"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Switch(
                                        checked = securityConfig.isBiometricEnabled,
                                        enabled = biometricAvailable,
                                        onCheckedChange = { enable ->
                                            onSetBiometricEnabled(enable)
                                            onShowMessage(
                                                if (enable) "Biometric unlock enabled." else "Biometric unlock disabled."
                                            )
                                        },
                                        modifier = Modifier.testTag("biometric_unlock_switch")
                                    )
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Auto-Lock Timing",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        AutoLockTiming.entries.forEach { timing ->
                                            FilterChip(
                                                selected = securityConfig.autoLockTiming == timing,
                                                onClick = { onAutoLockTimingChange(timing) },
                                                label = { Text(timing.label) },
                                                modifier = Modifier.testTag("autolock_${timing.name}")
                                            )
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { pendingSecurityAction = PendingSecurityAction.CHANGE_PIN },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("change_pin_button")
                                ) {
                                    Icon(Icons.Outlined.Password, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("Change PIN")
                                }
                                OutlinedButton(
                                    onClick = { pendingSecurityAction = PendingSecurityAction.UPDATE_QUESTIONS },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("update_questions_button")
                                ) {
                                    Icon(Icons.Outlined.QuestionAnswer, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("Questions")
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.VisibilityOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column {
                                    Text(
                                        text = "Hide task titles on Home Screen Widget when PIN lock is enabled",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Shows only Due & Overdue counts + Unlock button on widget",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = uiState.hideWidgetTitlesWhenLocked,
                                onCheckedChange = onHideWidgetTitlesWhenLockedChange,
                                modifier = Modifier.testTag("hide_widget_titles_switch")
                            )
                        }
                    }
                }
            }

            // Daily Morning Briefing Section
            item {
                val briefing = uiState.morningBriefingConfig
                SettingsSectionCard(
                    icon = Icons.Outlined.WbSunny,
                    title = "Daily Morning Briefing",
                    subtitle = "Daily notification summarizing Hospital & ${uiState.appearanceConfig.personalWorkspaceName} tasks"
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Morning Summary Alert",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = if (briefing.enabled) {
                                        "Scheduled daily at ${formatMinuteOfDay(briefing.minuteOfDay)}"
                                    } else {
                                        "Off — tap to get a daily morning digest"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = briefing.enabled,
                                onCheckedChange = { enable ->
                                    if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.POST_NOTIFICATIONS
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (!granted) {
                                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    }
                                    onMorningBriefingChange(briefing.copy(enabled = enable))
                                },
                                modifier = Modifier.testTag("morning_briefing_switch")
                            )
                        }

                        if (briefing.enabled) {
                            OutlinedButton(
                                onClick = { showBriefingTimePicker = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("morning_briefing_time_button")
                            ) {
                                Icon(Icons.Outlined.AccessTime, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Briefing Time: ${formatMinuteOfDay(briefing.minuteOfDay)}")
                            }
                        }
                    }
                }
            }

            // Off-Duty Quiet Hours (Hospital) Section
            item {
                val quiet = uiState.quietHoursConfig
                SettingsSectionCard(
                    icon = Icons.Outlined.Bedtime,
                    title = "Off-Duty Quiet Hours (Hospital)",
                    subtitle = "Silence non-urgent Hospital alerts off-shift. Personal reminders always deliver."
                ) {
                    Column(
                        modifier = Modifier.testTag("quiet_hours_card"),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Enable Hospital Quiet Hours",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = if (quiet.enabled) {
                                        "${formatMinuteOfDay(quiet.startMinute)} to ${formatMinuteOfDay(quiet.endMinute)}"
                                    } else {
                                        "All Hospital reminders deliver 24/7"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = quiet.enabled,
                                onCheckedChange = { enabled ->
                                    onQuietHoursChange(quiet.copy(enabled = enabled))
                                },
                                modifier = Modifier.testTag("quiet_hours_switch")
                            )
                        }

                        if (quiet.enabled) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { quietTimePickerTarget = QuietTimeTarget.START },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("quiet_hours_start_button")
                                ) {
                                    Icon(Icons.Outlined.AccessTime, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("From: ${formatMinuteOfDay(quiet.startMinute)}")
                                }
                                OutlinedButton(
                                    onClick = { quietTimePickerTarget = QuietTimeTarget.END },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("quiet_hours_end_button")
                                ) {
                                    Icon(Icons.Outlined.AccessTime, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("To: ${formatMinuteOfDay(quiet.endMinute)}")
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Full Off-Days (All-Day Quiet)",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    dayChipItems.forEach { (dayConst, label) ->
                                        val selected = dayConst in quiet.offDays
                                        FilterChip(
                                            selected = selected,
                                            onClick = {
                                                val updatedDays = if (selected) {
                                                    quiet.offDays - dayConst
                                                } else {
                                                    quiet.offDays + dayConst
                                                }
                                                onQuietHoursChange(quiet.copy(offDays = updatedDays))
                                            },
                                            label = { Text(label) },
                                            modifier = Modifier.testTag("quiet_day_$dayConst")
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                ) {
                                    Text(
                                        text = "Allow Urgent Priority Alerts",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "Urgent Hospital reminders still ring during quiet hours",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = quiet.allowUrgent,
                                    onCheckedChange = { allow ->
                                        onQuietHoursChange(quiet.copy(allowUrgent = allow))
                                    },
                                    modifier = Modifier.testTag("quiet_hours_allow_urgent_switch")
                                )
                            }

                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "Personal workspace reminders are never silenced by Off-Duty Quiet Hours.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Notifications, Pre-reminder Timing & Sound Tools Section
            item {
                SettingsSectionCard(
                    icon = Icons.Outlined.NotificationsActive,
                    title = "Notifications & Alert Timing",
                    subtitle = "Pre-reminder timing, exact alarm permission, and ringtone diagnostics"
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !canScheduleExactAlarms) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.errorContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Exact timing permission is off",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    Text(
                                        text = "Allow Alarms & reminders so MedDesk fires task alerts at the exact scheduled second without delays.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    Button(
                                        onClick = { openExactAlarmSettings() },
                                        modifier = Modifier.testTag("enable_exact_timing_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Alarm,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.size(6.dp))
                                        Text("Enable Exact Timing")
                                    }
                                }
                            }
                        } else {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Alarm,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Exact-to-the-second alarm timing is active",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }

                        Text(
                            text = "Default Pre-Reminder Alert",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            PreReminderTiming.entries.forEach { timing ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("pre_reminder_${timing.minutes}")
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = uiState.preReminderTiming == timing,
                                        onClick = { onPreReminderChange(timing) }
                                    )
                                    Text(
                                        text = timing.label,
                                        style = MaterialTheme.typography.bodyLarge,
                                        modifier = Modifier.padding(start = 6.dp)
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Text(
                            text = "Sound & Timing Diagnostics",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = {
                                    val needsPostPerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.POST_NOTIFICATIONS
                                        ) != PackageManager.PERMISSION_GRANTED
                                    if (needsPostPerm) {
                                        pendingTestAlertAfterPermission = true
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        onScheduleTestReminder()
                                        onShowMessage("Test reminder scheduled in 5 seconds. Keep device volume up.")
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("test_reminder_5s_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Alarm,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.size(8.dp))
                                Text("Test Reminder Alert (5 sec)")
                            }
                            OutlinedButton(
                                onClick = { openChannelToneSettings() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("change_notification_tone_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.MusicNote,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.size(8.dp))
                                Text("Change Notification Tone")
                            }
                        }
                    }
                }
            }

            // Default Country Code for WhatsApp
            item {
                SettingsSectionCard(
                    icon = Icons.Outlined.Chat,
                    title = "WhatsApp Country Code",
                    subtitle = "Prepended automatically to local phone numbers without a '+' prefix"
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = countryCodeInput,
                                onValueChange = { countryCodeInput = it },
                                label = { Text("Default Country Code") },
                                placeholder = { Text("+91") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("country_code_input")
                            )
                            Button(
                                onClick = {
                                    val digits = countryCodeInput.filter { it.isDigit() }
                                    val normalized = if (digits.isEmpty()) "+91" else "+$digits"
                                    countryCodeInput = normalized
                                    onCountryCodeChange(normalized)
                                    onShowMessage("Default country code set to $normalized.")
                                },
                                modifier = Modifier.testTag("save_country_code_button")
                            ) {
                                Text("Save")
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf("+91", "+1", "+44", "+971", "+65").forEach { preset ->
                                AssistChip(
                                    onClick = {
                                        countryCodeInput = preset
                                        onCountryCodeChange(preset)
                                        onShowMessage("Default country code set to $preset.")
                                    },
                                    label = { Text(preset) }
                                )
                            }
                        }
                    }
                }
            }

            // Appearance, Workspace Branding & Dynamic Colors Section
            item {
                val appearance = uiState.appearanceConfig
                val supportsDynamicColor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                SettingsSectionCard(
                    icon = Icons.Outlined.Palette,
                    title = "Appearance & Branding",
                    subtitle = "Theme mode, workspace name, and independent accent colors"
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            ThemePreference.entries.forEachIndexed { index, pref ->
                                SegmentedButton(
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = index,
                                        count = ThemePreference.entries.size
                                    ),
                                    selected = uiState.themePreference == pref,
                                    onClick = { onThemeChange(pref) },
                                    label = {
                                        Text(
                                            text = when (pref) {
                                                ThemePreference.SYSTEM -> "System"
                                                ThemePreference.LIGHT -> "Light"
                                                ThemePreference.DARK -> "Dark"
                                            }
                                        )
                                    }
                                )
                            }
                        }

                        if (supportsDynamicColor) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                ) {
                                    Text(
                                        text = "Use Wallpaper Colors (Material You)",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "Override workspace colors with Android system wallpaper palette",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = appearance.useDynamicWallpaperColors,
                                    onCheckedChange = onUseDynamicWallpaperColorsChange,
                                    modifier = Modifier.testTag("dynamic_wallpaper_colors_switch")
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        // Font Size Presets + Live Sample Preview
                        val selectedFontScale = AppFontScale.fromScale(appearance.fontScale)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Font Size",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = selectedFontScale.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AppFontScale.entries.forEach { preset ->
                                    FilterChip(
                                        selected = selectedFontScale == preset,
                                        onClick = { onFontScaleChange(preset.scale) },
                                        label = { Text(preset.label) },
                                        modifier = Modifier.testTag("font_scale_${preset.name}")
                                    )
                                }
                            }
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("font_scale_preview_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "Sample Task Preview (${selectedFontScale.label})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Inspect ICU Oxygen Manifold Pressure",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Biomedical • Due Today, 05:00 PM • Assigned to Ramesh Nair",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        // Editable Personal Workspace Name (default MyDesk)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = personalNameInput,
                                onValueChange = { personalNameInput = it },
                                label = { Text("Personal Workspace Name") },
                                placeholder = { Text("MyDesk") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("personal_workspace_name_input")
                            )
                            Button(
                                onClick = {
                                    val normalized = personalNameInput.trim().ifBlank { "MyDesk" }
                                    personalNameInput = normalized
                                    onPersonalWorkspaceNameChange(normalized)
                                    onShowMessage("Personal workspace header updated to \"$normalized\".")
                                },
                                modifier = Modifier.testTag("save_personal_name_button")
                            ) {
                                Text("Save")
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        AccentColorPickerGroup(
                            label = "Hospital Accent Color (MedDesk)",
                            selectedArgb = appearance.hospitalAccentColorArgb,
                            enabled = !appearance.useDynamicWallpaperColors || !supportsDynamicColor,
                            onSelectArgb = { argb ->
                                onWorkspaceAccentColorChange(Workspace.HOSPITAL, argb)
                            },
                            onOpenCustomPicker = { customColorPickerWorkspace = Workspace.HOSPITAL },
                            tagPrefix = "hospital_accent"
                        )

                        AccentColorPickerGroup(
                            label = "Personal Accent Color (${appearance.personalWorkspaceName})",
                            selectedArgb = appearance.personalAccentColorArgb,
                            enabled = !appearance.useDynamicWallpaperColors || !supportsDynamicColor,
                            onSelectArgb = { argb ->
                                onWorkspaceAccentColorChange(Workspace.PERSONAL, argb)
                            },
                            onOpenCustomPicker = { customColorPickerWorkspace = Workspace.PERSONAL },
                            tagPrefix = "personal_accent"
                        )

                        OutlinedButton(
                            onClick = {
                                onResetAccentColors()
                                onShowMessage("Workspace colors reset to Medical Teal & Indigo.")
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("reset_accent_colors_button")
                        ) {
                            Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Reset to Defaults")
                        }
                    }
                }
            }

            // Custom Departments & Personal Categories Manager
            item {
                val managedDepts = uiState.allDepartments.filter { it.workspaceEnum == managedWorkspace }
                val isPersonalManaged = managedWorkspace == Workspace.PERSONAL
                val unitNoun = if (isPersonalManaged) "Category" else "Department"

                SettingsSectionCard(
                    icon = Icons.Outlined.Business,
                    title = "Manage Departments & Categories",
                    subtitle = "Customize Hospital units and Personal categories independently"
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            Workspace.entries.forEachIndexed { index, ws ->
                                SegmentedButton(
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = index,
                                        count = Workspace.entries.size
                                    ),
                                    selected = managedWorkspace == ws,
                                    onClick = { managedWorkspace = ws },
                                    label = { Text(ws.label) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newDepartmentName,
                                onValueChange = { newDepartmentName = it },
                                label = { Text("New ${managedWorkspace.label} $unitNoun") },
                                placeholder = {
                                    Text(
                                        if (isPersonalManaged) "e.g., Fitness, Travel" else "e.g., Radiology, OT, Security"
                                    )
                                },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("add_department_input")
                            )
                            Button(
                                onClick = {
                                    val trimmed = newDepartmentName.trim()
                                    if (trimmed.isNotEmpty()) {
                                        onAddDepartment(trimmed, managedWorkspace) { added ->
                                            if (added) {
                                                newDepartmentName = ""
                                                onShowMessage("Added $unitNoun \"$trimmed\" to ${managedWorkspace.label}.")
                                            } else {
                                                onShowMessage("$unitNoun \"$trimmed\" already exists.")
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("add_department_button")
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(4.dp))
                                Text("Add")
                            }
                        }

                        val customDepts = managedDepts.filter { !it.isDefault }
                        if (customDepts.isNotEmpty()) {
                            Text(
                                text = "Custom ${managedWorkspace.label} ${if (isPersonalManaged) "Categories" else "Departments"}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                customDepts.forEach { dept ->
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = dept.name,
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                            IconButton(onClick = {
                                                onDeleteDepartment(dept.name, managedWorkspace)
                                            }) {
                                                Icon(
                                                    imageVector = Icons.Outlined.DeleteOutline,
                                                    contentDescription = "Delete ${dept.name}",
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Text(
                            text = "Standard ${managedWorkspace.label} ${if (isPersonalManaged) "Categories" else "Departments"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            managedDepts.filter { it.isDefault }.forEach { dept ->
                                Surface(
                                    shape = MaterialTheme.shapes.extraSmall,
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = dept.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Cloud Backup & Sync (Optional Google Sign-In + Firestore)
            item {
                CloudSyncSettingsCard(
                    account = cloudAndUpdateState.signedInAccount,
                    syncConfig = cloudAndUpdateState.cloudSyncConfig,
                    isSigningIn = cloudAndUpdateState.isSigningIn,
                    isSyncing = cloudAndUpdateState.isSyncing,
                    onSignInClick = {
                        onSuppressNextAutoLock()
                        onSignInWithGoogle(context)
                    },
                    onSignOutClick = onSignOutGoogle,
                    onSyncNowClick = onSyncCloudNow,
                    onAutoSyncToggle = onSetCloudAutoSync
                )
            }

            // Full Photo ZIP & JSON Backup & Restore (Google Drive compatible)
            item {
                SettingsSectionCard(
                    icon = Icons.Outlined.Backup,
                    title = "Backup & Restore (ZIP + Photos)",
                    subtitle = "Export a Google Drive-ready .zip containing all tasks, contacts, settings, and task photos"
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "All Workspaces: ${uiState.allTasks.size} task(s) • ${uiState.allContacts.size} contact(s)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    onSuppressNextAutoLock()
                                    val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault())
                                        .format(Date())
                                    exportZipLauncher.launch("MedDesk_Backup_$stamp.zip")
                                },
                                enabled = !isBackupBusy,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("export_backup_button")
                            ) {
                                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(if (isBackupBusy) "Working..." else "Export ZIP")
                            }
                            OutlinedButton(
                                onClick = {
                                    onSuppressNextAutoLock()
                                    importLauncher.launch(arrayOf("application/zip", "application/json", "*/*"))
                                },
                                enabled = !isBackupBusy,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("import_backup_button")
                            ) {
                                Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Restore ZIP/JSON")
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = {
                                    onSuppressNextAutoLock()
                                    val stamp = SimpleDateFormat("yyyyMMdd", Locale.getDefault())
                                        .format(Date())
                                    exportJsonLauncher.launch("MedDesk_Backup_$stamp.json")
                                },
                                enabled = !isBackupBusy,
                                modifier = Modifier.testTag("export_json_only_button")
                            ) {
                                Text("Export JSON Only (No Photos)")
                            }
                        }
                    }
                }
            }

            // App Version & Wireless In-App Updater
            item {
                AboutAndUpdatesSettingsCard(
                    manifestUrlOverride = cloudAndUpdateState.manifestUrlOverride,
                    availableUpdate = cloudAndUpdateState.availableUpdateManifest,
                    isCheckingUpdate = cloudAndUpdateState.isCheckingUpdate,
                    onSaveManifestUrl = { url ->
                        onSaveUpdateManifestUrl(url)
                        onShowMessage("Update manifest URL saved.")
                    },
                    onCheckForUpdatesClick = {
                        onCheckForUpdatesManual(
                            { manifest ->
                                activeUpdateDialogManifest = manifest
                            },
                            { msg ->
                                onShowMessage(msg)
                            }
                        )
                    },
                    onOpenAvailableUpdateDialog = {
                        activeUpdateDialogManifest = cloudAndUpdateState.availableUpdateManifest
                    }
                )
            }

            item { Spacer(modifier = Modifier.height(72.dp)) }
        }
    }

    quietTimePickerTarget?.let { target ->
        val quiet = uiState.quietHoursConfig
        val initialMinutes = if (target == QuietTimeTarget.START) quiet.startMinute else quiet.endMinute
        val timePickerState = rememberTimePickerState(
            initialHour = (initialMinutes / 60).coerceIn(0, 23),
            initialMinute = (initialMinutes % 60).coerceIn(0, 59),
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { quietTimePickerTarget = null },
            title = {
                Text(if (target == QuietTimeTarget.START) "Quiet Hours Start" else "Quiet Hours End")
            },
            text = {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val mins = (timePickerState.hour * 60) + timePickerState.minute
                    val updated = if (target == QuietTimeTarget.START) {
                        quiet.copy(startMinute = mins)
                    } else {
                        quiet.copy(endMinute = mins)
                    }
                    onQuietHoursChange(updated)
                    quietTimePickerTarget = null
                }) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { quietTimePickerTarget = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showProfileEditor) {
        UserProfileDialog(
            initialProfile = uiState.userProfile,
            isOnboarding = false,
            onSave = { updatedProfile ->
                onSaveUserProfile(updatedProfile)
                showProfileEditor = false
                onShowMessage("My Profile updated.")
            },
            onDismiss = { showProfileEditor = false }
        )
    }

    if (showFirstTimeSetupDialog) {
        FirstTimeSecuritySetupDialog(
            biometricHardwareAvailable = biometricAvailable,
            onCompleteSetup = { pin, q1, a1, q2, a2, enableBio ->
                onSetupInitialPin(pin, q1, a1, q2, a2, enableBio)
                if (pendingEnablePersonalVaultAfterSetup) {
                    onSetPersonalVaultLockEnabled(true)
                    pendingEnablePersonalVaultAfterSetup = false
                    onShowMessage("PIN & Personal Vault Lock enabled.")
                } else {
                    onShowMessage("PIN lock enabled and encrypted on-device.")
                }
                showFirstTimeSetupDialog = false
            },
            onDismiss = {
                pendingEnablePersonalVaultAfterSetup = false
                showFirstTimeSetupDialog = false
            }
        )
    }

    pendingSecurityAction?.let { action ->
        val title = when (action) {
            PendingSecurityAction.DISABLE_PIN -> "Disable PIN Lock"
            PendingSecurityAction.CHANGE_PIN -> "Verify Current PIN"
            PendingSecurityAction.UPDATE_QUESTIONS -> "Verify Current PIN"
            PendingSecurityAction.DISABLE_PERSONAL_VAULT -> "Disable Personal Vault Lock"
        }
        VerifyCurrentPinDialog(
            title = title,
            pinLength = securityConfig.pinLength,
            onVerifyPin = onVerifyCurrentPin,
            onVerified = {
                pendingSecurityAction = null
                when (action) {
                    PendingSecurityAction.DISABLE_PIN -> {
                        onSetPinEnabled(false)
                        onShowMessage("PIN lock disabled.")
                    }
                    PendingSecurityAction.CHANGE_PIN -> showChangePinDialog = true
                    PendingSecurityAction.UPDATE_QUESTIONS -> showUpdateQuestionsDialog = true
                    PendingSecurityAction.DISABLE_PERSONAL_VAULT -> {
                        onSetPersonalVaultLockEnabled(false)
                        onShowMessage("Personal Vault Lock disabled.")
                    }
                }
            },
            onDismiss = { pendingSecurityAction = null }
        )
    }

    if (showChangePinDialog) {
        ChangePinDialog(
            initialLength = securityConfig.pinLength,
            onSaveNewPin = { newPin ->
                onChangePin(newPin)
                showChangePinDialog = false
                onShowMessage("MedDesk PIN updated.")
            },
            onDismiss = { showChangePinDialog = false }
        )
    }

    if (showUpdateQuestionsDialog) {
        UpdateSecurityQuestionsDialog(
            currentQuestion1 = securityConfig.question1,
            currentQuestion2 = securityConfig.question2,
            onSaveQuestions = { q1, a1, q2, a2 ->
                onUpdateSecurityQuestions(q1, a1, q2, a2)
                showUpdateQuestionsDialog = false
                onShowMessage("Recovery security questions updated.")
            },
            onDismiss = { showUpdateQuestionsDialog = false }
        )
    }

    pendingImportBundle?.let { bundle ->
        AlertDialog(
            onDismissRequest = { pendingImportBundle = null },
            title = { Text("Restore Backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Choose how to restore the selected MedDesk backup:",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (bundle.photosRestored > 0) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Includes ${bundle.photosRestored} photo attachment(s) ready to restore.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedRestoreMode == RestoreMode.MERGE,
                            onClick = { selectedRestoreMode = RestoreMode.MERGE }
                        )
                        Column(modifier = Modifier.padding(start = 6.dp)) {
                            Text("Merge with Current Data", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Keeps existing tasks and contacts, adding new items from backup.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedRestoreMode == RestoreMode.REPLACE,
                            onClick = { selectedRestoreMode = RestoreMode.REPLACE }
                        )
                        Column(modifier = Modifier.padding(start = 6.dp)) {
                            Text("Replace All Data", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Clears current diary and restores tasks, contacts, photos, and settings from backup.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val selectedBundle = bundle
                        val mode = selectedRestoreMode
                        pendingImportBundle = null
                        scope.launch {
                            val result = onImportBackupBundle(selectedBundle, mode)
                            result.onSuccess { summary ->
                                val verb = if (summary.mode == RestoreMode.MERGE) "Merged" else "Restored"
                                val photoNote = if (summary.photosRestored > 0) {
                                    ", ${summary.photosRestored} photo(s)"
                                } else {
                                    ""
                                }
                                onShowMessage(
                                    "$verb ${summary.tasksImported} task(s), ${summary.contactsImported} contact(s)$photoNote."
                                )
                            }.onFailure { err ->
                                onShowMessage(err.message ?: "Failed to restore backup.")
                            }
                        }
                    }
                ) {
                    Text(if (selectedRestoreMode == RestoreMode.MERGE) "Merge" else "Replace")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingImportBundle = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    activeUpdateDialogManifest?.let { manifest ->
        AppUpdateDialog(
            manifest = manifest,
            downloadState = cloudAndUpdateState.updateDownloadState,
            canInstallUnknownApps = canInstallUnknownApps,
            onDownloadAndInstall = {
                onDownloadAndInstallUpdate(manifest) { apkFile ->
                    if (AppUpdater.canInstallUnknownApps(context)) {
                        onSuppressNextAutoLock()
                        AppUpdater.launchApkInstaller(context, apkFile).onFailure { err ->
                            onShowMessage(err.message ?: "Unable to open APK installer.")
                        }
                    }
                }
            },
            onInstallDownloadedApk = {
                val downloaded = cloudAndUpdateState.updateDownloadState as? UpdateDownloadState.Downloaded
                downloaded?.apkFile?.let { apkFile ->
                    onSuppressNextAutoLock()
                    AppUpdater.launchApkInstaller(context, apkFile).onFailure { err ->
                        onShowMessage(err.message ?: "Unable to open APK installer.")
                    }
                }
            },
            onOpenUnknownSourcesSettings = {
                onSuppressNextAutoLock()
                runCatching {
                    context.startActivity(AppUpdater.createUnknownSourcesSettingsIntent(context))
                }.onFailure {
                    onShowMessage("Open Android Settings -> Apps -> MedDesk -> Install unknown apps.")
                }
            },
            onDismiss = {
                activeUpdateDialogManifest = null
                onResetUpdateDownloadState()
            }
        )
    }

    if (showBriefingTimePicker) {
        val briefing = uiState.morningBriefingConfig
        val timePickerState = rememberTimePickerState(
            initialHour = (briefing.minuteOfDay / 60).coerceIn(0, 23),
            initialMinute = (briefing.minuteOfDay % 60).coerceIn(0, 59),
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { showBriefingTimePicker = false },
            title = { Text("Morning Briefing Time") },
            text = {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val mins = (timePickerState.hour * 60) + timePickerState.minute
                    onMorningBriefingChange(briefing.copy(minuteOfDay = mins))
                    showBriefingTimePicker = false
                    onShowMessage("Morning Briefing scheduled for ${formatMinuteOfDay(mins)}.")
                }) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBriefingTimePicker = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    customColorPickerWorkspace?.let { targetWorkspace ->
        val initialArgb = if (targetWorkspace == Workspace.PERSONAL) {
            uiState.appearanceConfig.personalAccentColorArgb
        } else {
            uiState.appearanceConfig.hospitalAccentColorArgb
        }
        CustomHexRgbColorDialog(
            workspaceLabel = if (targetWorkspace == Workspace.PERSONAL) {
                uiState.appearanceConfig.personalWorkspaceName
            } else {
                "MedDesk (Hospital)"
            },
            initialArgb = initialArgb,
            onApply = { argb ->
                onWorkspaceAccentColorChange(targetWorkspace, argb)
                customColorPickerWorkspace = null
            },
            onDismiss = { customColorPickerWorkspace = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccentColorPickerGroup(
    label: String,
    selectedArgb: Long,
    enabled: Boolean,
    onSelectArgb: (Long) -> Unit,
    onOpenCustomPicker: () -> Unit,
    tagPrefix: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = AccentColorPalette.formatHexRgb(selectedArgb),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AccentColorPalette.swatches.forEach { swatch ->
                val isSelected = (selectedArgb and 0x00FFFFFFL) == (swatch.argb and 0x00FFFFFFL)
                val fgColor = Color(AccentColorPalette.contrastForeground(swatch.argb).toInt())
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(swatch.argb.toInt()))
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                            shape = CircleShape
                        )
                        .clickable(enabled = enabled) { onSelectArgb(swatch.argb) }
                        .testTag("${tagPrefix}_${swatch.name}"),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = "${swatch.name} selected",
                            tint = fgColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            AssistChip(
                onClick = onOpenCustomPicker,
                enabled = enabled,
                leadingIcon = {
                    Icon(Icons.Outlined.Colorize, contentDescription = null, modifier = Modifier.size(16.dp))
                },
                label = { Text("Custom HEX") },
                modifier = Modifier.testTag("${tagPrefix}_custom_hex_button")
            )
        }
    }
}

@Composable
private fun CustomHexRgbColorDialog(
    workspaceLabel: String,
    initialArgb: Long,
    onApply: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    var rVal by remember { mutableFloatStateOf(((initialArgb shr 16) and 0xFF).toFloat()) }
    var gVal by remember { mutableFloatStateOf(((initialArgb shr 8) and 0xFF).toFloat()) }
    var bVal by remember { mutableFloatStateOf((initialArgb and 0xFF).toFloat()) }
    val currentArgb = 0xFF000000L or
        (rVal.toInt().coerceIn(0, 255).toLong() shl 16) or
        (gVal.toInt().coerceIn(0, 255).toLong() shl 8) or
        bVal.toInt().coerceIn(0, 255).toLong()

    var hexInput by remember { mutableStateOf(AccentColorPalette.formatHexRgb(initialArgb)) }
    var hexError by remember { mutableStateOf(false) }

    val previewFg = Color(AccentColorPalette.contrastForeground(currentArgb).toInt())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom Color • $workspaceLabel") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(currentArgb.toInt()),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Live Contrast Preview",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = previewFg
                        )
                        Text(
                            text = AccentColorPalette.formatHexRgb(currentArgb),
                            style = MaterialTheme.typography.labelMedium,
                            color = previewFg
                        )
                    }
                }

                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { raw ->
                        hexInput = raw
                        val parsed = AccentColorPalette.parseHexColorArgb(raw)
                        if (parsed != null) {
                            hexError = false
                            rVal = ((parsed shr 16) and 0xFF).toFloat()
                            gVal = ((parsed shr 8) and 0xFF).toFloat()
                            bVal = (parsed and 0xFF).toFloat()
                        } else {
                            hexError = true
                        }
                    },
                    label = { Text("HEX Color (#RRGGBB)") },
                    isError = hexError,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_hex_input")
                )

                Column {
                    Text("Red: ${rVal.toInt()}", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = rVal,
                        onValueChange = {
                            rVal = it
                            val updated = 0xFF000000L or (rVal.toInt().toLong() shl 16) or
                                (gVal.toInt().toLong() shl 8) or bVal.toInt().toLong()
                            hexInput = AccentColorPalette.formatHexRgb(updated)
                            hexError = false
                        },
                        valueRange = 0f..255f
                    )
                    Text("Green: ${gVal.toInt()}", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = gVal,
                        onValueChange = {
                            gVal = it
                            val updated = 0xFF000000L or (rVal.toInt().toLong() shl 16) or
                                (gVal.toInt().toLong() shl 8) or bVal.toInt().toLong()
                            hexInput = AccentColorPalette.formatHexRgb(updated)
                            hexError = false
                        },
                        valueRange = 0f..255f
                    )
                    Text("Blue: ${bVal.toInt()}", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = bVal,
                        onValueChange = {
                            bVal = it
                            val updated = 0xFF000000L or (rVal.toInt().toLong() shl 16) or
                                (gVal.toInt().toLong() shl 8) or bVal.toInt().toLong()
                            hexInput = AccentColorPalette.formatHexRgb(updated)
                            hexError = false
                        },
                        valueRange = 0f..255f
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(currentArgb) },
                enabled = !hexError,
                modifier = Modifier.testTag("apply_custom_hex_button")
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

private fun formatMinuteOfDay(totalMinutes: Int): String {
    val clamped = totalMinutes.coerceIn(0, 1439)
    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, clamped / 60)
        set(Calendar.MINUTE, clamped % 60)
    }
    return SimpleDateFormat("h:mm a", Locale.getDefault()).format(cal.time)
}

@Composable
private fun SettingsSectionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            content()
        }
    }
}
