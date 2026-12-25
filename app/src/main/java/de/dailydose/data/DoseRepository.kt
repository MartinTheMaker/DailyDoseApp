package de.dailydose.data

import androidx.room.withTransaction
import de.dailydose.domain.NO_TIME
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.nio.ByteBuffer
import java.time.Clock
import java.time.LocalDate
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()

class DoseRepository(private val database: DoseDatabase, private val clock: Clock = Clock.systemUTC()) {
    private val dao = database.dao()
    private val json = Json { prettyPrint = true }
    val snapshots = database.invalidationTracker
        .createFlow("Preparation", "Plan", "Intake", "Reminder").map { dao.snapshot() }

    suspend fun snapshot() = dao.snapshot()

    suspend fun save(preparation: Preparation, slots: List<Slot>, today: LocalDate) {
        validatePreparation(preparation)
        require(slots.isNotEmpty() && slots.map(Slot::id).toSet().size == slots.size) {
            "Mindestens eine eindeutige Einnahmezeit ist erforderlich."
        }
        slots.forEach {
            require(validId(it.id) && validTime(it.minute, it.weekdays, optional = true) &&
                (!it.remind || it.minute != NO_TIME) && it.dose.length <= 60 && it.quantity.length <= 40) {
                "Bitte prüfe Uhrzeiten, Dosierung und Einnahmetage."
            }
        }
        database.withTransaction {
            val existing = dao.preparation(preparation.id)
            val plans = dao.plans().filter { it.preparationId == preparation.id }
            val currentSlots = plans.filter { it.untilDay == null }.map { it.slotId }.toSet()
            require(existing == null || preparation.createdAt == existing.createdAt)
            val replacement = slots.map { slot ->
                Plan(newId(), slot.id, preparation.id, preparation.name, preparation.category,
                    slot.dose.trim().ifEmpty { preparation.dose }, preparation.unit,
                    slot.quantity.trim().ifEmpty { preparation.quantity },
                    preparation.color, slot.part, slot.minute, slot.weekdays, slot.remind,
                    slot.dose.trim(), slot.quantity.trim(), !preparation.active, today.toEpochDay(), null)
            }
            dao.savePreparation(preparation)
            if (existing?.active == preparation.active && currentSlots == slots.map(Slot::id).toSet() &&
                plans.filter { it.untilDay == null }.associateBy(Plan::slotId).let { current ->
                    replacement.all { plan ->
                        val old = current.getValue(plan.slotId)
                        old == plan.copy(id = old.id, fromDay = old.fromDay)
                    }
                }) return@withTransaction
            dao.closePlans(preparation.id, today.toEpochDay())
            dao.pruneUnusedVersions(preparation.id)
            dao.insertPlans(replacement)
        }
    }

    suspend fun setArchived(id: String, archived: Boolean, today: LocalDate) = database.withTransaction {
        val prep = dao.preparation(id) ?: return@withTransaction
        if (prep.active == !archived) return@withTransaction
        save(prep.copy(active = !archived), dao.snapshot().slots(id), today)
    }

    suspend fun setPlanReminder(id: String, slot: String, enabled: Boolean, today: LocalDate) = database.withTransaction {
        val prep = dao.preparation(id) ?: return@withTransaction
        val slots = dao.snapshot().slots(id)
        save(prep, slots.map { if (it.id == slot) it.copy(remind = enabled) else it }, today)
    }

    suspend fun document(planId: String, date: LocalDate, taken: Boolean, today: LocalDate): Boolean =
        database.withTransaction {
            val plan = dao.plan(planId) ?: return@withTransaction false
            if (date > today) return@withTransaction false
            if (taken) {
                if (!plan.occurs(date)) return@withTransaction false
                dao.mark(Intake(plan.slotId, date.toEpochDay(), plan.id, clock.millis()))
            } else {
                dao.unmark(plan.slotId, date.toEpochDay(), plan.id)
            }
            true
        }

    suspend fun save(reminder: Reminder) {
        validateReminder(reminder)
        dao.saveReminder(reminder)
    }

    suspend fun deleteReminder(id: String) = dao.deleteReminder(id)

