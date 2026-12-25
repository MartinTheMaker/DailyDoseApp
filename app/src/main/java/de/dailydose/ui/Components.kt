package de.dailydose.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.dailydose.data.ChecklistItem
import de.dailydose.domain.Category
import de.dailydose.domain.NO_TIME
import de.dailydose.domain.timeLabel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

val german: Locale = Locale.GERMANY
val fullDate: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, d. MMMM", german)
val monthYear: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", german)

@Composable
fun Heading(title: String, subtitle: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.displaySmall)
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun Panel(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = color)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
fun EmptyPanel(title: String, text: String, action: String? = null, onAction: () -> Unit = {}) {
    Panel(color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (action != null) FilledTonalButton(onClick = onAction) { Text(action) }
    }
}

@Composable
fun DoseGlyph(category: Category, index: Int, modifier: Modifier = Modifier) {
    val (background, ink) = prepColors(index)
    Box(modifier.size(44.dp).background(background, RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(24.dp)) {
            val line = 1.75.dp.toPx()
            if (category == Category.MEDICATION) {
                rotate(-45f) {
                    val top = size.height * 0.27f
                    drawRoundRect(ink, Offset(size.width * 0.12f, top),
                        Size(size.width * 0.76f, size.height * 0.46f), CornerRadius(size.height * 0.23f),
                        style = Stroke(line))
                    drawLine(ink, Offset(center.x, top), Offset(center.x, size.height - top), line)
                }
            } else {
                rotate(44f) {
                    drawOval(ink, Offset(size.width * 0.24f, size.height * 0.10f),
                        Size(size.width * 0.52f, size.height * 0.72f), style = Stroke(line))
                    drawLine(ink, Offset(center.x, size.height * 0.32f), Offset(center.x, size.height * 0.92f), line)
                }
            }
        }
    }
}

@Composable
fun IntakeRow(item: ChecklistItem, onChange: (Boolean) -> Unit, recorded: String? = null, enabled: Boolean = true) {
    val done = item.intake != null
    val color by animateColorAsState(
        if (done) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surface,
        label = "Einnahmestatus"
    )
    val plan = item.plan
    Surface(color = color, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()
        .toggleable(done, enabled = enabled, role = Role.Checkbox, onValueChange = onChange)) {
        Row(Modifier.padding(start = 13.dp, end = 15.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DoseGlyph(plan.category, plan.color)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(plan.name, style = MaterialTheme.typography.titleMedium)
                Text(listOfNotNull(plan.amount, plan.category.label, plan.minute.takeIf { it != NO_TIME }?.let(::timeLabel))
                    .joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (recorded != null) Text(recorded, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary)
            }
            if (enabled || done) Checkbox(checked = done, onCheckedChange = null, enabled = enabled || done)
        }
    }
}

@Composable
fun Overline(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(text.uppercase(german), style = MaterialTheme.typography.labelSmall,
        color = color, fontWeight = FontWeight.SemiBold)
}

@Composable
fun Checklist(
    items: List<ChecklistItem>,
    enabled: Boolean = true,
    recorded: (ChecklistItem) -> String? = { null },
    onChange: (ChecklistItem, Boolean) -> Unit
) {
    items.groupBy { it.plan.part }.forEach { (part, rows) ->
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 3.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Overline(part.label)
                Text("${rows.count { it.intake != null }}/${rows.size}", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            rows.forEach { row ->
                androidx.compose.runtime.key(row.plan.slotId) {
                    IntakeRow(row, { onChange(row, it) }, recorded(row), enabled)
                }
            }
        }
    }
}

@Composable
fun MonthDayLegend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(8.dp).background(color, RoundedCornerShape(50)))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

fun timelineDate(date: LocalDate): String = date.format(DateTimeFormatter.ofPattern("EEEE, d. MMMM yyyy", german))
