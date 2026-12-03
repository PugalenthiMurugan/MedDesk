package com.example.ui.screens

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.QuickNoteEntity
import com.example.data.model.Workspace
import com.example.ui.DiaryUiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.WorkspaceTopBar
import com.example.util.DateTimeUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesScreen(
    uiState: DiaryUiState,
    onWorkspaceSelected: (Workspace) -> Unit,
    onSearchChange: (String) -> Unit,
    onSaveNote: (QuickNoteEntity) -> Unit,
    onTogglePin: (Long, Boolean) -> Unit,
    onDeleteNote: (Long) -> Unit,
    onConvertToTask: (QuickNoteEntity) -> Unit,
    showEditorDialog: Boolean,
    editingNote: QuickNoteEntity?,
    onOpenEditor: (QuickNoteEntity?) -> Unit,
    onDismissEditor: () -> Unit,
    onRefresh: () -> Unit = {},
    personalVaultLocked: Boolean = false,
    onSuppressNextAutoLock: () -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var notePendingDelete by remember { mutableStateOf<QuickNoteEntity?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        WorkspaceTopBar(
            title = "Notes",
            subtitle = "${uiState.activeWorkspaceBrandName} • Scratchpad",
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
                OutlinedTextField(
                    value = uiState.noteSearchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Search quick notes...") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (uiState.noteSearchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .testTag("notes_search_input")
                )

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (uiState.filteredQuickNotes.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Outlined.StickyNote2,
                                title = if (uiState.noteSearchQuery.isNotBlank()) {
                                    "No matching notes"
                                } else {
                                    "No quick notes yet"
                                },
                                subtitle = "Jot down meeting memos, handoff thoughts, or errands and convert any note into a tracked task in 1 tap.",
                                actionLabel = "New Quick Note",
                                onAction = { onOpenEditor(null) }
                            )
                        }
                    } else {
                        items(
                            items = uiState.filteredQuickNotes,
                            key = { it.id }
                        ) { note ->
                            QuickNoteCard(
                                note = note,
                                onEdit = { onOpenEditor(note) },
                                onTogglePin = { onTogglePin(note.id, !note.isPinned) },
                                onDelete = { notePendingDelete = note },
                                onConvertToTask = { onConvertToTask(note) }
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
        QuickNoteEditorDialog(
            initialNote = editingNote,
            activeWorkspace = uiState.activeWorkspace,
            onSave = { entity ->
                onSaveNote(entity)
                onDismissEditor()
            },
            onDismiss = onDismissEditor,
            onSuppressNextAutoLock = onSuppressNextAutoLock,
            onShowMessage = onShowMessage
        )
    }

    notePendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { notePendingDelete = null },
            title = { Text("Delete Quick Note?") },
            text = { Text("Remove \"${target.title.ifBlank { "Untitled Note" }}\" permanently?") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        onDeleteNote(target.id)
                        notePendingDelete = null
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { notePendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun QuickNoteCard(
    note: QuickNoteEntity,
    onEdit: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
    onConvertToTask: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .testTag("quick_note_card_${note.id}"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (note.isPinned) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = if (note.isPinned) 1.2.dp else 1.dp,
            color = if (note.isPinned) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (note.isPinned) {
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PushPin,
                                    contentDescription = "Pinned",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "Pinned",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                    Text(
                        text = note.title.ifBlank { "Quick Memo" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onTogglePin,
                        modifier = Modifier.testTag("pin_note_${note.id}")
                    ) {
                        Icon(
                            imageVector = if (note.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                            contentDescription = if (note.isPinned) "Unpin Note" else "Pin Note",
                            tint = if (note.isPinned) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    IconButton(onClick = onEdit) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Edit Note"
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete Note",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            if (note.content.isNotBlank()) {
                Text(
                    text = note.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Updated ${DateTimeUtils.formatLogTimestamp(note.updatedAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FilledTonalButton(
                    onClick = onConvertToTask,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("convert_note_to_task_${note.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.TaskAlt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Convert to Task")
                }
            }
        }
    }
}

@Composable
private fun QuickNoteEditorDialog(
    initialNote: QuickNoteEntity?,
    activeWorkspace: Workspace,
    onSave: (QuickNoteEntity) -> Unit,
    onDismiss: () -> Unit,
    onSuppressNextAutoLock: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    var title by remember { mutableStateOf(initialNote?.title.orEmpty()) }
    var content by remember { mutableStateOf(initialNote?.content.orEmpty()) }
    var isPinned by remember { mutableStateOf(initialNote?.isPinned ?: false) }
    var contentError by remember { mutableStateOf(false) }
    var pendingVoiceTarget by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(initialNote?.id) {
        title = initialNote?.title.orEmpty()
        content = initialNote?.content.orEmpty()
        isPinned = initialNote?.isPinned ?: false
        contentError = false
    }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val target = pendingVoiceTarget
        pendingVoiceTarget = null
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (spoken.isNotEmpty()) {
                when (target) {
                    "title" -> title = if (title.isBlank()) spoken else "${title.trimEnd()} $spoken"
                    "content" -> {
                        content = if (content.isBlank()) spoken else "${content.trimEnd()}\n$spoken"
                        contentError = false
                    }
                }
            }
        }
    }

    fun startVoice(target: String) {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(
                RecognizerIntent.EXTRA_PROMPT,
                if (target == "title") "Speak note title" else "Speak quick note"
            )
        }
        onSuppressNextAutoLock()
        try {
            pendingVoiceTarget = target
            speechLauncher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            pendingVoiceTarget = null
            onShowMessage("Offline/device speech recognition is not available on this device.")
        } catch (_: Exception) {
            pendingVoiceTarget = null
            onShowMessage("Could not launch voice input.")
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.AutoMirrored.Outlined.NoteAdd, contentDescription = null) },
        title = { Text(if (initialNote == null) "New Quick Note" else "Edit Quick Note") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title (optional)") },
                    placeholder = { Text("e.g., OT Sterilization Memo") },
                    trailingIcon = {
                        IconButton(
                            onClick = { startVoice("title") },
                            modifier = Modifier.testTag("note_voice_title_button")
                        ) {
                            Icon(Icons.Outlined.Mic, contentDescription = "Dictate note title")
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("note_title_input")
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = {
                        content = it
                        contentError = false
                    },
                    label = { Text("Note Content *") },
                    placeholder = { Text("Jot down quick details, voice dictation, or reminders...") },
                    trailingIcon = {
                        IconButton(
                            onClick = { startVoice("content") },
                            modifier = Modifier.testTag("note_voice_content_button")
                        ) {
                            Icon(Icons.Outlined.Mic, contentDescription = "Dictate note content")
                        }
                    },
                    isError = contentError,
                    supportingText = if (contentError) {
                        { Text("Please enter a title or note content") }
                    } else null,
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("note_content_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Pin to top", style = MaterialTheme.typography.titleSmall)
                    Switch(
                        checked = isPinned,
                        onCheckedChange = { isPinned = it },
                        modifier = Modifier.testTag("note_pin_switch")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedTitle = title.trim()
                    val trimmedContent = content.trim()
                    if (trimmedTitle.isEmpty() && trimmedContent.isEmpty()) {
                        contentError = true
                        return@Button
                    }
                    val now = System.currentTimeMillis()
                    onSave(
                        QuickNoteEntity(
                            id = initialNote?.id ?: 0L,
                            workspace = (initialNote?.workspaceEnum ?: activeWorkspace).name,
                            title = trimmedTitle.ifBlank {
                                trimmedContent.lineSequence().firstOrNull()?.take(48).orEmpty()
                            },
                            content = trimmedContent,
                            isPinned = isPinned,
                            createdAt = initialNote?.createdAt ?: now,
                            updatedAt = now
                        )
                    )
                },
                modifier = Modifier.testTag("save_note_button")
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
