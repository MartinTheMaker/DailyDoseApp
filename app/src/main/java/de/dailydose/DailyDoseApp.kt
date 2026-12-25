package de.dailydose

import android.app.Application
import androidx.room.Room
import de.dailydose.data.DoseDatabase
import de.dailydose.data.DoseRepository
import de.dailydose.reminders.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class DailyDoseApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val database by lazy {
        Room.databaseBuilder(this, DoseDatabase::class.java, "dailydose.db").build()
    }
    val repository by lazy { DoseRepository(database) }
    val scheduler by lazy { ReminderScheduler(this, repository) }
}
