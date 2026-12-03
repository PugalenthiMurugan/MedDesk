package com.example.ui.security

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.security.AutoLockTiming
import com.example.security.SecurityConfigState
import com.example.security.SecurityPreferencesStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AppLockViewModel(
    private val securityStore: SecurityPreferencesStore,
    private val onSecurityChanged: () -> Unit = {}
) : ViewModel() {

    val securityConfig: StateFlow<SecurityConfigState> = securityStore.configState

    private val _isLocked = MutableStateFlow(
        securityStore.configState.value.isPinEnabled &&
            securityStore.configState.value.isPinConfigured
    )
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _pinError = MutableStateFlow<String?>(null)
    val pinError: StateFlow<String?> = _pinError.asStateFlow()

    private var backgroundedElapsedMs: Long? = null
    private var suppressNextAutoLock: Boolean = false

    fun suppressAutoLockForExternalFlow() {
        suppressNextAutoLock = true
    }

    fun onAppStopped(isChangingConfigurations: Boolean) {
        if (isChangingConfigurations) return
        if (suppressNextAutoLock) {
            suppressNextAutoLock = false
            return
        }
        val config = securityConfig.value
        if (!config.isPinEnabled || !config.isPinConfigured) return

        if (config.autoLockTiming == AutoLockTiming.IMMEDIATE) {
            _isLocked.value = true
            _pinError.value = null
            backgroundedElapsedMs = null
        } else if (config.autoLockTiming != AutoLockTiming.OFF) {
            backgroundedElapsedMs = SystemClock.elapsedRealtime()
        }
    }

    fun onAppStarted() {
        suppressNextAutoLock = false
        val config = securityConfig.value
        if (!config.isPinEnabled || !config.isPinConfigured) {
            _isLocked.value = false
            backgroundedElapsedMs = null
            return
        }
        val bgAt = backgroundedElapsedMs ?: return
        backgroundedElapsedMs = null

        if (config.autoLockTiming != AutoLockTiming.OFF) {
            val elapsed = SystemClock.elapsedRealtime() - bgAt
            if (elapsed >= config.autoLockTiming.durationMillis) {
                _isLocked.value = true
                _pinError.value = null
            }
        }
    }

    fun clearPinError() {
        _pinError.value = null
    }

    fun attemptUnlockWithPin(candidatePin: String): Boolean {
        val valid = securityStore.verifyPin(candidatePin)
        if (valid) {
            _isLocked.value = false
            _pinError.value = null
        } else {
            _pinError.value = "Incorrect PIN. Try again."
        }
        return valid
    }

    fun unlockFromBiometric() {
        _isLocked.value = false
        _pinError.value = null
    }

    fun verifyCurrentPin(pin: String): Boolean = securityStore.verifyPin(pin)

    fun setupInitialPin(
        pin: String,
        question1: String,
        answer1: String,
        question2: String,
        answer2: String,
        enableBiometric: Boolean
    ) {
        securityStore.setupPinAndQuestions(
            pin = pin,
            question1 = question1,
            answer1 = answer1,
            question2 = question2,
            answer2 = answer2,
            enableBiometric = enableBiometric
        )
        _isLocked.value = false
        _pinError.value = null
        onSecurityChanged()
    }

    fun setPinEnabled(enabled: Boolean) {
        securityStore.setPinEnabled(enabled)
        if (!enabled) {
            _isLocked.value = false
            _pinError.value = null
        }
        onSecurityChanged()
    }

    fun changePin(newPin: String) {
        securityStore.updatePin(newPin)
        _isLocked.value = false
        _pinError.value = null
        onSecurityChanged()
    }

    fun updateSecurityQuestions(
        question1: String,
        answer1: String,
        question2: String,
        answer2: String
    ) {
        securityStore.updateSecurityQuestions(question1, answer1, question2, answer2)
    }

    fun setBiometricEnabled(enabled: Boolean) {
        securityStore.setBiometricEnabled(enabled)
    }

    fun setPersonalVaultLockEnabled(enabled: Boolean) {
        securityStore.setPersonalVaultLockEnabled(enabled)
    }

    fun setAutoLockTiming(timing: AutoLockTiming) {
        securityStore.setAutoLockTiming(timing)
    }

    fun verifySecurityAnswers(answer1: String, answer2: String): Boolean {
        return securityStore.verifySecurityAnswers(answer1, answer2)
    }

    fun completeOfflinePinReset(newPin: String) {
        securityStore.updatePin(newPin)
        _isLocked.value = false
        _pinError.value = null
        onSecurityChanged()
    }

    class Factory(
        private val securityStore: SecurityPreferencesStore,
        private val onSecurityChanged: () -> Unit = {}
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AppLockViewModel(securityStore, onSecurityChanged) as T
        }
    }
}

