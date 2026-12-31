package com.riccardorestagno.lastdone.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ItemTest {
    private val today = LocalDate.of(2026, 12, 30)
    private val weekly = Repeat(1, RepeatUnit.WEEK)

    private fun item(name: String = "Water plant", repeat: Repeat? = null, due: LocalDate? = null, vararg daysAgo: Long) =
        Item(id = name.hashCode().toLong(), name = name, repeat = repeat, due = due, created = today.minusDays(100), resets = daysAgo.map(today::minusDays))

    @Test
    fun `without a repeat or a due date it is only tracked and never due`() {
        val item = item(daysAgo = longArrayOf(400))
        assertTrue(item.isOnlyTracked)
        assertNull(item.nextDue)
        assertFalse(item.isDue(today))
    }

    @Test
    fun `a repeat counts from the last reset`() {
        val item = item(repeat = weekly, daysAgo = longArrayOf(7, 20))
        assertEquals(today, item.nextDue)
        assertTrue(item.isDue(today))
        assertFalse(item.isDue(today.minusDays(1)))
    }

    @Test
    fun `a repeat that was never done is due from the day it was added`() {
        assertEquals(today.minusDays(100), item(repeat = weekly).nextDue)
    }

    @Test
    fun `months keep to the end of a shorter month`() {
        assertEquals(LocalDate.of(2027, 2, 28), Repeat(3, RepeatUnit.MONTH).after(LocalDate.of(2026, 11, 30)))
        assertEquals(LocalDate.of(2029, 2, 28), Repeat(1, RepeatUnit.YEAR).after(LocalDate.of(2028, 2, 29)))
    }

    @Test
    fun `a due date set by hand wins until the next reset`() {
        val item = item(repeat = weekly, due = today, daysAgo = longArrayOf(1))
        assertEquals(today, item.nextDue)
        assertEquals(today.plusDays(7), item.reset(today).nextDue)
    }

    @Test
    fun `a one-time due date is only tracked after its reset`() {
        assertTrue(item(due = today).reset(today).isOnlyTracked)
    }

    @Test
    fun `undo brings back the item as it was`() {
        for (before in listOf(item(repeat = weekly, due = today.minusDays(2), daysAgo = longArrayOf(9, 30)), item(due = today), item())) {
            assertEquals(before, before.reset(today).undoReset(today))
        }
    }

    @Test
    fun `a second reset on a day changes nothing`() {
        val done = item(due = today).reset(today)
        assertEquals(done, done.reset(today))
    }

    @Test
    fun `every reset is kept, the newest first`() {
        var item = item()
        for (daysAgo in listOf(30L, 20L, 10L, 0L)) item = item.reset(today.minusDays(daysAgo))
        assertEquals(listOf(0L, 10L, 20L, 30L).map(today::minusDays), item.resets)
    }

    @Test
    fun `an older day fits into the history and leaves the due date`() {
        val item = item(due = today.plusDays(3), daysAgo = longArrayOf(1, 30)).withReset(today.minusDays(10))
        assertEquals(listOf(1L, 10L, 30L).map(today::minusDays), item.resets)
        assertEquals(today.plusDays(3), item.due)
    }

    @Test
    fun `yesterday added by hand is a reset too, and removing it takes that back`() {
        val before = item(repeat = weekly, due = today, daysAgo = longArrayOf(20))
        val after = before.withReset(today.minusDays(1))
        assertEquals(today.plusDays(6), after.nextDue)
        assertEquals(before, after.withoutReset(today.minusDays(1)))
    }

    @Test
    fun `removing an older day leaves the rest`() {
        val item = item(repeat = weekly, daysAgo = longArrayOf(1, 10, 20)).withoutReset(today.minusDays(10))
        assertEquals(listOf(1L, 20L).map(today::minusDays), item.resets)
    }

    @Test
    fun `what is due soonest comes first, then what is only tracked, the longest ago first`() {
        val late = item("Late", weekly, null, 10)
        val soon = item("Soon", weekly, null, 3)
        val longAgo = item("Long ago", null, null, 200)
        val lately = item("Lately", null, null, 2)
        assertEquals(listOf(late, soon, longAgo, lately), listOf(lately, soon, longAgo, late).byTime(today))
    }

    @Test
    fun `a reset moves no row until tomorrow`() {
        val first = item("First", weekly, null, 10)
        val second = item("Second", weekly, null, 8)
        val done = first.reset(today)
        assertEquals(listOf(done, second), listOf(second, done).byTime(today))
        assertEquals(listOf(second, done), listOf(second, done).byTime(today.plusDays(1)))
    }

    @Test
    fun `undo and done again brings back the item as it was`() {
        val addedToday = item(due = today.plusDays(16), daysAgo = longArrayOf(0))
        for (done in listOf(addedToday, item(repeat = weekly, due = today, daysAgo = longArrayOf(9)).reset(today), item().reset(today))) {
            assertEquals(done, done.undoReset(today).reset(today))
        }

        val doneFiveDaysAgo = item(due = today.plusDays(10), daysAgo = longArrayOf(5, 30))
        assertEquals(doneFiveDaysAgo, doneFiveDaysAgo.withoutReset(today.minusDays(5)).withReset(today.minusDays(5)))
    }

    @Test
    fun `a due date that was set later also stays when more than one day is put right`() {
        val item = item(due = today.plusDays(10), daysAgo = longArrayOf(0, 5))
        assertEquals("done yesterday, not today", item.due, item.undoReset(today).withReset(today.minusDays(1)).due)

        val none = item.withoutReset(today).withoutReset(today.minusDays(5))
        assertEquals(item, none.withReset(today).withReset(today.minusDays(5)))
        assertEquals(item, none.withReset(today.minusDays(5)).withReset(today))
    }

    @Test
    fun `what is done after an undo has met a due date up to that day`() {
        val undone = item(due = today, daysAgo = longArrayOf(0)).undoReset(today)
        assertEquals(today, undone.due)
        assertNull(undone.reset(today).due)
    }

    @Test
    fun `after an undo, another day or a new due date counts as usual`() {
        val undone = item(due = today.plusDays(16), daysAgo = longArrayOf(0)).undoReset(today)
        assertNull(undone.reset(today.plusDays(1)).due)
        assertNull(undone.withDue(today.plusDays(2)).reset(today).due)
    }

    @Test
    fun `undo takes back one day, also when more are ahead of the phone's date`() {
        val item = item(daysAgo = longArrayOf(0, 1, 30))
        assertEquals(listOf(1L, 30L).map(today::minusDays), item.undoReset(today.minusDays(1)).resets)
        assertEquals(listOf(1L, 30L).map(today::minusDays), item.undoReset(today.minusYears(1)).resets)
    }

    @Test
    fun `a newer reset in a backup meets the due dates up to its day`() {
        val backup = item(daysAgo = longArrayOf(2, 60))
        val late = item(due = today.minusDays(20), daysAgo = longArrayOf(50)).withHistoryOf(backup)
        assertEquals(listOf(2L, 50L, 60L).map(today::minusDays), late.resets)
        assertNull(late.due)
        assertEquals(today.minusDays(20), late.undoReset(today.minusDays(2)).due)

        assertEquals("a later one stays", today, item(due = today, daysAgo = longArrayOf(50)).withHistoryOf(backup).due)
        val doneEarly = item(due = today.plusDays(9), daysAgo = longArrayOf(50)).reset(today)
        assertNull("done early over there", item(due = today.plusDays(9), daysAgo = longArrayOf(50)).withHistoryOf(doneEarly).due)
        assertEquals("older days change nothing", today.minusDays(1), item(due = today.minusDays(1), daysAgo = longArrayOf(1)).withHistoryOf(backup).due)
    }

    @Test
    fun `not now makes it due later and adds nothing to the history`() {
        val late = item(repeat = weekly, daysAgo = longArrayOf(9))
        val later = late.putOff(today.plusDays(3))
        assertEquals(today.plusDays(3), later.nextDue)
        assertEquals(today.minusDays(2), later.wasDue)
        assertEquals(late.resets, later.resets)
        assertFalse(later.isDue(today))
        assertTrue(later.isDue(today.plusDays(3)))
        assertEquals("a second time it keeps the first day", today.minusDays(2), later.putOff(today.plusDays(9)).wasDue)
    }

    @Test
    fun `what was put off can be put back as it was`() {
        for (before in listOf(item(repeat = weekly, daysAgo = longArrayOf(9)), item(due = today), item(repeat = weekly, due = today, daysAgo = longArrayOf(2)))) {
            assertEquals(before, before.putOff(today.plusDays(3)).putBack())
            assertEquals(before, before.putBack())
        }
    }

    @Test
    fun `done after it was put off, it starts over, and undo brings both days back`() {
        val later = item(repeat = weekly, daysAgo = longArrayOf(9)).putOff(today.plusDays(3))
        val done = later.reset(today)
        assertEquals(today.plusDays(7), done.nextDue)
        assertNull(done.wasDue)
        assertEquals(later, done.undoReset(today))
        val next = done.reset(today.plusDays(8)).undoReset(today.plusDays(8))
        assertNull("the time after that knows nothing of it", next.wasDue)
        assertNull(later.withDue(today.plusDays(5)).wasDue)
    }

    @Test
    fun `a newer reset in a backup meets what was put off here`() {
        val later = item(repeat = weekly, daysAgo = longArrayOf(9)).putOff(today.plusDays(3))
        val joined = later.withHistoryOf(item(repeat = weekly, daysAgo = longArrayOf(1, 9)))
        assertEquals(today.plusDays(6), joined.nextDue)
        assertNull(joined.wasDue)
        assertEquals("one from before it was due doesn't", today.plusDays(3), later.withHistoryOf(item(daysAgo = longArrayOf(4, 9))).nextDue)
    }

    @Test
    fun `putting off after an undo lets the next time clear the due date`() {
        val later = item(due = today, daysAgo = longArrayOf(0)).undoReset(today).putOff(today.plusDays(1))
        assertNull(later.reset(today).due)
    }

    @Test
    fun `by time, what is due now comes first, then what usually comes up soonest`() {
        val dueLater = item("Due in 5 days", null, today.plusDays(5))
        val dueNow = item("Due today", null, today)
        val usuallySoon = item("Usually in 2 days", null, null, 5, 12, 19)
        val usuallyBefore = item("Usually 3 days ago", null, null, 10, 17, 24)
        val never = item("Never done")
        assertEquals(listOf(dueNow, usuallyBefore, usuallySoon, dueLater, never), listOf(never, dueLater, usuallySoon, usuallyBefore, dueNow).byTime(today))
    }
}
