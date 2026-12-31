package com.riccardorestagno.lastdone.data

import com.riccardorestagno.lastdone.domain.Item
import com.riccardorestagno.lastdone.domain.Repeat
import com.riccardorestagno.lastdone.domain.RepeatUnit
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupTest {
    private val today = LocalDate.of(2026, 12, 30)

    @Test
    fun `a backup holds every item with its history`() {
        val items = listOf(
            Item(name = "Water plant", note = "0.5ml/4L", repeat = Repeat(3, RepeatUnit.MONTH), created = today, resets = listOf(today, today.minusDays(9))),
            Item(name = "Call \"Mum\" ☎", due = today.plusDays(4), created = today.minusDays(1)),
            Item(name = "Dentist", due = today.plusDays(3), created = today).reset(today),
            Item(name = "Water cactus", due = today, created = today).putOff(today.plusDays(3)),
            Item(name = "Clean the oven", created = today, remindsWhenLong = true),
        )
        assertEquals(items, Backup.read(Backup.write(items), today))
    }

    /** Backups that people keep have to stay readable: change the format only with a new version that reads this. */
    @Test
    fun `it reads a file of version 1`() {
        val text = """
            {"app": "last-done", "version": 1, "items": [
              {"name": "Water plant", "repeat": {"count": 2, "unit": "WEEK"}, "due": "2027-01-05", "created": "2026-01-01",
               "history": ["2026-11-01", "2026-12-01", "2026-11-01"]},
              {"name": "Haircut", "history": ["2026-12-21"], "color": "added later"}
            ]}
        """
        assertEquals(
            listOf(
                Item(
                    name = "Water plant",
                    repeat = Repeat(2, RepeatUnit.WEEK),
                    due = LocalDate.of(2027, 1, 5),
                    created = LocalDate.of(2026, 1, 1),
                    resets = listOf(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 11, 1)),
                ),
                Item(name = "Haircut", created = LocalDate.of(2026, 12, 21), resets = listOf(LocalDate.of(2026, 12, 21))),
            ),
            Backup.read(text, today),
        )
    }

    @Test
    fun `anything else is refused with a message`() {
        val refused = listOf(
            "",
            "hello",
            "[]",
            """{"app": "other", "version": 1, "items": []}""",
            """{"app": "last-done", "version": 99, "items": []}""",
            """{"app": "last-done", "version": 1, "items": [{"name": "A", "history": ["yesterday"]}]}""",
        )
        for (text in refused) assertThrows(text, BackupException::class.java) { Backup.read(text, today) }
    }

    @Test
    fun `a backup of a newer version says to update, whatever is in it`() {
        val text = """{"app": "last-done", "version": 2, "items": [{"name": "A", "repeat": {"count": 1, "unit": "QUARTER"}}], "places": 3}"""
        assertEquals("This backup is from a newer version. Update the app first.", assertThrows(BackupException::class.java) { Backup.read(text, today) }.message)
    }
}
