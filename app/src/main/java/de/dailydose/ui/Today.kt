package de.dailydose.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.dailydose.data.Snapshot
import de.dailydose.data.ChecklistItem
import de.dailydose.domain.Progress
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime

@Composable
fun TodayScreen(
    snapshot: Snapshot,
    today: LocalDate,
    add: () -> Unit,
    document: (ChecklistItem, Boolean) -> Unit
) {
    var hour by remember { mutableIntStateOf(LocalTime.now().hour) }
    LaunchedEffect(Unit) {
        while (true) {
            hour = LocalTime.now().hour
            delay(30_000)
        }
    }
    val items = remember(snapshot, today) { snapshot.checklist(today) }
    val progress = Progress(items.size, items.count { it.intake != null })
    Column(verticalArrangement = Arrangement.spacedBy(19.dp)) {
        Heading(when (hour) {
            in 5..10 -> "Guten Morgen!"
            in 11..17 -> "Guten Tag!"
            else -> "Guten Abend!"
        }, today.format(fullDate))
        ProgressCard(progress)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Deine Einnahmen", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            IconButton(onClick = add, modifier = Modifier.semantics { contentDescription = "Präparat hinzufügen" }) {
                Icon(Icons.Default.Add, contentDescription = null)
            }
        }
        if (items.isEmpty()) {
            EmptyPanel("Heute ist nichts geplant",
                if (snapshot.preparations.isEmpty()) "Lege dein erstes Präparat an, um deine Einnahmen zu dokumentieren."
                else "Für diesen Wochentag sind keine aktiven Einnahmen geplant.",
                if (snapshot.preparations.isEmpty()) "Präparat anlegen" else null, add)
        } else {
            AnimatedVisibility(progress.complete) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary)
                    Text("Alle Einnahmen für heute dokumentiert.", color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
            Checklist(items, onChange = document)
        }
    }
}

@Composable
private fun ProgressCard(progress: Progress) {
    val ratio by animateFloatAsState(progress.fraction, label = "Tagesfortschritt")
    Surface(color = Hero, contentColor = HeroInk, shape = RoundedCornerShape(28.dp),
        modifier = Modifier.fillMaxWidth()) {
        Box {
            Canvas(Modifier.matchParentSize()) {
                repeat(4) { index ->
                    val shift = index * 22.dp.toPx()
                    drawOval(Color.White.copy(alpha = .055f),
                        topLeft = Offset(size.width * .51f + shift, -47.dp.toPx() - shift),
                        size = Size(size.width * .69f, size.height * 1.85f), style = Stroke(1.dp.toPx()))
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Overline("Tagesfortschritt", HeroMuted)
                    Text("${progress.done} von ${progress.planned}", style = MaterialTheme.typography.headlineMedium)
                    Text("Einnahmen erledigt", color = HeroMuted, style = MaterialTheme.typography.bodyMedium)
                    Text("${progress.planned - progress.done} offen", color = HeroAccent,
                        style = MaterialTheme.typography.labelLarge)
                }
                Box(Modifier.size(86.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val width = 6.dp.toPx()
                        val inset = Offset(width / 2, width / 2)
                        val arcSize = Size(size.width - width, size.height - width)
                        drawArc(Color.White.copy(alpha = .16f), -90f, 360f, false, inset, arcSize,
                            style = Stroke(width, cap = StrokeCap.Round))
                        if (ratio > 0f) drawArc(HeroAccent, -90f, 360f * ratio, false, inset, arcSize,
                            style = Stroke(width, cap = StrokeCap.Round))
                    }
                    Text(progress.percent?.let { "$it %" } ?: "–", style = MaterialTheme.typography.titleMedium,
                        color = HeroAccent)
                }
            }
        }
    }
}
