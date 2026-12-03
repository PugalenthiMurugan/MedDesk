package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.ContactEntity
import com.example.data.model.Workspace
import com.example.ui.DiaryUiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.WorkspaceTopBar
import com.example.ui.theme.LocalHospColors
import com.example.util.CommunicationUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DirectoryScreen(
    uiState: DiaryUiState,
    onWorkspaceSelected: (Workspace) -> Unit,
    onSearchChange: (String) -> Unit,
    onSaveContact: (ContactEntity) -> Unit,
    onDeleteContact: (Long) -> Unit,
    showEditorDialog: Boolean,
    editingContact: ContactEntity?,
    onOpenEditor: (ContactEntity?) -> Unit,
    onDismissEditor: () -> Unit,
    onRefresh: () -> Unit = {},
    personalVaultLocked: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var contactPendingDelete by remember { mutableStateOf<ContactEntity?>(null) }
    val isPersonal = uiState.activeWorkspace == Workspace.PERSONAL

    Column(modifier = modifier.fillMaxSize()) {
        WorkspaceTopBar(
            title = "Directory",
            subtitle = if (isPersonal) {
                "${uiState.activeWorkspaceBrandName} • Personal Contacts"
            } else {
                "${uiState.activeWorkspaceBrandName} • Staff & Vendors"
            },
            activeWorkspace = uiState.activeWorkspace,
            onWorkspaceSelected = onWorkspaceSelected,
            personalVaultLocked = personalVaultLocked
        )

        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = uiState.contactSearchQuery,
                        onValueChange = onSearchChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("directory_search_input"),
                        placeholder = {
                            Text(
                                if (isPersonal) {
                                    "Search name, relationship, phone, or email"
                                } else {
                                    "Search name, role, department, phone, or email"
                                }
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Outlined.Search, contentDescription = null)
                        },
                        trailingIcon = {
                            if (uiState.contactSearchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchChange("") }) {
                                    Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium
                    )
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (uiState.filteredContacts.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Outlined.Contacts,
                                title = if (uiState.contactSearchQuery.isNotBlank()) {
                                    "No matching contacts"
                                } else if (isPersonal) {
                                    "No personal contacts yet"
                                } else {
                                    "Directory is empty"
                                },
                                subtitle = if (isPersonal) {
                                    "Save family, service providers, or personal contacts for quick follow-ups."
                                } else {
                                    "Save hospital department leads and vendors for one-tap follow-ups."
                                },
                                actionLabel = "Add Contact",
                                onAction = { onOpenEditor(null) }
                            )
                        }
                    } else {
                        items(
                            items = uiState.filteredContacts,
                            key = { it.id }
                        ) { contact ->
                            ContactCard(
                                contact = contact,
                                onCall = { CommunicationUtils.dialNumber(context, contact.phone) },
                                onWhatsApp = {
                                    val msg = CommunicationUtils.buildDirectoryFollowUpMessage(
                                        contactName = contact.name,
                                        isPersonal = isPersonal,
                                        userProfile = uiState.userProfile
                                    )
                                    CommunicationUtils.openWhatsApp(
                                        context = context,
                                        phone = contact.phone,
                                        message = msg,
                                        defaultCountryCode = uiState.defaultCountryCode
                                    )
                                },
                                onEmail = {
                                    val body = CommunicationUtils.buildDirectoryFollowUpMessage(
                                        contactName = contact.name,
                                        isPersonal = isPersonal,
                                        userProfile = uiState.userProfile
                                    )
                                    CommunicationUtils.sendEmail(
                                        context,
                                        contact.email,
                                        if (isPersonal) "Follow-Up" else "Hospital Operations Follow-Up",
                                        body
                                    )
                                },
                                onEdit = { onOpenEditor(contact) },
                                onDelete = { contactPendingDelete = contact }
                            )
                        }
                    }
                    item { Spacer(modifier = Modifier.height(76.dp)) }
                }
            }
        }
        }
    }

    if (showEditorDialog) {
        ContactEditorDialog(
            initialContact = editingContact,
            activeWorkspace = uiState.activeWorkspace,
            onDismiss = onDismissEditor,
            onSave = { saved ->
                onSaveContact(saved)
                onDismissEditor()
            }
        )
    }

    contactPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { contactPendingDelete = null },
            title = { Text("Delete Contact") },
            text = { Text("Remove ${target.name} from the directory? Existing tasks will keep their saved contact details.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        onDeleteContact(target.id)
                        contactPendingDelete = null
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { contactPendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ContactCard(
    contact: ContactEntity,
    onCall: () -> Unit,
    onWhatsApp: () -> Unit,
    onEmail: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val hospColors = LocalHospColors.current
    val initials = contact.name
        .split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifBlank { "?" }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("contact_card_${contact.id}"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = initials,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = contact.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (contact.roleOrDepartment.isNotBlank()) {
                        Text(
                            text = contact.roleOrDepartment,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Row {
                    IconButton(onClick = onEdit) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Edit ${contact.name}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete ${contact.name}",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            if (contact.phone.isNotBlank() || contact.email.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (contact.phone.isNotBlank()) {
                        Text(
                            text = "Phone: ${contact.phone}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (contact.email.isNotBlank()) {
                        Text(
                            text = "Email: ${contact.email}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalIconButton(
                    onClick = onCall,
                    enabled = contact.phone.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Outlined.Call, contentDescription = "Call ${contact.name}", modifier = Modifier.size(18.dp))
                        Text("Call", style = MaterialTheme.typography.labelMedium)
                    }
                }
                FilledTonalIconButton(
                    onClick = onWhatsApp,
                    enabled = contact.phone.isNotBlank(),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        contentColor = hospColors.whatsappGreen
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Outlined.Chat, contentDescription = "WhatsApp ${contact.name}", modifier = Modifier.size(18.dp))
                        Text("WhatsApp", style = MaterialTheme.typography.labelMedium)
                    }
                }
                FilledTonalIconButton(
                    onClick = onEmail,
                    enabled = contact.email.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Outlined.Email, contentDescription = "Email ${contact.name}", modifier = Modifier.size(18.dp))
                        Text("Email", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun ContactEditorDialog(
    initialContact: ContactEntity?,
    activeWorkspace: Workspace,
    onDismiss: () -> Unit,
    onSave: (ContactEntity) -> Unit
) {
    val targetWorkspace = initialContact?.workspaceEnum ?: activeWorkspace
    val isPersonal = targetWorkspace == Workspace.PERSONAL
    var name by remember(initialContact) { mutableStateOf(initialContact?.name.orEmpty()) }
    var roleOrDept by remember(initialContact) { mutableStateOf(initialContact?.roleOrDepartment.orEmpty()) }
    var phone by remember(initialContact) { mutableStateOf(initialContact?.phone.orEmpty()) }
    var email by remember(initialContact) { mutableStateOf(initialContact?.email.orEmpty()) }
    var nameError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initialContact == null) {
                    "Add ${targetWorkspace.label} Contact"
                } else {
                    "Edit Contact"
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        nameError = false
                    },
                    label = { Text("Name *") },
                    isError = nameError,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = roleOrDept,
                    onValueChange = { roleOrDept = it },
                    label = { Text(if (isPersonal) "Relationship / Label" else "Role / Department") },
                    placeholder = {
                        Text(if (isPersonal) "e.g., Family, Electrician, Doctor" else "e.g., Biomedical Lead • ICU")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone Number") },
                    placeholder = { Text("e.g., +919845012345") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email ID") },
                    placeholder = { Text("e.g., contact@example.org") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.trim().isEmpty()) {
                        nameError = true
                    } else {
                        onSave(
                            ContactEntity(
                                id = initialContact?.id ?: 0L,
                                name = name.trim(),
                                roleOrDepartment = roleOrDept.trim(),
                                phone = phone.trim(),
                                email = email.trim(),
                                createdAtMillis = initialContact?.createdAtMillis ?: System.currentTimeMillis(),
                                workspace = targetWorkspace.name
                            )
                        )
                    }
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
