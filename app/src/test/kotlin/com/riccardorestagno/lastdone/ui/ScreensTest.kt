package com.riccardorestagno.lastdone.ui

import android.app.NotificationManager
import android.graphics.Bitmap
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.captureToImage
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
        AppTheme { ItemScreen(item, today, { edit = it }, { history = it }, { isDeleted = true }, { isLeft = true }) }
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
    fun `the history lists each reset, and one can be removed`() {
        open(plant)
        compose.onNodeWithText("Done 2 times").assertIsDisplayed()
        picture("edit")
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Sun, Dec 13"))
        compose.onNodeWithText("after 2w").assertExists()
        tapIcon("Remove Sun, Dec 13")
        assertEquals(listOf(today.minusDays(3)), history!!(plant).resets)
    }

    @Test
    fun `done today adds to the history`() {
        open(plant)
        tap("Done today")
        assertEquals(listOf(today) + plant.resets, history!!(plant).resets)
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
    fun `the list opens, adds and marks as done`() {
        val calls = mutableListOf<String>()
        compose.setContent {
            AppTheme {
                ListScreen(listOf(plant), today, { calls += "open $it" }, { calls += "add" }, { calls += "settings" }, { id, isDone -> calls += "done $id $isDone" })
            }
        }
        picture("list")
        tap("Water plant")
        tapIcon("Add an item")
        tapIcon("Settings and widgets")
        tapIcon("Water plant, done today")
        assertEquals(listOf("open 1", "add", "settings", "done 1 true"), calls)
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

        compose.onNodeWithText("Bars").performScrollTo()
        tap("Bars")
        assertFalse(look.hasBars)
    }

    @Test
    fun `the settings show the widgets, the reminder and the backup`() {
        compose.setContent { AppTheme { SettingsScreen(listOf(plant), today, onBack = {}) } }
        picture("settings")
        for (text in listOf("Add a full page", "Tell me what's due", "Export", "Import")) compose.onNodeWithText(text).assertIsDisplayed()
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
            AppTheme { ListScreen(listOf(plant), today, {}, {}, {}, { _, _ -> }, Update(Version(1, 3, 0)), { isTapped = true }) }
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
}
