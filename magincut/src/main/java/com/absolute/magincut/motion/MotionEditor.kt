package com.absolute.magincut.motion

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.absolute.magincut.data.ClipEntity
import com.absolute.magincut.data.MotionLayerEntity
import java.util.Locale

/** A title is committed only when Save is pressed; dismissing the editor discards its draft. */
@Composable
fun MotionEditor(
    layers: List<MotionLayerEntity>,
    clip: ClipEntity,
    initialEditId: String? = null,
    onDismiss: () -> Unit,
    onSave: (String?, String, MotionPreset, TitlePlacement, Long, Long) -> Unit,
    onDelete: (String) -> Unit
) {
    val clipDurSec = ((clip.outUs - clip.inUs) / 1_000_000.0).toFloat().coerceAtLeast(0.1f)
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
    var colorHex by remember { mutableStateOf<String?>(null) }
    var bgMode by remember { mutableStateOf(0) }
    var sizeMode by remember { mutableStateOf(0) }
    var uppercase by remember { mutableStateOf(0) }
    var outlined by remember { mutableStateOf(0) }
    var delaySec by remember { mutableStateOf(0f) }
    var durSec by remember { mutableStateOf(clipDurSec) }
    fun edit(layer: MotionLayerEntity?) {
        editId = layer?.id
        title = layer?.text ?: ""
        preset = MotionPreset.fromName(layer?.preset)
        placement = TitlePlacement.fromName(layer?.placement)
        colorHex = layer?.colorHex
        bgMode = layer?.bgMode ?: 0
        sizeMode = layer?.sizeMode ?: 0
        uppercase = layer?.uppercase ?: 0
        outlined = layer?.outlined ?: 0
        val startUs = layer?.startUs?.coerceIn(clip.inUs, clip.outUs) ?: clip.inUs
        val endUs = layer?.endUs?.coerceIn(startUs, clip.outUs) ?: clip.outUs
        delaySec = ((startUs - clip.inUs) / 1_000_000.0).toFloat().coerceIn(0f, clipDurSec)
        durSec = ((endUs - startUs) / 1_000_000.0).toFloat().coerceIn(0.1f, clipDurSec)
        if (durSec > clipDurSec - delaySec) durSec = (clipDurSec - delaySec).coerceAtLeast(0.1f)
        editing = true
    }
    // Deep link from the timeline: open straight into editing the tapped title.
    LaunchedEffect(initialEditId) {
        val target = initialEditId?.let { id -> layers.firstOrNull { it.id == id } }
        if (target != null) edit(target)
    }
    AlertDialog(
        onDismissRequest = { if (editing) editing = false else onDismiss() },
        title = { Text(if (editing) "Title design" else "Motion titles") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                    Text("Color", style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TitleSwatches.forEach { swatch ->
                            FilterChip(
                                selected = colorHex == swatch.hex,
                                onClick = { colorHex = swatch.hex },
                                label = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            Modifier.size(10.dp).clip(CircleShape)
                                                .background(swatch.hex?.let { Color(parseTitleColor(it) ?: 0xFFFFFFFF.toInt()) } ?: Color.Transparent)
                                                .border(1.dp, if (swatch.hex == null) MaterialTheme.colorScheme.outline else Color.Transparent, CircleShape)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(swatch.label)
                                    }
                                },
                            )
                        }
                    }
                    Text("Style", style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("None" to 0, "Pill" to 1, "Box" to 2).forEach { (label, mode) ->
                            FilterChip(selected = bgMode == mode, onClick = { bgMode = mode }, label = { Text("Bg $label") })
                        }
                        listOf("Auto" to 0, "Small" to 1, "Large" to 2).forEach { (label, mode) ->
                            FilterChip(selected = sizeMode == mode, onClick = { sizeMode = mode }, label = { Text(label) })
                        }
                        FilterChip(selected = uppercase == 1, onClick = { uppercase = if (uppercase == 1) 0 else 1 }, label = { Text("ABC") })
                        FilterChip(selected = outlined == 1, onClick = { outlined = if (outlined == 1) 0 else 1 }, label = { Text("Outline") })
                    }
                    Text("Timing", style = MaterialTheme.typography.labelLarge)
                    Text(
                        String.format(Locale.US, "Starts at %.1fs · runs for %.1fs", delaySec, durSec),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    // Ranges always keep a positive width so Slider never divides by zero on
                    // very short clips; saveTitle coerces the result into the clip anyway.
                    val delayMax = (clipDurSec - 0.1f).coerceAtLeast(0.05f)
                    val durMax = (clipDurSec - delaySec).coerceAtLeast(0.2f)
                    Slider(
                        value = delaySec.coerceIn(0f, delayMax),
                        onValueChange = {
                            delaySec = it
                            if (durSec > clipDurSec - it) durSec = (clipDurSec - it).coerceAtLeast(0.1f)
                        },
                        valueRange = 0f..delayMax,
                    )
                    Slider(
                        value = durSec.coerceIn(0.1f, durMax),
                        onValueChange = { durSec = it },
                        valueRange = 0.1f..durMax,
                    )
                    Text("The title runs over the selected clip. Play or seek to preview the animation. Exports burn titles into the video.", style = MaterialTheme.typography.bodySmall)
                } else {
                    Text("Animated titles are saved on this clip and burned into exports.", style = MaterialTheme.typography.bodySmall)
                    if (layers.isEmpty()) Text("No motion titles yet.")
                    layers.forEach { layer ->
                        HorizontalDivider()
                        Text(layer.text, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                        Text(
                            "${MotionPreset.fromName(layer.preset).label} · ${TitlePlacement.fromName(layer.placement).label} · " +
                                String.format(Locale.US, "%.1fs in, %.1fs long", (layer.startUs - clip.inUs) / 1_000_000.0, (layer.endUs - layer.startUs) / 1_000_000.0),
                            style = MaterialTheme.typography.bodySmall,
                        )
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
                onSave(
                    editId, title, preset, placement,
                    (delaySec * 1_000_000).toLong(),
                    (durSec * 1_000_000).toLong(),
                )
                editing = false
            }, enabled = title.isNotBlank()) { Text("Save") }
            else TextButton(onClick = onDismiss) { Text("Done") }
        },
        dismissButton = if (editing) { { TextButton(onClick = { editing = false }) { Text("Cancel") } } } else null
    )
}

private data class Swatch(val label: String, val hex: String?)

private val TitleSwatches = listOf(
    Swatch("Auto", null),
    Swatch("White", "FFFFFF"),
    Swatch("Yellow", "CCFF73"),
    Swatch("Cyan", "BFF4EE"),
    Swatch("Pink", "FF8FB1"),
    Swatch("Green", "9BE564"),
    Swatch("Orange", "FFB347"),
    Swatch("Black", "111111"),
)
