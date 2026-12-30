package com.riccardorestagno.lastdone.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.riccardorestagno.lastdone.R
import com.riccardorestagno.lastdone.app
import com.riccardorestagno.lastdone.domain.Item
import com.riccardorestagno.lastdone.domain.Repeat
import com.riccardorestagno.lastdone.domain.RepeatUnit
import com.riccardorestagno.lastdone.domain.sinceWords
import com.riccardorestagno.lastdone.domain.span
import com.riccardorestagno.lastdone.domain.weekdayWords
import com.riccardorestagno.lastdone.domain.whenWords
import java.time.LocalDate
import kotlinx.coroutines.launch

/** Finds the item of a page and writes what the page changes. [id] is null for a new item. */
@Composable
fun ItemRoute(id: Long?, items: List<Item>?, today: LocalDate, onBack: () -> Unit) {
    val app = LocalContext.current.app
    val item = items?.find { it.id == id }
    if (id != null && item == null) {
        // Still reading, or it was deleted and an old notification or widget led here.
        LaunchedEffect(items != null) { if (items != null) onBack() }
        return
    }
    ItemScreen(
        item = item,
        today = today,
        onSave = { edit ->
            app.scope.launch { if (id == null) app.store.add(edit(Item(name = "", created = today))) else app.store.change(id, edit) }
            onBack()
        },
        onHistory = { edit -> if (id != null) app.scope.launch { app.store.change(id, edit) } },
        onDelete = {
            if (id != null) app.scope.launch { app.store.delete(id) }
            onBack()
        },
        onBack = onBack,
    )
}

/**
 * Adds or changes an item. Its name, note, repeat and due date are written by Save. Its history is written
 * at once, by itself, so that a reset on the widget meanwhile is never lost.
 */
