package com.riccardorestagno.lastdone.widget

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.view.View
import android.widget.ListView
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.riccardorestagno.lastdone.App
import com.riccardorestagno.lastdone.R
import com.riccardorestagno.lastdone.app
import com.riccardorestagno.lastdone.context
import com.riccardorestagno.lastdone.domain.Item
import com.riccardorestagno.lastdone.ui.MainActivity
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.xmlpull.v1.XmlPullParser

@RunWith(AndroidJUnit4::class)
class WidgetTapTest {
    private val app: App = context.app

    private fun tap(intent: Intent) = Robolectric.buildActivity(WidgetTapActivity::class.java, intent).create().get().also {
        assertTrue("it has no window, so it has to end at once", it.isFinishing)
    }

    @Test
    fun `a tap on a row stays on the Home screen`() {
        tap(WidgetTap.details(widgetId = 3, itemId = 7))
        assertEquals(ComponentName(context, WidgetTap.DetailsReceiver::class.java), shadowOf(app).broadcastIntents.last().component)
        assertNull(shadowOf(app).nextStartedActivity)
    }

    @Test
    fun `the details show in the widget that was tapped, until something changes`() {
        val manager = shadowOf(AppWidgetManager.getInstance(context))
        val (tapped, other) = List(2) { manager.createWidget(LastDoneWidget::class.java, R.layout.widget) }
        // Android fills the list only of a widget that hangs in a launcher.
        for (id in listOf(tapped, other)) AppWidgetHostView(context).addView(manager.getViewFor(id))
        val (plant, _) = runBlocking { listOf("Water plant", "Haircut").map { app.store.add(Item(name = it, created = LocalDate.now())) } }
        fun openRows(widgetId: Int) = manager.getViewFor(widgetId).findViewById<ListView>(R.id.list).let { list ->
            (0 until list.adapter.count).map { list.adapter.getView(it, null, list) }
                .filter { it.findViewById<View>(R.id.details).isVisible }.map { it.findViewById<TextView>(R.id.name).text.toString() }
        }

        runBlocking {
            app.widgets.refresh()
            app.widgets.open(tapped, plant)
        }
        assertEquals(listOf("Water plant"), openRows(tapped))
        assertEquals(emptyList<String>(), openRows(other))

        runBlocking { app.widgets.resize(tapped) }
        assertEquals("a launcher can report a size after a tap", listOf("Water plant"), openRows(tapped))

        runBlocking { app.store.change(plant) { it.reset(LocalDate.now()) } }
        assertEquals(emptyList<String>(), openRows(tapped))
    }

    @Test
    fun `Open leads to that item in the app`() {
        tap(WidgetTap.item(7))
        val opened = shadowOf(app).nextStartedActivity
        assertEquals(MainActivity.intent(context, itemId = 7).data, opened.data)
        assertEquals(ComponentName(context, MainActivity::class.java), opened.component)
    }

    @Test
    fun `an empty tap does nothing`() {
        tap(Intent())
        assertNull(shadowOf(app).nextStartedActivity)
    }

    @Test
    fun `the two pages that the title and the plus open are told apart`() {
        assertTrue(!WidgetTap.list(context).filterEquals(WidgetTap.newItem(context)))
    }

    /** With a largest size set, a launcher would stop the widget short of the page's edges. */
    @Test
    fun `nothing limits how large a widget gets`() {
        val packages = context.packageManager
        val providers = packages.queryBroadcastReceivers(Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE), PackageManager.GET_META_DATA)
        assertEquals(2, providers.size)
        for (provider in providers) {
            val xml = provider.activityInfo.loadXmlMetaData(packages, AppWidgetManager.META_DATA_APPWIDGET_PROVIDER)
            while (xml.eventType != XmlPullParser.START_TAG) xml.next()
            fun setting(id: Int): String? = (0 until xml.attributeCount).find { xml.getAttributeNameResource(it) == id }?.let(xml::getAttributeValue)
            assertEquals("0x${AppWidgetProviderInfo.RESIZE_BOTH}", setting(android.R.attr.resizeMode))
            assertNull(setting(android.R.attr.maxResizeWidth))
            assertNull(setting(android.R.attr.maxResizeHeight))
        }
    }

    @Test
    fun `the word on top changes the order of the widget that was tapped, and back`() {
        val manager = shadowOf(AppWidgetManager.getInstance(context))
        val (tapped, other) = List(2) { manager.createWidget(LastDoneWidget::class.java, R.layout.widget) }
        for (id in listOf(tapped, other)) AppWidgetHostView(context).addView(manager.getViewFor(id))
        runBlocking {
            app.store.add(Item(name = "Haircut", created = LocalDate.now()))
            app.store.add(Item(name = "Dentist", due = LocalDate.now(), created = LocalDate.now()))
        }
        fun names(widgetId: Int) = manager.getViewFor(widgetId).findViewById<ListView>(R.id.list).let { list ->
            (0 until list.adapter.count).map { list.adapter.getView(it, null, list).findViewById<TextView>(R.id.name).text.toString() }
        }
        fun word(widgetId: Int) = manager.getViewFor(widgetId).findViewById<TextView>(R.id.sort_word).text.toString()

        runBlocking { app.widgets.sort(tapped) }
        assertEquals("By time" to listOf("Dentist", "Haircut"), word(tapped) to names(tapped))
        runBlocking { app.widgets.refresh() }
        assertEquals("it stays after a change", listOf("Dentist", "Haircut"), names(tapped))
        assertEquals("My order" to listOf("Haircut", "Dentist"), word(other) to names(other))

        runBlocking { app.widgets.sort(tapped) }
        assertEquals("My order" to listOf("Haircut", "Dentist"), word(tapped) to names(tapped))

        manager.getViewFor(tapped).findViewById<View>(R.id.sort).performClick()
        val sent = shadowOf(app).broadcastIntents.last()
        assertEquals(ComponentName(context, WidgetTap.SortReceiver::class.java), sent.component)
        assertEquals(tapped, sent.getIntExtra("widget", 0))
    }
}
