package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppFontScale
import com.example.data.model.PreReminderTiming
import com.example.data.model.ThemePreference
import com.example.data.model.Workspace
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.Calendar

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "hosp_admin_settings")

data class QuietHoursConfig(
    val enabled: Boolean = false,
    val startMinute: Int = 20 * 60, // 8:00 PM
    val endMinute: Int = 7 * 60,    // 7:00 AM
    val offDays: Set<Int> = setOf(Calendar.SUNDAY),
    val allowUrgent: Boolean = true
)

data class AppearanceConfig(
    val personalWorkspaceName: String = DEFAULT_PERSONAL_WORKSPACE_NAME,
    val hospitalAccentColorArgb: Long = DEFAULT_HOSPITAL_ACCENT_ARGB,
    val personalAccentColorArgb: Long = DEFAULT_PERSONAL_ACCENT_ARGB,
    val useDynamicWallpaperColors: Boolean = false,
    val fontScale: Float = AppFontScale.NORMAL.scale
) {
    companion object {
        const val DEFAULT_PERSONAL_WORKSPACE_NAME = "MyDesk"
        const val DEFAULT_HOSPITAL_ACCENT_ARGB = 0xFF0F766EL
        const val DEFAULT_PERSONAL_ACCENT_ARGB = 0xFF4F46E5L
    }
}

data class MorningBriefingConfig(
    val enabled: Boolean = false,
    val minuteOfDay: Int = 8 * 60 // 8:00 AM
)

data class UserProfile(
    val fullName: String = "",
    val designation: String = "",
    val organization: String = "",
    val phone: String = "",
    val email: String = ""
) {
    val isConfigured: Boolean
        get() = fullName.isNotBlank() ||
            designation.isNotBlank() ||
            organization.isNotBlank() ||
            phone.isNotBlank() ||
            email.isNotBlank()
}

