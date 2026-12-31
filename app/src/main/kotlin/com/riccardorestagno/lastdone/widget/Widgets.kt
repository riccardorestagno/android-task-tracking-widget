package com.riccardorestagno.lastdone.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import com.riccardorestagno.lastdone.app
import com.riccardorestagno.lastdone.data.ItemStore
import com.riccardorestagno.lastdone.runInBackground
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The widget, which can be resized up to the whole page of the Home screen. */
open class LastDoneWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        runInBackground(context) { context.app.widgets.refresh(ids) }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        runInBackground(context) { context.app.widgets.resize(id) }

    override fun onDeleted(context: Context, ids: IntArray) = context.app.looks.remove(ids)

    override fun onRestored(context: Context, oldIds: IntArray, newIds: IntArray) = context.app.looks.move(oldIds, newIds)
}

/** The same widget, which takes a whole empty page when it is added. */
class FullPageWidget : LastDoneWidget()

/** Finds the widgets on the Home screen and draws them again. */
class Widgets(private val context: Context, private val store: ItemStore, private val looks: LookStore) {
    private val manager: AppWidgetManager = AppWidgetManager.getInstance(context)
    private val drawing = Mutex()

    /** The widgets with an item whose details show. It is lost with the process, which only closes them at the next drawing. */
    private val openItems = ConcurrentHashMap<Int, Long>()

    fun ids(): IntArray = providers().flatMap { manager.getAppWidgetIds(it).asList() }.toIntArray()

    /** Draws them with every item closed: after a change to an item, each hour and on a new day. */
    suspend fun refresh(ids: IntArray = ids()) {
        for (id in ids) openItems.remove(id)
        draw(ids)
    }

    /** Shows the details of an item in one widget, or with null of none. */
    suspend fun open(id: Int, item: Long?) {
        if (item == null) openItems.remove(id) else openItems[id] = item
        draw(intArrayOf(id))
    }

    /** Changes one widget between the order of one's own and by time, from the top and with every item closed. */
    suspend fun sort(id: Int) {
        drawing.withLock { LocalDate.now().let { today -> looks.setByTime(id, !looks.isByTime(id, today), today) } }
        openItems.remove(id)
        draw(intArrayOf(id), isFromTop = true)
    }

    /** A launcher can report a size at any time, also right after a tap, so what is open stays open. */
    suspend fun resize(id: Int) = draw(intArrayOf(id))

    /** One at a time, so that a slower drawing never puts older items over newer ones. */
    private suspend fun draw(ids: IntArray, isFromTop: Boolean = false): Unit = drawing.withLock {
        val items = if (ids.isEmpty()) emptyList() else store.all()
        for (id in ids) {
            looks.settle(id)
            val today = LocalDate.now()
            val views = WidgetViews(context, looks[id], size(id), id)
            manager.updateAppWidget(id, views.build(items, today, openItems[id], looks.isByTime(id, today), isFromTop))
        }
    }

    /** Asks the launcher to add a widget. False when the launcher cannot be asked. */
    fun add(isFullPage: Boolean): Boolean {
        val (resizable, fullPage) = providers()
        return manager.isRequestPinAppWidgetSupported && manager.requestPinAppWidget(if (isFullPage) fullPage else resizable, null, null)
    }

    /** How large a widget is while the phone is upright. Null when the launcher has not told it. */
    fun size(id: Int): WidgetSize? {
        val options = manager.getAppWidgetOptions(id)
        val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
        val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        return if (width > 0 && height > 0) WidgetSize(width, height) else null
    }

    private fun providers() = listOf(LastDoneWidget::class.java, FullPageWidget::class.java).map { ComponentName(context, it) }
}
