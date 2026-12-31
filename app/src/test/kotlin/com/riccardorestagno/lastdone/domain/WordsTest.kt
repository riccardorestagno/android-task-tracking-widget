package com.riccardorestagno.lastdone.domain

import java.time.LocalDate
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class WordsTest {
    private val today = LocalDate.of(2026, 12, 30)
    private val usual = Locale.getDefault()

    @Before
    fun speakEnglish() = Locale.setDefault(Locale.US)

    @After
    fun speakAsBefore() = Locale.setDefault(usual)

    @Test
    fun `a span has two units at most`() {
        val spans = mapOf(
            LocalDate.of(2026, 12, 30) to "0d",
            LocalDate.of(2026, 12, 24) to "6d",
            LocalDate.of(2026, 12, 23) to "1w",
            LocalDate.of(2026, 12, 22) to "1w 1d",
            LocalDate.of(2026, 11, 26) to "4w 6d",
            LocalDate.of(2026, 11, 25) to "1m",
            LocalDate.of(2026, 9, 21) to "3m 1w",
            LocalDate.of(2025, 12, 30) to "1y",
            LocalDate.of(2025, 11, 14) to "1y 1m",
        )
        for ((from, words) in spans) assertEquals("from $from", words, span(from, today))
    }

    @Test
    fun `an item's own page has the span in whole words`() {
        assertEquals("1 day", longSpan(today.minusDays(1), today))
        assertEquals("1 week 1 day", longSpan(today.minusDays(8), today))
        assertEquals("2 weeks", longSpan(today.minusDays(14), today))
        assertEquals("3 months 1 week", longSpan(LocalDate.of(2026, 9, 21), today))
        assertEquals("1 year 1 month", longSpan(LocalDate.of(2025, 11, 14), today))
    }

    @Test
    fun `it says when something is due`() {
        fun due(day: LocalDate) = Item(name = "Dentist", due = day, created = today).dueWords(today)
        assertEquals("Dec 22, 1w 1d late", due(today.minusDays(8)))
        assertEquals("today", due(today))
        assertEquals("tomorrow", due(today.plusDays(1)))
        assertEquals("in 6 days", due(today.plusDays(6)))
        assertEquals("Jan 9", due(today.plusDays(10)))
        assertEquals("Nov 14, 2027", due(LocalDate.of(2027, 11, 14)))
    }

    @Test
    fun `what is only tracked says when it was last done`() {
        val item = Item(name = "Haircut", created = today)
        assertNull(item.dueWords(today))
        assertEquals("Not done yet", item.lastWords(today))
        assertEquals("not yet", item.agoWords(today))
        assertEquals("Done today", item.reset(today).lastWords(today))
        assertEquals("today", item.reset(today).agoWords(today))
        assertEquals("Last done Dec 9", item.withReset(LocalDate.of(2026, 12, 9)).lastWords(today))
    }

    @Test
    fun `a repeat reads like a sentence`() {
        assertEquals("Every week", Repeat(1, RepeatUnit.WEEK).words())
        assertEquals("Every 3 months", Repeat(3, RepeatUnit.MONTH).words())
    }

    @Test
    fun `it says how long ago in one unit`() {
        val words = mapOf(1 to "yesterday", 2 to "2 days ago", 13 to "13 days ago", 14 to "2 weeks ago", 59 to "8 weeks ago", 60 to "2 months ago", 100 to "3 months ago", 400 to "13 months ago", 730 to "2 years ago", 1200 to "3 years ago")
        for ((days, said) in words) assertEquals("$days days", said, Item(name = "Haircut", created = today, resets = listOf(today.minusDays(days.toLong()))).agoWords(today))
    }

    @Test
    fun `the heading counts what is due`() {
        val tracked = Item(name = "Haircut", created = today)
        val due = Item(name = "Dentist", due = today, created = today)
        assertNull(dueCount(emptyList(), today))
        assertNull(dueCount(listOf(tracked), today))
        assertEquals("1 due", dueCount(listOf(tracked, due), today))
        assertEquals("None due", dueCount(listOf(tracked, due.copy(due = today.plusDays(1))), today))
    }

    @Test
    fun `it says that something was put off, and since when it is longer than usual`() {
        val dentist = Item(name = "Dentist", due = today.minusDays(4), created = today).putOff(today.plusDays(3))
        assertEquals("in 3 days, put off from Dec 26", dentist.dueWords(today))
        val oven = Item(name = "Clean the oven", created = today, resets = listOf(33L, 61L, 89L).map(today::minusDays))
        assertEquals("5 days longer than usual", oven.longWords(today))
        assertNull(oven.longWords(today.minusDays(4)))
    }

    @Test
    fun `the days to put something off to are different ones, the nearest first`() {
        val wednesday = listOf("Tomorrow" to today.plusDays(1), "The weekend" to today.plusDays(3), "Next week" to today.plusDays(5), "In a month" to LocalDate.of(2027, 1, 30))
        assertEquals(wednesday, laterDays(today))
        assertEquals(listOf("Tomorrow", "Next week", "In a month"), laterDays(today.plusDays(2)).map { it.first })
        assertEquals(listOf("Tomorrow", "Next week", "Next weekend", "In a month"), laterDays(today.plusDays(3)).map { it.first })
        assertEquals(listOf("Tomorrow", "Next weekend", "In a month"), laterDays(today.plusDays(4)).map { it.first })
    }
}
