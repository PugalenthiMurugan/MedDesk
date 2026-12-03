package com.example.ui.security

import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.LockReset
import androidx.compose.material.icons.outlined.QuestionAnswer
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.example.R
import com.example.security.BiometricAuthHelper
import com.example.security.SecurityConfigState

@Composable
fun AppLockScreen(
    config: SecurityConfigState,
    pinError: String?,
    canAutoTriggerBiometric: Boolean = true,
    onClearError: () -> Unit,
    onAttemptPin: (String) -> Boolean,
    onBiometricSuccess: () -> Unit,
    onVerifySecurityAnswers: (String, String) -> Boolean,
    onCompleteOfflinePinReset: (String) -> Unit,
    onSuppressNextAutoLock: () -> Unit
) {
    BackHandler(enabled = true) {
        // Prevent dismissing lock screen with back gesture/button
    }

    val context = LocalContext.current
    val activity = remember(context) { context.findFragmentActivity() }
    val biometricAvailable = remember(context) { BiometricAuthHelper.canAuthenticateBiometric(context) }

    var enteredPin by remember(config.pinLength) { mutableStateOf("") }
    var biometricMessage by remember { mutableStateOf<String?>(null) }
    var showForgotPinDialog by remember { mutableStateOf(false) }

    fun triggerBiometric() {
        if (activity == null || !biometricAvailable) return
        onSuppressNextAutoLock()
        BiometricAuthHelper.authenticateBiometric(
            activity = activity,
            onSuccess = {
                biometricMessage = null
                onBiometricSuccess()
            },
            onError = { msg ->
                biometricMessage = msg
            },
            onNegativeClick = {
                biometricMessage = null
            }
        )
    }

    LaunchedEffect(config.isBiometricEnabled, biometricAvailable, canAutoTriggerBiometric) {
        if (canAutoTriggerBiometric && config.isBiometricEnabled && biometricAvailable) {
            triggerBiometric()
        }
    }

    fun onDigitPressed(digit: String) {
        onClearError()
        biometricMessage = null
        if (enteredPin.length < config.pinLength) {
            val next = enteredPin + digit
            enteredPin = next
            if (next.length == config.pinLength) {
                val ok = onAttemptPin(next)
                if (!ok) {
                    enteredPin = ""
                }
            }
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("app_lock_screen"),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Logo & Prompt
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.tertiary,
                    shadowElevation = 4.dp,
                    modifier = Modifier.size(76.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_launcher_foreground),
                            contentDescription = "MedDesk Logo",
                            modifier = Modifier.size(76.dp)
                        )
                    }
                }
                Text(
                    text = "MedDesk Locked",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Enter your ${config.pinLength}-digit PIN to access your diary",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            // PIN Dots & Error Feedback
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(config.pinLength) { index ->
                        val filled = index < enteredPin.length
                        val borderColor = if (pinError != null) {
                            MaterialTheme.colorScheme.error
                        } else if (filled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline
                        }
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(
                                    if (filled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
                                )
                                .border(2.dp, borderColor, CircleShape)
                        )
                    }
                }

                val statusText = pinError ?: biometricMessage
                Text(
                    text = statusText.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (statusText != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.background,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.height(20.dp)
                )
            }

            // Keypad
            Column(
                modifier = Modifier.widthIn(max = 310.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9")
                )
                rows.forEach { rowDigits ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        rowDigits.forEach { d ->
                            PinKeypadDigitButton(
                                digit = d,
                                onClick = { onDigitPressed(d) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (config.isBiometricEnabled && biometricAvailable && activity != null) {
                        IconButton(
                            onClick = { triggerBiometric() },
                            modifier = Modifier
                                .size(66.dp)
                                .testTag("lock_biometric_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Fingerprint,
                                contentDescription = "Unlock with Biometrics",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.size(66.dp))
                    }

                    PinKeypadDigitButton(
                        digit = "0",
                        onClick = { onDigitPressed("0") }
                    )

                    IconButton(
                        onClick = {
                            onClearError()
                            if (enteredPin.isNotEmpty()) {
                                enteredPin = enteredPin.dropLast(1)
                            }
                        },
                        modifier = Modifier
                            .size(66.dp)
                            .testTag("pin_key_backspace")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Backspace,
                            contentDescription = "Backspace",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                TextButton(
                    onClick = { showForgotPinDialog = true },
                    modifier = Modifier.testTag("forgot_pin_button")
                ) {
                    Text("Forgot PIN?")
                }
            }
        }
    }

    if (showForgotPinDialog) {
        ForgotPinDialog(
            config = config,
            activity = activity,
            onSuppressNextAutoLock = onSuppressNextAutoLock,
            onVerifySecurityAnswers = onVerifySecurityAnswers,
            onResetPin = { newPin ->
                onCompleteOfflinePinReset(newPin)
                showForgotPinDialog = false
            },
            onDismiss = { showForgotPinDialog = false }
        )
    }
}

@Composable
private fun PinKeypadDigitButton(
    digit: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .size(66.dp)
            .testTag("pin_key_$digit")
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = digit,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

private enum class ForgotPinStep {
    CHOOSE_METHOD,
    SECURITY_QUESTIONS,
    SET_NEW_PIN
}

@Composable
private fun ForgotPinDialog(
    config: SecurityConfigState,
    activity: FragmentActivity?,
    onSuppressNextAutoLock: () -> Unit,
    onVerifySecurityAnswers: (String, String) -> Boolean,
    onResetPin: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val deviceCredAvailable = remember(context) {
        BiometricAuthHelper.canAuthenticateDeviceCredential(context)
    }

    var step by remember { mutableStateOf(ForgotPinStep.CHOOSE_METHOD) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var answer1 by remember { mutableStateOf("") }
    var answer2 by remember { mutableStateOf("") }

    var newPinLength by remember { mutableStateOf(config.pinLength) }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.LockReset,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                when (step) {
                    ForgotPinStep.CHOOSE_METHOD -> "Offline PIN Recovery"
                    ForgotPinStep.SECURITY_QUESTIONS -> "Security Questions"
                    ForgotPinStep.SET_NEW_PIN -> "Set New MedDesk PIN"
                }
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (step) {
                    ForgotPinStep.CHOOSE_METHOD -> {
                        Text(
                            text = "Verify your identity offline to set a new PIN. All your tasks, follow-up notes, and contacts remain completely safe.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        FilledTonalButton(
                            onClick = {
                                if (activity == null) {
                                    errorMsg = "Unable to launch device authentication."
                                    return@FilledTonalButton
                                }
                                errorMsg = null
                                onSuppressNextAutoLock()
                                BiometricAuthHelper.authenticateWithDeviceCredential(
                                    activity = activity,
                                    onSuccess = { step = ForgotPinStep.SET_NEW_PIN },
                                    onError = { msg -> errorMsg = msg }
                                )
                            },
                            enabled = deviceCredAvailable && activity != null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("recover_device_credential_button")
                        ) {
                            Icon(Icons.Outlined.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(8.dp))
                            Text("Use Phone Screen Lock / Biometrics")
                        }

                        if (!deviceCredAvailable) {
                            Text(
                                text = "Phone screen lock is not configured on this device.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                errorMsg = null
                                step = ForgotPinStep.SECURITY_QUESTIONS
                            },
                            enabled = config.hasSecurityQuestions,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("recover_questions_button")
                        ) {
                            Icon(Icons.Outlined.QuestionAnswer, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(8.dp))
                            Text("Answer Security Questions")
                        }
                    }

                    ForgotPinStep.SECURITY_QUESTIONS -> {
                        Text(
                            text = "1. ${config.question1}",
                            style = MaterialTheme.typography.labelLarge
                        )
                        OutlinedTextField(
                            value = answer1,
                            onValueChange = {
                                answer1 = it
                                errorMsg = null
                            },
                            label = { Text("Answer 1") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Text(
                            text = "2. ${config.question2}",
                            style = MaterialTheme.typography.labelLarge
                        )
                        OutlinedTextField(
                            value = answer2,
                            onValueChange = {
                                answer2 = it
                                errorMsg = null
                            },
                            label = { Text("Answer 2") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    ForgotPinStep.SET_NEW_PIN -> {
                        Text(
                            text = "Identity verified. Choose a new 4- or 6-digit PIN:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            listOf(4, 6).forEachIndexed { index, len ->
                                SegmentedButton(
                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
                                    selected = newPinLength == len,
                                    onClick = {
                                        newPinLength = len
                                        newPin = newPin.take(len)
                                        confirmPin = confirmPin.take(len)
                                        errorMsg = null
                                    },
                                    label = { Text("$len-Digit") }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = newPin,
                            onValueChange = { input ->
                                if (input.length <= newPinLength && input.all { it.isDigit() }) {
                                    newPin = input
                                    errorMsg = null
                                }
                            },
                            label = { Text("New $newPinLength-Digit PIN") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = confirmPin,
                            onValueChange = { input ->
                                if (input.length <= newPinLength && input.all { it.isDigit() }) {
                                    confirmPin = input
                                    errorMsg = null
                                }
                            },
                            label = { Text("Confirm New PIN") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (errorMsg != null) {
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            when (step) {
                ForgotPinStep.CHOOSE_METHOD -> Unit
                ForgotPinStep.SECURITY_QUESTIONS -> {
                    Button(
                        onClick = {
                            if (answer1.isBlank() || answer2.isBlank()) {
                                errorMsg = "Please answer both security questions."
                            } else if (onVerifySecurityAnswers(answer1, answer2)) {
                                errorMsg = null
                                step = ForgotPinStep.SET_NEW_PIN
                            } else {
                                errorMsg = "One or both answers did not match."
                            }
                        }
                    ) {
                        Text("Verify")
                    }
                }
                ForgotPinStep.SET_NEW_PIN -> {
                    Button(
                        onClick = {
                            when {
                                newPin.length != newPinLength ->
                                    errorMsg = "PIN must be $newPinLength digits."
                                newPin != confirmPin ->
                                    errorMsg = "PINs do not match."
                                else -> onResetPin(newPin)
                            }
                        }
                    ) {
                        Text("Save & Unlock")
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = {
                if (step == ForgotPinStep.SECURITY_QUESTIONS) {
                    errorMsg = null
                    step = ForgotPinStep.CHOOSE_METHOD
                } else {
                    onDismiss()
                }
            }) {
                Text(if (step == ForgotPinStep.SECURITY_QUESTIONS) "Back" else "Cancel")
            }
        }
    )
}

tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}
