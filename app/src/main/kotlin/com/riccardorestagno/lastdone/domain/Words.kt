package com.riccardorestagno.lastdone.domain

import java.time.LocalDate
import java.time.Period
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** The time between two days in two units at most: "5d", "4w 4d", "3m 1w", "1y 1m". */
fun span(from: LocalDate, to: LocalDate): String {
    val days = ChronoUnit.DAYS.between(from, to).coerceAtLeast(0)
    if (days < 7) return "${days}d"
    if (days < 35) return twoUnits(days / 7, "w", days % 7, "d")
    val period = Period.between(from, to)
    val months = period.toTotalMonths()
    return if (months < 12) twoUnits(months, "m", period.days / 7L, "w") else twoUnits(months / 12, "y", months % 12, "m")
}

private fun twoUnits(first: Long, firstUnit: String, second: Long, secondUnit: String) =
    "$first$firstUnit" + if (second > 0) " $second$secondUnit" else ""

/** "Dec 22", with the year when it is most of a year away. */
fun dayWords(day: LocalDate, today: LocalDate): String {
    val isFar = ChronoUnit.DAYS.between(day, today) !in -300..300
    return day.format(DateTimeFormatter.ofPattern(if (isFar) "MMM d, yyyy" else "MMM d", Locale.getDefault()))
}

/** "Tue, Dec 22", with the year when it is most of a year away. */
fun weekdayWords(day: LocalDate, today: LocalDate): String =
    day.format(DateTimeFormatter.ofPattern("EEE", Locale.getDefault())) + ", " + dayWords(day, today)

fun Item.sinceWords(today: LocalDate): String {
    val last = last
    return when {
        last == null -> "New"
        isDoneOn(today) -> "Today"
        else -> span(last, today)
    }
}

/** When it is due, or for what is only tracked the day it was last done. */
fun Item.whenWords(today: LocalDate): String {
    val due = nextDue ?: return last?.let { if (isDoneOn(today)) "Done today" else "Last " + dayWords(it, today) } ?: "Not done yet"
    val days = ChronoUnit.DAYS.between(today, due)
    return when {
        days < 0 -> span(due, today) + " late"
        days == 0L -> "Due today"
        days == 1L -> "Due tomorrow"
        days < 7 -> "Due in $days days"
        else -> "Due " + dayWords(due, today)
    }
}

fun Repeat.words(): String {
    val name = unit.name.lowercase()
    return if (count == 1) "every $name" else "every $count ${name}s"
}

/** The heading of the list: how much is due, or the app's name when nothing has a due date. */
fun headline(items: List<Item>, today: LocalDate): String {
    val due = items.count { it.isDue(today) }
    return when {
        items.all { it.isOnlyTracked } -> "Last done"
        due == 0 -> "None due"
        else -> "$due due"
    }
}
