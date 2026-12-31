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
    /** The newest reset that was taken back while a due date stayed. Doing it again up to that day leaves a later date alone. */
    val undone: LocalDate? = null,
    /** The day it was first due, when [due] is a later one that was picked with "Not now". Without a [due] it means nothing. */
    val putOffFrom: LocalDate? = null,
    /** With no due date, the daily reminder can name it once it takes longer than usual. */
    val remindsWhenLong: Boolean = false,
) {
    val last: LocalDate? get() = resets.firstOrNull()

    val nextDue: LocalDate? get() = due ?: repeat?.let { r -> last?.let(r::after) ?: created }

    val isOnlyTracked: Boolean get() = nextDue == null

    /** The day it was first due, if that was put off. */
    val wasDue: LocalDate? get() = putOffFrom.takeIf { due != null }

    fun isDoneOn(today: LocalDate): Boolean = last?.isBefore(today) == false

    fun isDue(today: LocalDate): Boolean = !isDoneOn(today) && nextDue?.isAfter(today) == false

    fun reset(today: LocalDate): Item = if (isDoneOn(today)) this else withReset(today)

    /** Takes back one reset, the newest: after a flight west or with a wrong clock, more of them can be ahead of today. */
    fun undoReset(today: LocalDate): Item = if (isDoneOn(today)) withoutReset(resets.first()) else this

    /** Adds a day to the history. When it is the newest one, it is the reset that a hand-set due date waited for. */
    fun withReset(day: LocalDate): Item = when {
        day in resets -> this
        last?.isAfter(day) == true -> copy(resets = (resets + day).sortedDescending())
        undone?.isBefore(day) == false && due?.isAfter(day) == true -> copy(resets = listOf(day) + resets, undone = undone.takeIf { it != day })
        // Undo brings a day back that it was put off to, so where that came from stays too.
        else -> copy(resets = listOf(day) + resets, due = null, dueBeforeReset = due, undone = null, putOffFrom = wasDue)
    }

    fun withoutReset(day: LocalDate): Item = when {
        day != last -> copy(resets = resets - day)
        due != null -> copy(resets = resets - day, dueBeforeReset = null, undone = undone?.takeIf { it.isAfter(day) } ?: day)
        else -> copy(resets = resets - day, due = dueBeforeReset, dueBeforeReset = null)
    }

    /** Joins a backup's history to this one. A newer reset in it has met a due date up to its day, and the one that it cleared there. */
    fun withHistoryOf(backup: Item): Item {
        val all = (resets + backup.resets).distinct().sortedDescending()
        val newest = all.firstOrNull()
        if (newest == last) return copy(resets = all)
        val isMet = due != null && (!(wasDue ?: due).isAfter(newest) || due == backup.dueBeforeReset)
        // What was put off is met from the day it was first due.
        return copy(resets = all, due = due.takeUnless { isMet }, dueBeforeReset = due.takeIf { isMet }, undone = null)
    }

    /** Sets a due date by hand, or none. */
    fun withDue(day: LocalDate?): Item = copy(due = day, undone = null, putOffFrom = null)

    /** "Not now": it is due on a later [day] instead, with nothing in the history. */
    fun putOff(day: LocalDate): Item = withDue(day).copy(putOffFrom = wasDue ?: nextDue)

    /** Makes it due again when it was before it was put off. */
    fun putBack(): Item {
        val day = wasDue ?: return this
        val byRepeat = withDue(null)
        return if (byRepeat.nextDue == day) byRepeat else withDue(day)
    }
}

/**
 * What is due now comes first, then what comes up soonest: by its due date, or else by when it usually is done again.
 * Last is what has neither, the longest ago first. A list is in the order of one's own without this.
 * An item reset today keeps its place until tomorrow, so that it is easy to find again, to undo it.
 */
fun List<Item>.byTime(today: LocalDate): List<Item> =
    map { it to it.undoReset(today) }
        .sortedWith(
            compareBy<Pair<Item, Item>> { (_, before) -> !before.isDue(today) }
                .thenBy { (_, before) -> before.nextDue ?: before.expected() ?: LocalDate.MAX }
                .thenBy { (_, before) -> before.last ?: LocalDate.MIN }
                .thenBy { (item, _) -> item.name.lowercase() },
        )
        .map { (item, _) -> item }
