package com.riccardorestagno.lastdone.domain

import java.time.LocalDate
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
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
    fun `it says when something is due`() {
        fun due(day: LocalDate) = Item(name = "Dentist", due = day, created = today).whenWords(today)
        assertEquals("1w 1d late", due(today.minusDays(8)))
        assertEquals("Due today", due(today))
        assertEquals("Due tomorrow", due(today.plusDays(1)))
        assertEquals("Due in 6 days", due(today.plusDays(6)))
        assertEquals("Due Jan 9", due(today.plusDays(10)))
        assertEquals("Due Nov 14, 2027", due(LocalDate.of(2027, 11, 14)))
    }

    @Test
    fun `what is only tracked says when it was last done`() {
        val item = Item(name = "Haircut", created = today)
        assertEquals("Not done yet", item.whenWords(today))
        assertEquals("New", item.sinceWords(today))
        assertEquals("Done today", item.reset(today).whenWords(today))
        assertEquals("Today", item.reset(today).sinceWords(today))
        assertEquals("Last Dec 9", item.withReset(LocalDate.of(2026, 12, 9)).whenWords(today))
    }

    @Test
    fun `a repeat reads like a sentence`() {
        assertEquals("every week", Repeat(1, RepeatUnit.WEEK).words())
        assertEquals("every 3 months", Repeat(3, RepeatUnit.MONTH).words())
    }

    @Test
    fun `the heading counts what is due`() {
        val tracked = Item(name = "Haircut", created = today)
        val due = Item(name = "Dentist", due = today, created = today)
        assertEquals("Last done", headline(emptyList(), today))
        assertEquals("Last done", headline(listOf(tracked), today))
        assertEquals("1 due", headline(listOf(tracked, due), today))
        assertEquals("None due", headline(listOf(tracked, due.copy(due = today.plusDays(1))), today))
    }
}
