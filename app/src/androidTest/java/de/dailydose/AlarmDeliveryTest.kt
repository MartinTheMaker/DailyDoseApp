package de.dailydose

import android.Manifest
import android.app.NotificationManager
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.dailydose.data.Preparation
import de.dailydose.data.Slot
import de.dailydose.data.newId
import de.dailydose.domain.Category
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

@RunWith(AndroidJUnit4::class)
class AlarmDeliveryTest {
    @Test fun androidDeliversAlarmAndRepeatedNotificationActionIsIdempotent() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        assumeTrue(InstrumentationRegistry.getArguments().getString("alarmIntegration") == "true")
        val app = instrumentation.targetContext.applicationContext as DailyDoseApp
        assertTrue("Enable exact alarms for the test package before running.", app.scheduler.exactAllowed())
        if (Build.VERSION.SDK_INT >= 33) {
            instrumentation.uiAutomation.grantRuntimePermission(app.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        assertTrue(app.scheduler.canNotify())
        val notifications = app.getSystemService(NotificationManager::class.java)
        val schedule = ZonedDateTime.now().plusSeconds(12).truncatedTo(ChronoUnit.MINUTES).plusMinutes(1)
        assumeTrue(schedule.toLocalDate() == LocalDate.now())
        val slot = Slot(newId(), minute = schedule.hour * 60 + schedule.minute, remind = true)
        val preparation = Preparation(newId(), "Alarmtest", Category.SUPPLEMENT, "2", "mg",
            "", "", 0, true, System.currentTimeMillis())
        val backup = app.repository.snapshot()
        val tag = "plan-${slot.id}"
        try {
            app.repository.save(preparation, listOf(slot), schedule.toLocalDate())
            app.scheduler.refresh()
            val notification = withTimeout(95_000) {
                var result = notifications.activeNotifications.firstOrNull { it.tag == tag }
                while (result == null) {
                    delay(300)
                    result = notifications.activeNotifications.firstOrNull { it.tag == tag }
                }
                result.notification
            }
            assertTrue(notification.extras.getCharSequence("android.text").toString().contains("Alarmtest"))
            val action = notification.actions.single().actionIntent
            action.send()
            action.send()
            withTimeout(8_000) {
                while (app.repository.snapshot().intakes.count { it.slotId == slot.id } != 1) delay(100)
            }
            assertEquals(1, app.repository.snapshot().intakes.count { it.slotId == slot.id })
        } finally {
            app.repository.replace(backup)
            app.scheduler.refresh()
            notifications.cancel(tag, 1)
        }
    }
}
