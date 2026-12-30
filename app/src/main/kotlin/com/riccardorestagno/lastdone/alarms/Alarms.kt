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
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, now.nextTimeAt(reminders.time).toMillis(), reminder)
        } else {
            manager.cancel(reminder)
        }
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

class AlarmReceiver : BroadcastReceiver() {
    /** Beside the two alarms, the phone sends this a restart, an update of the app and a change of its clock. */
    override fun onReceive(context: Context, intent: Intent) = runInBackground(context) {
        val app = context.app
        if (intent.action == REMIND && app.reminders.isOn) Notifications.showDue(context, app.store.all(), LocalDate.now())
        app.widgets.refresh()
        app.alarms.schedule()
    }

    companion object {
        const val NEW_DAY = "com.riccardorestagno.lastdone.NEW_DAY"
        const val REMIND = "com.riccardorestagno.lastdone.REMIND"
    }
}
