package de.dailydose

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.dailydose.data.*
import de.dailydose.domain.Category
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
class RepositoryTest {
    private lateinit var database: DoseDatabase
    private lateinit var repo: DoseRepository
    private val day = LocalDate.of(2026, 11, 18)
    private val clock = Clock.fixed(Instant.parse("2026-11-18T18:42:00Z"), ZoneOffset.UTC)
    private val preparation = Preparation(newId(), "Testpräparat", Category.SUPPLEMENT, "1", "mg",
        "", "", 0, true, clock.millis())
    private val first = Slot(newId(), minute = 480)
    private val second = Slot(newId(), minute = 1200)

    @Before fun setup() {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), DoseDatabase::class.java).build()
        repo = DoseRepository(database, clock)
    }

    @After fun close() = database.close()

    @Test fun creationEditingArchivingAndReactivationPreserveHistory() = runBlocking {
        repo.save(preparation, listOf(first, second), day)
        val initial = repo.snapshot().checklist(day)
        assertEquals(2, initial.size)
        assertTrue(repo.document(initial.first().plan.id, day, true, day))
        val tomorrow = day.plusDays(1)
        repo.save(preparation.copy(name = "Umbenannt", dose = "2"), listOf(first), tomorrow)
        assertEquals("Testpräparat", repo.snapshot().checklist(day).first().plan.name)
        assertEquals("2 mg", repo.snapshot().checklist(tomorrow).single().plan.amount)
        repo.setArchived(preparation.id, true, tomorrow)
        assertTrue(repo.snapshot().checklist(tomorrow).isEmpty())
        assertEquals(2, repo.snapshot().checklist(day).size)
        val later = tomorrow.plusDays(1)
        repo.setArchived(preparation.id, false, later)
        assertTrue(repo.snapshot().checklist(tomorrow).isEmpty())
        assertEquals(first.id, repo.snapshot().checklist(later).single().plan.slotId)
    }

    @Test fun repeatedConcurrentMarkIsIdempotentAndCanBeUndone() = runBlocking {
        repo.save(preparation, listOf(first), day)
        val plan = repo.snapshot().checklist(day).single().plan
        (1..12).map { async { repo.document(plan.id, day, true, day) } }.awaitAll()
        val saved = repo.snapshot().intakes.single()
        assertEquals(clock.millis(), saved.recordedAt)
        assertEquals(day.toEpochDay(), saved.day)
        assertFalse(repo.document(plan.id, day.plusDays(1), true, day))
        assertTrue(repo.document(plan.id, day, false, day))
        assertTrue(repo.snapshot().intakes.isEmpty())
    }

    @Test fun sameDayEditsKeepLoggedDoseAndHistoricalCorrectionUsesPlanDate() = runBlocking {
        repo.save(preparation, listOf(first), day)
        val old = repo.snapshot().checklist(day).single().plan
        assertTrue(repo.document(old.id, day, true, day.plusDays(2)))
        repo.save(preparation.copy(dose = "9"), listOf(first), day)
        assertEquals("1 mg", repo.snapshot().checklist(day).single().plan.amount)
        assertTrue(repo.document(old.id, day, false, day.plusDays(2)))
        assertEquals("9 mg", repo.snapshot().checklist(day).single().plan.amount)
    }

    @Test fun jsonRoundTripAndInvalidImportLeavesDatabaseUnchanged() = runBlocking {
        repo.save(preparation, listOf(first), day)
        repo.save(Reminder(newId(), "Test", 480, 127, true))
        val backup = repo.export()
        val original = repo.snapshot()
        val duplicate = original.copy(preparations = listOf(preparation, preparation))
        assertTrue(runCatching { repo.replace(duplicate) }.isFailure)
        assertTrue(runCatching { repo.readBackup("{}".byteInputStream()) }.isFailure)
        assertEquals(original, repo.snapshot())
        repo.replace(Snapshot.Empty)
        assertTrue(repo.snapshot().preparations.isEmpty())
        repo.replace(repo.readBackup(backup.byteInputStream()))
        assertEquals(original, repo.snapshot())
    }
}
