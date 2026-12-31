package com.riccardorestagno.lastdone.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riccardorestagno.lastdone.R
import com.riccardorestagno.lastdone.domain.Item
import com.riccardorestagno.lastdone.domain.headline
import com.riccardorestagno.lastdone.domain.inOrder
import com.riccardorestagno.lastdone.domain.isLong
import com.riccardorestagno.lastdone.domain.sinceWords
import com.riccardorestagno.lastdone.update.Update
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
    update: Update? = null,
    onUpdate: () -> Unit = {},
) = Scaffold(
    topBar = {
        Column {
            TopAppBar(
                title = { Text(headline(items.orEmpty(), today)) },
                actions = {
                    IconButton(onAdd) { AppIcon(R.drawable.ic_add, "Add an item") }
                    IconButton(onSettings) { AppIcon(R.drawable.ic_settings, "Settings and widgets") }
                },
            )
            if (update != null) UpdateLine(update, onUpdate)
        }
    },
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
            LazyColumn(Modifier.fillMaxSize(), contentPadding = room) {
                itemsIndexed(ordered, key = { _, item -> item.id }) { index, item -> ItemLine(item, today, index == 0) { onOpen(item.id) } }
            }
        }
    }
}

@Composable
private fun UpdateLine(update: Update, onUpdate: () -> Unit) = Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text("Version ${update.version} is ready")
            Text(update.problem ?: "This closes the app. Open it again after.", style = MaterialTheme.typography.bodyMedium)
        }
        Button(onUpdate) { Text("Update") }
    }
}

@Composable
fun InstallingScreen(update: Update) = Surface(Modifier.fillMaxSize()) {
    Column(Modifier.padding(32.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        CircularProgressIndicator()
        Text("Installing version ${update.version}", style = MaterialTheme.typography.titleLarge)
        Text("The app closes when it is done. Open it again after.", textAlign = TextAlign.Center)
    }
}

@Composable
private fun ItemLine(item: Item, today: LocalDate, isFirst: Boolean, onOpen: () -> Unit) =
    Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Open", onClick = onOpen).padding(horizontal = 16.dp)) {
        if (!isFirst) HorizontalDivider()
        Row(Modifier.heightIn(min = 60.dp).padding(vertical = 8.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Text(item.name, Modifier.weight(1f), fontSize = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val isLong = item.isLong(today)
            Text(
                item.sinceWords(today).let { if (isLong) "•  $it" else it },
                Modifier.semantics { if (isLong) contentDescription = "${item.sinceWords(today)}, longer than usual" },
                color = when {
                    item.isDue(today) -> MaterialTheme.colorScheme.error
                    isLong -> MaterialTheme.colorScheme.onSurface
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                fontSize = 15.sp,
            )
        }
    }
