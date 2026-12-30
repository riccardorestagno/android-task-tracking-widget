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
import java.time.LocalDate

/** The taps on a widget. */
object WidgetTap {
    private const val ITEM = "item"
    private const val SET_DONE = "set-done"

    fun list(context: Context): Intent = MainActivity.intent(context)

    fun newItem(context: Context): Intent = MainActivity.intent(context, isNew = true)

    /**
     * All rows of a list share one PendingIntent, which each part of a row fills in: an item to open, or one to
     * mark done. It has to be an activity, since only an activity may open another one.
     */
    fun template(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        1,
        Intent(context, WidgetTapActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
    )

    fun item(id: Long): Intent = Intent().putExtra(ITEM, id)

    fun done(id: Long, isDone: Boolean): Intent = Intent().putExtra(ITEM, id).putExtra(SET_DONE, isDone)

    fun handle(context: Context, intent: Intent) {
        val id = intent.getLongExtra(ITEM, 0)
        when {
            id == 0L -> Unit
            // A receiver keeps the process alive until the write is done. An activity that ends at once does not.
            intent.hasExtra(SET_DONE) -> context.sendBroadcast(
                Intent(context, DoneReceiver::class.java).putExtras(intent).addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
            )
            else -> context.startActivity(MainActivity.intent(context, itemId = id))
        }
    }

    class DoneReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = runInBackground(context) {
            context.app.store.setDone(intent.getLongExtra(ITEM, 0), intent.getBooleanExtra(SET_DONE, true), LocalDate.now())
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
