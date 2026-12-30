package com.riccardorestagno.lastdone.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.riccardorestagno.lastdone.R
import com.riccardorestagno.lastdone.domain.Item
import com.riccardorestagno.lastdone.domain.headline
import com.riccardorestagno.lastdone.domain.inOrder
import com.riccardorestagno.lastdone.domain.sinceWords
import com.riccardorestagno.lastdone.domain.whenWords
import com.riccardorestagno.lastdone.domain.words
import java.time.LocalDate
import kotlin.math.roundToInt

/** The room that a widget has, in dp. */
data class WidgetSize(val width: Int, val height: Int)

/**
 * Draws the widget. The launcher shows what this builds, at any size up to the whole page. The [size] only
 * decides what a small one leaves out, and is null when the launcher has not told it.
 */
class WidgetViews(private val context: Context, private val look: WidgetLook, size: WidgetSize?) {
    private val colors = look.palette(context)
    private val width = size?.width ?: Int.MAX_VALUE
    private val hasHeader = look.hasHeader && (size?.height ?: Int.MAX_VALUE) >= 120

    /** Too narrow for the time beside the name: it goes under it, in place of the details. */
    private val isTiny = width < 170

    fun build(items: List<Item>, today: LocalDate): RemoteViews {
        val shown = items.shownBy(look.shown, today).inOrder(today)
        return RemoteViews(context.packageName, R.layout.widget).apply {
            // The launcher leaves the corners alone when the root is `background` and clips itself.
            setInt(android.R.id.background, "setBackgroundColor", colors.background)
            setViewOutlinePreferredRadius(android.R.id.background, look.corners.toFloat(), TypedValue.COMPLEX_UNIT_DIP)

            setViewVisibility(R.id.header, if (hasHeader) View.VISIBLE else View.GONE)
            text(R.id.title, headline(items, today), if (isTiny) 15 else 22, colors.text)
            setInt(R.id.add_disc, "setColorFilter", colors.accent)
            setInt(R.id.add_icon, "setColorFilter", colors.onAccent)
            setOnClickPendingIntent(R.id.title, open(WidgetTap.list(context)))
            setOnClickPendingIntent(R.id.add, open(WidgetTap.newItem(context)))

            text(R.id.empty, if (items.isEmpty()) "Tap to add the first thing" else "Nothing due", 15, colors.softText)
            setOnClickPendingIntent(R.id.empty, open(if (items.isEmpty()) WidgetTap.newItem(context) else WidgetTap.list(context)))
            setViewVisibility(R.id.empty, if (shown.isEmpty()) View.VISIBLE else View.GONE)
            setViewVisibility(R.id.list, if (shown.isEmpty()) View.GONE else View.VISIBLE)

            val rows = RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(true).setViewTypeCount(1)
            shown.take(MOST_ROWS).forEach { rows.addItem(it.id, row(it, today)) }
            setRemoteAdapter(R.id.list, rows.build())
            setPendingIntentTemplate(R.id.list, WidgetTap.template(context))
        }
    }

    fun row(item: Item, today: LocalDate): RemoteViews = RemoteViews(context.packageName, R.layout.widget_row).apply {
        val isDone = item.isDoneOn(today)
        val isDue = item.isDue(today)
        val progress = item.progress(today)

        val name = item.name.take(MOST_LETTERS)

        text(R.id.name, name, 15, colors.text)
        text(R.id.since, item.sinceWords(today), 15, colors.text)
        setViewVisibility(R.id.since, if (isTiny) View.GONE else View.VISIBLE)

        setViewVisibility(R.id.bar, if (look.hasBars && progress != null) View.VISIBLE else View.GONE)
        setProgressBar(R.id.bar, 100, ((progress ?: 0f) * 100).roundToInt(), false)
        setColorStateList(R.id.bar, "setProgressTintList", ColorStateList.valueOf(if (isDue) colors.accent else colors.softText))
        setColorStateList(R.id.bar, "setProgressBackgroundTintList", ColorStateList.valueOf(colors.track))

        setViewVisibility(R.id.details, if (look.hasDetails || isTiny) View.VISIBLE else View.GONE)
        text(R.id.due, if (isTiny) item.sinceWords(today) else item.whenWords(today), 13, if (isDue) colors.accent else colors.softText)
        text(R.id.extra, item.note.take(MOST_LETTERS).ifEmpty { item.repeat?.words().orEmpty() }, 13, colors.softText)
        setViewVisibility(R.id.extra, if (width < 250) View.GONE else View.VISIBLE)

        setImageViewResource(R.id.ring, if (isDone) R.drawable.disc else R.drawable.ring)
        setInt(R.id.ring, "setColorFilter", if (isDone) colors.accent else colors.softText)
        setViewVisibility(R.id.check, if (isDone) View.VISIBLE else View.GONE)
        setInt(R.id.check, "setColorFilter", colors.onAccent)
        setContentDescription(R.id.tick, if (isDone) "Undo $name" else "Mark $name as done today")

        setOnClickFillInIntent(R.id.row, WidgetTap.item(item.id))
        setOnClickFillInIntent(R.id.tick, WidgetTap.done(item.id, !isDone))
    }

    private fun RemoteViews.text(id: Int, words: String, size: Int, color: Int) {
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

/** What is due keeps showing for the rest of the day once it is done, so that a tap can be taken back. */
fun List<Item>.shownBy(shown: Shown, today: LocalDate): List<Item> = when (shown) {
    Shown.ALL -> this
    Shown.DUE -> filter { it.isDue(today) || it.undoReset(today).isDue(today) }
    Shown.TRACKED -> filter { it.undoReset(today).isOnlyTracked }
}
