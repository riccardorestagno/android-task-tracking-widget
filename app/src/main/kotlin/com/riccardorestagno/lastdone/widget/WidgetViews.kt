package com.riccardorestagno.lastdone.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.riccardorestagno.lastdone.R
import com.riccardorestagno.lastdone.domain.Item
import com.riccardorestagno.lastdone.domain.dueWords
import com.riccardorestagno.lastdone.domain.headline
import com.riccardorestagno.lastdone.domain.inOrder
import com.riccardorestagno.lastdone.domain.isLong
import com.riccardorestagno.lastdone.domain.lastWords
import com.riccardorestagno.lastdone.domain.longWords
import com.riccardorestagno.lastdone.domain.sinceWords
import com.riccardorestagno.lastdone.domain.usualDays
import com.riccardorestagno.lastdone.domain.usualRepeat
import com.riccardorestagno.lastdone.domain.words
import java.time.LocalDate

/** The room that a widget has, in dp. */
data class WidgetSize(val width: Int, val height: Int)

/**
 * Draws the widget. The launcher shows what this builds, at any size up to the whole page. The [size] only
 * decides what a small one leaves out, and is null when the launcher has not told it. Without a [widgetId] it is
 * a picture of a widget, on which a tap does nothing.
 */
class WidgetViews(private val context: Context, private val look: WidgetLook, size: WidgetSize?, private val widgetId: Int? = null) {
    private val colors = look.palette(context)
    private val width = size?.width ?: Int.MAX_VALUE
    private val height = size?.height ?: Int.MAX_VALUE
    private val hasHeader = look.hasHeader && height >= 120

    /** Too narrow for the time beside the name: it goes under it. */
    private val isNarrow = width < 220

    /** Too low for an item with all of its details. Its own page has the rest. */
    private val isLow = height < 260

    /** With [openItem], that item's details show under its name. */
    fun build(items: List<Item>, today: LocalDate, openItem: Long? = null): RemoteViews {
        val shown = items.shownBy(look.shown, today).inOrder(today).take(MOST_ROWS)
        return RemoteViews(context.packageName, R.layout.widget).apply {
            // The launcher leaves the corners alone when the root is `background` and clips itself.
            setInt(android.R.id.background, "setBackgroundColor", colors.background)
            setViewOutlinePreferredRadius(android.R.id.background, look.corners.toFloat(), TypedValue.COMPLEX_UNIT_DIP)

            setViewVisibility(R.id.header, if (hasHeader) View.VISIBLE else View.GONE)
            text(R.id.title, headline(items, today), 17, colors.text)
            setInt(R.id.add, "setColorFilter", colors.text)

            text(R.id.empty, if (items.isEmpty()) "Tap to add the first thing" else "Nothing due", 15, colors.softText)
            setViewVisibility(R.id.empty, if (shown.isEmpty()) View.VISIBLE else View.GONE)
            setViewVisibility(R.id.list, if (shown.isEmpty()) View.GONE else View.VISIBLE)

            val rows = RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(true).setViewTypeCount(1)
            shown.forEachIndexed { index, item -> rows.addItem(item.id, row(item, today, isFirst = index == 0, isOpen = item.id == openItem)) }
            setRemoteAdapter(R.id.list, rows.build())
            // The details can reach past the widget's end.
            shown.indexOfFirst { it.id == openItem }.let { if (it >= 0) setScrollPosition(R.id.list, it) }

            if (widgetId != null) {
                setOnClickPendingIntent(R.id.title, open(WidgetTap.list(context)))
                setOnClickPendingIntent(R.id.add, open(WidgetTap.newItem(context)))
                setOnClickPendingIntent(R.id.empty, open(if (items.isEmpty()) WidgetTap.newItem(context) else WidgetTap.list(context)))
                setPendingIntentTemplate(R.id.list, WidgetTap.template(context))
            }
        }
    }

