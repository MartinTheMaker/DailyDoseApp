package de.dailydose.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.dailydose.DailyDoseApp
import de.dailydose.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime

class DoseViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as DailyDoseApp
    private val repo = app.repository
    private val preferences = Preferences(application)
    private val queue = Channel<String>(Channel.BUFFERED)
    val messages = queue.receiveAsFlow()
    val snapshots = repo.snapshots.retryWhen { _, attempt ->
        if (attempt == 0L) queue.send("Die Daten konnten nicht geladen werden. DailyDose versucht es erneut.")
        delay(2_000)
        true
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val settings = preferences.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val today = MutableStateFlow(LocalDate.now())
    val canNotify = MutableStateFlow(app.scheduler.canNotify())
    val exactAllowed = MutableStateFlow(app.scheduler.exactAllowed())
    val showToday = MutableStateFlow(false)
    val busy = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            while (true) {
                val now = ZonedDateTime.now()
                today.value = now.toLocalDate()
                val midnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
                delay(Duration.between(now, midnight).toMillis().coerceIn(100, 15_000))
            }
        }
    }

    fun onResume() {
        today.value = LocalDate.now()
        canNotify.value = app.scheduler.canNotify()
        exactAllowed.value = app.scheduler.exactAllowed()
        perform { withContext(Dispatchers.IO) { app.scheduler.refresh(keepPending = true) } }
    }

    fun document(item: ChecklistItem, date: LocalDate, taken: Boolean) = perform {
        if (!repo.document(item.plan.id, date, taken, LocalDate.now())) {
            queue.send("Der Einnahmeplan hat sich geändert. Bitte prüfe die Liste.")
        }
    }

    fun save(p: Preparation, slots: List<Slot>, onDone: () -> Unit) = change(onDone) {
        repo.save(p, slots, LocalDate.now())
    }

    fun archive(id: String, archive: Boolean) = change {
        repo.setArchived(id, archive, LocalDate.now())
    }

    fun saveReminder(r: Reminder, onDone: () -> Unit = {}) = change(onDone) { repo.save(r) }
    fun setPlanReminder(preparation: String, slot: String, enabled: Boolean) = change {
        repo.setPlanReminder(preparation, slot, enabled, LocalDate.now())
    }
    fun removeReminder(id: String, onDone: () -> Unit) = change(onDone) { repo.deleteReminder(id) }
    fun appearance(value: Appearance) = perform { preferences.appearance(value) }
    fun finishIntro() = perform { preferences.finishIntro() }
    fun testNotification() = perform {
        queue.send(if (app.scheduler.sendTest()) "Testbenachrichtigung gesendet."
            else "Bitte aktiviere Benachrichtigungen für DailyDose.")
    }

    fun export(uri: Uri) = exclusive {
        withContext(Dispatchers.IO) {
            val bytes = repo.export().toByteArray(Charsets.UTF_8)
            requireNotNull(app.contentResolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
        }
        queue.send("Sicherung exportiert.")
    }

    fun import(uri: Uri) = change(
        onDone = { queue.trySend("Sicherung importiert.") },
        clearNotifications = true
    ) {
        withContext(Dispatchers.IO) {
            val snapshot = requireNotNull(app.contentResolver.openInputStream(uri)).use(repo::readBackup)
            repo.replace(snapshot)
        }
    }

    fun deleteAll() = change(
        onDone = { queue.trySend("Alle Präparate, Einnahmen und Erinnerungen wurden gelöscht.") },
        clearNotifications = true
    ) { repo.replace(Snapshot.Empty) }

    private fun change(onDone: () -> Unit = {}, clearNotifications: Boolean = false, work: suspend () -> Unit) =
        exclusive {
            work()
            onDone()
            withContext(Dispatchers.IO) { app.scheduler.refresh(clearNotifications = clearNotifications) }
        }

    private fun exclusive(work: suspend () -> Unit) {
        if (busy.value) return
        busy.value = true
        perform {
            try {
                work()
            } finally {
                busy.value = false
            }
        }
    }

    private fun perform(work: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                work()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("DailyDose", "Operation failed (${e.javaClass.simpleName})")
                queue.send("Vorgang fehlgeschlagen. Bitte prüfe die Eingaben oder die Sicherungsdatei und versuche es erneut.")
            }
        }
    }
}
