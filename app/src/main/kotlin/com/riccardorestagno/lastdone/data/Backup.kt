package com.riccardorestagno.lastdone.data

import com.riccardorestagno.lastdone.domain.Item
import com.riccardorestagno.lastdone.domain.Repeat
import java.time.LocalDate
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json

/** The backup file: every item with its whole history, as JSON that a person can read. */
@Serializable
private data class BackupFile(val app: String, val version: Int, val items: List<BackupItem>)

/** The part of a backup of any version that tells whether this app can read the rest. */
@Serializable
private data class BackupHead(val app: String, val version: Int)

@Serializable
private data class BackupItem(
    val name: String,
    val note: String = "",
    val repeat: Repeat? = null,
    @Serializable(DayAsText::class) val due: LocalDate? = null,
    @Serializable(DayAsText::class) val created: LocalDate? = null,
    val history: List<@Serializable(DayAsText::class) LocalDate> = emptyList(),
    /** The due date that the newest day of the history cleared, for undo. */
    @Serializable(DayAsText::class) val dueBeforeReset: LocalDate? = null,
    @Serializable(DayAsText::class) val putOffFrom: LocalDate? = null,
    val remindsWhenLong: Boolean = false,
)

class BackupException(message: String) : Exception(message)

object Backup {
    /** From when the app was called Last Done. It stays, so that every backup can still be read. */
    private const val APP = "last-done"
    private const val VERSION = 1
    private const val NOT_A_BACKUP = "This isn't a Last Time backup."

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    fun write(items: List<Item>): String = json.encodeToString(
        BackupFile(
            APP,
            VERSION,
            items.map { BackupItem(it.name, it.note, it.repeat, it.due, it.created, it.resets, it.dueBeforeReset, it.putOffFrom, it.remindsWhenLong) },
        ),
    )

    /** Throws a [BackupException] whose message can be shown. */
    fun read(text: String, today: LocalDate): List<Item> {
        val head = decode<BackupHead>(text)
        if (head.app != APP) throw BackupException(NOT_A_BACKUP)
        if (head.version > VERSION) throw BackupException("This backup is from a newer version. Update the app first.")
        return decode<BackupFile>(text).items.filter { it.name.isNotBlank() }.map { it.toItem(today) }
    }

    private inline fun <reified T> decode(text: String): T = try {
        json.decodeFromString<T>(text)
    } catch (_: IllegalArgumentException) {
        throw BackupException(NOT_A_BACKUP)
    }

    private fun BackupItem.toItem(today: LocalDate): Item {
        val days = history.filter { !it.isAfter(today) }.distinct().sortedDescending()
        return Item(
            name = name.trim(),
            note = note.trim(),
            repeat = repeat?.takeIf { it.count in 1..Repeat.MAX_COUNT },
            due = due,
            created = created ?: days.lastOrNull() ?: today,
            resets = days,
            dueBeforeReset = dueBeforeReset,
            putOffFrom = putOffFrom,
            remindsWhenLong = remindsWhenLong,
        )
    }
}

/** A day as "2026-12-30". */
private object DayAsText : KSerializer<LocalDate> {
    override val descriptor = PrimitiveSerialDescriptor("Day", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalDate = decoder.decodeString().let { text ->
        runCatching { LocalDate.parse(text) }.getOrElse { throw SerializationException("Not a date: $text") }
    }
}
