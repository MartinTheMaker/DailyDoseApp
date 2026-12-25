package de.dailydose.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

const val EVERY_DAY = 127
const val NO_TIME = -1
val weekdayLabels = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")

enum class Category(val label: String) {
    MEDICATION("Medikament"), SUPPLEMENT("Supplement")
}

enum class DayPart(val label: String) {
    MORNING("Morgens"), NOON("Mittags"), EVENING("Abends"), NIGHT("Nachts"), ANY("Jederzeit")
}

fun scheduledWeekday(mask: Int, day: DayOfWeek): Boolean = mask and (1 shl (day.value - 1)) != 0

fun timeLabel(minute: Int): String = LocalTime.ofSecondOfDay(minute * 60L).toString()

fun daysLabel(mask: Int): String = if (mask == EVERY_DAY) "Täglich"
    else weekdayLabels.filterIndexed { index, _ -> mask and (1 shl index) != 0 }.joinToString(", ")

fun doseLabel(dose: String, unit: String, quantity: String): String =
    listOfNotNull(listOf(dose, unit).filter(String::isNotBlank).joinToString(" "),
        quantity.takeIf(String::isNotBlank)).joinToString(" · ")

data class Progress(val planned: Int, val done: Int) {
    val fraction: Float get() = if (planned == 0) 0f else done.toFloat() / planned
    val percent: Int? get() = if (planned == 0) null else ((100L * done + planned / 2) / planned).toInt()
    val complete: Boolean get() = planned > 0 && planned == done
}

fun aggregate(days: Iterable<Progress>): Progress =
    days.fold(Progress(0, 0)) { total, day -> Progress(total.planned + day.planned, total.done + day.done) }

fun datesEndingOn(day: LocalDate, count: Int): List<LocalDate> =
    (count - 1 downTo 0).map { day.minusDays(it.toLong()) }

fun nextOccurrence(minute: Int, mask: Int, after: Instant, zone: ZoneId): Instant? {
    val localDay = after.atZone(zone).toLocalDate()
    val time = LocalTime.ofSecondOfDay(minute * 60L)
    return (0L..7L).asSequence()
        .map(localDay::plusDays)
        .filter { scheduledWeekday(mask, it.dayOfWeek) }
        .map { it.atTime(time).atZone(zone).toInstant() }
        .firstOrNull { it > after }
}
