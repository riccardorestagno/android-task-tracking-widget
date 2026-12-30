package com.riccardorestagno.lastdone.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconToggleButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.riccardorestagno.lastdone.R
import com.riccardorestagno.lastdone.domain.Item
import com.riccardorestagno.lastdone.domain.headline
import com.riccardorestagno.lastdone.domain.inOrder
import com.riccardorestagno.lastdone.domain.sinceWords
import com.riccardorestagno.lastdone.domain.whenWords
import com.riccardorestagno.lastdone.domain.words
import java.time.LocalDate

/** Every item. [items] is null until they are read. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListScreen(
    items: List<Item>?,
    today: LocalDate,
    onOpen: (Long) -> Unit,
    onAdd: () -> Unit,
    onSettings: () -> Unit,
    onDone: (id: Long, isDone: Boolean) -> Unit,
) = Scaffold(
    topBar = {
        TopAppBar(
            title = { Text(headline(items.orEmpty(), today)) },
            actions = { IconButton(onSettings) { AppIcon(R.drawable.ic_settings, "Settings and widgets") } },
        )
    },
    floatingActionButton = { FloatingActionButton(onAdd) { AppIcon(R.drawable.ic_add, "Add an item") } },
) { room ->
    when {
        items == null -> Unit
        items.isEmpty() -> Column(
            Modifier.fillMaxSize().padding(room).padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Track the last time you did something", style = MaterialTheme.typography.titleMedium)
            Button(onAdd) { Text("Add the first one") }
        }
        else -> {
            val ordered = remember(items, today) { items.inOrder(today) }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = room.calculateTopPadding(), bottom = room.calculateBottomPadding() + 88.dp),
            ) {
                items(ordered, key = { it.id }) { ItemLine(it, today, { onOpen(it.id) }, { isDone -> onDone(it.id, isDone) }) }
            }
        }
    }
}

@Composable
private fun ItemLine(item: Item, today: LocalDate, onOpen: () -> Unit, onDone: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(onClickLabel = "Edit", onClick = onOpen).heightIn(min = 64.dp).padding(start = 16.dp, end = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    val isDue = item.isDue(today)
    Column(Modifier.weight(1f).padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row {
            Text(item.name, Modifier.weight(1f), fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(item.sinceWords(today), Modifier.padding(start = 8.dp), fontWeight = FontWeight.Medium)
        }
        item.progress(today)?.let { progress ->
            LinearProgressIndicator(
                progress = { progress },
                Modifier.fillMaxWidth().height(6.dp),
                color = if (isDue) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                item.whenWords(today),
                color = if (isDue) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                item.note.ifEmpty { item.repeat?.words().orEmpty() },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    DoneButton(item, today, onDone)
}

@Composable
private fun DoneButton(item: Item, today: LocalDate, onDone: (Boolean) -> Unit) {
    val isDone = item.isDoneOn(today)
    Box(Modifier.padding(start = 4.dp)) {
        OutlinedIconToggleButton(
            checked = isDone,
            onCheckedChange = onDone,
            modifier = Modifier.semantics { contentDescription = "${item.name}, done today" },
            colors = IconButtonDefaults.outlinedIconToggleButtonColors(
                checkedContainerColor = MaterialTheme.colorScheme.primary,
                checkedContentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        ) { if (isDone) AppIcon(R.drawable.ic_check, null) }
    }
}
