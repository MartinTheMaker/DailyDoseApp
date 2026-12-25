package de.dailydose.data

import androidx.room.*
import de.dailydose.domain.*
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import java.time.LocalDate

@Serializable
@Entity
data class Preparation(
    @PrimaryKey val id: String,
    val name: String,
    val category: Category,
    val dose: String,
    val unit: String,
    val quantity: String,
    val notes: String,
    val color: Int,
    val active: Boolean,
    val createdAt: Long
) {
    val amount get() = doseLabel(dose, unit, quantity)
}

@Serializable
@Entity(
    foreignKeys = [ForeignKey(entity = Preparation::class, parentColumns = ["id"],
        childColumns = ["preparationId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("preparationId"), Index("slotId"), Index("fromDay", "untilDay"),
        Index(value = ["id", "slotId"], unique = true)]
)
data class Plan(
    @PrimaryKey val id: String,
    val slotId: String,
    val preparationId: String,
    val name: String,
    val category: Category,
    val dose: String,
    val unit: String,
    val quantity: String,
    val color: Int,
    val part: DayPart,
    val minute: Int,
    val weekdays: Int,
    val remind: Boolean,
    val doseOverride: String,
    val quantityOverride: String,
    val archived: Boolean,
    val fromDay: Long,
    val untilDay: Long?
) {
    val amount get() = doseLabel(dose, unit, quantity)
    fun occurs(day: LocalDate): Boolean {
        val epoch = day.toEpochDay()
        return !archived && epoch >= fromDay && (untilDay == null || epoch < untilDay) &&
            scheduledWeekday(weekdays, day.dayOfWeek)
    }
}

@Serializable
@Entity(
    primaryKeys = ["slotId", "day"],
    foreignKeys = [ForeignKey(entity = Plan::class, parentColumns = ["id", "slotId"],
        childColumns = ["planId", "slotId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("planId", "slotId"), Index("day")]
)
data class Intake(val slotId: String, val day: Long, val planId: String, val recordedAt: Long)

@Serializable
@Entity
data class Reminder(
    @PrimaryKey val id: String,
    val title: String,
    val minute: Int,
    val weekdays: Int,
    val active: Boolean
)

@Serializable
data class Slot(
    val id: String,
    val part: DayPart = DayPart.ANY,
    val minute: Int = NO_TIME,
    val weekdays: Int = EVERY_DAY,
    val dose: String = "",
    val remind: Boolean = false,
    val quantity: String = ""
)

data class ChecklistItem(val plan: Plan, val intake: Intake?)

@Serializable
data class Snapshot(
    val version: Int,
    val preparations: List<Preparation>,
    val plans: List<Plan>,
    val intakes: List<Intake>,
    val reminders: List<Reminder>
) {
    private val plansById by lazy { plans.associateBy(Plan::id) }
    private val intakesByDay by lazy { intakes.groupBy(Intake::day) }

    fun checklist(date: LocalDate): List<ChecklistItem> {
        val logged = intakesByDay[date.toEpochDay()].orEmpty().associateBy(Intake::slotId)
        val scheduled = plans.filter { it.occurs(date) }.associateBy(Plan::slotId)
        return (scheduled.keys + logged.keys).mapNotNull { slot ->
            val intake = logged[slot]
            val plan = intake?.let { plansById[it.planId] } ?: scheduled[slot]
            plan?.let { ChecklistItem(it, intake) }
        }.sortedWith(compareBy({ it.plan.part.ordinal }, { it.plan.minute }, { it.plan.name }, { it.plan.slotId }))
    }

    fun progress(date: LocalDate): Progress = checklist(date).let { rows ->
        Progress(rows.size, rows.count { it.intake != null })
    }

    fun slots(preparationId: String): List<Slot> = plans.asSequence()
        .filter { it.preparationId == preparationId && it.untilDay == null }
        .sortedWith(compareBy({ it.part.ordinal }, { it.minute }, { it.slotId }))
        .map { Slot(it.slotId, it.part, it.minute, it.weekdays, it.doseOverride, it.remind, it.quantityOverride) }.toList()

    companion object {
        val Empty = Snapshot(1, emptyList(), emptyList(), emptyList(), emptyList())
    }
}

@Dao
interface DoseDao {
    @Query("SELECT * FROM Preparation ORDER BY name COLLATE NOCASE, id")
    suspend fun preparations(): List<Preparation>
    @Query("SELECT * FROM Plan ORDER BY fromDay, id")
    suspend fun plans(): List<Plan>
    @Query("SELECT * FROM Intake")
    suspend fun intakes(): List<Intake>
    @Query("SELECT * FROM Reminder ORDER BY minute, title")
    suspend fun reminders(): List<Reminder>

    @Transaction
    suspend fun snapshot() = Snapshot(1, preparations(), plans(), intakes(), reminders())

    @Query("SELECT * FROM Preparation WHERE id = :id")
    suspend fun preparation(id: String): Preparation?
    @Query("SELECT * FROM Plan WHERE id = :id")
    suspend fun plan(id: String): Plan?

    @Upsert suspend fun savePreparation(preparation: Preparation)
    @Insert suspend fun insertPlans(plans: List<Plan>)
    @Insert suspend fun insertPreparations(preparations: List<Preparation>)
    @Insert suspend fun insertIntakes(intakes: List<Intake>)
    @Insert suspend fun insertReminders(reminders: List<Reminder>)
    @Upsert suspend fun saveReminder(reminder: Reminder)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun mark(intake: Intake): Long

    @Query("UPDATE Plan SET untilDay = max(fromDay, :day) WHERE preparationId = :id AND (untilDay IS NULL OR untilDay > :day)")
    suspend fun closePlans(id: String, day: Long)
    @Query("DELETE FROM Plan WHERE preparationId = :id AND untilDay = fromDay AND NOT EXISTS (SELECT 1 FROM Intake WHERE Intake.planId = Plan.id)")
    suspend fun pruneUnusedVersions(id: String)
    @Query("DELETE FROM Intake WHERE slotId = :slot AND day = :day AND planId = :planId")
    suspend fun unmark(slot: String, day: Long, planId: String)
    @Query("DELETE FROM Reminder WHERE id = :id")
    suspend fun deleteReminder(id: String)
    @Query("DELETE FROM Reminder")
    suspend fun clearReminders()
    @Query("DELETE FROM Preparation")
    suspend fun clearPreparations()
}

@Database(entities = [Preparation::class, Plan::class, Intake::class, Reminder::class],
    version = 1, exportSchema = true)
abstract class DoseDatabase : RoomDatabase() {
    abstract fun dao(): DoseDao
}
