package com.riccardorestagno.lastdone.widget

import android.app.Activity
import android.app.Application
import android.appwidget.AppWidgetHostView
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.os.Looper
import android.os.Parcel
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ListView
import android.widget.ProgressBar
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
import java.time.Duration
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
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

    private fun show(look: WidgetLook = WidgetLook(), width: Int = 380, height: Int = 700, items: List<Item> = this.items, openItem: Long? = null, isByTime: Boolean = false): AppWidgetHostView {
        val density = context.resources.displayMetrics.density
        val host = AppWidgetHostView(context).apply { setAppWidget(0, null) }
        val page = Robolectric.buildActivity(Activity::class.java).setup().get()
        page.addContentView(host, ViewGroup.LayoutParams((width * density).toInt(), (height * density).toInt()))
        // An item opens in a widget that is there already: the launcher changes its views and keeps where it was scrolled to.
        for (open in listOfNotNull(0L, openItem)) {
            val views = WidgetViews(context, look, WidgetSize(width, height), widgetId = 5).build(items, today, open, isByTime)
            // Android's own code: Robolectric puts a shorter one in its place, which leaves lists out.
            directlyOn<Any?, AppWidgetHostView>(host, AppWidgetHostView::class.java, "updateAppWidget", ClassParameter.from(RemoteViews::class.java, views))
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        }
        return host
    }

    /** Paints it over a made-up wallpaper. With PICTURES=1 the picture is kept in app/build/pictures. */
    private fun View.paint(name: String): Bitmap = createBitmap(width, height).also { picture ->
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
        assertEquals("8 days ago", host.rows()[0].words(R.id.ago_below))
        assertEquals("nothing of the name is cut", 0, host.rows()[0].findViewById<TextView>(R.id.name).layout.let { it.getEllipsisCount(it.lineCount - 1) })
    }

    @Test
    fun `the whole list shows on a full page, in the order of one's own or by time`() {
        assertEquals(items.map { it.name }, show().rows().map { it.words(R.id.name) })
        val host = show(isByTime = true)
        assertEquals(listOf("Last time", "1 due", "By time"), listOf(R.id.title, R.id.due_count, R.id.sort_word).map { host.words(it) })
        assertEquals(
            listOf("Water plant", "Go to the gym", "Change the water filter of the coffee machine", "Fertilize plant", "Clean the oven", "Call grandma", "Haircut"),
            host.rows().map { it.words(R.id.name) },
        )
        assertEquals("8 days ago", host.rows()[0].words(R.id.ago))
        assertTrue("nothing is open", host.rows().none { it.findViewById<View>(R.id.details).isVisible })
    }

    @Test
    fun `an item opens in place, with what there is to know and a way into the app`() {
        fun open(id: Long) = show(openItem = id).also { it.paint("open-$id") }.rows().single { it.findViewById<View>(R.id.details).isVisible }
        assertEquals("Last done Dec 22\nDue Dec 29, 1d late\nEvery week", open(1).words(R.id.facts))
        assertEquals("Last done Nov 20\nDue Jan 20\nEvery 2 months\nThe one under the sink", open(2).words(R.id.facts))
        assertEquals("Last done Dec 9\nNo due date", open(3).words(R.id.facts))
        assertEquals("Not done yet\nNo due date", open(7).words(R.id.facts))
        val low = show(height = 200, openItem = 2).rows().single { it.findViewById<View>(R.id.details).isVisible }
        assertEquals("a low widget leaves the rest to the item's page", "Last done Nov 20\nDue Jan 20", low.words(R.id.facts))
        assertEquals("Open Water plant", open(1).findViewById<View>(R.id.open).contentDescription)
    }

    /** On newer versions the launcher also counts the taps, with a service that the tests don't have. */
    @Test
    @Config(sdk = [31])
    fun `a tap on a row shows its details, another one hides them, and Open leads into the app`() {
        fun sent(tap: (ListView) -> Unit): Intent {
            tap(show(openItem = 1).findViewById(R.id.list))
            return shadowOf(context as Application).nextStartedActivity
        }
        fun tapRow(index: Int) = sent { it.performItemClick(it.getChildAt(index), index, it.getItemIdAtPosition(index)) }
        for ((index, item) in listOf(0 to 0L, 1 to 2L)) {
            val intent = tapRow(index)
            assertEquals(5, intent.getIntExtra("widget", 0))
            assertEquals(item, intent.getLongExtra("item", -1))
        }
        val open = sent { it.getChildAt(0).findViewById<View>(R.id.open).performClick() }
        assertFalse(open.hasExtra("widget"))
        assertEquals(1, open.getLongExtra("item", -1))
    }

    @Test
    fun `the details fit in a widget of any size, with every text size`() {
        for ((width, height) in listOf(130 to 200, 180 to 200, 180 to 420, 250 to 200, 380 to 180, 380 to 420)) for (textSize in listOf(80, 100, 160)) {
            val host = show(WidgetLook(textSize = textSize), width, height, openItem = 2)
            host.paint("open-${width}x$height-$textSize")
            val row = host.rows().single { it.findViewById<View>(R.id.details).isVisible }
            val list = host.findViewById<ListView>(R.id.list)
            val button = listOf(R.id.open, R.id.open_below).map { row.findViewById<TextView>(it) }.single { it.isVisible }
            assertEquals("$width x $height at $textSize %: the button's word is whole", "Open".length to 0, button.layout.getLineEnd(0) to button.layout.getEllipsisCount(0))
            val onList = Rect().also { list.offsetDescendantRectToMyCoords(button, it) }
            // Taller details than the widget start at their top.
            if (row.height <= list.height) assertTrue("$width x $height at $textSize %: it scrolled to the button", onList.top + button.height <= list.height)
        }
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
    fun `the header can be turned off`() {
        val host = show(WidgetLook(hasHeader = false, corners = 0))
        assertFalse(host.findViewById<View>(R.id.header).isVisible)
        host.paint("plain")
    }

    @Test
    fun `it can show only what is due, or only what is tracked`() {
        fun names(shown: Shown) = show(WidgetLook(shown = shown)).rows().map { it.words(R.id.name) }
        assertEquals("what was due and is done today stays until tomorrow", listOf("Water plant", "Go to the gym"), names(Shown.DUE))
        assertEquals(listOf("Haircut", "Call grandma", "Clean the oven"), names(Shown.TRACKED))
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

    /** A launcher refuses a whole layout over one view that it doesn't allow, such as a plain View. */
    @Test
    fun `the pictures for the picker and while loading can be drawn by a launcher`() {
        for ((name, layout) in listOf("picker" to R.layout.widget_preview, "loading" to R.layout.widget_loading)) {
            val room = FrameLayout(context)
            room.addView(RemoteViews(context.packageName, layout).apply(context, room))
            val (width, height) = listOf(300, 220).map { (it * context.resources.displayMetrics.density).toInt() }
            room.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
            room.layout(0, 0, width, height)
            room.paint(name)
        }
    }

    @Test
    fun `it is drawn in every preset and text size`() {
        for (preset in Preset.entries) show(preset.on(WidgetLook()), height = 420).paint("preset-${preset.name.lowercase()}")
        show(WidgetLook(textSize = 160), height = 420).paint("text-largest")
        show(WidgetLook(textSize = 80), height = 420).paint("text-smallest")
        show(WidgetLook(usesWallpaper = true), height = 420).paint("wallpaper-colors")
    }

    @Test
    fun `it marks what takes longer than usual, and says how often it is usually done`() {
        val oven = item(1, "Clean the oven", null, 33, 61, 89)
        val haircut = item(2, "Haircut", null, 9, 44, 79)
        fun row(index: Int, width: Int = 380) = show(width = width, items = listOf(oven, haircut), openItem = index + 1L).also { it.paint("rhythm-$index-$width") }.rows()[index]
        assertEquals("4 weeks ago", row(0).words(R.id.ago))
        assertEquals("4 weeks ago, longer than usual", row(0).findViewById<View>(R.id.ago).contentDescription)
        assertEquals("4 weeks ago", row(0, width = 180).words(R.id.ago_below))
        assertEquals("Last done Nov 27\nNo due date\nUsually every 4 weeks\n5 days longer than usual", row(0).words(R.id.facts))
        assertEquals("9 days ago", row(1).words(R.id.ago))
        assertEquals("Last done Dec 21\nNo due date\nUsually every 5 weeks", row(1).words(R.id.facts))
    }

    @Test
    fun `what was put off is not due, and says since when it was`() {
        val plant = item(1, "Water plant", Repeat(1, RepeatUnit.WEEK), 11).putOff(today.plusDays(3))
        val host = show(items = listOf(plant), openItem = 1).also { it.paint("put-off") }
        assertEquals("None due", host.words(R.id.due_count))
        assertEquals("Last done Dec 19\nDue in 3 days, put off from Dec 26\nEvery week", host.rows()[0].words(R.id.facts))
    }

    @Test
    fun `the line under an item fills up until it is time again`() {
        val rows = show(items = items + item(8, "Water cactus", Repeat(4, RepeatUnit.WEEK), 7)).rows()
        fun line(name: String) = rows.single { it.words(R.id.name) == name }.findViewById<ProgressBar>(R.id.line)
        assertEquals(listOf(100, 25, 0, 0), listOf("Water plant", "Water cactus", "Go to the gym", "Haircut").map { line(it).progress })
        assertEquals(WidgetLook().accent, line("Water plant").progressTintList!!.defaultColor)
        val tomorrow = item(9, "Dentist", Repeat(1, RepeatUnit.YEAR), 364)
        assertEquals("a year is not full on its last day", 99, show(items = listOf(tomorrow)).rows().single().findViewById<ProgressBar>(R.id.line).progress)
    }

    /** The title says what the widget is for, so it is whole where there is room for it at all. */
    @Test
    fun `the title is whole at any width, and the order can be changed from 200 dp on`() {
        for (width in listOf(150, 180, 200, 250, 270, 300, 380)) for (textSize in listOf(80, 100, 130)) {
            val host = show(WidgetLook(textSize = textSize), width = width, height = 300).also { it.paint("title-$width-$textSize") }
            val title = host.findViewById<TextView>(R.id.title)
            if (width >= 180 || textSize <= 100) assertEquals("$width at $textSize %", 0, title.layout.getEllipsisCount(0))
            val word = host.findViewById<TextView>(R.id.sort_word)
            if (word.isShown) assertEquals("$width at $textSize %: the word", 0 to "My order".length, word.layout.getEllipsisCount(0) to word.layout.getLineEnd(0))
            if (textSize == 100) assertEquals("$width", width >= 200, host.findViewById<View>(R.id.sort).isVisible)
        }
        assertEquals("nothing there to change it back", "Clean the oven", show(width = 150, height = 400, isByTime = true, items = items.reversed()).rows().first().words(R.id.name))
    }
}
