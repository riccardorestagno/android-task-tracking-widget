package com.riccardorestagno.lastdone.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.riccardorestagno.lastdone.databaseInMemory
import com.riccardorestagno.lastdone.domain.Item
import com.riccardorestagno.lastdone.domain.Repeat
import com.riccardorestagno.lastdone.domain.RepeatUnit
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ItemStoreTest {
    private val today = LocalDate.of(2026, 12, 30)
    private val db = databaseInMemory()
    private var changes = 0
    private val store = ItemStore(db) { changes++ }

    private val plant = Item(
        name = "Water plant",
        note = "Half a liter",
        repeat = Repeat(2, RepeatUnit.WEEK),
        due = today.plusDays(1),
        created = today.minusDays(50),
        resets = listOf(today.minusDays(3), today.minusDays(17)),
        dueBeforeReset = today.minusDays(4),
    )

    @After
    fun close() = db.close()

    @Test
    fun `an item comes back as it was added`() = runBlocking {
        val id = store.add(plant)
        assertEquals(plant.copy(id = id), store.get(id))
        assertEquals(listOf(plant.copy(id = id)), store.items.first())
    }

    @Test
    fun `a repeat can be removed and the history stays`() = runBlocking {
        val id = store.add(plant)
        store.change(id) { it.copy(repeat = null, due = null) }
        assertNull(store.get(id)!!.nextDue)
        assertEquals(plant.resets, store.get(id)!!.resets)
    }

    @Test
    fun `resets add up in the history, and undo takes back only today`() = runBlocking {
        val id = store.add(plant)
        store.change(id) { it.reset(today) }
        store.change(id) { it.reset(today) }
        assertEquals(listOf(today) + plant.resets, store.get(id)!!.resets)
        store.change(id) { it.undoReset(today) }
        assertEquals(plant.copy(id = id, dueBeforeReset = null), store.get(id))
    }

    @Test
    fun `saving a page keeps a reset that the widget made meanwhile`() = runBlocking {
        val id = store.add(plant)
        store.change(id) { it.reset(today) }
        store.change(id) { it.copy(name = "Water plants") }
        assertEquals(today, store.get(id)!!.last)
    }

    @Test
    fun `a deleted item takes its history with it, and a late tap on it does nothing`() = runBlocking {
        val id = store.add(plant)
        val other = store.add(plant.copy(name = "Water cactus"))
        store.delete(id)
        store.change(id) { it.reset(today) }
        assertEquals(listOf(other), store.all().map { it.id })
        assertEquals(2, store.all().single().resets.size)
    }

    @Test
    fun `each write tells the widgets`() = runBlocking {
        val id = store.add(plant)
        store.change(id) { it.reset(today) }
        store.delete(id)
        store.merge(listOf(plant))
        assertEquals(4, changes)
    }

    @Test
    fun `a backup adds what is missing and joins the histories`() = runBlocking {
        val id = store.add(plant)
        val backup = listOf(
            Item(name = "WATER PLANT", created = today, resets = listOf(today.minusDays(3), today.minusDays(90))),
            Item(name = "Haircut", created = today, resets = listOf(today.minusDays(9))),
        )
        repeat(2) { store.merge(backup) }

        assertEquals(listOf("Water plant", "Haircut"), store.all().map { it.name })
        assertEquals(plant.copy(id = id, resets = plant.resets + today.minusDays(90)), store.get(id))
    }

    @Test
    fun `items with the same name stay apart in a backup`() = runBlocking {
        val kitchen = Item(name = "Change filter", note = "Kitchen", repeat = Repeat(3, RepeatUnit.MONTH), created = today, resets = listOf(today.minusDays(5)))
        val bathroom = Item(name = "change filter", note = "Bathroom", created = today, resets = listOf(today.minusDays(200)))
        val backup = Backup.read(Backup.write(listOf(kitchen, bathroom)), today)
        fun now() = runBlocking { store.all().map { it.copy(id = 0) } }

        repeat(2) { store.merge(backup) }
        assertEquals(listOf(kitchen, bathroom), now())

        store.delete(store.all().first().id)
        store.merge(backup)
        assertEquals("the one that is left keeps its own history", listOf(bathroom, kitchen), now())
    }

    @Test
    fun `two items that look the same are told apart by their history`() = runBlocking {
        val first = Item(name = "Change filter", created = today, resets = listOf(today.minusDays(5)))
        val second = first.copy(resets = listOf(today.minusDays(200)))
        store.add(second)
        store.merge(listOf(first, second))
        assertEquals(listOf(second, first), store.all().map { it.copy(id = 0) })
    }

    @Test
    fun `an undo is remembered, so that done again brings the due date back`() = runBlocking {
        val dentist = plant.copy(due = today.plusDays(16), resets = listOf(today), dueBeforeReset = null)
        val id = store.add(dentist)
        store.change(id) { it.undoReset(today) }
        store.change(id) { it.reset(today) }
        assertEquals(dentist.copy(id = id), store.get(id))
    }

    @Test
    fun `it keeps that something was put off, and that a reminder is wanted`() = runBlocking {
        val later = plant.putOff(today.plusDays(9)).copy(remindsWhenLong = true)
        val id = store.add(later)
        assertEquals(later.copy(id = id), store.get(id))
    }

    private fun names() = runBlocking { store.all().map { it.name } }

    @Test
    fun `items keep the order that they were put in, and a new one goes to the end`() = runBlocking {
        val (gym, plant, hair) = listOf("Gym", "Water plant", "Haircut").map { store.add(Item(name = it, created = today)) }
        store.arrange(listOf(hair, gym, plant))
        assertEquals(listOf("Haircut", "Gym", "Water plant"), names())
        store.change(gym) { it.reset(today) }
        store.add(Item(name = "Dentist", created = today))
        assertEquals(listOf("Haircut", "Gym", "Water plant", "Dentist"), names())
        assertEquals("the screens see the same", names(), store.items.first().map { it.name })
    }

    @Test
    fun `an order from before something was added or deleted still works`() = runBlocking {
        val (gym, plant, hair) = listOf("Gym", "Water plant", "Haircut").map { store.add(Item(name = it, created = today)) }
        store.delete(plant)
        store.arrange(listOf(plant, hair))
        assertEquals(listOf("Haircut", "Gym"), names())
        assertEquals(2, store.all().size)
        assertEquals(gym, store.all().last().id)
    }

    @Test
    fun `a backup has the order too`() = runBlocking {
        val ids = listOf("Gym", "Water plant", "Haircut").map { store.add(Item(name = it, created = today)) }
        store.arrange(ids.reversed())
        val backup = Backup.read(Backup.write(store.all()), today)
        ids.forEach { store.delete(it) }
        store.merge(backup)
        assertEquals(listOf("Haircut", "Water plant", "Gym"), names())
    }
}
