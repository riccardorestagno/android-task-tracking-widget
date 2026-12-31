package com.riccardorestagno.lastdone.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Period
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** The time between two days in two units at most: "5d", "4w 4d", "3m 1w", "1y 1m". */
fun span(from: LocalDate, to: LocalDate): String =
    units(from, to).joinToString(" ") { (count, unit) -> "$count${unit.name.first().lowercase()}" }

/** The same time in whole words: "5 days", "3 months 1 week". */
fun longSpan(from: LocalDate, to: LocalDate): String = units(from, to).joinToString(" ") { (count, unit) -> counted(count, unit) }

private fun units(from: LocalDate, to: LocalDate): List<Pair<Long, RepeatUnit>> {
    val days = ChronoUnit.DAYS.between(from, to).coerceAtLeast(0)
    if (days < 7) return listOf(days to RepeatUnit.DAY)
    val period = Period.between(from, to)
    val months = period.toTotalMonths()
    return when {
        days < 35 -> listOf(days / 7 to RepeatUnit.WEEK, days % 7 to RepeatUnit.DAY)
        months < 12 -> listOf(months to RepeatUnit.MONTH, period.days / 7L to RepeatUnit.WEEK)
        else -> listOf(months / 12 to RepeatUnit.YEAR, months % 12 to RepeatUnit.MONTH)
    }.filter { (count, _) -> count > 0 }
}

private fun counted(count: Long, unit: RepeatUnit): String = "$count ${unit.name.lowercase()}" + if (count == 1L) "" else "s"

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

/** "Last done Dec 9", or that it is done or was never done. */
fun Item.lastWords(today: LocalDate): String {
    val last = last
    return when {
        last == null -> "Not done yet"
        isDoneOn(today) -> "Done today"
        else -> "Last done " + dayWords(last, today)
    }
}

/** When it is due, to stand after the word "Due": "Dec 26, 4d late", "today", "in 3 days, put off from Dec 26". Null when it is only tracked. */
fun Item.dueWords(today: LocalDate): String? {
    val due = nextDue ?: return null
    val days = ChronoUnit.DAYS.between(today, due)
    return when {
        days < 0 -> dayWords(due, today) + ", " + span(due, today) + " late"
        days == 0L -> "today"
        days == 1L -> "tomorrow"
        days < 7 -> "in $days days"
        else -> dayWords(due, today)
    } + wasDue?.let { ", put off from ${dayWords(it, today)}" }.orEmpty()
}

/** "5 days longer than usual", or null when it isn't. */
fun Item.longWords(today: LocalDate): String? = if (isLong(today)) longSpan(expected()!!, today) + " longer than usual" else null

/** The days to put something off to, the nearest first, with what to call them. */
fun laterDays(today: LocalDate): List<Pair<String, LocalDate>> {
    val isWeekend = today.dayOfWeek >= DayOfWeek.SATURDAY
    return listOf(
        "Tomorrow" to today.plusDays(1),
        (if (isWeekend) "Next weekend" else "The weekend") to today.with(TemporalAdjusters.next(DayOfWeek.SATURDAY)),
        "Next week" to today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)),
        "In a month" to today.plusMonths(1),
    ).sortedBy { (_, day) -> day }.distinctBy { (_, day) -> day }
}

fun Repeat.words(): String = if (count == 1) "Every ${unit.name.lowercase()}" else "Every ${counted(count.toLong(), unit)}"

/** The heading of the list: how much is due, or the app's name when nothing has a due date. */
fun headline(items: List<Item>, today: LocalDate): String {
    val due = items.count { it.isDue(today) }
    return when {
        items.all { it.isOnlyTracked } -> "Last done"
        due == 0 -> "None due"
        else -> "$due due"
    }
}
