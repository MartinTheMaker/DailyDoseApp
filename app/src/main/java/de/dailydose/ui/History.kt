@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package de.dailydose.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.dailydose.data.ChecklistItem
import de.dailydose.data.Snapshot
import de.dailydose.domain.Progress
import de.dailydose.domain.aggregate
import de.dailydose.domain.datesEndingOn
import de.dailydose.domain.weekdayLabels
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private const val DAY_MILLIS = 86_400_000L
private val sameDayTime = DateTimeFormatter.ofPattern("HH:mm 'Uhr'", german)
private val fullTime = DateTimeFormatter.ofPattern("dd.MM.yyyy 'um' HH:mm 'Uhr'", german)

@Composable
fun HistoryScreen(snapshot: Snapshot, today: LocalDate, document: (ChecklistItem, LocalDate, Boolean) -> Unit) {
    var selection by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    var visible by rememberSaveable { mutableLongStateOf(today.withDayOfMonth(1).toEpochDay()) }
    var picker by rememberSaveable { mutableStateOf(false) }
    val selected = LocalDate.ofEpochDay(selection)
    val month = YearMonth.from(LocalDate.ofEpochDay(visible))
    val stats = remember(snapshot, today) { datesEndingOn(today, 30).map(snapshot::progress) }
    val items = remember(snapshot, selected) { snapshot.checklist(selected) }

    if (picker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = selection * DAY_MILLIS,
            initialDisplayedMonthMillis = visible * DAY_MILLIS)
        DatePickerDialog(onDismissRequest = { picker = false },
            dismissButton = { TextButton(onClick = { picker = false }) { Text("Abbrechen") } },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        val date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        selection = date.toEpochDay()
                        visible = date.withDayOfMonth(1).toEpochDay()
                    }
                    picker = false
                }, enabled = state.selectedDateMillis != null) { Text("Übernehmen") }
            }) { DatePicker(state, showModeToggle = true) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(17.dp)) {
        Heading("Verlauf", "Deine Einnahmen im Rückblick")
        Panel {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(month.format(monthYear), modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = { visible = month.minusMonths(1).atDay(1).toEpochDay() }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Vorheriger Monat")
                }
                IconButton(onClick = { visible = month.plusMonths(1).atDay(1).toEpochDay() }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Nächster Monat")
                }
                IconButton(onClick = { picker = true }) { Icon(Icons.Default.DateRange, "Datum auswählen") }
            }
            Calendar(month, selected, today, snapshot) { selection = it.toEpochDay() }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(11.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                MonthDayLegend(MaterialTheme.colorScheme.primary, "Erledigt")
                MonthDayLegend(MaterialTheme.colorScheme.tertiary, "Teilweise")
                MonthDayLegend(MaterialTheme.colorScheme.outline, "Offen")
            }
        }

        Text(timelineDate(selected), style = MaterialTheme.typography.titleLarge)
        if (items.isEmpty()) {
            EmptyPanel("Keine Einnahmen geplant", "Für diesen Tag enthält dein Plan keine Einnahmen.")
        } else {
            if (selected > today) Text("Geplante Einnahmen für einen zukünftigen Tag.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            Checklist(items, enabled = selected <= today, recorded = { item ->
                item.intake?.let {
                    val at = Instant.ofEpochMilli(it.recordedAt).atZone(ZoneId.systemDefault())
                    "Erfasst " + at.format(if (at.toLocalDate() == selected) sameDayTime else fullTime)
                }
            }) { item, taken -> document(item, selected, taken) }
        }

        Text("Einnahmequote", style = MaterialTheme.typography.titleLarge)
        Panel {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat("Letzte 7 Tage", aggregate(stats.takeLast(7)), Modifier.weight(1f))
                Stat("Letzte 30 Tage", aggregate(stats), Modifier.weight(1f))
            }
            HorizontalDivider()
            Text("${stats.count(Progress::complete)} vollständig erledigte Tage in den letzten 30 Tagen",
                style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun Calendar(month: YearMonth, selected: LocalDate, today: LocalDate, snapshot: Snapshot,
                     pick: (LocalDate) -> Unit) {
    val first = month.atDay(1)
    val offset = first.dayOfWeek.value - 1
    val rows = (offset + month.lengthOfMonth() + 6) / 7
    val statuses = remember(month, today, snapshot) {
        (1..month.lengthOfMonth()).associateWith { snapshot.progress(month.atDay(it)) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row {
            weekdayLabels.forEach {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        repeat(rows) { week ->
            Row {
                repeat(7) { weekday ->
                    val day = week * 7 + weekday - offset + 1
                    if (day !in 1..month.lengthOfMonth()) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        val date = month.atDay(day)
                        val progress = statuses.getValue(day)
                        val dot: Color? = when {
                            date > today || progress.planned == 0 -> null
                            progress.complete -> MaterialTheme.colorScheme.primary
                            progress.done > 0 -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.outline
                        }
                        val description = timelineDate(date) + when {
                            date > today -> ", in der Zukunft"
                            progress.planned == 0 -> ", keine Einnahmen geplant"
                            else -> ", ${progress.done} von ${progress.planned} dokumentiert"
                        }
                        Box(Modifier.weight(1f).heightIn(min = 48.dp)
                            .selectable(date == selected, role = Role.Button, onClick = { pick(date) })
                            .semantics { contentDescription = description },
                            contentAlignment = Alignment.Center) {
                            Column(Modifier.background(
                                if (date == selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                CircleShape).padding(horizontal = 6.dp, vertical = 5.dp).clearAndSetSemantics {},
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(day.toString(), style = MaterialTheme.typography.labelMedium,
                                    color = if (date == today) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface)
                                Spacer(Modifier.height(3.dp))
                                Box(Modifier.size(5.dp).background(dot ?: Color.Transparent, CircleShape))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, data: Progress, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(data.percent?.let { "$it %" } ?: "–", style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary)
        Text(if (data.planned == 0) "Keine Einnahmen geplant" else "${data.done} von ${data.planned} Einnahmen",
            style = MaterialTheme.typography.bodySmall)
    }
}
