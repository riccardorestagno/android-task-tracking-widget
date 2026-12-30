package com.riccardorestagno.lastdone.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.riccardorestagno.lastdone.App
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
    fun `a tap on a ring marks the item done, and the next one takes it back`() {
        val id = runBlocking { app.store.add(Item(name = "Water plant", created = LocalDate.now())) }
        for (isDone in listOf(true, false)) {
            tap(WidgetTap.done(id, isDone))
            val sent = shadowOf(app).broadcastIntents.last()
            assertEquals(ComponentName(context, WidgetTap.DoneReceiver::class.java), sent.component)
            runBlocking {
                app.store.setDone(id, sent.getBooleanExtra("set-done", !isDone), LocalDate.now())
                assertEquals(isDone, app.store.get(id)!!.isDoneOn(LocalDate.now()))
            }
        }
    }

    @Test
    fun `a tap on a row opens that item`() {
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
}
