package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.preferences.UserProfile

@Composable
fun UserProfileDialog(
    initialProfile: UserProfile,
    isOnboarding: Boolean,
    onSave: (UserProfile) -> Unit,
    onDismiss: () -> Unit
) {
    var fullName by remember(initialProfile) { mutableStateOf(initialProfile.fullName) }
    var designation by remember(initialProfile) { mutableStateOf(initialProfile.designation) }
    var organization by remember(initialProfile) { mutableStateOf(initialProfile.organization) }
    var phone by remember(initialProfile) { mutableStateOf(initialProfile.phone) }
    var email by remember(initialProfile) { mutableStateOf(initialProfile.email) }
    var nameError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.AccountCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(if (isOnboarding) "Welcome to MedDesk" else "My Profile")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (isOnboarding) {
                        "Enter your details to personalize your dashboard, follow-up message signatures, and shift handover PDFs."
                    } else {
                        "Used in your Dashboard greeting, message signatures, and shift handover PDFs."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = fullName,
                    onValueChange = {
                        fullName = it
                        nameError = false
                    },
                    label = { Text("Full Name *") },
                    placeholder = { Text("e.g., Dr. Kavita Sharma") },
                    isError = nameError,
                    supportingText = if (nameError) {
                        { Text("Please enter your name") }
                    } else null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_full_name_input")
                )

                OutlinedTextField(
                    value = designation,
                    onValueChange = { designation = it },
                    label = { Text("Designation / Role") },
                    placeholder = { Text("e.g., Hospital Administrator") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_designation_input")
                )

                OutlinedTextField(
                    value = organization,
                    onValueChange = { organization = it },
                    label = { Text("Hospital / Organization") },
                    placeholder = { Text("e.g., City Medical Center") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_organization_input")
                )

                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Official Phone Number") },
                    placeholder = { Text("e.g., +919845012345") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_phone_input")
                )

                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Official Email ID") },
                    placeholder = { Text("e.g., admin@hospital.org") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_email_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedName = fullName.trim()
                    if (trimmedName.isEmpty()) {
                        nameError = true
                    } else {
                        onSave(
                            UserProfile(
                                fullName = trimmedName,
                                designation = designation.trim(),
                                organization = organization.trim(),
                                phone = phone.trim(),
                                email = email.trim()
                            )
                        )
                    }
                },
                modifier = Modifier.testTag("save_user_profile_button")
            ) {
                Text(if (isOnboarding) "Get Started" else "Save")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("skip_user_profile_button")
            ) {
                Text(if (isOnboarding) "Skip for now" else "Cancel")
            }
        }
    )
}
