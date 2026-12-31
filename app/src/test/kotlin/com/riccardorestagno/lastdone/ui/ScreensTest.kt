package com.riccardorestagno.lastdone.ui

import android.app.NotificationManager
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.riccardorestagno.lastdone.alarms.ReminderStore
import com.riccardorestagno.lastdone.context
import com.riccardorestagno.lastdone.domain.Item
import com.riccardorestagno.lastdone.domain.Repeat
import com.riccardorestagno.lastdone.domain.RepeatUnit
import com.riccardorestagno.lastdone.update.Update
import com.riccardorestagno.lastdone.update.Version
import com.riccardorestagno.lastdone.widget.Preset
import com.riccardorestagno.lastdone.widget.WidgetLook
import java.io.File
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class ScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 12, 30)
    private val blank = Item(name = "", created = today)
    private val plant = Item(1, "Water plant", "", Repeat(2, RepeatUnit.WEEK), created = today, resets = listOf(today.minusDays(3), today.minusDays(17)))

    private var edit: ((Item) -> Item)? = null
    private var history: ((Item) -> Item)? = null
    private var isDeleted = false
    private var isLeft = false

    @Before
    fun speakEnglish() = Locale.setDefault(Locale.US)

    private fun open(item: Item?) = compose.setContent {
        AppTheme { EditScreen(item, today, { edit = it }, { history = it }, { isDeleted = true }, { isLeft = true }) }
    }

    /** Shows an item's page, which changes the item as the app does. Returns the item as it is now. */
    private fun visit(item: Item, onEdit: () -> Unit = {}): () -> Item {
        var shown by mutableStateOf(item)
        compose.setContent { AppTheme { ItemScreen(shown, today, { shown = it(shown) }, onEdit, { isLeft = true }) } }
        return { shown }
    }

    /** With PICTURES=1 the screen is kept in app/build/pictures. */
    private fun picture(name: String) {
        if (System.getenv("PICTURES") == null) return
        val file = File("build/pictures/screen-$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()

    private fun tapIcon(description: String) = compose.onNodeWithContentDescription(description).performClick()

    @Test
    fun `a new item is only tracked unless a repeat is turned on`() {
        open(null)
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNodeWithText("Name").performTextInput(" Haircut ")
        picture("new")
        tap("Save")
        assertEquals(Item(name = "Haircut", created = today, resets = listOf(today)), edit!!(blank))
    }

    @Test
    fun `a new item can repeat and can be not done yet`() {
        open(null)
        compose.onNodeWithText("Name").performTextInput("Water plant")
        tapIcon("Clear: Last done")
        tap("Repeat")
        compose.onNodeWithText("Every").performTextReplacement("10")
        tap("days")
        tap("Save")
        assertEquals(Item(name = "Water plant", repeat = Repeat(10, RepeatUnit.DAY), created = today), edit!!(blank))
    }

    @Test
    fun `turning the repeat off leaves the item only tracked, with its history`() {
        open(plant)
        tap("Repeat")
        tap("Save")
        assertNull(edit!!(plant).repeat)
        assertTrue(edit!!(plant).isOnlyTracked)
        assertEquals(plant.resets, edit!!(plant).resets)
    }

    @Test
    fun `saving leaves a due date gone that a reset on the widget cleared meanwhile`() {
        val dentist = Item(1, "Dentist", due = today, created = today)
        open(dentist)
        tap("Save")
        assertNull(edit!!(dentist.reset(today)).due)
        assertEquals(today, edit!!(dentist).due)
    }

    @Test
    fun `a repeat needs a number`() {
        open(plant)
        compose.onNodeWithText("Every").performTextReplacement("0")
        compose.onNodeWithText("Save").assertIsNotEnabled()
    }

    @Test
    fun `a day can be removed from the history`() {
        open(plant)
        picture("edit")
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Sun, Dec 13"))
        compose.onNodeWithText("after 2w").assertExists()
        tapIcon("Remove Sun, Dec 13")
        assertEquals(listOf(today.minusDays(3)), history!!(plant).resets)
    }

    @Test
    fun `an item is marked as done on its page, and that can be undone`() {
        val fertilizer = Item(2, "Fertilize plant", "Half a cap", Repeat(3, RepeatUnit.MONTH), created = today, resets = listOf(LocalDate.of(2026, 9, 26)))
        val now = visit(fertilizer)
        for (text in listOf("3 months", "since Sep 26", "Dec 26, 4d late", "Every 3 months", "Half a cap", "Sat, Sep 26")) compose.onNodeWithText(text).assertExists(text)
        picture("item-due")

        tap("Done today")
        assertEquals(fertilizer.reset(today), now())
        compose.onNodeWithText("Last time was Sep 26").assertIsDisplayed()
        compose.onNodeWithText("Mar 30").assertIsDisplayed()
        compose.onNodeWithText("after 3m").assertExists()
        picture("item-done")

        tap("Undo")
        assertEquals(fertilizer, now())
        compose.onNodeWithText("Done today").assertIsDisplayed()
    }

    @Test
    fun `an item without a due date says only what there is`() {
        var isEditing = false
        visit(Item(3, "Haircut", created = today)) { isEditing = true }
        compose.onNodeWithText("Not done yet").assertIsDisplayed()
        for (absent in listOf("Due", "Note", "History")) compose.onNodeWithText(absent).assertDoesNotExist()
        picture("item-new")
        tap("Edit")
        assertTrue(isEditing)
    }

    @Test
    fun `another day can be added on an item's page`() {
        val now = visit(plant)
        tap("Done on another day")
        tap("OK")
        assertEquals("the day that is picked at first", plant.reset(today), now())
    }

    @Test
    fun `a due date that comes back with a removed day shows, and can be cleared`() {
        var item by mutableStateOf(Item(1, "Dentist", due = LocalDate.of(2027, 1, 10), created = today).reset(today))
        compose.setContent { AppTheme { EditScreen(item, today, { edit = it }, { item = it(item) }, {}, { isLeft = true }) } }
        tapIcon("Remove Wed, Dec 30")
        compose.onNodeWithText("Sun, Jan 10").assertIsDisplayed()
        tap("Save")
        assertEquals(LocalDate.of(2027, 1, 10), edit!!(item).due)

        tapIcon("Clear: Due date")
        compose.onNodeWithText("Sun, Jan 10").assertDoesNotExist()
        tap("Save")
        assertNull(edit!!(item).due)
        tapIcon("Back")
        assertFalse("there is something to lose", isLeft)
    }

    @Test
    fun `deleting asks first`() {
        open(plant)
        tapIcon("Delete")
        assertFalse(isDeleted)
        tap("Delete")
        assertTrue(isDeleted)
    }

    @Test
    fun `leaving asks only when something changed`() {
        open(plant)
        compose.onNodeWithText("Water plant").performTextReplacement("Water plants")
        tapIcon("Back")
        assertFalse(isLeft)
        tap("Leave")
        assertTrue(isLeft)
    }

    @Test
    fun `the list opens and adds, and has nothing that marks as done`() {
        val calls = mutableListOf<String>()
        val late = plant.copy(id = 3, name = "Clean the filter of the coffee machine and put it back", repeat = Repeat(2, RepeatUnit.DAY))
        compose.setContent {
            AppTheme {
                ListScreen(listOf(plant, plant.copy(id = 2, name = "Haircut", repeat = null), late), today, { calls += "open $it" }, { calls += "add" }, { calls += "settings" })
            }
        }
        picture("list")
        tap("Water plant")
        tapIcon("Add an item")
        tapIcon("Settings and widgets")
        assertEquals(listOf("open 1", "add", "settings"), calls)
    }

    @Test
    fun `the look of a widget can be changed`() {
        var look = WidgetLook()
        val state = mutableStateOf(look)
        compose.setContent {
            AppTheme { LookScreen(state.value, listOf(plant), { state.value = it; look = it }, {}, {}) }
        }
        picture("look")
        compose.onNodeWithText("Berry").performScrollTo()
        tap("Berry")
        assertEquals(Preset.BERRY.on(WidgetLook()), look)

        compose.onNodeWithText("Background").performScrollTo()
        tap("Background")
        compose.onNodeWithText("Color code").performTextReplacement("#123456")
        tap("OK")
        assertEquals(0xFF123456.toInt(), look.background)

        compose.onNodeWithText("Title and + button").performScrollTo()
        tap("Title and + button")
        assertFalse(look.hasHeader)
    }

    @Test
    fun `the settings show the widgets, the reminder and the backup`() {
        compose.setContent { AppTheme { SettingsScreen(listOf(plant), today, onBack = {}) } }
        picture("settings")
        for (text in listOf("Add a full page", "Tell me what's due", "Export", "Import")) compose.onNodeWithText(text).assertIsDisplayed()
        compose.onNodeWithText("One notification a day, only when there is something to do again").assertIsDisplayed()
    }

    @Test
    fun `color codes are read with and without the hash`() {
        assertEquals(0xFF03642B.toInt(), colorOf("#03642B"))
        assertEquals(0xFF03642B.toInt(), colorOf("03642b"))
        assertEquals("#03642B", hexOf(0xFF03642B.toInt()))
        for (wrong in listOf("", "#12345", "#12345G", "-12345")) assertNull(wrong, colorOf(wrong))
    }

    @Test
    fun `the reminder shows as off while the phone blocks notifications`() {
        ReminderStore(context).isOn = true
        shadowOf(context.getSystemService(NotificationManager::class.java)).setNotificationsEnabled(false)
        compose.setContent { AppTheme { SettingsScreen(listOf(plant), today, onBack = {}) } }
        compose.onNodeWithText("Notifications are blocked in the phone's settings").assertIsDisplayed()
        compose.onNode(hasText("Tell me what's due")).assertIsOff()
    }

    @Test
    fun `an update that is ready can be installed from the list`() {
        var isTapped = false
        compose.setContent {
            AppTheme { ListScreen(listOf(plant), today, {}, {}, {}, Update(Version(1, 3, 0)), { isTapped = true }) }
        }
        picture("update")
        compose.onNodeWithText("Version 1.3.0 is ready").assertIsDisplayed()
        tap("Update")
        assertTrue(isTapped)
    }

    @Test
    fun `while it installs there is nothing to type into`() {
        compose.mainClock.autoAdvance = false
        compose.setContent { AppTheme { InstallingScreen(Update(Version(1, 3, 0), isInstalling = true)) } }
        compose.onNodeWithText("Installing version 1.3.0").assertIsDisplayed()
        picture("installing")
    }

    @Test
    fun `something that is due can wait, and be put back`() {
        val fertilizer = Item(2, "Fertilize plant", "Half a cap", Repeat(3, RepeatUnit.MONTH), created = today, resets = listOf(LocalDate.of(2026, 9, 26)))
        val now = visit(fertilizer)
        tap("Not now")
        for (text in listOf("Thu, Dec 31", "Sat, Jan 2", "Mon, Jan 4", "Sat, Jan 30")) compose.onNodeWithText(text).assertIsDisplayed()
        picture("item-not-now")
        tap("The weekend")
        assertEquals(fertilizer.putOff(LocalDate.of(2027, 1, 2)), now())
        compose.onNodeWithText("In 3 days, put off from Dec 26").assertIsDisplayed()
        compose.onNodeWithText("The weekend").assertDoesNotExist()
        compose.onNodeWithText("Not now").assertDoesNotExist()
        picture("item-put-off")
        tap("Put back to Dec 26")
        assertEquals(fertilizer, now())

        tap("Not now")
        tap("Another day")
        tap("OK")
        assertEquals("tomorrow is picked at first", fertilizer.putOff(today.plusDays(1)), now())
    }

    @Test
    fun `an item's page shows how often it is usually done, and can remind of it`() {
        val oven = Item(4, "Clean the oven", created = today, resets = listOf(33L, 61L, 89L, 116L, 146L, 173L, 202L).map(today::minusDays))
        val now = visit(oven)
        for (text in listOf("Every 4 weeks", "4 weeks 2 days")) compose.onNodeWithText(text).assertExists(text)
        compose.onNodeWithContentDescription("Done Jul 10, Aug 6, Sep 5, Oct 2, Oct 30, Nov 27; expected Dec 25").assertIsDisplayed()
        compose.onNodeWithText("Not now").assertDoesNotExist()
        picture("item-rhythm")
        tap("Remind me when it runs long")
        assertTrue(now().remindsWhenLong)
        compose.onNodeWithText("The daily reminder is off in Settings").assertDoesNotExist()
    }

    @Test
    fun `it says when the reminder that it needs is off`() {
        val oven = Item(4, "Clean the oven", created = today, resets = listOf(33L, 61L, 89L).map(today::minusDays), remindsWhenLong = true)
        compose.setContent { AppTheme { ItemScreen(oven, today, {}, {}, {}, isReminding = false) } }
        compose.onNodeWithText("The daily reminder is off in Settings").assertIsDisplayed()
        picture("item-rhythm-off")
    }

    @Test
    fun `an item with a due date and a rhythm shows both`() {
        visit(plant.copy(resets = plant.resets + today.minusDays(33)))
        compose.onNodeWithContentDescription("Done Nov 27, Dec 13, Dec 27; due Jan 10").assertIsDisplayed()
        compose.onNodeWithText("Remind me when it runs long").assertDoesNotExist()
        picture("item-rhythm-due")
    }

    private val many = (1L..30L).map { Item(it, "Item $it", created = today, resets = listOf(today.minusDays(it))) }

    private fun longList(): () -> List<Long>? {
        var arranged: List<Long>? = null
        compose.setContent { AppTheme { ListScreen(many, today, {}, {}, {}, onArrange = { arranged = it }, hasHint = true) } }
        return { arranged }
    }

    private fun hold(text: String) = compose.onNodeWithText(text).performTouchInput {
        down(center)
        advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
        moveBy(Offset(0f, 1f))
    }

    @Test
    fun `a held item moves with the finger, and past the end the list goes along`() {
        val arranged = longList()
        hold("Item 1")
        compose.onRoot().performTouchInput { moveBy(Offset(0f, 130.dp.toPx())) }
        compose.waitForIdle()
        picture("list-held")
        assertNull("only when it is let go", arranged())
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        assertEquals(listOf(2L, 3L, 1L, 4L), arranged()!!.take(4))

        hold("Item 4")
        compose.onRoot().performTouchInput { moveTo(Offset(center.x, height - 1f)) }
        compose.waitForIdle()
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        assertEquals("the list went to its end ${arranged()}", 4L, arranged()!!.last())
        assertEquals("nothing is lost", many.map { it.id }.toSet(), arranged()!!.toSet())
    }

    @Test
    fun `the first item in view can be passed, and the list stays`() {
        val arranged = longList()
        hold("Item 3")
        for (step in 1..4) compose.onRoot().performTouchInput { moveBy(Offset(0f, -40.dp.toPx())) }
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        assertEquals(listOf(3L, 1L, 2L, 4L), arranged()!!.take(4))
        compose.onNodeWithText("Item 3").assertIsDisplayed()
    }

    @Test
    fun `an item can be moved without dragging, and holding it alone does nothing`() {
        val arranged = longList()
        hold("Item 2")
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        assertNull(arranged())
        val actions = compose.onNode(hasText("Item 2") and hasClickAction()).fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf("Move up", "Move down"), actions.map { it.label })
        compose.runOnUiThread { actions.first().action() }
        assertEquals(listOf(2L, 1L, 3L), arranged()!!.take(3))
    }

    @Test
    fun `a second finger on another item changes nothing about the one that is held`() {
        val arranged = longList()
        val other = compose.onNodeWithText("Item 8").fetchSemanticsNode().boundsInRoot.center
        hold("Item 1")
        compose.onRoot().performTouchInput { moveBy(Offset(0f, 130.dp.toPx())) }
        compose.waitForIdle()
        compose.onRoot().performTouchInput {
            down(1, other)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            repeat(5) { moveBy(1, Offset(0f, 30.dp.toPx())) }
        }
        compose.waitForIdle()
        compose.onRoot().performTouchInput { up(0) }
        compose.waitForIdle()
        compose.onRoot().performTouchInput { up(1) }
        compose.waitForIdle()
        assertEquals(listOf(2L, 3L, 1L) + (4L..30L), arranged())
    }
}
