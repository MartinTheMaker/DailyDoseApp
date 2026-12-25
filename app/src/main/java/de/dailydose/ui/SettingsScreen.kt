@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package de.dailydose.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import de.dailydose.BuildConfig
import de.dailydose.data.Appearance
import de.dailydose.data.Reminder
import de.dailydose.data.Settings
import de.dailydose.data.Snapshot
import de.dailydose.data.newId
import de.dailydose.domain.EVERY_DAY
import de.dailydose.domain.NO_TIME
import de.dailydose.domain.daysLabel
import de.dailydose.domain.timeLabel
import de.dailydose.viewmodel.DoseViewModel

@Composable
fun SettingsScreen(
    settings: Settings,
    data: Snapshot,
    model: DoseViewModel,
    add: () -> Unit,
    edit: (String) -> Unit,
    openPreparation: (String) -> Unit
) {
    val context = LocalContext.current
    val canNotify by model.canNotify.collectAsState()
    val exact by model.exactAllowed.collectAsState()
    val busy by model.busy.collectAsState()
    val reminders = data.reminders
    val linked = remember(data) {
        data.plans.filter { it.untilDay == null && !it.archived && it.minute != NO_TIME }
            .sortedWith(compareBy({ it.minute }, { it.name }))
    }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var importUri by rememberSaveable { mutableStateOf<String?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { model.onResume() }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        it?.let(model::export)
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        importUri = it?.toString()
    }
    if (confirmDelete) ConfirmDialog("Alle Daten löschen?",
        "Alle Präparate, Einnahmen und Erinnerungen werden dauerhaft gelöscht.", "Daten löschen",
        onClose = { confirmDelete = false }, onConfirm = model::deleteAll)
    val backup = importUri
    if (backup != null) ConfirmDialog("Sicherung importieren?",
        "Die Sicherung ersetzt alle aktuellen Präparate, Einnahmen und Erinnerungen.", "Ersetzen",
        onClose = { importUri = null }, onConfirm = { model.import(backup.toUri()) })

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Heading("Einstellungen")
        Panel {
            Text("Darstellung", style = MaterialTheme.typography.titleLarge)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                Appearance.entries.forEachIndexed { index, item ->
                    SegmentedButton(settings.appearance == item, onClick = { model.appearance(item) },
                        shape = SegmentedButtonDefaults.itemShape(index, Appearance.entries.size),
                        label = { Text(item.label) })
                }
            }
        }
        Panel {
            Text("Benachrichtigungen", style = MaterialTheme.typography.titleLarge)
            Text(if (canNotify) "Benachrichtigungen sind aktiviert." else "Benachrichtigungen sind deaktiviert.",
                color = if (canNotify) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!canNotify && Build.VERSION.SDK_INT >= 33) {
                    FilledTonalButton(onClick = { permission.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                        Text("Berechtigung anfragen")
                    }
                }
                OutlinedButton(onClick = {
                    context.startActivity(Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, context.packageName))
                }) { Text("Android-Einstellungen") }
            }
            Text(if (exact) "Genaue Alarme sind erlaubt."
                else "Android kann Erinnerungen im Energiesparmodus verzögert zustellen.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (Build.VERSION.SDK_INT >= 31 && !exact) {
                OutlinedButton(onClick = {
                    val intent = Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        "package:${context.packageName}".toUri())
                    try {
                        context.startActivity(intent)
                    } catch (_: android.content.ActivityNotFoundException) {
                        context.startActivity(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            "package:${context.packageName}".toUri()))
                    }
                }) { Text("Genaue Alarme erlauben") }
            }
            TextButton(onClick = model::testNotification, enabled = canNotify) { Text("Testbenachrichtigung senden") }
        }
        Panel {
            Text("Allgemeine Erinnerungen", style = MaterialTheme.typography.titleLarge)
            if (reminders.isEmpty()) Text("Noch keine Erinnerungen. Präparatbezogene Erinnerungen stellst du im jeweiligen Einnahmeplan ein.",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            reminders.forEach { reminder ->
                key(reminder.id) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(reminder.title, style = MaterialTheme.typography.titleMedium)
                            Text("${timeLabel(reminder.minute)} Uhr · ${daysLabel(reminder.weekdays)}",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { edit(reminder.id) }) {
                            Icon(Icons.Default.Edit, "Erinnerung bearbeiten")
                        }
                        Switch(checked = reminder.active, onCheckedChange = { model.saveReminder(reminder.copy(active = it)) },
                            enabled = !busy, modifier = Modifier.padding(end = 2.dp)
                                .semantics { contentDescription = reminder.title })
                    }
                    HorizontalDivider()
                }
            }
            FilledTonalButton(onClick = add) { Text("Erinnerung hinzufügen") }
        }
        if (linked.isNotEmpty()) Panel {
            Text("Präparatbezogene Erinnerungen", style = MaterialTheme.typography.titleLarge)
            linked.forEach { plan ->
                key(plan.slotId) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(plan.name, style = MaterialTheme.typography.titleMedium)
                            Text("${timeLabel(plan.minute)} Uhr · ${daysLabel(plan.weekdays)}",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { openPreparation(plan.preparationId) }) {
                            Icon(Icons.Default.Edit, "Einnahmeplan bearbeiten")
                        }
                        Switch(checked = plan.remind, enabled = !busy, onCheckedChange = {
                            model.setPlanReminder(plan.preparationId, plan.slotId, it)
                        }, modifier = Modifier.semantics { contentDescription = "${plan.name}, ${timeLabel(plan.minute)} Uhr" })
                    }
                    if (plan != linked.last()) HorizontalDivider()
                }
            }
        }

        Panel {
            Text("Daten", style = MaterialTheme.typography.titleLarge)
            Text("JSON-Sicherungen enthalten deine Präparate, Einnahmen und Erinnerungen.", style = MaterialTheme.typography.bodyMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = !busy, onClick = { export.launch("DailyDose-Sicherung.json") }) { Text("Exportieren") }
                OutlinedButton(enabled = !busy, onClick = { import.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) {
                    Text("Importieren")
                }
            }
            TextButton(onClick = { confirmDelete = true }, enabled = !busy) {
                Text("Alle Daten löschen", color = MaterialTheme.colorScheme.error)
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        }

        Panel {
            Text("Über DailyDose", style = MaterialTheme.typography.titleLarge)
            Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelLarge)
            Text("DailyDose speichert deine Daten lokal auf diesem Gerät. Du wählst beim Export selbst aus, wo die Sicherung gespeichert wird.",
                style = MaterialTheme.typography.bodyMedium)
            Text("DailyDose dient der persönlichen Dokumentation und ersetzt keine ärztliche Beratung.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun ReminderEditor(original: Reminder?, busy: Boolean, save: (Reminder) -> Unit, remove: () -> Unit) {
    val id = rememberSaveable { original?.id ?: newId() }
    var title by rememberSaveable { mutableStateOf(original?.title.orEmpty()) }
    var minute by rememberSaveable { mutableIntStateOf(original?.minute ?: 480) }
    var days by rememberSaveable { mutableIntStateOf(original?.weekdays ?: EVERY_DAY) }
    var active by rememberSaveable { mutableStateOf(original?.active ?: true) }
    var time by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    if (time) ClockDialog(minute, { time = false }) { minute = it }
    if (deleting) ConfirmDialog("Erinnerung löschen?",
        "Diese Erinnerung wird aus deinem Zeitplan entfernt.", "Löschen", { deleting = false }, remove)
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Heading(if (original == null) "Neue Erinnerung" else "Erinnerung bearbeiten")
        Entry(title, { title = it }, "Titel", 100, required = true)
        OutlinedButton(onClick = { time = true }) { Text("${timeLabel(minute)} Uhr") }
        Weekdays(days) { days = it }
        Panel { SwitchLine("Erinnerung aktiv", active) { active = it } }
        Button(onClick = { save(Reminder(id, title.trim(), minute, days, active)) }, enabled = !busy &&
            title.isNotBlank() && days != 0, modifier = Modifier.fillMaxWidth()) { Text("Speichern") }
        if (original != null) TextButton(onClick = { deleting = true }, enabled = !busy,
            modifier = Modifier.fillMaxWidth()) { Text("Erinnerung löschen", color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
fun ConfirmDialog(title: String, message: String, action: String, onClose: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(onDismissRequest = onClose, title = { Text(title) }, text = { Text(message) },
        dismissButton = { TextButton(onClick = onClose) { Text("Abbrechen") } },
        confirmButton = {
            TextButton(onClick = { onClose(); onConfirm() }) { Text(action, color = MaterialTheme.colorScheme.error) }
        })
}