@Composable
fun ItemScreen(
    item: Item?,
    today: LocalDate,
    onSave: ((Item) -> Item) -> Unit,
    onHistory: ((Item) -> Item) -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(item?.name.orEmpty()) }
    var note by rememberSaveable { mutableStateOf(item?.note.orEmpty()) }
    var isRepeating by rememberSaveable { mutableStateOf(item?.repeat != null) }
    var count by rememberSaveable { mutableStateOf((item?.repeat?.count ?: 1).toString()) }
    var unit by rememberSaveable { mutableStateOf(item?.repeat?.unit ?: RepeatUnit.WEEK) }
    val firstDue by rememberSaveable { mutableStateOf(item?.due) }
    var due by rememberSaveable { mutableStateOf(firstDue) }
    var last by rememberSaveable { mutableStateOf<LocalDate?>(today) }
    // What the page started from, to tell whether there is something to lose.
    val start = rememberSaveable { listOf(name, note, "$isRepeating", count, unit.name, "$due", "$last").joinToString("\n") }
    val isChanged = start != listOf(name, note, "$isRepeating", count, unit.name, "$due", "$last").joinToString("\n")

    val repeat = count.toIntOrNull()?.takeIf { it in 1..Repeat.MAX_COUNT }?.let { Repeat(it, unit) }
    val canSave = name.isNotBlank() && (!isRepeating || repeat != null)

    var dialog by rememberSaveable { mutableStateOf<ItemDialog?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val leave = { if (isChanged) dialog = ItemDialog.DISCARD else onBack() }
    BackHandler(onBack = leave)

    fun save() = onSave { now ->
        val changed = now.copy(name = name.trim(), note = note.trim(), repeat = repeat.takeIf { isRepeating })
        when {
            item == null -> changed.copy(due = due, resets = listOfNotNull(last))
            // A due date that was not touched here may be gone by now, by a reset on the widget.
            due == firstDue -> changed
            else -> changed.withDue(due)
        }
    }

    Page(
        title = if (item == null) "New item" else "Edit item",
        onBack = leave,
        snackbar = snackbar,
        actions = {
            if (item != null) IconButton({ dialog = ItemDialog.DELETE }) { AppIcon(R.drawable.ic_delete, "Delete") }
            Button(::save, Modifier.padding(end = 8.dp), enabled = canSave) { Text("Save") }
        },
    ) { room ->
        LazyColumn(Modifier.fillMaxSize().padding(room).imePadding().padding(horizontal = 16.dp)) {
            item("fields") {
                OutlinedTextField(
                    name,
                    { name = it },
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    label = { Text("Name") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                OutlinedTextField(
                    note,
                    { note = it },
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    label = { Text("Note (optional)") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                if (item == null) {
                    DayLine("Last done", last, "Not yet", today, onPick = { dialog = ItemDialog.LAST }, onClear = { last = null })
                }
                SwitchLine(
                    "Repeat",
                    isRepeating,
                    { isRepeating = it },
                    about = if (isRepeating) "Due again after each reset" else "Off: only track when I last did it",
                )
                if (isRepeating) RepeatFields(count, { count = it }, unit, { unit = it }, isWrong = repeat == null)
                DayLine(
                    "Due date",
                    due,
                    if (isRepeating) "By the repeat" else "None",
                    today,
                    onPick = { dialog = ItemDialog.DUE },
                    onClear = { due = null },
                    about = if (due != null) "Until the next reset" else null,
                )
            }
            if (item != null) {
                item("history-title") {
                    SectionTitle("History")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(if (item.last == null || item.isDoneOn(today)) item.whenWords(today) else "${item.sinceWords(today)} since the last time")
                            SoftText(if (item.resets.size == 1) "Done once" else "Done ${item.resets.size} times")
                        }
                        if (item.isDoneOn(today)) OutlinedButton({ onHistory { it.undoReset(today) } }) { Text("Undo today") }
                        else Button({ onHistory { it.reset(today) } }) { Text("Done today") }
                    }
                    TextButton({ dialog = ItemDialog.PAST }) { Text("Add another day") }
                }
                itemsIndexed(item.resets, key = { _, day -> day.toEpochDay() }) { index, day ->
                    HistoryLine(day, item.resets.getOrNull(index + 1), today) {
                        onHistory { it.withoutReset(day) }
                        scope.launch {
                            val answer = snackbar.showSnackbar("Removed ${weekdayWords(day, today)}", "Undo", duration = SnackbarDuration.Short)
                            if (answer == SnackbarResult.ActionPerformed) onHistory { it.withReset(day) }
                        }
                    }
                }
            }
        }
    }

    val past = today.minusYears(30)..today
    val close = { dialog = null }
    when (dialog) {
        ItemDialog.LAST -> DayDialog(last ?: today, past, { last = it }, close)
        ItemDialog.PAST -> DayDialog(today, past, { day -> onHistory { it.withReset(day) } }, close)
        ItemDialog.DUE -> DayDialog(due ?: item?.nextDue?.takeIf { it.isAfter(today) } ?: today, today.minusYears(1)..today.plusYears(30), { due = it }, close)
        ItemDialog.DELETE -> Question("Delete ${item?.name}?", "Its history goes with it.", "Delete", onDelete, close)
        ItemDialog.DISCARD -> Question("Leave without saving?", "What you changed here will be lost.", "Leave", onBack, close)
        null -> Unit
    }
}

private enum class ItemDialog { LAST, PAST, DUE, DELETE, DISCARD }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RepeatFields(count: String, onCount: (String) -> Unit, unit: RepeatUnit, onUnit: (RepeatUnit) -> Unit, isWrong: Boolean) =
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        OutlinedTextField(
            count,
            { text -> onCount(text.filter(Char::isDigit).take(3)) },
            Modifier.width(88.dp),
            label = { Text("Every") },
            isError = isWrong,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RepeatUnit.entries.forEach { choice ->
                FilterChip(choice == unit, { onUnit(choice) }, { Text(choice.name.lowercase() + if (count == "1") "" else "s") })
            }
        }
    }

@Composable
private fun DayLine(label: String, day: LocalDate?, none: String, today: LocalDate, onPick: () -> Unit, onClear: () -> Unit, about: String? = null) =
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (about != null) SoftText(about)
        }
        if (day != null) IconButton(onClear) { AppIcon(R.drawable.ic_close, "Clear: $label") }
        OutlinedButton(onPick) { Text(if (day == today) "Today" else day?.let { weekdayWords(it, today) } ?: none) }
    }

@Composable
private fun HistoryLine(day: LocalDate, before: LocalDate?, today: LocalDate, onRemove: () -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(weekdayWords(day, today), Modifier.weight(1f))
        if (before != null) SoftText("after ${span(before, day)}")
        IconButton(onRemove) { AppIcon(R.drawable.ic_close, "Remove ${weekdayWords(day, today)}") }
    }

@Composable
private fun Question(title: String, text: String, yes: String, onYes: () -> Unit, onClose: () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(title) },
    text = { Text(text) },
    confirmButton = {
        TextButton({
            onClose()
            onYes()
        }) { Text(yes) }
    },
    dismissButton = { TextButton(onClose) { Text("Cancel") } },
)
