@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package de.dailydose.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.dp
import de.dailydose.data.*
import de.dailydose.domain.*
import kotlinx.serialization.json.Json

@Composable
fun PreparationsScreen(snapshot: Snapshot, open: (String) -> Unit, add: () -> Unit) {
    var archived by rememberSaveable { mutableStateOf(false) }
    val results = snapshot.preparations.filter { it.active != archived }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Heading("Präparate", "Medikamente und Supplements verwalten")
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf("Aktiv", "Archiviert").forEachIndexed { index, label ->
                SegmentedButton(selected = archived == (index == 1), onClick = { archived = index == 1 },
                    shape = SegmentedButtonDefaults.itemShape(index, 2), label = { Text(label) })
            }
        }
        if (results.isEmpty()) {
            if (archived) EmptyPanel("Archiv ist leer", "Archivierte Präparate erscheinen hier und können reaktiviert werden.")
            else EmptyPanel("Keine aktiven Präparate", "Füge ein Präparat mit einem oder mehreren Einnahmeplänen hinzu.",
                "Präparat anlegen", add)
        }
        results.forEach { p ->
            key(p.id) {
                Panel(Modifier.clickable(role = Role.Button, onClickLabel = "Bearbeiten") { open(p.id) }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        DoseGlyph(p.category, p.color)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(p.name, style = MaterialTheme.typography.titleMedium)
                            Text("${p.category.label} · ${p.amount}", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Default.Edit, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val slots = snapshot.slots(p.id)
                    Text(slots.joinToString("  ·  ") { if (it.minute == NO_TIME) it.part.label else timeLabel(it.minute) },
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
fun PreparationEditor(
    original: Preparation?,
    originalSlots: List<Slot>,
    busy: Boolean,
    save: (Preparation, List<Slot>) -> Unit,
    archive: (Boolean) -> Unit
) {
    val id = rememberSaveable { original?.id ?: newId() }
    val created = rememberSaveable { original?.createdAt ?: System.currentTimeMillis() }
    var name by rememberSaveable { mutableStateOf(original?.name.orEmpty()) }
    var category by rememberSaveable { mutableStateOf(original?.category ?: Category.SUPPLEMENT) }
    var dose by rememberSaveable { mutableStateOf(original?.dose.orEmpty()) }
    var unit by rememberSaveable { mutableStateOf(original?.unit.orEmpty()) }
    var quantity by rememberSaveable { mutableStateOf(original?.quantity.orEmpty()) }
    var notes by rememberSaveable { mutableStateOf(original?.notes.orEmpty()) }
    var color by rememberSaveable { mutableIntStateOf(original?.color ?: 0) }
    var active by rememberSaveable { mutableStateOf(original?.active ?: true) }
    var slotJson by rememberSaveable {
        mutableStateOf(Json.encodeToString(originalSlots.ifEmpty { listOf(Slot(newId())) }))
    }
    val slots = remember(slotJson) { Json.decodeFromString<List<Slot>>(slotJson) }
    var editedSlot by rememberSaveable { mutableStateOf<String?>(null) }
    val openSlot = editedSlot
    if (openSlot != null) {
        val existing = slots.find { it.id == openSlot }
        SlotEditor(existing ?: Slot(openSlot), allowDelete = existing != null && slots.size > 1,
            dismiss = { editedSlot = null },
            apply = { slot ->
                slotJson = Json.encodeToString(
                    if (slots.any { it.id == slot.id }) slots.map { if (it.id == slot.id) slot else it }
                    else slots + slot
                )
                editedSlot = null
            },
            delete = {
                slotJson = Json.encodeToString(slots.filter { it.id != openSlot })
                editedSlot = null
            })
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Heading(if (original == null) "Neues Präparat" else "Präparat bearbeiten")
        Entry(name, { name = it }, "Name", 120, required = true)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            Category.entries.forEachIndexed { index, value ->
                SegmentedButton(selected = category == value, onClick = { category = value },
                    shape = SegmentedButtonDefaults.itemShape(index, Category.entries.size), label = { Text(value.label) })
            }
        }
        Panel {
            Text("Standarddosierung", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Entry(dose, { dose = it }, "Dosierung", 60, Modifier.weight(1.2f), required = true)
                Entry(unit, { unit = it }, "Einheit", 30, Modifier.weight(1f))
            }
            Entry(quantity, { quantity = it }, "Anzahl, z. B. 1 Kapsel", 40)
        }
        Entry(notes, { notes = it }, "Notizen", 2000, multiline = true)
        Text("Farbe", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val names = listOf("Grün", "Orange", "Blau", "Rosa")
            names.forEachIndexed { index, label ->
                val colors = prepColors(index)
                IconButton(onClick = { color = index }, modifier = Modifier
                    .semantics { contentDescription = if (color == index) "$label, ausgewählt" else label }) {
                    Box(Modifier.size(40.dp).background(colors.first, CircleShape), contentAlignment = Alignment.Center) {
                        if (index == color) Icon(Icons.Default.Check, null, tint = colors.second)
                    }
                }
            }
        }
        Text("Einnahmeplan", style = MaterialTheme.typography.titleLarge)
        slots.forEach { slot ->
            Panel(Modifier.clickable(role = Role.Button, onClickLabel = "Einnahme bearbeiten") { editedSlot = slot.id },
                color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(slotTitle(slot), style = MaterialTheme.typography.titleMedium)
                        Text(listOf(daysLabel(slot.weekdays), slot.dose.takeIf(String::isNotBlank),
                            "Erinnerung".takeIf { slot.remind }).filterNotNull().joinToString(" · "),
                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(Icons.Default.Edit, contentDescription = null)
                }
            }
        }
        OutlinedButton(onClick = { editedSlot = newId() }) { Text("Einnahmezeit hinzufügen") }
        if (original == null) SwitchLine("Präparat aktiv", active) { active = it }
        Button(
            onClick = {
                save(Preparation(id, name.trim(), category, dose.trim(), unit.trim(), quantity.trim(), notes.trim(),
                    color, original?.active ?: active, created), slots)
            }, enabled = !busy && name.isNotBlank() && dose.isNotBlank(), modifier = Modifier.fillMaxWidth()
        ) { Text("Speichern") }
        if (original != null) {
            TextButton(onClick = { archive(original.active) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(if (original.active) "Präparat archivieren" else "Präparat reaktivieren")
            }
        }
    }
}

private fun slotTitle(slot: Slot): String = if (slot.minute == NO_TIME) slot.part.label
    else "${timeLabel(slot.minute)} · ${slot.part.label}"

@Composable
private fun SlotEditor(original: Slot, allowDelete: Boolean, dismiss: () -> Unit,
                       apply: (Slot) -> Unit, delete: () -> Unit) {
    var part by rememberSaveable { mutableStateOf(original.part) }
    var minute by rememberSaveable { mutableIntStateOf(original.minute) }
    var days by rememberSaveable { mutableIntStateOf(original.weekdays) }
    var dose by rememberSaveable { mutableStateOf(original.dose) }
    var quantity by rememberSaveable { mutableStateOf(original.quantity) }
    var remind by rememberSaveable { mutableStateOf(original.remind) }
    var timeDialog by rememberSaveable { mutableStateOf(false) }
    if (timeDialog) ClockDialog(if (minute == NO_TIME) 480 else minute, { timeDialog = false }) {
        minute = it
        if (part == DayPart.ANY) part = when (it / 60) {
            in 5..10 -> DayPart.MORNING
            in 11..15 -> DayPart.NOON
            in 16..21 -> DayPart.EVENING
            else -> DayPart.NIGHT
        }
    }
    ModalBottomSheet(onDismissRequest = dismiss) {
        Column(Modifier.fillMaxWidth().heightIn(max = 570.dp).verticalScroll(rememberScrollState())
            .padding(start = 22.dp, end = 22.dp, bottom = 24.dp).imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Geplante Einnahme", style = MaterialTheme.typography.headlineMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DayPart.entries.forEach { item ->
                    FilterChip(selected = part == item, onClick = { part = item }, label = { Text(item.label) })
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { timeDialog = true }) {
                    Text(if (minute == NO_TIME) "Uhrzeit wählen" else "${timeLabel(minute)} Uhr")
                }
                if (minute != NO_TIME) TextButton(onClick = { minute = NO_TIME; remind = false }) {
                    Text("Uhrzeit entfernen")
                }
            }
            Weekdays(days) { days = it }
            Entry(dose, { dose = it }, "Abweichende Dosierung", 60)
            Entry(quantity, { quantity = it }, "Abweichende Anzahl", 40)
            SwitchLine("Einnahmeerinnerung", remind, enabled = minute != NO_TIME) { remind = it }
            if (minute == NO_TIME) Text("Wähle eine Uhrzeit für eine Erinnerung.", style = MaterialTheme.typography.bodySmall)
            Button(onClick = { apply(Slot(original.id, part, minute, days, dose, remind, quantity)) },
                enabled = days != 0, modifier = Modifier.fillMaxWidth()) { Text("Übernehmen") }
            if (allowDelete) {
                TextButton(onClick = delete, modifier = Modifier.fillMaxWidth()) { Text("Einnahmezeit entfernen") }
            }
        }
    }
}

@Composable
fun Entry(value: String, change: (String) -> Unit, label: String, limit: Int,
          modifier: Modifier = Modifier, required: Boolean = false, multiline: Boolean = false) {
    OutlinedTextField(value, { if (it.length <= limit) change(it) }, modifier = modifier.fillMaxWidth(),
        label = { Text(if (required) "$label *" else label) }, singleLine = !multiline,
        minLines = if (multiline) 2 else 1, maxLines = if (multiline) 5 else 1,
        keyboardOptions = KeyboardOptions(imeAction = if (multiline) ImeAction.Default else ImeAction.Next))
}

@Composable
fun Weekdays(mask: Int, change: (Int) -> Unit) {
    Column {
        Text("Einnahmetage", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = mask == EVERY_DAY, onClick = { change(EVERY_DAY) }, label = { Text("Täglich") })
            weekdayLabels.forEachIndexed { i, name ->
                val bit = 1 shl i
                FilterChip(selected = mask and bit != 0, onClick = { change(mask xor bit) }, label = { Text(name) })
            }
        }
        if (mask == 0) Text("Wähle mindestens einen Wochentag.", color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun ClockDialog(initial: Int, dismiss: () -> Unit, onTime: (Int) -> Unit) {
    val state = rememberTimePickerState(initial / 60, initial % 60, is24Hour = true)
    AlertDialog(onDismissRequest = dismiss, title = { Text("Uhrzeit wählen") },
        text = {
            Box(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) {
                TimePicker(state, layoutType = TimePickerLayoutType.Vertical)
            }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("Abbrechen") } },
        confirmButton = {
            TextButton(onClick = {
                onTime(state.hour * 60 + state.minute)
                dismiss()
            }) { Text("Übernehmen") }
        })
}

@Composable
fun SwitchLine(label: String, checked: Boolean, enabled: Boolean = true, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked, change, enabled = enabled,
            modifier = Modifier.semantics { contentDescription = label })
    }
}
