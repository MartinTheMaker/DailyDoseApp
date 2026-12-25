package de.dailydose.reminders

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.edit
import androidx.core.net.toUri
import de.dailydose.DailyDoseApp
import de.dailydose.MainActivity
import de.dailydose.R
import de.dailydose.data.DoseRepository
import de.dailydose.data.Plan
import de.dailydose.data.Snapshot
import de.dailydose.data.newId
import de.dailydose.domain.nextOccurrence
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private const val FIRE = "de.dailydose.FIRE"
private const val MARK = "de.dailydose.MARK"
private const val EXACT_ALARM_CHANGED = "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"
private const val CHANNEL = "intake_reminders"
private const val TOKEN = "token"
private const val AT = "at"
private val MAX_DELAY: Duration = Duration.ofHours(2)

private data class Event(val id: String, val title: String, val time: Instant, val plan: Plan? = null)

// Save the dispatch token before returning control to Android so a new process can accept the next alarm.
@SuppressLint("ApplySharedPref")
class ReminderScheduler(private val context: Context, private val repository: DoseRepository) {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val previous = context.getSharedPreferences("alarm_dispatch", Context.MODE_PRIVATE)
    private val deliveries = context.getSharedPreferences("alarm_delivery_days", Context.MODE_PRIVATE)
    private val lock = Mutex()

    init {
        notifications.createNotificationChannel(NotificationChannel(CHANNEL, "Einnahmeerinnerungen",
            NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Allgemeine und präparatbezogene Einnahmeerinnerungen"
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        })
    }

    fun exactAllowed(): Boolean = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()

