package com.riccardorestagno.lastdone.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riccardorestagno.lastdone.app
import com.riccardorestagno.lastdone.domain.Item
import com.riccardorestagno.lastdone.domain.dayWords
import com.riccardorestagno.lastdone.domain.dueWords
import com.riccardorestagno.lastdone.domain.longSpan
import com.riccardorestagno.lastdone.domain.span
import com.riccardorestagno.lastdone.domain.weekdayWords
import com.riccardorestagno.lastdone.domain.words
import java.time.LocalDate
import kotlinx.coroutines.launch

/** Finds the item of a page and writes its resets. */
@Composable
fun ItemRoute(id: Long, items: List<Item>?, today: LocalDate, onEdit: () -> Unit, onBack: () -> Unit, onGone: () -> Unit) {
    val app = LocalContext.current.app
    val item = items?.find { it.id == id }
    if (item != null) ItemScreen(item, today, { edit -> app.scope.launch { app.store.change(id, edit) } }, onEdit, onBack)
    // Still reading, or it was deleted and an old notification or widget led here.
    else LaunchedEffect(items != null) { if (items != null) onGone() }
}

/** One item: how long ago it was, what marks it done, and its history. */
@Composable
fun ItemScreen(item: Item, today: LocalDate, onHistory: ((Item) -> Item) -> Unit, onEdit: () -> Unit, onBack: () -> Unit) {
    var isPicking by rememberSaveable { mutableStateOf(false) }

    Page(title = "", onBack = onBack, actions = { TextButton(onEdit) { Text("Edit") } }) { room ->
        LazyColumn(Modifier.fillMaxSize().padding(room), contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 24.dp)) {
            item("since") { Since(item, today) }
            item("done") {
                val size = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                if (item.isDoneOn(today)) OutlinedButton({ onHistory { it.undoReset(today) } }, size) { Text("Undo", fontSize = 17.sp) }
                else Button({ onHistory { it.reset(today) } }, size) { Text("Done today", fontSize = 17.sp) }
                TextButton({ isPicking = true }, Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 24.dp)) { Text("Done on another day") }
            }
            item("facts") {
                item.dueWords(today)?.let { due ->
                    Fact("Due", due.replaceFirstChar(Char::uppercase), if (item.isDue(today)) MaterialTheme.colorScheme.error else Color.Unspecified)
                }
                Fact("Repeat", item.repeat?.words() ?: "None")
                if (item.note.isNotEmpty()) Fact("Note", item.note)
            }
            itemsIndexed(item.resets, key = { _, day -> day.toEpochDay() }) { index, day ->
                if (index == 0) HorizontalDivider()
                Row(Modifier.fillMaxWidth().padding(top = if (index == 0) 16.dp else 0.dp, bottom = 12.dp)) {
                    SoftText(if (index == 0) "History" else "", Modifier.weight(1f).alignByBaseline())
                    item.resets.getOrNull(index + 1)?.let { before -> SoftText("after ${span(before, day)}", Modifier.alignByBaseline().padding(end = 12.dp)) }
                    Text(if (day == today) "Today" else weekdayWords(day, today), Modifier.alignByBaseline())
                }
            }
        }
    }

    if (isPicking) DayDialog(today, today.minusYears(MOST_YEARS_AGO)..today, { day -> onHistory { it.withReset(day) } }, { isPicking = false })
}

@Composable
private fun Since(item: Item, today: LocalDate) = Column(Modifier.padding(bottom = 28.dp)) {
    val last = item.last
    val (big, from) = when {
        last == null -> "Not done yet" to null
        item.isDoneOn(today) -> "Today" to item.resets.getOrNull(1)?.let { "Last time was ${dayWords(it, today)}" }
        else -> longSpan(last, today) to "since ${dayWords(last, today)}"
    }
    Text(item.name, Modifier.semantics { heading() }, fontSize = 17.sp)
    Text(big, Modifier.padding(vertical = 4.dp), fontSize = 44.sp, fontWeight = FontWeight.Light, lineHeight = 48.sp)
    if (from != null) SoftText(from)
}

@Composable
private fun Fact(label: String, value: String, color: Color = Color.Unspecified) {
    HorizontalDivider()
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 14.dp)) {
        SoftText(label, Modifier.alignByBaseline().padding(end = 24.dp))
        Text(value, Modifier.weight(1f).alignByBaseline(), color = color, textAlign = TextAlign.End)
    }
}
