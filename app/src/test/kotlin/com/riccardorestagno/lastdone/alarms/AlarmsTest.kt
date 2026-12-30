package com.riccardorestagno.lastdone.alarms

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.riccardorestagno.lastdone.context
import com.riccardorestagno.lastdone.domain.Item
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class AlarmsTest {
    private val now = ZonedDateTime.of(2026, 12, 30, 10, 0, 0, 0, ZoneId.of("America/Toronto"))
    private val today = now.toLocalDate()

    private fun alarms() = shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms.map { it.triggerAtMs }.sorted()

    private fun notifications(): List<Notification> =
        shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications

    @Test
    fun `a time that has passed today is tomorrow's`() {
        assertEquals(now.plusHours(1), now.nextTimeAt(LocalTime.of(11, 0)))
        assertEquals(now.plusHours(23), now.nextTimeAt(LocalTime.of(9, 0)))
        assertEquals(now.plusDays(1), now.nextTimeAt(LocalTime.of(10, 0)))
    }

    @Test
    fun `reminders are off until they are turned on`() {
        val reminders = ReminderStore(context)
        val midnight = ZonedDateTime.of(2026, 12, 31, 0, 0, 0, 0, now.zone).toInstant().toEpochMilli()

        Alarms(context, reminders).schedule(now)
        assertEquals(listOf(midnight), alarms())

        reminders.isOn = true
        reminders.time = LocalTime.of(18, 30)
        Alarms(context, reminders).schedule(now)
        assertEquals(listOf(now.withHour(18).withMinute(30).toInstant().toEpochMilli(), midnight), alarms())

        reminders.isOn = false
        Alarms(context, reminders).schedule(now)
        assertEquals(listOf(midnight), alarms())
    }

    @Test
    fun `one notification names what is due, and only that`() {
        val tracked = Item(1, "Haircut", created = today)
        fun due(id: Long, name: String, day: LocalDate) = Item(id, name, due = day, created = today)

        Notifications.showDue(context, listOf(tracked, due(2, "Dentist", today.plusDays(1))), today)
        assertEquals(0, notifications().size)

        Notifications.showDue(context, listOf(tracked, due(2, "Dentist", today)), today)
        assertEquals("Dentist", notifications().single().extras.getString(Notification.EXTRA_TITLE))

        Notifications.showDue(context, listOf(tracked, due(2, "Dentist", today), due(3, "Water plant", today.minusDays(2))), today)
        assertEquals("2 due", notifications().single().extras.getString(Notification.EXTRA_TITLE))
        assertEquals("Water plant, Dentist", notifications().single().extras.getString(Notification.EXTRA_TEXT))
    }
}
