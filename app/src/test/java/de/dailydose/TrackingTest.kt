package de.dailydose

import de.dailydose.data.Intake
import de.dailydose.data.Plan
import de.dailydose.data.Snapshot
import de.dailydose.data.newId
import de.dailydose.data.validateBackup
import de.dailydose.domain.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class TrackingTest {
    private val monday = LocalDate.of(2026, 11, 16)
    private val berlin = ZoneId.of("Europe/Berlin")

    private fun plan(id: String = "a", days: Int = EVERY_DAY, minute: Int = 480) =
        Plan(id, id, "prep", "Präparat", Category.SUPPLEMENT, "1", "mg", "", 0, DayPart.MORNING,
            minute, days, false, "", "", false, monday.toEpochDay(), null)

    @Test fun dayBeforeCreationHasNoScheduledIntakes() {
        val data = Snapshot.Empty.copy(plans = listOf(plan()))
        assertTrue(data.checklist(monday.minusDays(1)).isEmpty())
        assertEquals(1, data.checklist(monday).size)
    }

    @Test fun weekdayMaskSelectsMondayWednesdayFriday() {
        val mask = 1 or (1 shl 2) or (1 shl 4)
        val data = Snapshot.Empty.copy(plans = listOf(plan(days = mask)))
        assertEquals(listOf(1, 0, 1, 0, 1, 0, 0),
            (0L..6L).map { data.progress(monday.plusDays(it)).planned })
    }

    @Test fun multipleDailyIntakesRemainIndependent() {
        val data = Snapshot.Empty.copy(plans = listOf(plan(), plan("b", minute = 1200)),
            intakes = listOf(Intake("a", monday.toEpochDay(), "a", 0)))
        assertEquals(Progress(2, 1), data.progress(monday))
        assertNull(data.checklist(monday).last().intake)
    }

    @Test fun progressSupportsZeroAndWeightedAggregation() {
        assertNull(Progress(0, 0).percent)
        assertFalse(Progress(0, 0).complete)
        assertEquals(50, Progress(2, 1).percent)
        assertEquals(75, aggregate(listOf(Progress(3, 3), Progress(1, 0), Progress(0, 0))).percent)
        assertEquals(7, datesEndingOn(monday, 7).size)
        assertEquals(monday, datesEndingOn(monday, 30).last())
    }

    @Test fun versionBoundaryPreservesHistoryAndDocumentedSnapshot() {
        val Tuesday = monday.plusDays(1)
        val old = plan().copy(untilDay = Tuesday.toEpochDay())
        val new = old.copy(id = "b", fromDay = Tuesday.toEpochDay(), untilDay = null, dose = "2")
        val data = Snapshot.Empty.copy(plans = listOf(old, new), intakes = listOf(
            Intake(old.slotId, Tuesday.toEpochDay(), old.id, 42)))
        assertEquals("1 mg", data.checklist(monday).single().plan.amount)
        assertEquals("1 mg", data.checklist(Tuesday).single().plan.amount)
        assertEquals("2 mg", data.checklist(Tuesday.plusDays(1)).single().plan.amount)
        assertEquals(1, data.progress(Tuesday).done)
    }

    @Test fun nextDayStartsOpenWithoutRemovingOldRecord() {
        val data = Snapshot.Empty.copy(plans = listOf(plan()),
            intakes = listOf(Intake("a", monday.toEpochDay(), "a", 0)))
        assertTrue(data.progress(monday).complete)
        assertEquals(Progress(1, 0), data.progress(monday.plusDays(1)))
        assertEquals(Progress(1, 0), data.progress(monday.plusDays(9)))
        assertEquals(1, data.intakes.size)
    }

    @Test fun upcomingReminderIsStrictlyInFutureAndRespectsWeekday() {
        val at = Instant.parse("2026-11-16T07:00:00Z")
        assertEquals(at, nextOccurrence(480, 1, at.minusMillis(1), berlin))
        assertEquals(at.plusSeconds(7 * 86_400), nextOccurrence(480, 1, at, berlin))
    }

    @Test fun sameLocalReminderShiftsWhenTimeZoneChanges() {
        val at = Instant.parse("2026-11-16T00:00:00Z")
        assertEquals(Instant.parse("2026-11-16T07:00:00Z"), nextOccurrence(480, EVERY_DAY, at, berlin))
        assertEquals(Instant.parse("2026-11-16T13:00:00Z"),
            nextOccurrence(480, EVERY_DAY, at, ZoneId.of("America/New_York")))
    }

    @Test fun daylightSavingGapMovesForwardAndOverlapFiresOnce() {
        assertEquals(Instant.parse("2026-03-29T01:30:00Z"),
            nextOccurrence(150, EVERY_DAY, Instant.parse("2026-03-29T00:00:00Z"), berlin))
        val fall = Instant.parse("2026-10-25T00:30:00Z")
        assertEquals(fall, nextOccurrence(150, EVERY_DAY, fall.minusMillis(1), berlin))
        assertEquals(Instant.parse("2026-10-26T01:30:00Z"), nextOccurrence(150, EVERY_DAY, fall, berlin))
    }

    @Test fun backupRejectsDuplicateSlotsOnTheSameDay() {
        val prep = de.dailydose.data.Preparation(newId(), "Präparat", Category.SUPPLEMENT,
            "1", "mg", "", "", 0, true, 0)
        val plan = plan().copy(id = newId(), slotId = newId(), preparationId = prep.id)
        val record = Intake(plan.slotId, monday.toEpochDay(), plan.id, 0)
        val backup = Snapshot(1, listOf(prep), listOf(plan), listOf(record), emptyList())
        validateBackup(backup)
        assertThrows(IllegalArgumentException::class.java) {
            validateBackup(backup.copy(intakes = listOf(record, record.copy(recordedAt = 1))))
        }
    }
}
