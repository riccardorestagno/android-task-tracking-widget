package com.riccardorestagno.lastdone.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riccardorestagno.lastdone.alarms.Notifications
import com.riccardorestagno.lastdone.app
import com.riccardorestagno.lastdone.domain.Item
import com.riccardorestagno.lastdone.domain.dayWords
import com.riccardorestagno.lastdone.domain.dueWords
import com.riccardorestagno.lastdone.domain.laterDays
import com.riccardorestagno.lastdone.domain.longSpan
import com.riccardorestagno.lastdone.domain.span
import com.riccardorestagno.lastdone.domain.usualDays
import com.riccardorestagno.lastdone.domain.usualRepeat
import com.riccardorestagno.lastdone.domain.weekdayWords
import com.riccardorestagno.lastdone.domain.words
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.launch

/** Finds the item of a page and writes what is changed on it. */
@Composable
fun ItemRoute(id: Long, items: List<Item>?, today: LocalDate, onEdit: () -> Unit, onBack: () -> Unit, onGone: () -> Unit) {
    val app = LocalContext.current.app
    val item = items?.find { it.id == id }
    if (item != null) {
        val isReminding = app.reminders.isOn && Notifications.areAllowed(app)
        ItemScreen(item, today, { edit -> app.scope.launch { app.store.change(id, edit) } }, onEdit, onBack, isReminding)
    }
    // Still reading, or it was deleted and an old notification or widget led here.
    else LaunchedEffect(items != null) { if (items != null) onGone() }
}

/** One item: how long ago it was, what marks it done or puts it off, how often it is usually done, and its history. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ItemScreen(
    item: Item,
    today: LocalDate,
    onChange: ((Item) -> Item) -> Unit,
    onEdit: () -> Unit,
    onBack: () -> Unit,
    /** Whether the daily reminder is on. */
    isReminding: Boolean = true,
) {
    var isPicking by rememberSaveable { mutableStateOf(false) }
    var isPuttingOff by rememberSaveable { mutableStateOf(false) }
    var isPickingLater by rememberSaveable { mutableStateOf(false) }
    val putOff = { day: LocalDate ->
        onChange { it.putOff(day) }
        isPuttingOff = false
    }

    Page(title = "", onBack = onBack, actions = { TextButton(onEdit) { Text("Edit") } }) { room ->
        LazyColumn(Modifier.fillMaxSize().padding(room), contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 24.dp)) {
            item("since") { Since(item, today) }
            item("done") {
                val size = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                if (item.isDoneOn(today)) OutlinedButton({ onChange { it.undoReset(today) } }, size) { Text("Undo", fontSize = 17.sp) }
                else Button({ onChange { it.reset(today) } }, size) { Text("Done today", fontSize = 17.sp) }
                val wasDue = item.wasDue
                FlowRow(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.SpaceAround) {
                    TextButton({ isPicking = true }) { Text("Done on another day") }
                    if (item.isDue(today)) TextButton({ isPuttingOff = !isPuttingOff }) { Text("Not now") }
                    else if (wasDue != null && !item.isDoneOn(today)) TextButton({ onChange(Item::putBack) }) { Text("Put back to ${dayWords(wasDue, today)}") }
                }
                if (isPuttingOff && item.isDue(today)) LaterDays(today, putOff) { isPickingLater = true }
                Spacer(Modifier.height(24.dp))
            }
            val usual = item.usualDays()
            if (usual != null) item("rhythm") { RhythmLine(item, today, Modifier.padding(bottom = 24.dp)) }
            item("facts") {
                item.dueWords(today)?.let { due ->
                    Fact("Due", due.replaceFirstChar(Char::uppercase), if (item.isDue(today)) MaterialTheme.colorScheme.error else Color.Unspecified)
                }
                Fact("Repeat", item.repeat?.words() ?: "None")
                if (item.note.isNotEmpty()) Fact("Note", item.note)
                if (usual != null) {
                    Fact("Usually", usualRepeat(usual).words())
                    Fact("Longest", longestSpan(item))
                    if (item.isOnlyTracked) {
                        HorizontalDivider()
                        SwitchLine(
                            "Remind me when it runs long",
                            item.remindsWhenLong,
                            { isOn -> onChange { it.copy(remindsWhenLong = isOn) } },
                            about = if (item.remindsWhenLong && !isReminding) "The daily reminder is off in Settings" else null,
                        )
                    }
                }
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

    if (isPicking) DayDialog(today, today.minusYears(MOST_YEARS_AGO)..today, { day -> onChange { it.withReset(day) } }, { isPicking = false })
    if (isPickingLater) today.plusDays(1).let { tomorrow -> DayDialog(tomorrow, tomorrow..today.plusYears(MOST_YEARS_AHEAD), putOff) { isPickingLater = false } }
}

@Composable
private fun LaterDays(today: LocalDate, onPick: (LocalDate) -> Unit, onPickOther: () -> Unit) =
    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(20.dp), MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.colorScheme.onSurface) {
        Column {
            for ((words, day) in laterDays(today)) LaterDay(words, weekdayWords(day, today)) { onPick(day) }
            LaterDay("Another day", "", onPickOther)
        }
    }

@Composable
private fun LaterDay(words: String, day: String, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 20.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(words, Modifier.weight(1f))
    SoftText(day)
}

/** The longest time that it took until it was done again. */
private fun longestSpan(item: Item): String =
    item.resets.zipWithNext().maxBy { (later, earlier) -> ChronoUnit.DAYS.between(earlier, later) }.let { (later, earlier) -> longSpan(earlier, later) }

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
