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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

        Alarms(context, reminders).setReminder(true, LocalTime.of(18, 30), now)
        assertEquals(listOf(now.withHour(18).withMinute(30).toInstant().toEpochMilli(), midnight), alarms())

        Alarms(context, reminders).setReminder(false, LocalTime.of(18, 30), now)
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

    @Test
    fun `a reminder that was missed comes at once, and only once`() {
        val reminders = ReminderStore(context)
        val alarms = Alarms(context, reminders)
        fun at(time: ZonedDateTime) = time.toInstant().toEpochMilli()
        fun next(time: ZonedDateTime) = alarms.schedule(time).let { alarms().first() }
        val nine = now.withHour(9)

        alarms.setReminder(true, LocalTime.of(9, 0), now)
        assertEquals("turned on at 10, so from tomorrow", at(nine.plusDays(1)), alarms().last())
        assertFalse(alarms.takeReminder(now))

        val late = nine.plusDays(1).plusMinutes(20)
        assertEquals("the phone was off, or the app started before the alarm came", at(late), next(late))
        assertTrue(alarms.takeReminder(late))
        assertFalse("a second alarm", alarms.takeReminder(late))
        assertEquals(at(nine.plusDays(2)), alarms.schedule(late).let { alarms().last() })

        val days = nine.plusDays(6).minusHours(2)
        assertEquals("off for days", at(days), next(days))
        assertTrue(alarms.takeReminder(days))
        assertTrue("and that day's own", alarms.takeReminder(days.plusHours(2)))

        alarms.setReminder(false, LocalTime.of(9, 0), days)
        assertFalse(alarms.takeReminder(days.plusDays(1).plusHours(2)))
    }

    @Test
    fun `a reminder of version 0_0_1 is kept from being missed too`() {
        val reminders = ReminderStore(context)
        val alarms = Alarms(context, reminders)
        reminders.isOn = true
        reminders.time = LocalTime.of(9, 0)
        alarms.schedule(now.withHour(8))
        assertEquals("not at once", now.withHour(9).toInstant().toEpochMilli(), alarms().first())
        val late = now.withHour(9).plusMinutes(20)
        alarms.schedule(late)
        assertEquals("the app started before the alarm came", late.toInstant().toEpochMilli(), alarms().first())
        assertTrue(alarms.takeReminder(late))
    }

    @Test
    fun `blocked notifications are seen`() {
        val manager = context.getSystemService(NotificationManager::class.java)
        assertTrue(Notifications.areAllowed(context))
        shadowOf(manager).setNotificationsEnabled(false)
        assertFalse(Notifications.areAllowed(context))
    }

    @Test
    fun `the notification names what runs long only if it was asked to`() {
        val oven = Item(1, "Clean the oven", created = today, resets = listOf(33L, 61L, 89L).map(today::minusDays))
        Notifications.showDue(context, listOf(oven), today)
        assertEquals(0, notifications().size)

        val asked = oven.copy(remindsWhenLong = true)
        Notifications.showDue(context, listOf(asked), today)
        assertEquals("5 days longer than usual", notifications().single().extras.getString(Notification.EXTRA_TEXT))

        Notifications.showDue(context, listOf(asked, Item(2, "Dentist", due = today, created = today)), today)
        assertEquals("2 to do again", notifications().single().extras.getString(Notification.EXTRA_TITLE))
        assertEquals("Dentist, Clean the oven", notifications().single().extras.getString(Notification.EXTRA_TEXT))
    }
}
