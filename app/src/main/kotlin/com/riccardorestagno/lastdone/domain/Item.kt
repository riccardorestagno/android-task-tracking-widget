package com.riccardorestagno.lastdone.domain

import java.time.LocalDate
import kotlinx.serialization.Serializable

enum class RepeatUnit { DAY, WEEK, MONTH, YEAR }

@Serializable
data class Repeat(val count: Int, val unit: RepeatUnit) {
    /** A month or year later keeps to the end of a shorter month: Nov 30 + 3 months is Feb 28. */
    fun after(day: LocalDate): LocalDate = when (unit) {
        RepeatUnit.DAY -> day.plusDays(count.toLong())
        RepeatUnit.WEEK -> day.plusWeeks(count.toLong())
        RepeatUnit.MONTH -> day.plusMonths(count.toLong())
        RepeatUnit.YEAR -> day.plusYears(count.toLong())
    }

    companion object {
        const val MAX_COUNT = 999
    }
}

/**
 * Something that is done again and again. With no [repeat] and no [due] it is only tracked:
 * it shows the time since it was last done and is never due.
 */
data class Item(
    val id: Long = 0,
    val name: String,
    val note: String = "",
    val repeat: Repeat? = null,
    /** A due date set by hand. It holds until the next reset. */
    val due: LocalDate? = null,
    val created: LocalDate,
    /** Every day it was done, the newest first. */
    val resets: List<LocalDate> = emptyList(),
    /** The hand-set due date that the newest reset cleared, so that undo can bring it back. */
    val dueBeforeReset: LocalDate? = null,
) {
    val last: LocalDate? get() = resets.firstOrNull()

    val nextDue: LocalDate? get() = due ?: repeat?.let { r -> last?.let(r::after) ?: created }

    val isOnlyTracked: Boolean get() = nextDue == null

    fun isDoneOn(today: LocalDate): Boolean = last?.isBefore(today) == false

    fun isDue(today: LocalDate): Boolean = !isDoneOn(today) && nextDue?.isAfter(today) == false

    fun reset(today: LocalDate): Item = if (isDoneOn(today)) this else withReset(today)

    fun undoReset(today: LocalDate): Item = if (isDoneOn(today)) withoutResets { !it.isBefore(today) } else this

    /** Adds a day to the history. When it is the newest one, it is the reset that a hand-set due date waited for. */
    fun withReset(day: LocalDate): Item = when {
        day in resets -> this
        last?.isAfter(day) == true -> copy(resets = (resets + day).sortedDescending())
        else -> copy(resets = listOf(day) + resets, due = null, dueBeforeReset = due)
    }

    fun withoutReset(day: LocalDate): Item = withoutResets { it == day }

    private fun withoutResets(isGone: (LocalDate) -> Boolean): Item {
        val left = resets.filterNot(isGone)
        return if (left.firstOrNull() == last) copy(resets = left)
        else copy(resets = left, due = due ?: dueBeforeReset, dueBeforeReset = null)
    }

    /** How much of the time from the last reset to the due date has passed, 0 to 1. Null when it is only tracked. */
    fun progress(today: LocalDate): Float? {
        val end = nextDue ?: return null
        val start = last ?: created
        return when {
            isDoneOn(today) -> 0f
            !end.isAfter(today) -> 1f
            else -> ((today.toEpochDay() - start.toEpochDay()).toFloat() / (end.toEpochDay() - start.toEpochDay())).coerceIn(0f, 1f)
        }
    }
}

/**
 * What is due soonest comes first, then what is only tracked, the longest ago first.
 * An item reset today keeps its place until tomorrow, so a tap never moves the row under the finger.
 */
fun List<Item>.inOrder(today: LocalDate): List<Item> =
    map { it to it.undoReset(today) }
        .sortedWith(
            compareBy<Pair<Item, Item>> { (_, before) -> before.nextDue ?: LocalDate.MAX }
                .thenBy { (_, before) -> before.last ?: LocalDate.MIN }
                .thenBy { (item, _) -> item.name.lowercase() },
        )
        .map { (item, _) -> item }
