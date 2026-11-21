package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.MemoryCategory
import com.example.model.MemoryItem
import com.example.model.MemoryStatus
import com.example.model.SharedList
import com.example.util.TimeUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoryDetailSheet(
    item: MemoryItem,
    currentUserId: String,
    spaces: List<SharedList>,
    isReorganizing: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        content: String,
        category: MemoryCategory,
        status: MemoryStatus,
        actionableTask: Boolean,
        tags: List<String>,
        subtasks: List<String>,
        space: SharedList?,
        reminderMillis: Long?
    ) -> Unit,
    onToggleSubtask: (String) -> Unit,
    onReorganizeWithAi: () -> Unit,
    onDelete: () -> Unit,
    onAddCollaborator: (String) -> Unit,
    onRemoveCollaborator: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    BackHandler(onBack = onDismiss)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        MemoryDetailContent(
            item = item,
            currentUserId = currentUserId,
            spaces = spaces,
            isReorganizing = isReorganizing,
            onDismiss = onDismiss,
            onSave = onSave,
            onToggleSubtask = onToggleSubtask,
            onReorganizeWithAi = onReorganizeWithAi,
            onDelete = onDelete,
            onAddCollaborator = onAddCollaborator,
            onRemoveCollaborator = onRemoveCollaborator,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemoryDetailContent(
    item: MemoryItem,
    currentUserId: String,
    spaces: List<SharedList>,
    isReorganizing: Boolean,
    onDismiss: (() -> Unit)?,
    onSave: (
        title: String,
        content: String,
        category: MemoryCategory,
        status: MemoryStatus,
        actionableTask: Boolean,
        tags: List<String>,
        subtasks: List<String>,
        space: SharedList?,
        reminderMillis: Long?
    ) -> Unit,
    onToggleSubtask: (String) -> Unit,
    onReorganizeWithAi: () -> Unit,
    onDelete: () -> Unit,
    onAddCollaborator: (String) -> Unit,
    onRemoveCollaborator: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isOwner = item.ownerId == currentUserId

    var title by remember(item.id, item.title) { mutableStateOf(item.title) }
    var content by remember(item.id, item.content) { mutableStateOf(item.content) }
    var category by remember(item.id, item.category) { mutableStateOf(item.categoryEnum) }
    var status by remember(item.id, item.status) { mutableStateOf(item.statusEnum) }
    var actionableTask by remember(item.id, item.actionableTask) { mutableStateOf(item.actionableTask) }
    var tagsText by remember(item.id, item.tags) { mutableStateOf(item.tags.joinToString(", ")) }
    val editableSubtasks = remember(item.id, item.subtasks) {
        mutableStateListOf<String>().apply { addAll(item.subtasks) }
    }
    var newSubtaskText by remember { mutableStateOf("") }
    var reminderMillis by remember(item.id, item.reminderAtMillis) { mutableStateOf(item.reminderAtMillis) }
    var selectedSpace by remember(item.id, item.sharedListId, spaces) {
        mutableStateOf(spaces.firstOrNull { it.id == item.sharedListId || it.name == item.sharedListName })
    }
    var collaboratorInput by remember { mutableStateOf("") }
    var showReminderDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header Row
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = if (isOwner) "Edit Memory & Task" else "Shared Memory",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isOwner) {
                    IconButton(
                        onClick = {
                            onDelete()
                            onDismiss?.invoke()
                        },
                        modifier = Modifier.testTag("delete_memory_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete memory",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
                if (onDismiss != null) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close detail"
                        )
                    }
                }
            }
        }

        if (!item.aiNote.isNullOrBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = item.aiNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Title") },
            enabled = isOwner,
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = content,
            onValueChange = { content = it },
            label = { Text("Notes / Details") },
            enabled = isOwner,
            minLines = 3,
            maxLines = 6,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        // Status selection (Active / Completed / Snoozed) - both owner and collaborators can change status
        Text(
            text = "Status",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MemoryStatus.entries.forEach { st ->
                FilterChip(
                    selected = status == st,
                    onClick = { status = st },
                    label = { Text(st.displayName) }
                )
            }
        }

        // Category selection
        Text(
            text = "Category",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MemoryCategory.entries.forEach { cat ->
                FilterChip(
                    selected = category == cat,
                    onClick = { if (isOwner) category = cat },
                    enabled = isOwner,
                    label = { Text(cat.displayName) }
                )
            }
        }

        // Reminder scheduling
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Smart Reminder",
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    text = reminderMillis?.let { TimeUtils.formatFullDateTime(it) } ?: "No reminder scheduled",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (reminderMillis != null && reminderMillis!! < System.currentTimeMillis() && status == MemoryStatus.ACTIVE) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            FilledTonalButton(
                onClick = { showReminderDialog = true },
                modifier = Modifier.testTag("detail_schedule_reminder_btn")
            ) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(if (reminderMillis == null) "Set" else "Change")
            }
        }

        if (isOwner) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Actionable Task",
                    style = MaterialTheme.typography.labelLarge
                )
                Switch(
                    checked = actionableTask,
                    onCheckedChange = { actionableTask = it }
                )
            }

            // Space selection
            if (spaces.isNotEmpty()) {
                Text(
                    text = "Space",
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    spaces.forEach { space ->
                        FilterChip(
                            selected = selectedSpace?.id == space.id,
                            onClick = { selectedSpace = space },
                            label = { Text(space.name) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = tagsText,
                onValueChange = { tagsText = it },
                label = { Text("Tags (comma separated)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Subtasks Section
        Text(
            text = "Actionable Steps (${item.completedSubtasks.size}/${editableSubtasks.size})",
            style = MaterialTheme.typography.labelLarge
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            editableSubtasks.forEachIndexed { idx, step ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = step in item.completedSubtasks,
                        onCheckedChange = { onToggleSubtask(step) }
                    )
                    Text(
                        text = step,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    if (isOwner) {
                        IconButton(onClick = { editableSubtasks.removeAt(idx) }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Remove step",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
            if (editableSubtasks.size < 10) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = newSubtaskText,
                        onValueChange = { newSubtaskText = it },
                        placeholder = { Text("Add a step…") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            val clean = newSubtaskText.trim()
                            if (clean.isNotBlank() && clean !in editableSubtasks) {
                                editableSubtasks.add(clean)
                                newSubtaskText = ""
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add step")
                    }
                }
            }
        }

        if (isOwner) {
            OutlinedButton(
                onClick = onReorganizeWithAi,
                enabled = !isReorganizing,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_reorganize_button")
            ) {
                if (isReorganizing) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Re-organizing with AI…")
                } else {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("AI Auto-Organize & Extract Steps")
                }
            }
        }

        HorizontalDivider()

        // Collaboration & Sharing section
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Collaboration (${item.memberUids.size} member${if (item.memberUids.size == 1) "" else "s"})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Owner can edit & manage members. Collaborators can toggle status, check off steps, and reschedule reminders.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            item.memberUids.forEach { uid ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (uid == currentUserId) "You ($uid)" else uid,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (uid == item.ownerId) "Owner" else "Collaborator",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (isOwner && uid != item.ownerId) {
                            IconButton(onClick = { onRemoveCollaborator(uid) }) {
                                Icon(
                                    imageVector = Icons.Rounded.PersonRemove,
                                    contentDescription = "Remove collaborator",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            if (isOwner) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = collaboratorInput,
                        onValueChange = { collaboratorInput = it },
                        placeholder = { Text("Paste collaborator Recall User ID…") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(
                        onClick = {
                            if (collaboratorInput.isNotBlank()) {
                                onAddCollaborator(collaboratorInput.trim())
                                collaboratorInput = ""
                            }
                        },
                        enabled = collaboratorInput.isNotBlank()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GroupAdd,
                            contentDescription = "Share with collaborator",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(4.dp))

        Button(
            onClick = {
                val parsedTags = tagsText.split(",")
                    .map { it.trim().lowercase().removePrefix("#") }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .take(8)
                onSave(
                    title,
                    content,
                    category,
                    status,
                    actionableTask,
                    parsedTags,
                    editableSubtasks.toList(),
                    selectedSpace,
                    reminderMillis
                )
                onDismiss?.invoke()
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("save_memory_detail_button")
        ) {
            Text("Save Changes")
        }
    }

    if (showReminderDialog) {
        ReminderPickerDialog(
            initialMillis = reminderMillis,
            onSelectMillis = { reminderMillis = it },
            onDismiss = { showReminderDialog = false }
        )
    }
}
