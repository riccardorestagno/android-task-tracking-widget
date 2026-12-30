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
import com.riccardorestagno.lastdone.ui.MainActivity
import java.time.LocalDate

object Notifications {
    private const val CHANNEL = "due"
    private const val ID = 1

    /** Whether the phone's settings let the reminder through. */
    fun areAllowed(context: Context): Boolean = context.getSystemService(NotificationManager::class.java).run {
        areNotificationsEnabled() && getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    /** One notification for everything that is due, or none. */
    fun showDue(context: Context, items: List<Item>, today: LocalDate) {
        val due = items.filter { it.isDue(today) }.inOrder(today)
        val manager = context.getSystemService(NotificationManager::class.java)
        if (due.isEmpty()) return manager.cancel(ID)

        manager.createNotificationChannel(NotificationChannel(CHANNEL, "What's due", NotificationManager.IMPORTANCE_DEFAULT))
        val one = due.singleOrNull()
        val lines = Notification.InboxStyle().also { style -> due.forEach { style.addLine("${it.name}: due ${it.dueWords(today)}") } }
        val open = MainActivity.intent(context, itemId = one?.id)
        val notification = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_check)
            .setContentTitle(one?.name ?: "${due.size} due")
            .setContentText(one?.let { "Due ${it.dueWords(today)}" } ?: due.joinToString { it.name })
            .setContentIntent(PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(true)
        if (one == null) notification.setStyle(lines)
        manager.notify(ID, notification.build())
    }
}
