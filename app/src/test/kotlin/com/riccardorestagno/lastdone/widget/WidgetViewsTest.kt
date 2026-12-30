package com.riccardorestagno.lastdone.widget

import android.appwidget.AppWidgetHostView
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Parcel
import android.view.View
import android.widget.FrameLayout
import android.widget.ListView
import android.widget.RemoteViews
import android.widget.TextView
import androidx.core.graphics.createBitmap
import androidx.core.view.isVisible
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.riccardorestagno.lastdone.R
import com.riccardorestagno.lastdone.context
import com.riccardorestagno.lastdone.domain.Item
import com.riccardorestagno.lastdone.domain.Repeat
import com.riccardorestagno.lastdone.domain.RepeatUnit
import java.io.File
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadow.api.Shadow.directlyOn
import org.robolectric.util.ReflectionHelpers.ClassParameter

/** Shows the widget the way a launcher does, and looks at what came out. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [31, 37], qualifiers = "w411dp-h891dp-xhdpi")
class WidgetViewsTest {
    private val today = LocalDate.of(2026, 12, 30)

    private val items = listOf(
        item(1, "Water plant", Repeat(1, RepeatUnit.WEEK), 8),
        item(2, "Change the water filter of the coffee machine", Repeat(2, RepeatUnit.MONTH), 40, note = "The one under the sink"),
        item(3, "Haircut", null, 21),
        item(4, "Go to the gym", Repeat(3, RepeatUnit.DAY), 0, 4),
        item(5, "Call grandma", null, 400),
        item(6, "Fertilize plant", Repeat(3, RepeatUnit.MONTH), 30, note = "1 cap for 4 L"),
        item(7, "Clean the oven", null),
    )

    private fun item(id: Long, name: String, repeat: Repeat?, vararg daysAgo: Long, note: String = "") =
        Item(id, name, note, repeat, created = today.minusDays(3), resets = daysAgo.map(today::minusDays))

    @Before
    fun speakEnglish() = Locale.setDefault(Locale.US)

    private fun show(look: WidgetLook = WidgetLook(), width: Int = 380, height: Int = 700, items: List<Item> = this.items): AppWidgetHostView {
        val density = context.resources.displayMetrics.density
        val host = AppWidgetHostView(context).apply { setAppWidget(0, null) }
        // Android's own code: Robolectric puts a shorter one in its place, which leaves lists out.
        val views = WidgetViews(context, look, WidgetSize(width, height)).build(items, today)
        directlyOn<Any?, AppWidgetHostView>(host, AppWidgetHostView::class.java, "updateAppWidget", ClassParameter.from(RemoteViews::class.java, views))
        val room = FrameLayout(context).apply { addView(host, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT) }
        repeat(2) {
            room.measure(exactly(width * density), exactly(height * density))
            room.layout(0, 0, room.measuredWidth, room.measuredHeight)
            shadowOf(android.os.Looper.getMainLooper()).idle()
        }
        return host
    }

    private fun exactly(size: Float) = View.MeasureSpec.makeMeasureSpec(size.toInt(), View.MeasureSpec.EXACTLY)

    /** Paints it over a made-up wallpaper. With PICTURES=1 the picture is kept in app/build/pictures. */
    private fun AppWidgetHostView.paint(name: String): Bitmap = createBitmap(width, height).also { picture ->
        val canvas = Canvas(picture)
        val wallpaper = LinearGradient(0f, 0f, width.toFloat(), height.toFloat(), 0xFF3B5B8C.toInt(), 0xFFB46A55.toInt(), Shader.TileMode.CLAMP)
        canvas.drawPaint(Paint().apply { shader = wallpaper })
        draw(canvas)
        if (System.getenv("PICTURES") != null) {
            val file = File("build/pictures/$name.png").apply { parentFile!!.mkdirs() }
            file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun AppWidgetHostView.rows() = findViewById<ListView>(R.id.list).let { list -> (0 until list.childCount).map(list::getChildAt) }

    private fun View.words(id: Int) = findViewById<TextView>(id).text.toString()

    @Test
    fun `it fills its room at any size, up to the whole screen`() {
        for ((width, height) in listOf(130 to 100, 130 to 200, 180 to 200, 380 to 180, 380 to 700, 411 to 891, 891 to 411)) {
            val host = show(width = width, height = height)
            val density = context.resources.displayMetrics.density
            val ground = host.findViewById<View>(android.R.id.background)
            assertEquals("$width x $height", (width * density).toInt() to (height * density).toInt(), ground.width to ground.height)
            assertTrue("$width x $height shows a row", host.rows().isNotEmpty())
            host.paint("size-${width}x$height")
        }
    }

    @Test
    fun `the smallest one keeps the name and the time`() {
        val host = show(width = 130, height = 60)
        assertFalse(host.findViewById<View>(R.id.header).isVisible)
        assertEquals("Water plant", host.rows()[0].words(R.id.name))
        assertEquals("1w 1d", host.rows()[0].words(R.id.due))
        assertEquals("nothing of the name is cut", 0, host.rows()[0].findViewById<TextView>(R.id.name).layout.let { it.getEllipsisCount(it.lineCount - 1) })
    }

    @Test
    fun `a ring is empty until the item is done`() {
        val picture = show(WidgetLook(background = Color.RED, hasHeader = false)).let { host ->
            val ring = host.rows()[0].findViewById<View>(R.id.ring)
            createBitmap(ring.width, ring.height).also { ring.draw(Canvas(it)) }
        }
        assertEquals(0, Color.alpha(picture.getPixel(picture.width / 2, picture.height / 2)))
        assertTrue(Color.alpha(picture.getPixel(picture.width / 2, picture.height / 24)) > 100)
    }

    @Test
    fun `the whole list shows on a full page, what is due first`() {
        val host = show()
        assertEquals("1 due", host.words(R.id.title))
        assertEquals(
            listOf("Water plant", "Go to the gym", "Change the water filter of the coffee machine", "Fertilize plant", "Clean the oven", "Call grandma", "Haircut"),
            host.rows().map { it.words(R.id.name) },
        )
        assertEquals("1d late", host.rows()[0].words(R.id.due))
    }

    @Test
    fun `what is only tracked has no bar and no due date`() {
        val haircut = show().rows().last()
        assertEquals("3w", haircut.words(R.id.since))
        assertEquals("Last Dec 9", haircut.words(R.id.due))
        assertEquals("", haircut.words(R.id.extra))
        assertFalse(haircut.findViewById<View>(R.id.bar).isVisible)
    }

    @Test
    fun `a ring says what a tap on it does`() {
        val rows = show().rows()
        assertEquals("Mark Water plant as done today", rows[0].findViewById<View>(R.id.tick).contentDescription)
        assertEquals("Undo Go to the gym", rows[1].findViewById<View>(R.id.tick).contentDescription)
        assertTrue(rows[1].findViewById<View>(R.id.check).isVisible)
    }

    @Test
    fun `the background can be any color and let the wallpaper through`() {
        fun middle(look: WidgetLook, name: String) = show(look, items = emptyList()).paint(name).getPixel(20, 700)
        val wallpaper = middle(WidgetLook(opacity = 0), "clear")
        val red = middle(WidgetLook(background = Color.RED), "red")
        val half = middle(WidgetLook(background = Color.BLACK, opacity = 50), "half")
        assertEquals(Color.RED, red)
        assertEquals(Color.red(wallpaper) / 2f, Color.red(half).toFloat(), 2f)
        assertTrue(Color.blue(wallpaper) > 60)
    }

    @Test
    fun `corners go from square to round`() {
        fun corner(corners: Int) = show(WidgetLook(background = Color.RED, corners = corners)).findViewById<View>(android.R.id.background)
        for (corners in listOf(0, 48)) {
            val outline = android.graphics.Outline()
            corner(corners).outlineProvider.getOutline(corner(corners), outline)
            assertEquals(corners * context.resources.displayMetrics.density, outline.radius, 1f)
        }
    }

    @Test
    fun `parts can be turned off`() {
        val host = show(WidgetLook(hasHeader = false, hasBars = false, hasDetails = false, corners = 0))
        assertFalse(host.findViewById<View>(R.id.header).isVisible)
        assertFalse(host.rows()[0].findViewById<View>(R.id.bar).isVisible)
        assertFalse(host.rows()[0].findViewById<View>(R.id.details).isVisible)
        host.paint("plain")
    }

    @Test
    fun `it can show only what is due, or only what is tracked`() {
        fun names(shown: Shown) = show(WidgetLook(shown = shown)).rows().map { it.words(R.id.name) }
        assertEquals("what was due and is done today stays until tomorrow", listOf("Water plant", "Go to the gym"), names(Shown.DUE))
        assertEquals(listOf("Clean the oven", "Call grandma", "Haircut"), names(Shown.TRACKED))
    }

    /** All of it goes to the launcher in one message, and Android drops one that nears 1 MB. */
    @Test
    fun `a very long list stays small enough to send`() {
        val page = "A whole page that was pasted. ".repeat(1_000)
        val many = (1L..500L).map { item(it, page, Repeat(2, RepeatUnit.WEEK), it % 40, note = page) }
        val parcel = Parcel.obtain()
        WidgetViews(context, WidgetLook(), size = null).build(many, today).writeToParcel(parcel, 0)
        assertTrue("${parcel.dataSize()} bytes", parcel.dataSize() < 500_000)
        parcel.recycle()
    }

    @Test
    fun `an empty widget invites to add something`() {
        val host = show(items = emptyList())
        assertTrue(host.findViewById<View>(R.id.empty).isVisible)
        assertEquals("Tap to add the first thing", host.words(R.id.empty))
        assertEquals("Nothing due", show(WidgetLook(shown = Shown.DUE), items = items.filter { it.isOnlyTracked }).words(R.id.empty))
    }

    @Test
    fun `it is drawn in every preset and text size`() {
        for (preset in Preset.entries) show(preset.on(WidgetLook()), height = 420).paint("preset-${preset.name.lowercase()}")
        show(WidgetLook(textSize = 160), height = 420).paint("text-largest")
        show(WidgetLook(textSize = 80), height = 420).paint("text-smallest")
        show(WidgetLook(usesWallpaper = true), height = 420).paint("wallpaper-colors")
    }
}
