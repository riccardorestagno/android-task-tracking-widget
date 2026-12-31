package com.riccardorestagno.lastdone.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/** So many of the newest gaps count, so that a new habit takes over from an old one. */
private const val RECENT_GAPS = 9

/** The days from each time it was done to the next, the newest first. */
fun Item.gaps(): List<Long> = resets.zipWithNext { later, earlier -> ChronoUnit.DAYS.between(earlier, later) }

/** How many days it usually takes until it is done again, or null until it was done three times. One long break doesn't change it. */
fun Item.usualDays(): Int? {
    val gaps = gaps().take(RECENT_GAPS).sorted()
    if (gaps.size < 2) return null
    return ((gaps[(gaps.size - 1) / 2] + gaps[gaps.size / 2]) / 2.0).roundToInt()
}

/** The day on which it comes up again if it goes as usual. */
fun Item.expected(): LocalDate? = usualDays()?.let { last?.plusDays(it.toLong()) }

/**
 * Whether it takes longer than usual this time. Half of the time it takes a little longer than the usual,
 * so a tenth more doesn't count. What has a due date is due by that instead.
 */
fun Item.isLong(today: LocalDate): Boolean {
    val usual = usualDays() ?: return false
    return isOnlyTracked && !isDoneOn(today) && today.isAfter(expected()!!.plusDays((usual + 9) / 10L))
}

/**
 * How much of the time until it comes up again has passed, from 0 to 1: up to its due date, or else as long as it
 * usually takes. Null when there is nothing to go by.
 */
fun Item.passed(today: LocalDate): Float? {
    val next = nextDue ?: expected() ?: return null
    if (isDoneOn(today)) return 0f
    val start = last ?: created
    val whole = ChronoUnit.DAYS.between(start, next)
    return if (whole <= 0) 1f else (ChronoUnit.DAYS.between(start, today) / whole.toFloat()).coerceIn(0f, 1f)
}

/** Whether the daily reminder names it. */
fun Item.isToRemind(today: LocalDate): Boolean = isDue(today) || (remindsWhenLong && isLong(today))

/** About how often, in one unit: every 7 days, 4 weeks or 3 months. */
fun usualRepeat(days: Int): Repeat = when {
    days < 14 -> Repeat(days, RepeatUnit.DAY)
    days < 60 -> Repeat((days / 7.0).roundToInt(), RepeatUnit.WEEK)
    days < 700 -> Repeat((days / 30.44).roundToInt(), RepeatUnit.MONTH)
    else -> Repeat((days / 365.25).roundToInt(), RepeatUnit.YEAR)
}
