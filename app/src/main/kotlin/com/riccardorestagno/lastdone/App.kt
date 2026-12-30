package com.riccardorestagno.lastdone

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.res.Configuration
import com.riccardorestagno.lastdone.alarms.Alarms
import com.riccardorestagno.lastdone.alarms.ReminderStore
import com.riccardorestagno.lastdone.data.AppDatabase
import com.riccardorestagno.lastdone.data.ItemStore
import com.riccardorestagno.lastdone.update.Updates
import com.riccardorestagno.lastdone.widget.LookStore
import com.riccardorestagno.lastdone.widget.Widgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Holds the one copy of everything that the screens, the widgets and the alarms share. */
class App : Application() {
    /** For writes that have to finish when the screen that started them is closed. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val store: ItemStore by lazy { ItemStore(AppDatabase.open(this)) { widgets.refresh() } }
    val looks by lazy { LookStore(this) }
    val widgets: Widgets by lazy { Widgets(this, store, looks) }
    val reminders by lazy { ReminderStore(this) }
    val alarms by lazy { Alarms(this, reminders) }

    /** Tests put one here that asks a server of their own. */
    lateinit var updates: Updates

    override fun onCreate() {
        super.onCreate()
        updates = Updates(this)
        alarms.schedule()
    }

    /** Day and night have their own wallpaper colors. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        scope.launch { widgets.refresh() }
    }
}

val Context.app: App get() = applicationContext as App

/** Keeps the process alive until the work is done, past the end of onReceive. */
fun BroadcastReceiver.runInBackground(context: Context, work: suspend () -> Unit) {
    val pending: BroadcastReceiver.PendingResult? = goAsync()
    context.app.scope.launch {
        try {
            work()
        } finally {
            pending?.finish()
        }
    }
}