    suspend fun export(): String = json.encodeToString(dao.snapshot())

    fun readBackup(input: InputStream): Snapshot {
        val limit = 16 * 1024 * 1024
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            require(output.size() + count <= limit) { "Die Sicherungsdatei ist zu groß." }
            output.write(buffer, 0, count)
        }
        val content = Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(output.toByteArray())).toString()
        return json.decodeFromString<Snapshot>(content).also(::validateBackup)
    }

    suspend fun replace(snapshot: Snapshot) {
        validateBackup(snapshot)
        database.withTransaction {
            dao.clearReminders()
            dao.clearPreparations()
            dao.insertPreparations(snapshot.preparations)
            dao.insertPlans(snapshot.plans)
            dao.insertIntakes(snapshot.intakes)
            dao.insertReminders(snapshot.reminders)
        }
    }
}

private fun validId(id: String) = id.length == 36 && runCatching { UUID.fromString(id).toString() == id }.getOrDefault(false)

private fun validTime(minute: Int, weekdays: Int, optional: Boolean = false) =
    (minute in 0..1439 || optional && minute == NO_TIME) && weekdays in 1..127

private fun validatePreparation(p: Preparation) {
    require(validId(p.id) && p.name.isNotBlank() && p.name.length <= 120 &&
        p.dose.isNotBlank() && p.dose.length <= 60 && p.unit.length <= 30 &&
        p.quantity.length <= 40 && p.notes.length <= 2000 && p.color in 0..3) {
        "Bitte prüfe Name und Dosierung."
    }
}

private fun validateReminder(r: Reminder) {
    require(validId(r.id) && r.title.isNotBlank() && r.title.length <= 100 && validTime(r.minute, r.weekdays)) {
        "Bitte gib einen Titel, eine Uhrzeit und mindestens einen Wochentag an."
    }
}

fun validateBackup(data: Snapshot) {
    require(data.version == 1) { "Diese Sicherungsversion wird nicht unterstützt." }
    data.preparations.forEach(::validatePreparation)
    data.reminders.forEach(::validateReminder)
    val prepIds = data.preparations.map(Preparation::id).toSet()
    val plans = data.plans.associateBy(Plan::id)
    require(prepIds.size == data.preparations.size && plans.size == data.plans.size &&
        data.reminders.map(Reminder::id).toSet().size == data.reminders.size)
    val minDay = LocalDate.MIN.toEpochDay()
    val maxDay = LocalDate.MAX.toEpochDay()
    data.plans.forEach { p ->
        require(validId(p.id) && validId(p.slotId) && p.preparationId in prepIds &&
            p.name.isNotBlank() && p.name.length <= 120 && p.dose.isNotBlank() && p.dose.length <= 60 &&
            p.unit.length <= 30 && p.quantity.length <= 40 && p.color in 0..3 &&
            p.doseOverride.length <= 60 && p.quantityOverride.length <= 40 &&
            validTime(p.minute, p.weekdays, optional = true) && (!p.remind || p.minute != NO_TIME) &&
            p.fromDay in minDay..maxDay && (p.untilDay == null || p.untilDay in p.fromDay..maxDay))
    }
    val current = data.plans.filter { it.untilDay == null }.groupBy(Plan::preparationId)
    data.preparations.forEach { p ->
        require(current[p.id]?.all { it.archived == !p.active } == true)
    }
    data.plans.groupBy(Plan::slotId).values.forEach { versions ->
        require(versions.map(Plan::preparationId).toSet().size == 1)
        require(versions.count { it.untilDay == null } <= 1)
        require(versions.filter { it.fromDay != it.untilDay && !it.archived }
            .sortedBy(Plan::fromDay).zipWithNext().all { (older, newer) ->
                older.untilDay?.let { it <= newer.fromDay } == true
            })
    }
    require(data.intakes.map { it.slotId to it.day }.toSet().size == data.intakes.size)
    data.intakes.forEach { intake ->
        val plan = requireNotNull(plans[intake.planId])
        require(plan.slotId == intake.slotId && !plan.archived && intake.day in plan.fromDay..maxDay)
    }
}