    fun canNotify(): Boolean = (Build.VERSION.SDK_INT < 33 ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
        notifications.areNotificationsEnabled() &&
        notifications.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE

    fun sendTest(): Boolean = post("test", "Testbenachrichtigung", "DailyDose-Erinnerungen sind aktiviert.")

    suspend fun refresh(keepPending: Boolean = false, clearNotifications: Boolean = false) = lock.withLock {
        if (clearNotifications) {
            notifications.cancelAll()
            deliveries.edit { clear() }
        }
        val now = Instant.now()
        val zone = ZoneId.systemDefault()
        val snapshot = repository.snapshot()
        val pending = previous.getLong(AT, 0)
        // Preserve a pending, delayed alarm when returning from Android settings.
        val after = if (keepPending && pending > 0 &&
            Instant.ofEpochMilli(pending) <= now && Instant.ofEpochMilli(pending) >= now.minus(MAX_DELAY)) {
            Instant.ofEpochMilli(pending - 1)
        } else now
        schedule(events(snapshot, after, zone).minOfOrNull(Event::time), now)
    }

    private fun events(snapshot: Snapshot, after: Instant, zone: ZoneId): List<Event> = buildList {
        snapshot.reminders.filter { it.active }.forEach { r ->
            nextOccurrence(r.minute, r.weekdays, after, zone)?.let { add(Event(r.id, r.title, it)) }
        }
        snapshot.plans.filter { it.remind && !it.archived && it.untilDay == null }.forEach { p ->
            val start = LocalDate.ofEpochDay(p.fromDay).atStartOfDay(zone).toInstant().minusMillis(1)
            nextOccurrence(p.minute, p.weekdays, maxOf(after, start), zone)?.let {
                add(Event(p.slotId, p.name, it, p))
            }
        }
    }

    private fun alarmIntent(code: Int, flags: Int, token: String? = null): PendingIntent? =
        PendingIntent.getBroadcast(context, code, Intent(context, AlarmReceiver::class.java)
            .setAction(FIRE).putExtra(TOKEN, token), PendingIntent.FLAG_IMMUTABLE or flags)

    private fun schedule(next: Instant?, now: Instant) {
        val exact = exactAllowed()
        if (next != null && previous.getLong(AT, 0) == next.toEpochMilli() &&
            previous.getBoolean("exact", false) == exact && alarmIntent(2, PendingIntent.FLAG_NO_CREATE) != null) return
        for (code in 1..2) {
            alarmIntent(code, PendingIntent.FLAG_NO_CREATE)?.let {
                alarms.cancel(it)
                it.cancel()
            }
        }
        if (next == null) {
            previous.edit(commit = true) { clear() }
            return
        }
        val token = newId()
        val at = next.toEpochMilli()
        val trigger = maxOf(at, now.toEpochMilli() + 500)
        var exactScheduled = exact
        if (exactScheduled) {
            try {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger,
                    requireNotNull(alarmIntent(1, PendingIntent.FLAG_UPDATE_CURRENT, token)))
            } catch (_: SecurityException) {
                exactScheduled = false
            }
        }
        val fallback = if (exactScheduled) trigger + Duration.ofMinutes(10).toMillis() else trigger
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, fallback,
            requireNotNull(alarmIntent(2, PendingIntent.FLAG_UPDATE_CURRENT, token)))
        previous.edit(commit = true) {
            putLong(AT, at)
            putString(TOKEN, token)
            putBoolean("exact", exactScheduled)
        }
    }

    @Suppress("MissingPermission")
    private fun post(key: String, title: String, body: String, plan: Plan? = null, day: LocalDate? = null): Boolean {
        if (!canNotify()) return false
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java)
            .setData("dailydose://heute/${plan?.slotId.orEmpty()}".toUri())
            .putExtra("showToday", true).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val builder = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification).setContentTitle(title).setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body)).setAutoCancel(true)
            .setContentIntent(open).setVisibility(Notification.VISIBILITY_PRIVATE).setLocalOnly(true)
            .setPublicVersion(Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("DailyDose").setContentText("Einnahmeerinnerung").build())
        if (plan != null && day != null) {
            val mark = PendingIntent.getBroadcast(context, 0,
                Intent(context, AlarmReceiver::class.java).setAction(MARK)
                    .setData("dailydose://mark/${plan.id}/$day".toUri())
                    .putExtra("plan", plan.id).putExtra("day", day.toEpochDay()).putExtra("key", key),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            builder.addAction(Notification.Action.Builder(
                android.graphics.drawable.Icon.createWithResource(context, R.drawable.ic_notification),
                "Als eingenommen markieren", mark).build())
        }
        return try {
            notifications.notify(key, 1, builder.build())
            true
        } catch (_: SecurityException) {
            false
        }
    }

    suspend fun handle(action: String, intent: Intent) {
        when (action) {
            FIRE -> fire(intent.getStringExtra(TOKEN))
            MARK -> {
                val date = intent.getLongExtra("day", Long.MIN_VALUE)
                val today = LocalDate.now()
                val plan = intent.getStringExtra("plan")
                if (plan != null && date == today.toEpochDay()) repository.document(plan, today, true, today)
                intent.getStringExtra("key")?.let { notifications.cancel(it, 1) }
            }
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
            EXACT_ALARM_CHANGED -> {
                lock.withLock {
                    if (action != EXACT_ALARM_CHANGED) {
                        previous.edit(commit = true) { clear() }
                    }
                }
                refresh(keepPending = action == EXACT_ALARM_CHANGED)
            }
        }
    }

    private suspend fun fire(token: String?) = lock.withLock {
        if (token == null || token != previous.getString(TOKEN, null)) return@withLock
        val at = Instant.ofEpochMilli(previous.getLong(AT, 0))
        val now = Instant.now()
        val zone = ZoneId.systemDefault()
        val snapshot = repository.snapshot()
        val today = now.atZone(zone).toLocalDate()
        val day = today.toEpochDay()
        val completed = snapshot.checklist(today).filter { it.intake != null }.map { it.plan.slotId }.toSet()
        if (now >= at && now <= at.plus(MAX_DELAY)) {
            deliveries.edit(commit = true) {
                deliveries.all.forEach { (key, deliveredDay) ->
                    if (deliveredDay is Long && deliveredDay < day - 8) remove(key)
                }
                events(snapshot, at.minusMillis(1), zone)
                    .filter { it.time <= now && it.time.atZone(zone).toLocalDate() == today }
                    .forEach { event ->
                        val plan = event.plan
                        val key = if (plan == null) "general-${event.id}" else "plan-${event.id}"
                        if (deliveries.getLong(key, Long.MIN_VALUE) != day) {
                            val posted = if (plan == null) {
                                post(key, event.title, "Öffne deine Tagesübersicht in DailyDose.")
                            } else if (event.id !in completed && plan.occurs(today)) {
                                post(key, "DailyDose", "Zeit für ${plan.name} · ${plan.amount}", plan, today)
                            } else false
                            if (posted) putLong(key, day)
                        }
                    }
            }
        }
        schedule(events(snapshot, now, zone).minOfOrNull(Event::time), now)
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val result = goAsync()
        val app = context.applicationContext as DailyDoseApp
        app.scope.launch {
            try {
                app.scheduler.handle(action, intent)
            } catch (e: Exception) {
                Log.e("DailyDoseAlarm", "Reminder dispatch failed", e)
            } finally {
                result.finish()
            }
        }
    }
}
