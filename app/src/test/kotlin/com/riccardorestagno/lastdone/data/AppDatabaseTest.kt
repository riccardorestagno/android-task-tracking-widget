package com.riccardorestagno.lastdone.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.riccardorestagno.lastdone.context
import com.riccardorestagno.lastdone.domain.Item
import com.riccardorestagno.lastdone.domain.Repeat
import com.riccardorestagno.lastdone.domain.RepeatUnit
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** What a phone has in its database has to be there after an update. */
@RunWith(AndroidJUnit4::class)
class AppDatabaseTest {
    private val day = LocalDate.of(2026, 12, 30)

    /** Makes the database as a released version made it, from the schema that was kept of it. */
    private fun databaseOf(version: Int, vararg rows: String) {
        val schema = Json.parseToJsonElement(File("schemas/${AppDatabase::class.java.name}/$version.json").readText()).jsonObject["database"]!!.jsonObject
        context.openOrCreateDatabase("last-done.db", 0, null).use { db ->
            for (table in schema["entities"]!!.jsonArray.map { it.jsonObject }) {
                db.execSQL(table["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table["tableName"]!!.jsonPrimitive.content))
            }
            for (setup in schema["setupQueries"]!!.jsonArray) db.execSQL(setup.jsonPrimitive.content)
            rows.forEach(db::execSQL)
            db.version = version
        }
    }

    @Test
    fun `everything of version 1 is still there`() {
        databaseOf(
            version = 1,
            "INSERT INTO items (id, name, note, repeatCount, repeatUnit, due, created, dueBeforeReset) VALUES " +
                "(3, 'Water plant', 'Half a liter', 2, 'WEEK', ${day.toEpochDay()}, ${day.minusDays(90).toEpochDay()}, ${day.minusDays(4).toEpochDay()}), " +
                "(7, 'Haircut', '', NULL, NULL, NULL, ${day.toEpochDay()}, NULL)",
            "INSERT INTO resets (itemId, day) VALUES (3, ${day.minusDays(17).toEpochDay()}), (3, ${day.minusDays(3).toEpochDay()})",
        )
        val db = AppDatabase.open(context)
        assertEquals(
            listOf(
                Item(3, "Water plant", "Half a liter", Repeat(2, RepeatUnit.WEEK), day, day.minusDays(90), listOf(day.minusDays(3), day.minusDays(17)), day.minusDays(4)),
                Item(7, "Haircut", created = day),
            ),
            runBlocking { ItemStore(db).all() },
        )
        db.close()
    }

    @Test
    fun `everything of version 2 is still there`() {
        databaseOf(
            version = 2,
            "INSERT INTO items (id, name, note, repeatCount, repeatUnit, due, created, dueBeforeReset, undone) VALUES " +
                "(3, 'Dentist', 'Bring the card', NULL, NULL, ${day.toEpochDay()}, ${day.minusDays(90).toEpochDay()}, NULL, ${day.minusDays(4).toEpochDay()})",
            "INSERT INTO resets (itemId, day) VALUES (3, ${day.minusDays(17).toEpochDay()})",
        )
        val db = AppDatabase.open(context)
        val dentist = Item(3, "Dentist", "Bring the card", due = day, created = day.minusDays(90), resets = listOf(day.minusDays(17)), undone = day.minusDays(4))
        assertEquals(listOf(dentist), runBlocking { ItemStore(db).all() })
        db.close()
    }
}
