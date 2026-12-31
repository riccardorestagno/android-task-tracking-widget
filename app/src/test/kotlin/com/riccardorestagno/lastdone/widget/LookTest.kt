package com.riccardorestagno.lastdone.widget

import android.content.Context
import android.graphics.Color
import androidx.core.content.edit
import androidx.core.graphics.ColorUtils
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.riccardorestagno.lastdone.context
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LookTest {
    private val looks = LookStore(context)
    private val clear = Preset.CLEAR.on(WidgetLook())
    private val paper = Preset.PAPER.on(WidgetLook())

    @Test
    fun `transparency reaches from solid to fully see-through`() {
        assertEquals(255, Color.alpha(WidgetLook(opacity = 100).palette(context).background))
        assertEquals(127, Color.alpha(WidgetLook(opacity = 50).palette(context).background))
        assertEquals(0, Color.alpha(clear.palette(context).background))
        assertEquals("the text stays solid", 255, Color.alpha(clear.palette(context).text))
    }

    @Test
    fun `every solid preset can be read`() {
        for (preset in Preset.entries) {
            val look = preset.on(WidgetLook())
            assertTrue("$preset text", ColorUtils.calculateContrast(look.text, look.background) >= 7)
            assertTrue("$preset accent", ColorUtils.calculateContrast(look.accent, look.background) >= 4.5)
        }
    }

    @Test
    fun `a preset changes the colors and keeps the other choices`() {
        val look = WidgetLook(corners = 0, textSize = 130, shown = Shown.DUE, hasHeader = false, usesWallpaper = true)
        assertEquals(look.copy(background = paper.background, text = paper.text, accent = paper.accent, usesWallpaper = false), Preset.PAPER.on(look))
    }

    @Test
    fun `each widget keeps its own look, and a new one starts with the latest`() {
        assertEquals(LookStore.FIRST, looks[1])
        looks.settle(1)
        looks[2] = paper
        assertEquals(LookStore.FIRST, looks[1])
        assertEquals(paper, looks[2])
        assertEquals(paper, looks[3])
        assertEquals("they are kept", paper, LookStore(context)[2])
    }

    @Test
    fun `looks follow the widgets to a new phone and go with a removed one`() {
        looks[1] = paper
        looks[2] = clear
        looks.move(intArrayOf(1, 2), intArrayOf(2, 7))
        assertEquals(paper, looks[2])
        assertEquals(clear, looks[7])

        looks[8] = WidgetLook()
        looks.remove(intArrayOf(7))
        assertEquals(WidgetLook(), looks[7])
    }

    /** The defaults can be others in a later version. */
    @Test
    fun `a look is kept whole, also where it is the default`() {
        val saved = context.getSharedPreferences("widget-looks", Context.MODE_PRIVATE)
        saved.edit { putString("2", """{"opacity":40}""") }
        looks[1] = WidgetLook()
        looks.settle(2)
        for (id in listOf("1", "2")) for (part in listOf("background", "text", "accent", "opacity", "corners", "textSize", "shown", "hasHeader")) {
            assertTrue("$id $part", "\"$part\":" in saved.getString(id, null)!!)
        }
        assertEquals("written by 0.0.1", WidgetLook(opacity = 40), looks[2])
    }

    @Test
    fun `a look that still has bars and details keeps the rest`() {
        context.getSharedPreferences("widget-looks", Context.MODE_PRIVATE).edit { putString("1", """{"opacity":40,"corners":8,"hasBars":true,"hasDetails":false}""") }
        assertEquals("written by 0.1.0", WidgetLook(opacity = 40, corners = 8), looks[1])
    }

    @Test
    fun `a widget goes by time for the day on which it was tapped`() {
        val today = LocalDate.of(2026, 12, 30)
        looks.setByTime(1, true, today)
        assertTrue(looks.isByTime(1, today))
        assertFalse("another widget", looks.isByTime(2, today))
        assertFalse("the next day", looks.isByTime(1, today.plusDays(1)))
        looks.setByTime(1, false, today)
        assertFalse(looks.isByTime(1, today))

        looks.setByTime(1, true, today)
        looks.remove(intArrayOf(1))
        assertFalse(looks.isByTime(1, today))
    }
}
