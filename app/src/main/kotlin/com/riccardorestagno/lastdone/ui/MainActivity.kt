package com.riccardorestagno.lastdone.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.riccardorestagno.lastdone.alarms.nextTimeAt
import com.riccardorestagno.lastdone.app
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var route by mutableStateOf(LIST)
    private var today by mutableStateOf(LocalDate.now())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        route = savedInstanceState?.getString(ROUTE) ?: intent.route() ?: LIST
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.RESUMED) { keepToday() } }
        setContent {
            AppTheme {
                val items by app.store.items.collectAsState(initial = null)
                val update by app.updates.ready.collectAsState()
                val allowUpdates = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                    if (app.updates.mayInstall()) installUpdate()
                }
                BackHandler(enabled = route != LIST) { route = LIST }
                val installing = update?.takeIf { it.isInstalling }
                // The update closes the app, so nobody should be typing by then.
                if (installing != null) InstallingScreen(installing) else when (route) {
                    LIST -> ListScreen(
                        items = items,
                        today = today,
                        onOpen = { route = "$ITEM$it" },
                        onAdd = { route = NEW },
                        onSettings = { route = SETTINGS },
                        onDone = { id, isDone -> app.scope.launch { app.store.setDone(id, isDone, today) } },
                        update = update,
                        onUpdate = {
                            if (app.updates.mayInstall()) installUpdate()
                            else allowUpdates.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:$packageName".toUri()))
                        },
                    )
                    SETTINGS -> SettingsScreen(items = items.orEmpty(), today = today, onBack = { route = LIST })
                    // The key gives each item its own fields when the widget opens one while another is open.
                    else -> key(route) {
                        ItemRoute(id = route.removePrefix(ITEM).toLongOrNull(), items = items, today = today, onBack = { route = LIST })
                    }
                }
            }
        }
    }

    private fun installUpdate() {
        app.scope.launch { app.updates.install(isAsked = true) }
    }

    override fun onStart() {
        super.onStart()
        app.updates.onOpen()
        app.scope.launch { app.updates.look() }
    }

    /** An update closes the app, so it waits until someone leaves. Other pages can have something half done. */
    override fun onStop() {
        super.onStop()
        app.updates.onLeave()
        if (route == LIST && !isChangingConfigurations) app.scope.launch { app.updates.install(isAsked = false) }
    }

    /** The app can stay on the screen past midnight, or while the phone changes to another time zone. */
    private suspend fun keepToday() {
        while (true) {
            today = LocalDate.now()
            val now = ZonedDateTime.now()
            delay(Duration.between(now, now.nextTimeAt(LocalTime.MIDNIGHT)).toMillis().coerceIn(1, 60_000))
        }
    }

    /** The app's icon has no page in it: it comes back to the one that was open. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.route()?.let { route = it }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(ROUTE, route)
    }

    private fun Intent.route(): String? = data?.schemeSpecificPart

    companion object {
        private const val ROUTE = "route"
        private const val LIST = "list"
        private const val NEW = "new"
        private const val ITEM = "item/"
        private const val SETTINGS = "settings"

        /** The page is in the address, since a PendingIntent is told apart by that and not by its extras. */
        fun intent(context: Context, isNew: Boolean = false, itemId: Long? = null): Intent {
            val route = if (isNew) NEW else itemId?.let { "$ITEM$it" } ?: LIST
            return Intent(context, MainActivity::class.java).setData("last-done:$route".toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
