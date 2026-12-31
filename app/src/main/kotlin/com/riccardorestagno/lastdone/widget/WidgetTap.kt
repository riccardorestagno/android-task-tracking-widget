package com.riccardorestagno.lastdone.widget

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.riccardorestagno.lastdone.app
import com.riccardorestagno.lastdone.runInBackground
import com.riccardorestagno.lastdone.ui.MainActivity

/** The taps on a widget. */
object WidgetTap {
    private const val ITEM = "item"
    private const val WIDGET = "widget"

    fun list(context: Context): Intent = MainActivity.intent(context)

    fun newItem(context: Context): Intent = MainActivity.intent(context, isNew = true)

    /**
     * All rows of a list share one PendingIntent, which each part of a row fills in: an item whose details to
     * show in the widget, or one to open. It has to be an activity, since only an activity may open another one.
     */
    fun template(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        1,
        Intent(context, WidgetTapActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
    )

    fun item(id: Long): Intent = Intent().putExtra(ITEM, id)

    /** Shows an item's details in a widget, or with null none. */
    fun details(widgetId: Int, itemId: Long?): Intent = Intent().putExtra(WIDGET, widgetId).putExtra(ITEM, itemId ?: 0L)

    /** Changes a widget between the order of one's own and by time. */
    fun sort(context: Context, widgetId: Int): PendingIntent = PendingIntent.getBroadcast(
        context,
        widgetId,
        Intent(context, SortReceiver::class.java).putExtra(WIDGET, widgetId).addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun handle(context: Context, intent: Intent) {
        when {
            // A receiver keeps the process alive until the widget is drawn. An activity that ends at once does not.
            intent.hasExtra(WIDGET) -> context.sendBroadcast(
                Intent(context, DetailsReceiver::class.java).putExtras(intent).addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
            )
            intent.hasExtra(ITEM) -> context.startActivity(MainActivity.intent(context, itemId = intent.getLongExtra(ITEM, 0)))
        }
    }

    class DetailsReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = runInBackground(context) {
            context.app.widgets.open(intent.getIntExtra(WIDGET, 0), intent.getLongExtra(ITEM, 0).takeIf { it != 0L })
        }
    }

    class SortReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = runInBackground(context) {
            context.app.widgets.sort(intent.getIntExtra(WIDGET, 0))
        }
    }
}

/** Has no window: it passes a row's tap on and is gone. */
class WidgetTapActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WidgetTap.handle(this, intent)
        finish()
    }
}
