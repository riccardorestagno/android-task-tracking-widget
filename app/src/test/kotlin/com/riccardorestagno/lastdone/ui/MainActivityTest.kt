package com.riccardorestagno.lastdone.ui

import android.content.Intent
import android.os.Looper
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.riccardorestagno.lastdone.app
import com.riccardorestagno.lastdone.context
import com.riccardorestagno.lastdone.domain.Item
import java.time.Duration
import java.time.LocalDate
import java.util.TimeZone
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The whole app, from a tap on the widget to the database. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [31, 37], qualifiers = "w411dp-h891dp-xhdpi")
class MainActivityTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val store = context.app.store
    private val today = LocalDate.now()

    private fun waitFor(text: String) = compose.waitUntil(5_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    /** What Android does with a new intent for a page that is open already. */
    private fun ActivityScenario<MainActivity>.deliver(intent: Intent) =
        onActivity { InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(it, intent) }

    private fun stored() = runBlocking { store.all() }

    @Test
    fun `an item is added, changed and deleted`() {
        ActivityScenario.launch<MainActivity>(MainActivity.intent(context, isNew = true)).use {
            waitFor("New item")
            compose.onNodeWithText("Name").performTextInput("Haircut")
            compose.onNodeWithText("Save").performClick()
            waitFor("Haircut")
            assertEquals(Item(id = stored().single().id, name = "Haircut", created = today, resets = listOf(today)), stored().single())

            compose.onNodeWithText("Haircut").performClick()
            waitFor("Undo")
            compose.onNodeWithText("Undo").performClick()
            waitFor("Not done yet")
            compose.onNodeWithText("Edit").performClick()
            waitFor("Edit item")
            compose.onNodeWithText("Note (optional)").performTextInput("Short")
            compose.onNodeWithText("Save").performClick()
            waitFor("Short")
            assertEquals(Item(id = stored().single().id, name = "Haircut", note = "Short", created = today), stored().single())

            compose.onNodeWithText("Edit").performClick()
            waitFor("Edit item")
            compose.onNodeWithContentDescription("Delete").performClick()
            compose.onNodeWithText("Delete").performClick()
            waitFor("Add the first one")
            assertEquals(emptyList<Item>(), stored())
        }
    }

    @Test
    fun `the widget opens another item with that item's own fields`() {
        val (first, second) = runBlocking { listOf("Haircut", "Dentist").map { store.add(Item(name = it, created = today)) } }
        ActivityScenario.launch<MainActivity>(MainActivity.intent(context, itemId = first)).use { scenario ->
            waitFor("Haircut")
            scenario.deliver(MainActivity.intent(context, itemId = second))
            waitFor("Dentist")
            compose.onNodeWithText("Haircut").assertDoesNotExist()
        }
    }

    @Test
    fun `the app's icon comes back to what was being typed`() {
        ActivityScenario.launch<MainActivity>(MainActivity.intent(context, isNew = true)).use { scenario ->
            waitFor("New item")
            compose.onNodeWithText("Name").performTextInput("Hair")
            scenario.deliver(Intent(Intent.ACTION_MAIN))
            compose.onNodeWithText("Hair").assertIsDisplayed()
            scenario.recreate()
            compose.onNodeWithText("Hair").assertIsDisplayed()
        }
    }

    @Test
    fun `Back from an item goes to where it was opened`() {
        val id = runBlocking { store.add(Item(name = "Haircut", created = today)) }
        fun ActivityScenario<MainActivity>.goBack() = onActivity { it.onBackPressedDispatcher.onBackPressed() }
        ActivityScenario.launch<MainActivity>(MainActivity.intent(context, itemId = id)).use { scenario ->
            waitFor("Done today")
            scenario.onActivity { activity ->
                activity.onBackPressedDispatcher.onBackPressed()
                assertTrue("the widget", activity.isFinishing)
            }
        }
        ActivityScenario.launch<MainActivity>(MainActivity.intent(context)).use { scenario ->
            waitFor("Haircut")
            compose.onNodeWithText("Haircut").performClick()
            waitFor("Done today")
            compose.onNodeWithText("Edit").performClick()
            waitFor("Edit item")
            scenario.goBack()
            waitFor("Done today")
            scenario.goBack()
            waitFor("Last time")
            scenario.onActivity { assertFalse("the list", it.isFinishing) }
        }
    }

    @Test
    fun `an item that is gone leads to the list`() {
        ActivityScenario.launch<MainActivity>(MainActivity.intent(context, itemId = 99)).use { waitFor("Add the first one") }
    }

    /** Between these two time zones it is never the same day, which stands in for midnight. */
    @Test
    fun `an open app moves on to the next day by itself`() {
        val zone = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Etc/GMT+12"))
            runBlocking { store.add(Item(name = "Haircut", created = LocalDate.now(), resets = listOf(LocalDate.now()))) }
            ActivityScenario.launch<MainActivity>(MainActivity.intent(context)).use {
                waitFor("today")
                TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati"))
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(1))
                compose.onNodeWithText("today").assertDoesNotExist()
            }
        } finally {
            TimeZone.setDefault(zone)
        }
    }

    @Test
    fun `the list goes by time and back, and an item that is moved stays there`() {
        runBlocking { for ((name, due) in listOf("Haircut" to null, "Gym" to null, "Dentist" to today)) store.add(Item(name = name, due = due, created = today)) }
        fun shown() = listOf("Haircut", "Gym", "Dentist").sortedBy { compose.onNodeWithText(it).fetchSemanticsNode().positionInRoot.y }
        ActivityScenario.launch<MainActivity>(MainActivity.intent(context)).use {
            waitFor("Haircut")
            compose.onNodeWithText("Hold an item to move it").assertIsDisplayed()
            compose.onNodeWithText("My order").performClick()
            assertEquals(listOf("Dentist", "Gym", "Haircut"), shown())
            compose.onNodeWithText("By time").performClick()
            assertEquals(listOf("Haircut", "Gym", "Dentist"), shown())

            compose.onNodeWithText("Dentist").performTouchInput {
                down(center)
                advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
                repeat(10) { moveBy(Offset(0f, -13.dp.toPx())) }
                up()
            }
            compose.waitUntil(5_000) { stored().map { it.name } == listOf("Dentist", "Haircut", "Gym") }
            assertEquals(listOf("Dentist", "Haircut", "Gym"), shown())
            compose.onNodeWithText("Hold an item to move it").assertDoesNotExist()
        }
    }

    @Test
    fun `the list still goes by time after the phone is turned`() {
        runBlocking { for (name in listOf("Haircut", "Gym")) store.add(Item(name = name, created = today)) }
        ActivityScenario.launch<MainActivity>(MainActivity.intent(context)).use { scenario ->
            waitFor("My order")
            compose.onNodeWithText("My order").performClick()
            scenario.recreate()
            waitFor("Haircut")
            compose.onNodeWithText("By time").performClick()
            scenario.recreate()
            waitFor("Haircut")
            compose.onNodeWithText("My order").assertIsDisplayed()
        }
    }
}
