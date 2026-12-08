package com.absolute.magincut.motion

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.absolute.magincut.data.MotionLayerEntity

/** A title is committed only when Save is pressed; dismissing the editor discards its draft. */
@Composable
fun MotionEditor(
    layers: List<MotionLayerEntity>,
    onDismiss: () -> Unit,
    onSave: (String?, String, MotionPreset, TitlePlacement) -> Unit,
    onDelete: (String) -> Unit
) {
    var deleteId by remember { mutableStateOf<String?>(null) }
    if (deleteId != null) {
        AlertDialog(onDismissRequest = { deleteId = null }, title = { Text("Delete title?") },
            text = { Text("This removes the title from this clip.") },
            confirmButton = { TextButton(onClick = { deleteId?.let(onDelete); deleteId = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleteId = null }) { Text("Cancel") } })
    }
    var editing by remember { mutableStateOf(false) }
    var editId by remember { mutableStateOf<String?>(null) }
    var title by remember { mutableStateOf("") }
    var preset by remember { mutableStateOf(MotionPreset.RISE) }
    var placement by remember { mutableStateOf(TitlePlacement.CENTER) }
    fun edit(layer: MotionLayerEntity?) {
        editId = layer?.id
        title = layer?.text ?: ""
        preset = MotionPreset.entries.firstOrNull { it.name == layer?.preset } ?: MotionPreset.RISE
        placement = TitlePlacement.entries.firstOrNull { it.name == layer?.placement } ?: TitlePlacement.CENTER
        editing = true
    }
    AlertDialog(
        onDismissRequest = { if (editing) editing = false else onDismiss() },
        title = { Text(if (editing) "Title design" else "Motion titles") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 440.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (editing) {
                    OutlinedTextField(value = title, onValueChange = { if (it.length <= 160) title = it },
                        label = { Text("Your title") }, modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 4)
                    Text("Animation", style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MotionPreset.entries.forEach { item ->
                            FilterChip(selected = preset == item, onClick = { preset = item }, label = { Text(item.label) })
                        }
                    }
                    Text("Position", style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TitlePlacement.entries.forEach { item ->
                            FilterChip(selected = placement == item, onClick = { placement = item }, label = { Text(item.label) })
                        }
                    }
                    Text("The title runs over the selected clip. Play or seek to preview the animation.", style = MaterialTheme.typography.bodySmall)
                } else {
                    Text("Animated titles are saved on this clip for preview. They are not included in exports yet.", style = MaterialTheme.typography.bodySmall)
                    if (layers.isEmpty()) Text("No motion titles yet.")
                    layers.forEach { layer ->
                        HorizontalDivider()
                        Text(layer.text, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                        Text("${layer.preset.lowercase().replaceFirstChar { it.uppercase() }} · ${layer.placement.lowercase()}", style = MaterialTheme.typography.bodySmall)
                        Row {
                            TextButton(onClick = { edit(layer) }) { Text("Edit") }
                            TextButton(onClick = { deleteId = layer.id }) { Text("Delete") }
                        }
                    }
                    OutlinedButton(onClick = { edit(null) }) { Text("+ Add motion title") }
                }
            }
        },
        confirmButton = {
            if (editing) TextButton(onClick = {
                onSave(editId, title, preset, placement)
                editing = false
            }, enabled = title.isNotBlank()) { Text("Save") }
            else TextButton(onClick = onDismiss) { Text("Done") }
        },
        dismissButton = if (editing) { { TextButton(onClick = { editing = false }) { Text("Cancel") } } } else null
    )
}