    /** The launcher draws a new row over an old one, so everything is set for each of them. */
    private fun row(item: Item, today: LocalDate, isFirst: Boolean, isOpen: Boolean) = RemoteViews(context.packageName, R.layout.widget_row).apply {
        val name = item.name.take(MOST_LETTERS)
        val isLong = item.isLong(today)
        val since = item.sinceWords(today)
        val sinceColor = when {
            item.isDue(today) -> colors.accent
            isLong -> colors.text
            else -> colors.softText
        }

        setInt(R.id.line, "setBackgroundColor", colors.line)
        setViewVisibility(R.id.line, if (isFirst && !hasHeader) View.INVISIBLE else View.VISIBLE)

        text(R.id.name, if (isOpen) name.styled(StyleSpan(Typeface.BOLD)) else name, 17, colors.text)
        for ((id, isShown) in listOf(R.id.since to !isNarrow, R.id.since_below to isNarrow)) {
            text(id, if (isLong) "•  $since" else since, 15, sinceColor)
            setContentDescription(id, if (isLong) "$since, longer than usual" else since)
            setViewVisibility(id, if (isShown) View.VISIBLE else View.GONE)
        }

        setViewVisibility(R.id.details, if (isOpen) View.VISIBLE else View.GONE)
        text(R.id.facts, if (isOpen) facts(item, today) else "", 15, colors.softText)
        for ((id, isShown) in listOf(R.id.open to (width >= 250), R.id.open_below to (width < 250))) {
            text(id, "Open", 15, colors.text)
            setColorStateList(id, "setBackgroundTintList", ColorStateList.valueOf(colors.softText))
            setContentDescription(id, "Open $name")
            setViewVisibility(id, if (isShown) View.VISIBLE else View.GONE)
            setOnClickFillInIntent(id, WidgetTap.item(item.id))
        }
        if (widgetId != null) setOnClickFillInIntent(R.id.row, WidgetTap.details(widgetId, item.id.takeUnless { isOpen }))
    }

    private fun facts(item: Item, today: LocalDate) = SpannableStringBuilder(item.lastWords(today)).apply {
        val due = item.dueWords(today)?.let { "Due $it" } ?: "No due date"
        append("\n").append(if (item.isDue(today)) due.styled(ForegroundColorSpan(colors.accent)) else due)
        if (isLow) return@apply
        item.repeat?.let { append("\n").append(it.words()) }
        if (item.isOnlyTracked) item.usualDays()?.let { append("\nUsually ").append(usualRepeat(it).words().replaceFirstChar(Char::lowercase)) }
        item.longWords(today)?.let { append("\n").append(it.styled(ForegroundColorSpan(colors.text))) }
        if (item.note.isNotEmpty()) append("\n").append(item.note.take(MOST_LETTERS))
    }

    private fun CharSequence.styled(style: Any) = SpannableStringBuilder(this).apply { setSpan(style, 0, length, Spannable.SPAN_INCLUSIVE_EXCLUSIVE) }

    private fun RemoteViews.text(id: Int, words: CharSequence, size: Int, color: Int) {
        setTextViewText(id, words)
        setTextColor(id, color)
        setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, size * look.textSize / 100f)
    }

    private fun open(intent: Intent): PendingIntent =
        PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private companion object {
        /** What reaches the launcher in one go is limited to about 1 MB. The app itself lists everything. */
        const val MOST_ROWS = 100

        /** Of a name or a note, more than the lines that are shown can hold. A pasted page would fill the message. */
        const val MOST_LETTERS = 150
    }
}

/** What is due keeps showing for the rest of the day once it is done, so that it can be found again to undo it. */
fun List<Item>.shownBy(shown: Shown, today: LocalDate): List<Item> = when (shown) {
    Shown.ALL -> this
    Shown.DUE -> filter { it.isDue(today) || it.undoReset(today).isDue(today) }
    Shown.TRACKED -> filter { it.undoReset(today).isOnlyTracked }
}
