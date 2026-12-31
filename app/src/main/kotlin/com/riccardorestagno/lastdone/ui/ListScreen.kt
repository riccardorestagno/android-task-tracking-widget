package com.riccardorestagno.lastdone.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.riccardorestagno.lastdone.R
import com.riccardorestagno.lastdone.domain.APP_NAME
import com.riccardorestagno.lastdone.domain.Item
import com.riccardorestagno.lastdone.domain.agoWords
import com.riccardorestagno.lastdone.domain.byTime
import com.riccardorestagno.lastdone.domain.dueCount
import com.riccardorestagno.lastdone.domain.isLong
import com.riccardorestagno.lastdone.update.Update
import com.riccardorestagno.lastdone.widget.sortWord
import java.time.LocalDate

/** Every item. [items] is null until they are read, and comes in the order of one's own. */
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
    isByTime: Boolean = false,
    onSort: () -> Unit = {},
    onArrange: (List<Long>) -> Unit = {},
    /** Until someone has moved an item. */
    hasHint: Boolean = false,
) = Scaffold(
    topBar = {
        Column {
            TopAppBar(
                title = { Text(dueCount(items.orEmpty(), today) ?: APP_NAME, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                actions = {
                    if (items.orEmpty().size > 1) SortButton(isByTime, onSort)
                    IconButton(onAdd) { AppIcon(R.drawable.ic_add, "Add an item") }
                    IconButton(onSettings) { AppIcon(R.drawable.ic_settings, "Settings and widgets") }
                },
            )
            if (update != null) UpdateLine(update, onUpdate)
            if (hasHint && !isByTime && items.orEmpty().size > 1) SoftText("Hold an item to move it", Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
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
            // Each order starts at its top.
            val list = key(isByTime) { rememberLazyListState() }
            if (isByTime) {
                val ordered = remember(items, today) { items.byTime(today) }
                LazyColumn(Modifier.fillMaxSize(), list, room) {
                    itemsIndexed(ordered, key = { _, item -> item.id }) { index, item -> ItemLine(item, today, index == 0, { onOpen(item.id) }) }
                }
            } else {
                ItemsToArrange(items, today, list, room, onOpen, onArrange)
            }
        }
    }
}

@Composable
private fun SortButton(isByTime: Boolean, onSort: () -> Unit) = TextButton(
    onSort,
    contentPadding = PaddingValues(horizontal = 12.dp),
    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
) {
    AppIcon(R.drawable.ic_sort, null, Modifier.size(16.dp))
    Text(sortWord(isByTime), Modifier.padding(start = 6.dp), maxLines = 1)
}

/** The items in the order of one's own, which changes by holding one and dragging it. */
@Composable
private fun ItemsToArrange(items: List<Item>, today: LocalDate, list: LazyListState, room: PaddingValues, onOpen: (Long) -> Unit, onArrange: (List<Long>) -> Unit) {
    val ids = items.map { it.id }
    val arranging = remember(ids, list) { Arranging(list, ids, onArrange) }
    val byId = remember(items) { items.associateBy { it.id } }
    val touch = LocalHapticFeedback.current
    arranging.Follow()
    LazyColumn(Modifier.fillMaxSize(), list, room) {
        itemsIndexed(arranging.ids, key = { _, id -> id }) { index, id ->
            val isHeld = arranging.held == id
            val modifier = if (isHeld) Modifier.zIndex(1f).graphicsLayer { translationY = arranging.shift(id) } else Modifier.animateItem()
            ItemLine(
                byId.getValue(id),
                today,
                isFirst = index == 0,
                onOpen = { onOpen(id) },
                modifier = modifier,
                isHeld = isHeld,
                hold = Modifier.movable(arranging, id) { touch.performHapticFeedback(HapticFeedbackType.LongPress) }.semantics {
                    customActions = listOfNotNull(
                        if (index > 0) CustomAccessibilityAction("Move up") { arranging.step(id, -1); true } else null,
                        if (index < ids.lastIndex) CustomAccessibilityAction("Move down") { arranging.step(id, 1); true } else null,
                    )
                },
            )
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
private fun ItemLine(
    item: Item,
    today: LocalDate,
    isFirst: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    isHeld: Boolean = false,
    hold: Modifier = Modifier,
) = Surface(
    modifier.fillMaxWidth(),
    RoundedCornerShape(if (isHeld) 16.dp else 0.dp),
    if (isHeld) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surface,
    MaterialTheme.colorScheme.onSurface,
    shadowElevation = if (isHeld) 8.dp else 0.dp,
) {
    Column(Modifier.clickable(onClickLabel = "Open", onClick = onOpen).then(hold).padding(horizontal = 16.dp)) {
        HorizontalDivider(color = if (isFirst || isHeld) Color.Transparent else MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.heightIn(min = 60.dp).padding(vertical = 8.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Text(item.name, Modifier.weight(1f), fontSize = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val isLong = item.isLong(today)
            val ago = item.agoWords(today)
            Text(
                if (isLong) "•  $ago" else ago,
                Modifier.semantics { if (isLong) contentDescription = "$ago, longer than usual" },
                color = when {
                    item.isDue(today) -> MaterialTheme.colorScheme.error
                    isLong -> MaterialTheme.colorScheme.onSurface
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                fontSize = 15.sp,
            )
        }
    }
}
