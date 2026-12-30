package com.riccardorestagno.lastdone.ui

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.riccardorestagno.lastdone.app
import com.riccardorestagno.lastdone.domain.Item
import com.riccardorestagno.lastdone.domain.Repeat
import com.riccardorestagno.lastdone.domain.RepeatUnit
import com.riccardorestagno.lastdone.widget.WidgetLook
import com.riccardorestagno.lastdone.widget.WidgetViews
import java.time.LocalDate
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/** Changes how one widget looks, with the widget itself as the preview, over the phone's own wallpaper. */
class LookActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        setResult(RESULT_CANCELED, result)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return finish()

        enableEdgeToEdge()
        setContent {
            AppTheme {
                val items by app.store.items.collectAsState(initial = emptyList())
                var saved by rememberSaveable { mutableStateOf(Json.encodeToString(app.looks[id])) }
                LookScreen(
                    look = Json.decodeFromString(saved),
                    items = items.ifEmpty { EXAMPLES },
                    onChange = { saved = Json.encodeToString(it) },
                    onCancel = ::finish,
                    onSave = {
                        app.looks[id] = Json.decodeFromString(saved)
                        app.scope.launch { app.widgets.refresh(intArrayOf(id)) }
                        setResult(RESULT_OK, result)
                        finish()
                    },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        app.updates.onOpen()
    }

    override fun onStop() {
        super.onStop()
        app.updates.onLeave()
    }

    companion object {
        fun intent(context: Context, widgetId: Int): Intent =
            Intent(context, LookActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)

        private val today = LocalDate.now()

        /** What the preview shows as long as there are no items. */
        private val EXAMPLES = listOf(
            Item(1, "Water plant", repeat = Repeat(1, RepeatUnit.WEEK), created = today, resets = listOf(today.minusDays(8))),
            Item(2, "Haircut", repeat = Repeat(1, RepeatUnit.MONTH), created = today, resets = listOf(today.minusDays(20))),
            Item(3, "Call a friend", created = today, resets = listOf(today.minusDays(12))),
        )
    }
}

@Composable
fun LookScreen(look: WidgetLook, items: List<Item>, onChange: (WidgetLook) -> Unit, onCancel: () -> Unit, onSave: () -> Unit) =
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(0.4f).statusBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp)) { WidgetPreview(look, items) }
        Surface(Modifier.weight(0.6f), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
            LookControls(look, onChange, onCancel, onSave)
        }
    }

@Composable
private fun WidgetPreview(look: WidgetLook, items: List<Item>) = AndroidView(
    factory = { context ->
        // On Android 12 the host crashes without it when it has to fall back to its own error text.
        val provider = AppWidgetManager.getInstance(context).getInstalledProvidersForPackage(context.packageName, null).firstOrNull()
        AppWidgetHostView(context).apply { setAppWidget(0, provider) }
    },
    modifier = Modifier.fillMaxSize().testTag("preview").clearAndSetSemantics { contentDescription = "Preview" },
    update = { view -> view.updateAppWidget(WidgetViews(view.context, look, size = null).build(items, LocalDate.now())) },
)