data class CloudSyncConfig(
    val autoSyncEnabled: Boolean = true,
    val lastSyncAtMillis: Long = 0L,
    val lastSyncMessage: String = ""
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val PRE_REMINDER_MINUTES = intPreferencesKey("pre_reminder_minutes")
        val THEME_PREFERENCE = stringPreferencesKey("theme_preference")
        val DEFAULT_COUNTRY_CODE = stringPreferencesKey("default_country_code")
        val HOSPITAL_TICKET_COUNTER = intPreferencesKey("hospital_ticket_counter")
        val PERSONAL_TICKET_COUNTER = intPreferencesKey("personal_ticket_counter")
        val QUIET_HOURS_ENABLED = booleanPreferencesKey("quiet_hours_enabled")
        val QUIET_HOURS_START_MINUTE = intPreferencesKey("quiet_hours_start_minute")
        val QUIET_HOURS_END_MINUTE = intPreferencesKey("quiet_hours_end_minute")
        val QUIET_HOURS_OFF_DAYS = stringPreferencesKey("quiet_hours_off_days")
        val QUIET_HOURS_ALLOW_URGENT = booleanPreferencesKey("quiet_hours_allow_urgent")
        val PERSONAL_WORKSPACE_NAME = stringPreferencesKey("personal_workspace_name")
        val HOSPITAL_ACCENT_COLOR_ARGB = longPreferencesKey("hospital_accent_color_argb")
        val PERSONAL_ACCENT_COLOR_ARGB = longPreferencesKey("personal_accent_color_argb")
        val USE_DYNAMIC_WALLPAPER_COLORS = booleanPreferencesKey("use_dynamic_wallpaper_colors")
        val FONT_SCALE = floatPreferencesKey("font_scale")
        val MORNING_BRIEFING_ENABLED = booleanPreferencesKey("morning_briefing_enabled")
        val MORNING_BRIEFING_MINUTE = intPreferencesKey("morning_briefing_minute")
        val HIDE_WIDGET_TITLES_WHEN_LOCKED = booleanPreferencesKey("hide_widget_titles_when_locked")
        val USER_FULL_NAME = stringPreferencesKey("user_full_name")
        val USER_DESIGNATION = stringPreferencesKey("user_designation")
        val USER_ORGANIZATION = stringPreferencesKey("user_organization")
        val USER_PHONE = stringPreferencesKey("user_phone")
        val USER_EMAIL = stringPreferencesKey("user_email")
        val PROFILE_ONBOARDING_COMPLETED = booleanPreferencesKey("profile_onboarding_completed")
        val CLOUD_AUTO_SYNC_ENABLED = booleanPreferencesKey("cloud_auto_sync_enabled")
        val LAST_CLOUD_SYNC_MILLIS = longPreferencesKey("last_cloud_sync_millis")
        val LAST_CLOUD_SYNC_MESSAGE = stringPreferencesKey("last_cloud_sync_message")
        val SETTINGS_UPDATED_AT_MILLIS = longPreferencesKey("settings_updated_at_millis")
        val SYNC_TOMBSTONES = stringPreferencesKey("sync_tombstones")
        val UPDATE_MANIFEST_URL_OVERRIDE = stringPreferencesKey("update_manifest_url_override")
        val AVAILABLE_UPDATE_CODE = intPreferencesKey("available_update_code")
        val AVAILABLE_UPDATE_NAME = stringPreferencesKey("available_update_name")
        val AVAILABLE_UPDATE_CHANGELOG = stringPreferencesKey("available_update_changelog")
        val AVAILABLE_UPDATE_APK_URL = stringPreferencesKey("available_update_apk_url")
    }

    val preReminderTimingFlow: Flow<PreReminderTiming> = context.dataStore.data.map { prefs ->
        val mins = prefs[Keys.PRE_REMINDER_MINUTES] ?: PreReminderTiming.THIRTY_MIN.minutes
        PreReminderTiming.fromMinutes(mins)
    }

    val themePreferenceFlow: Flow<ThemePreference> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.THEME_PREFERENCE] ?: ThemePreference.SYSTEM.name
        ThemePreference.fromString(raw)
    }

    val defaultCountryCodeFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.DEFAULT_COUNTRY_CODE] ?: "+91"
    }

    val hospitalTicketCounterFlow: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[Keys.HOSPITAL_TICKET_COUNTER] ?: 100
    }

    val personalTicketCounterFlow: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[Keys.PERSONAL_TICKET_COUNTER] ?: 100
    }

    val quietHoursConfigFlow: Flow<QuietHoursConfig> = context.dataStore.data.map { prefs ->
        val rawDays = prefs[Keys.QUIET_HOURS_OFF_DAYS]
        val offDays = if (rawDays == null) {
            setOf(Calendar.SUNDAY)
        } else {
            rawDays.split(",")
                .mapNotNull { it.trim().toIntOrNull() }
                .filter { it in Calendar.SUNDAY..Calendar.SATURDAY }
                .toSet()
        }
        QuietHoursConfig(
            enabled = prefs[Keys.QUIET_HOURS_ENABLED] ?: false,
            startMinute = (prefs[Keys.QUIET_HOURS_START_MINUTE] ?: (20 * 60)).coerceIn(0, 1439),
            endMinute = (prefs[Keys.QUIET_HOURS_END_MINUTE] ?: (7 * 60)).coerceIn(0, 1439),
            offDays = offDays,
            allowUrgent = prefs[Keys.QUIET_HOURS_ALLOW_URGENT] ?: true
        )
    }

    val appearanceConfigFlow: Flow<AppearanceConfig> = context.dataStore.data.map { prefs ->
        AppearanceConfig(
            personalWorkspaceName = prefs[Keys.PERSONAL_WORKSPACE_NAME]
                ?.takeIf { it.isNotBlank() }
                ?: AppearanceConfig.DEFAULT_PERSONAL_WORKSPACE_NAME,
            hospitalAccentColorArgb = prefs[Keys.HOSPITAL_ACCENT_COLOR_ARGB]
                ?: AppearanceConfig.DEFAULT_HOSPITAL_ACCENT_ARGB,
            personalAccentColorArgb = prefs[Keys.PERSONAL_ACCENT_COLOR_ARGB]
                ?: AppearanceConfig.DEFAULT_PERSONAL_ACCENT_ARGB,
            useDynamicWallpaperColors = prefs[Keys.USE_DYNAMIC_WALLPAPER_COLORS] ?: false,
            fontScale = AppFontScale.fromScale(prefs[Keys.FONT_SCALE]).scale
        )
    }

    val morningBriefingConfigFlow: Flow<MorningBriefingConfig> = context.dataStore.data.map { prefs ->
        MorningBriefingConfig(
            enabled = prefs[Keys.MORNING_BRIEFING_ENABLED] ?: false,
            minuteOfDay = (prefs[Keys.MORNING_BRIEFING_MINUTE] ?: (8 * 60)).coerceIn(0, 1439)
        )
    }

    val hideWidgetTitlesWhenLockedFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.HIDE_WIDGET_TITLES_WHEN_LOCKED] ?: false
    }

    val userProfileFlow: Flow<UserProfile> = context.dataStore.data.map { prefs ->
        UserProfile(
            fullName = prefs[Keys.USER_FULL_NAME].orEmpty(),
            designation = prefs[Keys.USER_DESIGNATION].orEmpty(),
            organization = prefs[Keys.USER_ORGANIZATION].orEmpty(),
            phone = prefs[Keys.USER_PHONE].orEmpty(),
            email = prefs[Keys.USER_EMAIL].orEmpty()
        )
    }

    val profileOnboardingCompletedFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.PROFILE_ONBOARDING_COMPLETED] ?: false
    }

    val cloudSyncConfigFlow: Flow<CloudSyncConfig> = context.dataStore.data.map { prefs ->
        CloudSyncConfig(
            autoSyncEnabled = prefs[Keys.CLOUD_AUTO_SYNC_ENABLED] ?: true,
            lastSyncAtMillis = prefs[Keys.LAST_CLOUD_SYNC_MILLIS] ?: 0L,
            lastSyncMessage = prefs[Keys.LAST_CLOUD_SYNC_MESSAGE].orEmpty()
        )
    }

    val updateManifestUrlOverrideFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.UPDATE_MANIFEST_URL_OVERRIDE].orEmpty()
    }

    val availableUpdateCodeFlow: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[Keys.AVAILABLE_UPDATE_CODE] ?: 0
    }

    suspend fun getPreReminderMinutes(): Int {
        return preReminderTimingFlow.first().minutes
    }

    suspend fun getDefaultCountryCode(): String {
        return defaultCountryCodeFlow.first()
    }

    suspend fun getThemePreference(): ThemePreference {
        return themePreferenceFlow.first()
    }

    suspend fun getQuietHoursConfig(): QuietHoursConfig {
        return quietHoursConfigFlow.first()
    }

    suspend fun getAppearanceConfig(): AppearanceConfig {
        return appearanceConfigFlow.first()
    }

    suspend fun getMorningBriefingConfig(): MorningBriefingConfig {
        return morningBriefingConfigFlow.first()
    }

    suspend fun getHideWidgetTitlesWhenLocked(): Boolean {
        return hideWidgetTitlesWhenLockedFlow.first()
    }

    suspend fun getUserProfile(): UserProfile {
        return userProfileFlow.first()
    }

    suspend fun getTicketCounter(workspace: Workspace): Int {
        val prefs = context.dataStore.data.first()
        return when (workspace) {
            Workspace.HOSPITAL -> prefs[Keys.HOSPITAL_TICKET_COUNTER] ?: 100
            Workspace.PERSONAL -> prefs[Keys.PERSONAL_TICKET_COUNTER] ?: 100
        }
    }

    suspend fun peekNextTicketNumber(workspace: Workspace, existingMaxNumber: Int): Int {
        val stored = getTicketCounter(workspace)
        return maxOf(stored, existingMaxNumber, 100) + 1
    }

    suspend fun commitTicketNumber(workspace: Workspace, usedNumber: Int) {
        context.dataStore.edit { prefs ->
            when (workspace) {
                Workspace.HOSPITAL -> {
                    val current = prefs[Keys.HOSPITAL_TICKET_COUNTER] ?: 100
                    if (usedNumber > current) prefs[Keys.HOSPITAL_TICKET_COUNTER] = usedNumber
                }
                Workspace.PERSONAL -> {
                    val current = prefs[Keys.PERSONAL_TICKET_COUNTER] ?: 100
                    if (usedNumber > current) prefs[Keys.PERSONAL_TICKET_COUNTER] = usedNumber
                }
            }
        }
    }

    suspend fun setTicketCounters(hospitalCounter: Int, personalCounter: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.HOSPITAL_TICKET_COUNTER] = maxOf(hospitalCounter, 100)
            prefs[Keys.PERSONAL_TICKET_COUNTER] = maxOf(personalCounter, 100)
        }
    }

    suspend fun setPreReminderTiming(timing: PreReminderTiming) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PRE_REMINDER_MINUTES] = timing.minutes
        }
    }

    suspend fun setThemePreference(theme: ThemePreference) {
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_PREFERENCE] = theme.name
        }
    }

    suspend fun setDefaultCountryCode(code: String) {
        val digits = code.filter { it.isDigit() }
        val normalized = if (digits.isEmpty()) "+91" else "+$digits"
        context.dataStore.edit { prefs ->
            prefs[Keys.DEFAULT_COUNTRY_CODE] = normalized
        }
    }

    suspend fun setQuietHoursConfig(config: QuietHoursConfig) {
        val serializedDays = config.offDays
            .filter { it in Calendar.SUNDAY..Calendar.SATURDAY }
            .sorted()
            .joinToString(",")
        context.dataStore.edit { prefs ->
            prefs[Keys.QUIET_HOURS_ENABLED] = config.enabled
            prefs[Keys.QUIET_HOURS_START_MINUTE] = config.startMinute.coerceIn(0, 1439)
            prefs[Keys.QUIET_HOURS_END_MINUTE] = config.endMinute.coerceIn(0, 1439)
            prefs[Keys.QUIET_HOURS_OFF_DAYS] = serializedDays
            prefs[Keys.QUIET_HOURS_ALLOW_URGENT] = config.allowUrgent
        }
    }

    suspend fun setPersonalWorkspaceName(name: String) {
        val cleaned = name.trim().ifBlank { AppearanceConfig.DEFAULT_PERSONAL_WORKSPACE_NAME }
        context.dataStore.edit { prefs ->
            prefs[Keys.PERSONAL_WORKSPACE_NAME] = cleaned
        }
    }

    suspend fun setWorkspaceAccentColor(workspace: Workspace, argb: Long) {
        val opaque = argb or 0xFF000000L
        context.dataStore.edit { prefs ->
            when (workspace) {
                Workspace.HOSPITAL -> prefs[Keys.HOSPITAL_ACCENT_COLOR_ARGB] = opaque
                Workspace.PERSONAL -> prefs[Keys.PERSONAL_ACCENT_COLOR_ARGB] = opaque
            }
        }
    }

    suspend fun setUseDynamicWallpaperColors(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.USE_DYNAMIC_WALLPAPER_COLORS] = enabled
        }
    }

    suspend fun setFontScale(scale: Float) {
        val resolved = AppFontScale.fromScale(scale).scale
        context.dataStore.edit { prefs ->
            prefs[Keys.FONT_SCALE] = resolved
        }
    }

    suspend fun resetAccentColorsToDefaults() {
        context.dataStore.edit { prefs ->
            prefs[Keys.HOSPITAL_ACCENT_COLOR_ARGB] = AppearanceConfig.DEFAULT_HOSPITAL_ACCENT_ARGB
            prefs[Keys.PERSONAL_ACCENT_COLOR_ARGB] = AppearanceConfig.DEFAULT_PERSONAL_ACCENT_ARGB
        }
    }

    suspend fun setAppearanceConfig(config: AppearanceConfig) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PERSONAL_WORKSPACE_NAME] = config.personalWorkspaceName
                .trim()
                .ifBlank { AppearanceConfig.DEFAULT_PERSONAL_WORKSPACE_NAME }
            prefs[Keys.HOSPITAL_ACCENT_COLOR_ARGB] = config.hospitalAccentColorArgb or 0xFF000000L
            prefs[Keys.PERSONAL_ACCENT_COLOR_ARGB] = config.personalAccentColorArgb or 0xFF000000L
            prefs[Keys.USE_DYNAMIC_WALLPAPER_COLORS] = config.useDynamicWallpaperColors
            prefs[Keys.FONT_SCALE] = AppFontScale.fromScale(config.fontScale).scale
        }
    }

    suspend fun setMorningBriefingConfig(config: MorningBriefingConfig) {
        context.dataStore.edit { prefs ->
            prefs[Keys.MORNING_BRIEFING_ENABLED] = config.enabled
            prefs[Keys.MORNING_BRIEFING_MINUTE] = config.minuteOfDay.coerceIn(0, 1439)
        }
    }

    suspend fun setHideWidgetTitlesWhenLocked(hide: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.HIDE_WIDGET_TITLES_WHEN_LOCKED] = hide
        }
    }

    suspend fun setUserProfile(profile: UserProfile) {
        context.dataStore.edit { prefs ->
            prefs[Keys.USER_FULL_NAME] = profile.fullName.trim()
            prefs[Keys.USER_DESIGNATION] = profile.designation.trim()
            prefs[Keys.USER_ORGANIZATION] = profile.organization.trim()
            prefs[Keys.USER_PHONE] = profile.phone.trim()
            prefs[Keys.USER_EMAIL] = profile.email.trim()
            prefs[Keys.PROFILE_ONBOARDING_COMPLETED] = true
            prefs[Keys.SETTINGS_UPDATED_AT_MILLIS] = System.currentTimeMillis()
        }
    }

    suspend fun setProfileOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PROFILE_ONBOARDING_COMPLETED] = completed
        }
    }

    suspend fun getCloudSyncConfig(): CloudSyncConfig = cloudSyncConfigFlow.first()

    suspend fun setCloudAutoSyncEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.CLOUD_AUTO_SYNC_ENABLED] = enabled
        }
    }

    suspend fun recordCloudSyncStatus(timestampMillis: Long, message: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_CLOUD_SYNC_MILLIS] = timestampMillis
            prefs[Keys.LAST_CLOUD_SYNC_MESSAGE] = message
        }
    }

    suspend fun getSettingsUpdatedAtMillis(): Long {
        return context.dataStore.data.first()[Keys.SETTINGS_UPDATED_AT_MILLIS] ?: 0L
    }

    suspend fun setSettingsUpdatedAtMillis(updatedAtMillis: Long) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SETTINGS_UPDATED_AT_MILLIS] = updatedAtMillis
        }
    }

    suspend fun addDeletedTombstone(syncKey: String, deletedAtMillis: Long = System.currentTimeMillis()) {
        val cleaned = syncKey.trim()
        if (cleaned.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = parseTombstones(prefs[Keys.SYNC_TOMBSTONES])
            current[cleaned] = deletedAtMillis
            // Bound to most recent 500 tombstones to keep DataStore compact
            val trimmed = current.entries
                .sortedByDescending { it.value }
                .take(500)
                .associate { it.key to it.value }
            prefs[Keys.SYNC_TOMBSTONES] = serializeTombstones(trimmed)
        }
    }

    suspend fun getDeletedTombstones(): Map<String, Long> {
        return parseTombstones(context.dataStore.data.first()[Keys.SYNC_TOMBSTONES])
    }

    suspend fun getUpdateManifestUrlOverride(): String {
        return updateManifestUrlOverrideFlow.first()
    }

    suspend fun setUpdateManifestUrlOverride(url: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.UPDATE_MANIFEST_URL_OVERRIDE] = url.trim()
        }
    }

    suspend fun saveCachedAvailableUpdate(
        versionCode: Int,
        versionName: String,
        changelog: String,
        apkUrl: String
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.AVAILABLE_UPDATE_CODE] = versionCode
            prefs[Keys.AVAILABLE_UPDATE_NAME] = versionName
            prefs[Keys.AVAILABLE_UPDATE_CHANGELOG] = changelog
            prefs[Keys.AVAILABLE_UPDATE_APK_URL] = apkUrl
        }
    }

    suspend fun clearCachedAvailableUpdate() {
        context.dataStore.edit { prefs ->
            prefs[Keys.AVAILABLE_UPDATE_CODE] = 0
            prefs[Keys.AVAILABLE_UPDATE_NAME] = ""
            prefs[Keys.AVAILABLE_UPDATE_CHANGELOG] = ""
            prefs[Keys.AVAILABLE_UPDATE_APK_URL] = ""
        }
    }

    private fun parseTombstones(raw: String?): MutableMap<String, Long> {
        val result = linkedMapOf<String, Long>()
        if (raw.isNullOrBlank()) return result
        raw.split('\n').forEach { line ->
            val idx = line.lastIndexOf('=')
            if (idx > 0) {
                val key = line.substring(0, idx).trim()
                val ts = line.substring(idx + 1).trim().toLongOrNull()
                if (key.isNotEmpty() && ts != null) {
                    result[key] = ts
                }
            }
        }
        return result
    }

    private fun serializeTombstones(map: Map<String, Long>): String {
        return map.entries.joinToString("\n") { "${it.key}=${it.value}" }
    }
}

