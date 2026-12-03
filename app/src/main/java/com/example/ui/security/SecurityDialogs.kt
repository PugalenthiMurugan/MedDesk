package com.example.ui.security

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Password
import androidx.compose.material.icons.outlined.QuestionAnswer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.security.SecurityDefaults

@Composable
fun FirstTimeSecuritySetupDialog(
    biometricHardwareAvailable: Boolean,
    onCompleteSetup: (
        pin: String,
        question1: String,
        answer1: String,
        question2: String,
        answer2: String,
        enableBiometric: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var step by remember { mutableStateOf(0) } // 0 = PIN, 1 = Security Questions
    var pinLength by remember { mutableStateOf(4) }
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var enableBiometric by remember { mutableStateOf(biometricHardwareAvailable) }

    var question1 by remember { mutableStateOf(SecurityDefaults.PRESET_QUESTIONS[0]) }
    var answer1 by remember { mutableStateOf("") }
    var question2 by remember { mutableStateOf(SecurityDefaults.PRESET_QUESTIONS[1]) }
    var answer2 by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(if (step == 0) "Set MedDesk PIN" else "Set Recovery Questions")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (step == 0) {
                    Text(
                        text = "Protect hospital operations notes with an encrypted 4- or 6-digit PIN.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        listOf(4, 6).forEachIndexed { idx, len ->
                            SegmentedButton(
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2),
                                selected = pinLength == len,
                                onClick = {
                                    pinLength = len
                                    pin = pin.take(len)
                                    confirmPin = confirmPin.take(len)
                                    errorMsg = null
                                },
                                label = { Text("$len-Digit PIN") }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = pin,
                        onValueChange = { input ->
                            if (input.length <= pinLength && input.all { it.isDigit() }) {
                                pin = input
                                errorMsg = null
                            }
                        },
                        label = { Text("Enter $pinLength-Digit PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { input ->
                            if (input.length <= pinLength && input.all { it.isDigit() }) {
                                confirmPin = input
                                errorMsg = null
                            }
                        },
                        label = { Text("Confirm PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (biometricHardwareAvailable) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Fingerprint / Face Unlock", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Prompt biometrics automatically on lock screen",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = enableBiometric,
                                onCheckedChange = { enableBiometric = it }
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Add 2 personal recovery questions for offline PIN reset (zero data loss).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SecurityQuestionField(
                        label = "Security Question 1",
                        question = question1,
                        onQuestionChange = {
                            question1 = it
                            errorMsg = null
                        },
                        answer = answer1,
                        onAnswerChange = {
                            answer1 = it
                            errorMsg = null
                        }
                    )
                    SecurityQuestionField(
                        label = "Security Question 2",
                        question = question2,
                        onQuestionChange = {
                            question2 = it
                            errorMsg = null
                        },
                        answer = answer2,
                        onAnswerChange = {
                            answer2 = it
                            errorMsg = null
                        }
                    )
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
            if (step == 0) {
                Button(onClick = {
                    when {
                        pin.length != pinLength ->
                            errorMsg = "Please enter a $pinLength-digit PIN."
                        pin != confirmPin ->
                            errorMsg = "PINs do not match."
                        else -> {
                            errorMsg = null
                            step = 1
                        }
                    }
                }) {
                    Text("Next")
                }
            } else {
                Button(onClick = {
                    when {
                        question1.isBlank() || question2.isBlank() ->
                            errorMsg = "Both security questions are required."
                        question1.trim().equals(question2.trim(), ignoreCase = true) ->
                            errorMsg = "Please choose two different security questions."
                        answer1.isBlank() || answer2.isBlank() ->
                            errorMsg = "Please provide answers to both questions."
                        else -> onCompleteSetup(
                            pin,
                            question1.trim(),
                            answer1.trim(),
                            question2.trim(),
                            answer2.trim(),
                            enableBiometric
                        )
                    }
                }) {
                    Text("Enable Lock")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = {
                if (step == 1) {
                    errorMsg = null
                    step = 0
                } else {
                    onDismiss()
                }
            }) {
                Text(if (step == 1) "Back" else "Cancel")
            }
        }
    )
}

@Composable
fun VerifyCurrentPinDialog(
    title: String,
    pinLength: Int,
    onVerifyPin: (String) -> Boolean,
    onVerified: () -> Unit,
    onDismiss: () -> Unit
) {
    var pinInput by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.Password,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Enter your current $pinLength-digit MedDesk PIN to continue.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { input ->
                        if (input.length <= 6 && input.all { it.isDigit() }) {
                            pinInput = input
                            errorMsg = null
                        }
                    },
                    label = { Text("Current PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    isError = errorMsg != null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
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
            Button(onClick = {
                if (onVerifyPin(pinInput)) {
                    onVerified()
                } else {
                    errorMsg = "Incorrect PIN."
                    pinInput = ""
                }
            }) {
                Text("Verify")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun ChangePinDialog(
    initialLength: Int,
    onSaveNewPin: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var pinLength by remember { mutableStateOf(initialLength) }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.Password,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("Change MedDesk PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    listOf(4, 6).forEachIndexed { idx, len ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2),
                            selected = pinLength == len,
                            onClick = {
                                pinLength = len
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
                        if (input.length <= pinLength && input.all { it.isDigit() }) {
                            newPin = input
                            errorMsg = null
                        }
                    },
                    label = { Text("New $pinLength-Digit PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { input ->
                        if (input.length <= pinLength && input.all { it.isDigit() }) {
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
            Button(onClick = {
                when {
                    newPin.length != pinLength ->
                        errorMsg = "PIN must be $pinLength digits."
                    newPin != confirmPin ->
                        errorMsg = "PINs do not match."
                    else -> onSaveNewPin(newPin)
                }
            }) {
                Text("Update PIN")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun UpdateSecurityQuestionsDialog(
    currentQuestion1: String,
    currentQuestion2: String,
    onSaveQuestions: (String, String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var q1 by remember {
        mutableStateOf(currentQuestion1.ifBlank { SecurityDefaults.PRESET_QUESTIONS[0] })
    }
    var a1 by remember { mutableStateOf("") }
    var q2 by remember {
        mutableStateOf(currentQuestion2.ifBlank { SecurityDefaults.PRESET_QUESTIONS[1] })
    }
    var a2 by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.QuestionAnswer,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("Update Security Questions") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Set 2 personal questions & new answers for offline PIN recovery.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SecurityQuestionField(
                    label = "Security Question 1",
                    question = q1,
                    onQuestionChange = {
                        q1 = it
                        errorMsg = null
                    },
                    answer = a1,
                    onAnswerChange = {
                        a1 = it
                        errorMsg = null
                    }
                )
                SecurityQuestionField(
                    label = "Security Question 2",
                    question = q2,
                    onQuestionChange = {
                        q2 = it
                        errorMsg = null
                    },
                    answer = a2,
                    onAnswerChange = {
                        a2 = it
                        errorMsg = null
                    }
                )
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
            Button(onClick = {
                when {
                    q1.isBlank() || q2.isBlank() ->
                        errorMsg = "Both questions are required."
                    q1.trim().equals(q2.trim(), ignoreCase = true) ->
                        errorMsg = "Choose two different security questions."
                    a1.isBlank() || a2.isBlank() ->
                        errorMsg = "Both answers are required."
                    else -> onSaveQuestions(q1.trim(), a1.trim(), q2.trim(), a2.trim())
                }
            }) {
                Text("Save Questions")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SecurityQuestionField(
    label: String,
    question: String,
    onQuestionChange: (String) -> Unit,
    answer: String,
    onAnswerChange: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = it }
        ) {
            OutlinedTextField(
                value = question,
                onValueChange = onQuestionChange,
                label = { Text(label) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                modifier = Modifier
                    .menuAnchor(MenuAnchorType.PrimaryEditable)
                    .fillMaxWidth()
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                SecurityDefaults.PRESET_QUESTIONS.forEach { preset ->
                    DropdownMenuItem(
                        text = { Text(preset) },
                        onClick = {
                            onQuestionChange(preset)
                            expanded = false
                        }
                    )
                }
            }
        }
        OutlinedTextField(
            value = answer,
            onValueChange = onAnswerChange,
            label = { Text("Answer") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
