package com.riccardorestagno.lastdone.alarms

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import com.riccardorestagno.lastdone.app
import com.riccardorestagno.lastdone.runInBackground
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/** Whether to send a daily notification of what is due, and when. */
class ReminderStore(context: Context) {
    private val saved = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)

    var isOn: Boolean
        get() = saved.getBoolean("on", false)
        set(value) = saved.edit { putBoolean("on", value) }

    var time: LocalTime
        get() = LocalTime.ofSecondOfDay(saved.getInt("time", LocalTime.of(9, 0).toSecondOfDay()).toLong())
        set(value) = saved.edit { putInt("time", value.toSecondOfDay()) }

    /** The day of the last reminder, or null before the first one. */
    var lastDay: LocalDate?
        get() = if (saved.contains("last-day")) LocalDate.ofEpochDay(saved.getLong("last-day", 0)) else null
        set(value) = saved.edit { if (value == null) remove("last-day") else putLong("last-day", value.toEpochDay()) }
}

/** The two things that happen by the clock: the widgets move on at midnight, and the reminder is sent. */
class Alarms(private val context: Context, private val reminders: ReminderStore) {
    private val manager = context.getSystemService(AlarmManager::class.java)

    /** Sets both for their next time. The phone forgets them when it restarts or the app is updated. */
    fun schedule(now: ZonedDateTime = ZonedDateTime.now()) {
        // Nobody sees the widget while the phone sleeps, so this one doesn't wake it.
        manager.set(AlarmManager.RTC, now.nextTimeAt(LocalTime.MIDNIGHT).toMillis(), pending(AlarmReceiver.NEW_DAY))
        val reminder = pending(AlarmReceiver.REMIND)
        if (reminders.isOn) {
            // Turned on by version 0.0.1, which didn't keep the day
            if (reminders.lastDay == null) reminders.lastDay = now.dayOfLast(reminders.time)
            // The phone was off at the time, or the app starts before Android has sent it, which can take an hour.
            val isMissed = reminders.lastDay?.isBefore(now.dayOfLast(reminders.time)) == true
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, (if (isMissed) now else now.nextTimeAt(reminders.time)).toMillis(), reminder)
        } else {
            manager.cancel(reminder)
        }
    }

    /** Turns the reminder on or off. When its time has passed today, the first one comes tomorrow. */
    fun setReminder(isOn: Boolean, time: LocalTime, now: ZonedDateTime = ZonedDateTime.now()) {
        reminders.isOn = isOn
        reminders.time = time
        reminders.lastDay = now.dayOfLast(time)
        schedule(now)
    }

    /** Whether to send the reminder now. True once a day, however many alarms arrive. */
    fun takeReminder(now: ZonedDateTime = ZonedDateTime.now()): Boolean {
        val day = now.dayOfLast(reminders.time)
        if (!reminders.isOn || reminders.lastDay == day) return false
        reminders.lastDay = day
        return true
    }

    private fun pending(action: String): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, AlarmReceiver::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun ZonedDateTime.toMillis() = toInstant().toEpochMilli()
}

fun ZonedDateTime.nextTimeAt(time: LocalTime): ZonedDateTime {
    val today = with(time)
    return if (today.isAfter(this)) today else plusDays(1).with(time)
}

/** The day on which it was last this time. */
private fun ZonedDateTime.dayOfLast(time: LocalTime): LocalDate =
    if (toLocalTime().isBefore(time)) toLocalDate().minusDays(1) else toLocalDate()

class AlarmReceiver : BroadcastReceiver() {
    /** Beside the two alarms, the phone sends this a restart, an update of the app and a change of its clock. */
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.app
        val isReminder = intent.action == REMIND && app.alarms.takeReminder()
        runInBackground(context) {
            if (isReminder) Notifications.showDue(context, app.store.all(), LocalDate.now())
            app.widgets.refresh()
            app.alarms.schedule()
        }
    }

    companion object {
        const val NEW_DAY = "com.riccardorestagno.lastdone.NEW_DAY"
        const val REMIND = "com.riccardorestagno.lastdone.REMIND"
    }
}
