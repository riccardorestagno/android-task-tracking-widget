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
import androidx.core.content.edit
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

    /** The widget or the reminder opened this item, so Back leaves the app instead of going through the list. */
    private var isVisit = false
    private var today by mutableStateOf(LocalDate.now())

    /** The day on which the list was changed to go by time. Like on a widget, that lasts for the day. */
    private var byTimeOn by mutableStateOf<LocalDate?>(null)
    private var hasHint by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        route = savedInstanceState?.getString(ROUTE) ?: intent.route() ?: LIST
        isVisit = savedInstanceState?.getBoolean(VISIT) ?: true
        byTimeOn = savedInstanceState?.getString(BY_TIME_ON)?.let(LocalDate::parse)
        hasHint = !getPreferences(MODE_PRIVATE).getBoolean(HAS_MOVED, false)
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.RESUMED) { keepToday() } }
        setContent {
            AppTheme {
                val items by app.store.items.collectAsState(initial = null)
                val update by app.updates.ready.collectAsState()
                val allowUpdates = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                    if (app.updates.mayInstall()) installUpdate()
                }
                BackHandler(enabled = route != LIST, ::goBack)
                val installing = update?.takeIf { it.isInstalling }
                // The update closes the app, so nobody should be typing by then.
                if (installing != null) InstallingScreen(installing) else when (route) {
                    LIST -> ListScreen(
                        items = items,
                        today = today,
                        onOpen = {
                            isVisit = false
                            route = "$ITEM$it"
                        },
                        onAdd = { route = NEW },
                        onSettings = { route = SETTINGS },
                        update = update,
                        onUpdate = {
                            if (app.updates.mayInstall()) installUpdate()
                            else allowUpdates.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:$packageName".toUri()))
                        },
                        isByTime = byTimeOn == today,
                        onSort = { byTimeOn = today.takeIf { byTimeOn != today } },
                        onArrange = ::arrange,
                        hasHint = hasHint,
                    )
                    SETTINGS -> SettingsScreen(items = items.orEmpty(), today = today, onBack = ::goBack)
                    // The key gives each item its own fields when the widget opens one while another is open.
                    else -> key(route) {
                        val id = route.substringAfter('/', "").toLongOrNull()
                        if (id == null || route.startsWith(EDIT)) EditRoute(id, items, today, onBack = ::goBack)
                        else ItemRoute(id, items, today, onEdit = { route = "$EDIT$id" }, onBack = ::goBack, onGone = { route = LIST })
                    }
                }
            }
        }
    }

    private fun goBack() = when {
        route.startsWith(EDIT) -> route = ITEM + route.removePrefix(EDIT)
        route.startsWith(ITEM) && isVisit -> finish()
        else -> route = LIST
    }

    private fun arrange(ids: List<Long>) {
        app.scope.launch { app.store.arrange(ids) }
        if (hasHint) getPreferences(MODE_PRIVATE).edit { putBoolean(HAS_MOVED, true) }
        hasHint = false
    }

    private fun installUpdate() {
        app.scope.launch { app.updates.install(isAsked = true) }
    }

    override fun onStart() {
        super.onStart()
        app.updates.onOpen()
        app.scope.launch { app.updates.look() }
    }

    /** An update closes the app, so it waits until someone leaves. The pages to type in can have something half done. */
    override fun onStop() {
        super.onStop()
        app.updates.onLeave()
        if ((route == LIST || route.startsWith(ITEM)) && !isChangingConfigurations) app.scope.launch { app.updates.install(isAsked = false) }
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
        intent.route()?.let {
            isVisit = true
            route = it
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(ROUTE, route)
        outState.putBoolean(VISIT, isVisit)
        outState.putString(BY_TIME_ON, byTimeOn?.toString())
    }

    private fun Intent.route(): String? = data?.schemeSpecificPart

    companion object {
        private const val ROUTE = "route"
        private const val VISIT = "visit"
        private const val BY_TIME_ON = "by time on"
        private const val HAS_MOVED = "has moved"
        private const val LIST = "list"
        private const val NEW = "new"
        private const val ITEM = "item/"
        private const val EDIT = "edit/"
        private const val SETTINGS = "settings"

        /** The page is in the address, since a PendingIntent is told apart by that and not by its extras. */
        fun intent(context: Context, isNew: Boolean = false, itemId: Long? = null): Intent {
            val route = if (isNew) NEW else itemId?.let { "$ITEM$it" } ?: LIST
            return Intent(context, MainActivity::class.java).setData("last-done:$route".toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
