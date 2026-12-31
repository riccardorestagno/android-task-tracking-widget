package com.riccardorestagno.lastdone.alarms

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import com.riccardorestagno.lastdone.R
import com.riccardorestagno.lastdone.domain.Item
import com.riccardorestagno.lastdone.domain.dueWords
import com.riccardorestagno.lastdone.domain.inOrder
import com.riccardorestagno.lastdone.domain.isToRemind
import com.riccardorestagno.lastdone.domain.longWords
import com.riccardorestagno.lastdone.ui.MainActivity
import java.time.LocalDate

object Notifications {
    private const val CHANNEL = "due"
    private const val ID = 1

    /** Whether the phone's settings let the reminder through. */
    fun areAllowed(context: Context): Boolean = context.getSystemService(NotificationManager::class.java).run {
        areNotificationsEnabled() && getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    /** One notification for everything that is due, and for what takes longer than usual if its page says so, or none. */
    fun showDue(context: Context, items: List<Item>, today: LocalDate) {
        val due = items.filter { it.isToRemind(today) }.inOrder(today)
        val manager = context.getSystemService(NotificationManager::class.java)
        if (due.isEmpty()) return manager.cancel(ID)

        manager.createNotificationChannel(NotificationChannel(CHANNEL, "What's due", NotificationManager.IMPORTANCE_DEFAULT))
        val one = due.singleOrNull()
        val lines = Notification.InboxStyle().also { style -> due.forEach { style.addLine("${it.name}: ${it.why(today).replaceFirstChar(Char::lowercase)}") } }
        val open = MainActivity.intent(context, itemId = one?.id)
        val notification = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_check)
            .setContentTitle(one?.name ?: if (due.all { it.isDue(today) }) "${due.size} due" else "${due.size} to do again")
            .setContentText(one?.why(today) ?: due.joinToString { it.name })
            .setContentIntent(PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(true)
        if (one == null) notification.setStyle(lines)
        manager.notify(ID, notification.build())
    }

    private fun Item.why(today: LocalDate): String = longWords(today) ?: "Due ${dueWords(today)}"
}
