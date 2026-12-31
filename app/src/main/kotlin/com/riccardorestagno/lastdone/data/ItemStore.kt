package com.riccardorestagno.lastdone.data

import androidx.room.withTransaction
import com.riccardorestagno.lastdone.domain.Item
import com.riccardorestagno.lastdone.domain.Repeat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Every read and write of the items and their history. [onChange] runs after each write: the widgets show the same items. */
class ItemStore(private val db: AppDatabase, private val onChange: suspend () -> Unit = {}) {
    private val dao = db.items()

    /** In the order of one's own. */
    val items: Flow<List<Item>> = dao.watch().map { rows -> rows.map(ItemWithResets::toItem) }

    /** In the order of one's own, as in a backup too. */
    suspend fun all(): List<Item> = dao.all().map(ItemWithResets::toItem)

    suspend fun get(id: Long): Item? = dao.byId(id)?.toItem()

    /** Adds an item at the end. Returns its id. */
    suspend fun add(item: Item): Long = db.withTransaction { write(item.copy(id = 0)) }.also { onChange() }

    /**
     * Changes an item as it is now, not as a screen last saw it: something else may have changed it in the meantime.
     * Does nothing when the item is gone.
     */
    suspend fun change(id: Long, edit: (Item) -> Item) {
        db.withTransaction {
            val item = get(id) ?: return@withTransaction
            val changed = edit(item)
            if (changed != item) write(changed)
        }
        onChange()
    }

    /** Puts the items in this order. One that was added in the meantime stays behind them. */
    suspend fun arrange(ids: List<Long>) {
        db.withTransaction {
            val here = dao.all().map { it.item.id }
            val known = ids.filter(here.toSet()::contains)
            (known + (here - known.toSet())).forEachIndexed { index, id -> dao.setPlace(id, index + 1) }
        }
        onChange()
    }

    suspend fun delete(id: Long) {
        dao.delete(id)
        onChange()
    }

    /**
     * Adds a backup to what is here. An item that is here already keeps its settings and gains the backup's
     * history, so importing the same file twice changes nothing. A new one goes to the end, in the backup's order.
     */
    suspend fun merge(backup: List<Item>) {
        db.withTransaction {
            for ((item, here) in backup.zip(sameItems(backup, all()))) write(here?.withHistoryOf(item) ?: item.copy(id = 0))
        }
        onChange()
    }

    /**
     * For each item of a backup the one here that it is, or null. That is one with its name which no other item
     * of the backup is: two "Change filter" stay two. Among several, the note and the history tell them apart.
     */
    private fun sameItems(backup: List<Item>, here: List<Item>): List<Item?> {
        val left = here.toMutableList()
        val found = arrayOfNulls<Item>(backup.size)
        fun pair(isSame: (Item, Item) -> Boolean) = backup.forEachIndexed { i, item ->
            if (found[i] == null) found[i] = left.find { it.name.equals(item.name, ignoreCase = true) && isSame(it, item) }?.also(left::remove)
        }
        pair { a, b -> a.note == b.note && a.resets.any(b.resets::contains) }
        pair { a, b -> a.note == b.note }
        pair { _, _ -> true }
        return found.toList()
    }

    private suspend fun write(item: Item): Long {
        val place = dao.placeOf(item.id) ?: (dao.lastPlace() + 1)
        val added = dao.put(item.toRow(place))
        val id = if (added > 0) added else item.id
        dao.clearResets(id)
        dao.addResets(item.resets.distinct().map { ResetRow(id, it) })
        return id
    }
}

private fun Item.toRow(place: Int) =
    ItemRow(id, name, note, repeat?.count, repeat?.unit, due, created, dueBeforeReset, undone, putOffFrom, remindsWhenLong, place)

private fun ItemWithResets.toItem() = Item(
    id = item.id,
    name = item.name,
    note = item.note,
    repeat = if (item.repeatCount != null && item.repeatUnit != null) Repeat(item.repeatCount, item.repeatUnit) else null,
    due = item.due,
    created = item.created,
    resets = resets.map { it.day }.sortedDescending(),
    dueBeforeReset = item.dueBeforeReset,
    undone = item.undone,
    putOffFrom = item.putOffFrom,
    remindsWhenLong = item.remindsWhenLong,
)
