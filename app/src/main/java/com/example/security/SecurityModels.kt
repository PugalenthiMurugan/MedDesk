package com.example.security

enum class AutoLockTiming(val durationMillis: Long, val label: String) {
    IMMEDIATE(0L, "Immediate on background"),
    ONE_MINUTE(60_000L, "1 min"),
    FIVE_MINUTES(300_000L, "5 min"),
    OFF(-1L, "Off");

    companion object {
        fun fromString(value: String?): AutoLockTiming =
            entries.firstOrNull { it.name == value } ?: IMMEDIATE
    }
}

data class SecurityConfigState(
    val isPinEnabled: Boolean = false,
    val isPinConfigured: Boolean = false,
    val pinLength: Int = 4,
    val isBiometricEnabled: Boolean = false,
    val isPersonalVaultLockEnabled: Boolean = false,
    val hasSecurityQuestions: Boolean = false,
    val question1: String = "",
    val question2: String = "",
    val autoLockTiming: AutoLockTiming = AutoLockTiming.IMMEDIATE
)

object SecurityDefaults {
    val PRESET_QUESTIONS = listOf(
        "What was the name of the first hospital or clinic you worked at?",
        "What city were you born in?",
        "What is your mother's maiden name?",
        "What was your childhood nickname?",
        "What was the name of your first pet?",
        "What is the name of the street you grew up on?"
    )
}
