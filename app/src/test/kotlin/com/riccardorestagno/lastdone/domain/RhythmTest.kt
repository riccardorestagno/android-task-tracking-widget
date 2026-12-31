package com.riccardorestagno.lastdone.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RhythmTest {
    private val today = LocalDate.of(2026, 12, 30)

    private fun item(vararg daysAgo: Long) = Item(name = "Clean the oven", created = today, resets = daysAgo.map(today::minusDays))

    @Test
    fun `it takes three times to know what is usual`() {
        assertNull(item().usualDays())
        assertNull(item(5).usualDays())
        assertNull(item(5, 12).usualDays())
        assertNull(item(5, 12).expected())
        assertEquals(7, item(5, 12, 19).usualDays())
        assertEquals(today.plusDays(2), item(5, 12, 19).expected())
    }

    @Test
    fun `one long break doesn't change it, and a new habit does`() {
        assertEquals(7, item(1, 8, 15, 115, 122, 129).usualDays())
        val lately = (0L..9L).map { it * 7 } + (1L..30L).map { 63 + it * 30 }
        assertEquals(7, item(*lately.toLongArray()).usualDays())
    }

    @Test
    fun `with an even number of gaps it is the middle of the two`() = assertEquals(9, item(0, 7, 17).usualDays())

    @Test
    fun `a little longer than usual is not long yet`() {
        assertFalse(item(8, 15, 22).isLong(today))
        assertTrue(item(9, 16, 23).isLong(today))
        assertFalse(item(33, 63, 93).isLong(today))
        assertTrue(item(34, 64, 94).isLong(today))
    }

    @Test
    fun `it is not long with a due date, once it is done, or without a rhythm`() {
        val long = item(20, 27, 34)
        assertTrue(long.isLong(today))
        assertFalse(long.copy(repeat = Repeat(1, RepeatUnit.MONTH)).isLong(today))
        assertFalse(long.withDue(today.plusDays(3)).isLong(today))
        assertFalse(long.reset(today).isLong(today))
        assertFalse(item(400).isLong(today))
    }

    @Test
    fun `only what asks for it is in the reminder when it runs long`() {
        val long = item(20, 27, 34)
        assertFalse(long.isToRemind(today))
        assertTrue(long.copy(remindsWhenLong = true).isToRemind(today))
        assertFalse(item(2, 9, 16).copy(remindsWhenLong = true).isToRemind(today))
        assertTrue(long.withDue(today).isToRemind(today))
    }

    @Test
    fun `it is said in one unit`() {
        val words = mapOf(1 to "Every day", 7 to "Every 7 days", 13 to "Every 13 days", 14 to "Every 2 weeks", 28 to "Every 4 weeks", 59 to "Every 8 weeks", 60 to "Every 2 months", 91 to "Every 3 months", 365 to "Every 12 months", 731 to "Every 2 years")
        for ((days, said) in words) assertEquals("$days days", said, usualRepeat(days).words())
    }

    @Test
    fun `the line of an item fills up until it is time again`() {
        assertEquals("by what is usual", 0.5f, item(5, 15, 25).passed(today)!!, 0f)
        assertEquals(1f, item(30, 40, 50).passed(today)!!, 0f)
        assertEquals("by its repeat", 0.25f, item(7).copy(repeat = Repeat(4, RepeatUnit.WEEK)).passed(today)!!, 0f)
        assertEquals("by its due date", 0.5f, item(4).withDue(today.plusDays(4)).passed(today)!!, 0f)
        assertEquals("done today", 0f, item(0, 10, 20).passed(today)!!, 0f)
        assertEquals("never done and due since it was added", 1f, item().copy(repeat = Repeat(1, RepeatUnit.WEEK)).passed(today)!!, 0f)
        assertNull("nothing to go by", item(5).passed(today))
    }
}
