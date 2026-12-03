package com.example.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Suppress("DEPRECATION")
class SecurityPreferencesStore(context: Context) {

    private companion object {
        const val PREFS_FILE = "meddesk_security_prefs"
        const val KEY_PIN_ENABLED = "pin_enabled"
        const val KEY_PIN_LENGTH = "pin_length"
        const val KEY_PIN_HASH = "pin_hash"
        const val KEY_PIN_SALT = "pin_salt"
        const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"
        const val KEY_PERSONAL_VAULT_LOCK_ENABLED = "personal_vault_lock_enabled"
        const val KEY_AUTO_LOCK_TIMING = "auto_lock_timing"
        const val KEY_Q1 = "sec_q1"
        const val KEY_A1_HASH = "sec_a1_hash"
        const val KEY_A1_SALT = "sec_a1_salt"
        const val KEY_Q2 = "sec_q2"
        const val KEY_A2_HASH = "sec_a2_hash"
        const val KEY_A2_SALT = "sec_a2_salt"
    }

    private val prefs: SharedPreferences = createEncryptedPrefs(context.applicationContext)

    private val _configState = MutableStateFlow(readConfigState())
    val configState: StateFlow<SecurityConfigState> = _configState.asStateFlow()

    private fun createEncryptedPrefs(appContext: Context): SharedPreferences {
        return try {
            val masterKeyAlias = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC)
            EncryptedSharedPreferences.create(
                PREFS_FILE,
                masterKeyAlias,
                appContext,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (_: Exception) {
            // If Keystore key was invalidated externally, clear only the security prefs file and recreate
            appContext.deleteSharedPreferences(PREFS_FILE)
            val masterKeyAlias = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC)
            EncryptedSharedPreferences.create(
                PREFS_FILE,
                masterKeyAlias,
                appContext,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }
    }

    private fun readConfigState(): SecurityConfigState {
        val pinHash = prefs.getString(KEY_PIN_HASH, "").orEmpty()
        val q1 = prefs.getString(KEY_Q1, "").orEmpty()
        val q2 = prefs.getString(KEY_Q2, "").orEmpty()
        val a1Hash = prefs.getString(KEY_A1_HASH, "").orEmpty()
        val a2Hash = prefs.getString(KEY_A2_HASH, "").orEmpty()
        val storedLen = prefs.getInt(KEY_PIN_LENGTH, 4)

        return SecurityConfigState(
            isPinEnabled = prefs.getBoolean(KEY_PIN_ENABLED, false) && pinHash.isNotBlank(),
            isPinConfigured = pinHash.isNotBlank(),
            pinLength = if (storedLen == 6) 6 else 4,
            isBiometricEnabled = prefs.getBoolean(KEY_BIOMETRIC_ENABLED, false),
            isPersonalVaultLockEnabled = prefs.getBoolean(KEY_PERSONAL_VAULT_LOCK_ENABLED, false),
            hasSecurityQuestions = q1.isNotBlank() && q2.isNotBlank() && a1Hash.isNotBlank() && a2Hash.isNotBlank(),
            question1 = q1,
            question2 = q2,
            autoLockTiming = AutoLockTiming.fromString(prefs.getString(KEY_AUTO_LOCK_TIMING, null))
        )
    }

    private fun refresh() {
        _configState.value = readConfigState()
    }

    fun setupPinAndQuestions(
        pin: String,
        question1: String,
        answer1: String,
        question2: String,
        answer2: String,
        enableBiometric: Boolean
    ) {
        val pinSalt = PinCryptoHelper.generateSaltHex()
        val pinHash = PinCryptoHelper.hashSecret(pin, pinSalt, isAnswer = false)

        val a1Salt = PinCryptoHelper.generateSaltHex()
        val a1Hash = PinCryptoHelper.hashSecret(answer1, a1Salt, isAnswer = true)

        val a2Salt = PinCryptoHelper.generateSaltHex()
        val a2Hash = PinCryptoHelper.hashSecret(answer2, a2Salt, isAnswer = true)

        prefs.edit()
            .putBoolean(KEY_PIN_ENABLED, true)
            .putInt(KEY_PIN_LENGTH, if (pin.length == 6) 6 else 4)
            .putString(KEY_PIN_SALT, pinSalt)
            .putString(KEY_PIN_HASH, pinHash)
            .putBoolean(KEY_BIOMETRIC_ENABLED, enableBiometric)
            .putString(KEY_Q1, question1.trim())
            .putString(KEY_A1_SALT, a1Salt)
            .putString(KEY_A1_HASH, a1Hash)
            .putString(KEY_Q2, question2.trim())
            .putString(KEY_A2_SALT, a2Salt)
            .putString(KEY_A2_HASH, a2Hash)
            .apply()
        refresh()
    }

    fun setPinEnabled(enabled: Boolean) {
        prefs.edit()
            .putBoolean(KEY_PIN_ENABLED, enabled && _configState.value.isPinConfigured)
            .apply()
        refresh()
    }

    fun updatePin(newPin: String) {
        val pinSalt = PinCryptoHelper.generateSaltHex()
        val pinHash = PinCryptoHelper.hashSecret(newPin, pinSalt, isAnswer = false)
        prefs.edit()
            .putBoolean(KEY_PIN_ENABLED, true)
            .putInt(KEY_PIN_LENGTH, if (newPin.length == 6) 6 else 4)
            .putString(KEY_PIN_SALT, pinSalt)
            .putString(KEY_PIN_HASH, pinHash)
            .apply()
        refresh()
    }

    fun updateSecurityQuestions(
        question1: String,
        answer1: String,
        question2: String,
        answer2: String
    ) {
        val a1Salt = PinCryptoHelper.generateSaltHex()
        val a1Hash = PinCryptoHelper.hashSecret(answer1, a1Salt, isAnswer = true)

        val a2Salt = PinCryptoHelper.generateSaltHex()
        val a2Hash = PinCryptoHelper.hashSecret(answer2, a2Salt, isAnswer = true)

        prefs.edit()
            .putString(KEY_Q1, question1.trim())
            .putString(KEY_A1_SALT, a1Salt)
            .putString(KEY_A1_HASH, a1Hash)
            .putString(KEY_Q2, question2.trim())
            .putString(KEY_A2_SALT, a2Salt)
            .putString(KEY_A2_HASH, a2Hash)
            .apply()
        refresh()
    }

    fun setBiometricEnabled(enabled: Boolean) {
        prefs.edit()
            .putBoolean(KEY_BIOMETRIC_ENABLED, enabled)
            .apply()
        refresh()
    }

    fun setPersonalVaultLockEnabled(enabled: Boolean) {
        prefs.edit()
            .putBoolean(KEY_PERSONAL_VAULT_LOCK_ENABLED, enabled)
            .apply()
        refresh()
    }

    fun setAutoLockTiming(timing: AutoLockTiming) {
        prefs.edit()
            .putString(KEY_AUTO_LOCK_TIMING, timing.name)
            .apply()
        refresh()
    }

    fun verifyPin(candidatePin: String): Boolean {
        val salt = prefs.getString(KEY_PIN_SALT, "").orEmpty()
        val hash = prefs.getString(KEY_PIN_HASH, "").orEmpty()
        return PinCryptoHelper.verifySecret(candidatePin, salt, hash, isAnswer = false)
    }

    fun verifySecurityAnswers(answer1: String, answer2: String): Boolean {
        val a1Salt = prefs.getString(KEY_A1_SALT, "").orEmpty()
        val a1Hash = prefs.getString(KEY_A1_HASH, "").orEmpty()
        val a2Salt = prefs.getString(KEY_A2_SALT, "").orEmpty()
        val a2Hash = prefs.getString(KEY_A2_HASH, "").orEmpty()

        val match1 = PinCryptoHelper.verifySecret(answer1, a1Salt, a1Hash, isAnswer = true)
        val match2 = PinCryptoHelper.verifySecret(answer2, a2Salt, a2Hash, isAnswer = true)
        return match1 && match2
    }
}
