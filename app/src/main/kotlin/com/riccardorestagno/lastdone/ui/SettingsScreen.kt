package com.riccardorestagno.lastdone.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.riccardorestagno.lastdone.alarms.Notifications
import com.riccardorestagno.lastdone.app
import com.riccardorestagno.lastdone.data.Backup
import com.riccardorestagno.lastdone.data.BackupException
import com.riccardorestagno.lastdone.domain.Item
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(items: List<Item>, today: LocalDate, onBack: () -> Unit) {
    val snackbar = remember { SnackbarHostState() }
    Page("Settings", onBack, snackbar) { room ->
        Column(Modifier.fillMaxSize().padding(room).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            WidgetSection(snackbar)
            ReminderSection(snackbar)
            BackupSection(items, today, snackbar)
            UpdateSection()
        }
    }
}

@Composable
private fun WidgetSection(snackbar: SnackbarHostState) {
    val context = LocalContext.current
    val widgets = context.app.widgets
    val scope = rememberCoroutineScope()
    var ids by remember { mutableStateOf(widgets.ids().toList()) }
    // A widget is added and removed on the Home screen, so look again on the way back.
    LifecycleResumeEffect(Unit) {
        ids = widgets.ids().toList()
        onPauseOrDispose {}
    }
    fun add(isFullPage: Boolean) {
        if (!widgets.add(isFullPage)) scope.launch { snackbar.showSnackbar("Touch and hold the Home screen, then tap Widgets.") }
    }

    SectionTitle("Widgets")
    ids.forEachIndexed { index, id ->
        val size = widgets.size(id)?.let { "${it.width} × ${it.height} dp" }.orEmpty()
        LinkLine(if (ids.size == 1) "Change the look" else "Change the look of widget ${index + 1}", size) {
            context.startActivity(LookActivity.intent(context, id))
        }
    }
    Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
        Button({ add(isFullPage = true) }) { Text("Add a full page") }
        OutlinedButton({ add(isFullPage = false) }) { Text("Add a smaller one") }
    }
    SoftText("Touch and hold a widget to resize it, up to the whole page.", Modifier.padding(top = 8.dp))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderSection(snackbar: SnackbarHostState) {
    val context = LocalContext.current
    val app = context.app
    val scope = rememberCoroutineScope()
    var isOn by remember { mutableStateOf(app.reminders.isOn) }
    var time by remember { mutableStateOf(app.reminders.time) }
    var isPicking by remember { mutableStateOf(false) }
    // They can be blocked in the phone's settings at any time, so look again on the way back.
    var isAllowed by remember { mutableStateOf(Notifications.areAllowed(context)) }
    LifecycleResumeEffect(Unit) {
        isAllowed = Notifications.areAllowed(context)
        onPauseOrDispose {}
    }

    fun save(newIsOn: Boolean, newTime: LocalTime) {
        isOn = newIsOn
        time = newTime
        app.alarms.setReminder(newIsOn, newTime)
    }

    fun turnOnIfAllowed() {
        isAllowed = Notifications.areAllowed(context)
        if (isAllowed) save(true, time)
        else scope.launch { snackbar.showSnackbar("Allow notifications for Last Time in the phone's settings first.") }
    }

    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { turnOnIfAllowed() }

    SectionTitle("Reminders")
    SwitchLine(
        "Tell me what's due",
        isOn && isAllowed,
        {
            when {
                !it -> save(false, time)
                !isAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> ask.launch(Manifest.permission.POST_NOTIFICATIONS)
                else -> turnOnIfAllowed()
            }
        },
        about = if (isOn && !isAllowed) "Notifications are blocked in the phone's settings" else "One notification a day, only when there is something to do again",
    )
    if (isOn && isAllowed) LinkLine("Time", time.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))) { isPicking = true }

    if (isPicking) {
        val picker = rememberTimePickerState(time.hour, time.minute)
        AlertDialog(
            onDismissRequest = { isPicking = false },
            text = { TimePicker(picker) },
            confirmButton = {
                TextButton({
                    save(isOn, LocalTime.of(picker.hour, picker.minute))
                    isPicking = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton({ isPicking = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun BackupSection(items: List<Item>, today: LocalDate, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun tell(message: String) = scope.launch { snackbar.showSnackbar(message) }

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { file ->
        if (file != null) scope.launch { tell(context.exportTo(file)) }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        if (file != null) scope.launch { tell(context.importFrom(file, today)) }
    }
    fun open(launch: () -> Unit) = try {
        launch()
    } catch (_: ActivityNotFoundException) {
        tell("This phone has no app to pick a file.")
    }

    SectionTitle("Backup")
    SoftText("Everything is kept on this phone. A backup file has every item with its whole history.")
    Row(Modifier.padding(vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
        Button({ open { export.launch("last-time-$today.json") } }, enabled = items.isNotEmpty()) { Text("Export") }
        // Some file apps don't know what a .json file is and would show it greyed out.
        OutlinedButton({ open { import.launch(arrayOf("*/*")) } }) { Text("Import") }
    }
    SoftText("Importing adds to what is here. Nothing is removed.")
}

@Composable
private fun UpdateSection() {
    val updates = LocalContext.current.app.updates
    var isOn by remember { mutableStateOf(updates.isOn) }

    SectionTitle("Updates")
    SwitchLine(
        "Update by itself",
        isOn,
        {
            isOn = it
            updates.isOn = it
        },
        Modifier.padding(bottom = 24.dp),
        about = "Looks on GitHub for a new version when you open the app. This is version ${updates.installed}.",
    )
    updates.refused?.let { Text("Version $it could not be installed over this one.", Modifier.padding(bottom = 24.dp)) }
}

/** Writes a backup, and returns what to tell. */
private suspend fun Context.exportTo(file: Uri): String = withContext(Dispatchers.IO) {
    try {
        val items = app.store.all()
        // "wt" also shortens a longer file that is written over.
        contentResolver.openOutputStream(file, "wt")!!.use { it.write(Backup.write(items).toByteArray()) }
        "Exported ${items.size} items"
    } catch (_: Exception) {
        // The file belongs to another app, a cloud drive for one, which can fail in any way.
        "The backup could not be written."
    }
}

private suspend fun Context.importFrom(file: Uri, today: LocalDate): String = withContext(Dispatchers.IO) {
    try {
        val backup = Backup.read(contentResolver.openInputStream(file)!!.use { it.readBytes() }.decodeToString(), today)
        app.store.merge(backup)
        "Imported ${backup.size} items"
    } catch (error: BackupException) {
        error.message!!
    } catch (_: Exception) {
        "The file could not be read."
    }
}

@Composable
private fun LinkLine(text: String, value: String, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(text, Modifier.weight(1f))
    SoftText(value)
}
