package com.riccardorestagno.lastdone.widget

import android.content.Context
import android.graphics.Color
import androidx.core.content.edit
import androidx.core.graphics.ColorUtils
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Which items a widget lists. */
enum class Shown(val words: String) { ALL("Everything"), DUE("Only what's due"), TRACKED("Only without a due date") }

/**
 * How one widget looks. Each widget on the Home screen has its own. Colors are opaque ARGB.
 * The defaults fill in what version 0.0.1 left out of a saved look. A new widget starts with [LookStore.FIRST].
 */
@Serializable
data class WidgetLook(
    val background: Int = 0xFF03642B.toInt(),
    val text: Int = Color.WHITE,
    val accent: Int = 0xFFEFDD71.toInt(),
    /** Take the three colors from the phone's wallpaper instead. */
    val usesWallpaper: Boolean = false,
    /** How solid the background is, in percent. 0 is fully see-through. */
    val opacity: Int = 100,
    /** The corners' radius in dp. */
    val corners: Int = 24,
    /** The text's size in percent. */
    val textSize: Int = 100,
    val shown: Shown = Shown.ALL,
    val hasHeader: Boolean = true,
) {
    companion object {
        val CORNERS = 0..48
        val TEXT_SIZES = 80..160
    }
}

/** The colors a widget is painted with, worked out from its look. */
data class Palette(val background: Int, val text: Int, val softText: Int, val fill: Int, val line: Int, val accent: Int)

fun WidgetLook.palette(context: Context): Palette {
    val isNight = context.resources.configuration.isNightModeActive
    fun pick(own: Int, day: Int, night: Int) = if (usesWallpaper) context.getColor(if (isNight) night else day) else own
    val ground = pick(background, android.R.color.system_accent1_50, android.R.color.system_neutral1_900)
    val ink = pick(text, android.R.color.system_neutral1_900, android.R.color.system_neutral1_50)
    val mark = pick(accent, android.R.color.system_accent1_600, android.R.color.system_accent1_200)
    return Palette(
        background = ColorUtils.setAlphaComponent(ground, opacity.coerceIn(0, 100) * 255 / 100),
        text = ink,
        softText = ColorUtils.setAlphaComponent(ink, 0xC8),
        fill = ColorUtils.setAlphaComponent(ink, 0x90),
        line = ColorUtils.setAlphaComponent(ink, 0x28),
        accent = mark,
    )
}

/** Looks to start from. */
enum class Preset(val words: String, private val look: WidgetLook) {
    GRAPHITE("Graphite", WidgetLook(background = 0xFF1A1C1D.toInt(), text = 0xFFEDEEEE.toInt(), accent = 0xFFF0A08A.toInt())),
    FOREST("Forest", WidgetLook()),
    MIDNIGHT("Midnight", WidgetLook(background = 0xFF101820.toInt(), accent = 0xFF8AB4F8.toInt())),
    BLACK("Black", WidgetLook(background = Color.BLACK, accent = 0xFFDEC63F.toInt())),
    PAPER("Paper", WidgetLook(background = 0xFFFAF7F0.toInt(), text = 0xFF1F2421.toInt(), accent = 0xFF1F6F43.toInt())),
    BERRY("Berry", WidgetLook(background = 0xFF5B1A3A.toInt(), accent = 0xFFFFB3C7.toInt())),
    GLASS("Glass", WidgetLook(background = Color.BLACK, accent = 0xFFFFE082.toInt(), opacity = 40)),
    CLEAR("Clear", WidgetLook(background = Color.BLACK, accent = 0xFFFFE082.toInt(), opacity = 0)),
    ;

    /** The colors and the see-through part of this preset on a look, which keeps its other choices. */
    fun on(other: WidgetLook): WidgetLook = other.copy(
        background = look.background,
        text = look.text,
        accent = look.accent,
        opacity = look.opacity,
        usesWallpaper = false,
    )
}

/** Keeps each widget's look, and which ones go by time. A new widget starts with the look that was saved last. */
class LookStore(context: Context) {
    private val saved = context.getSharedPreferences("widget-looks", Context.MODE_PRIVATE)

    /** With the defaults written out, so that a widget keeps its look when a later version has others. */
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    operator fun get(widgetId: Int): WidgetLook = read("$widgetId") ?: read(LATEST) ?: FIRST

    operator fun set(widgetId: Int, look: WidgetLook) {
        val text = json.encodeToString(look)
        saved.edit { putString("$widgetId", text).putString(LATEST, text) }
    }

    /** Gives a new widget a look of its own, so that a later change to another widget leaves it alone. Version 0.0.1 kept only what differs from the defaults. */
    fun settle(widgetId: Int) {
        val whole = json.encodeToString(this[widgetId])
        if (saved.getString("$widgetId", null) != whole) saved.edit { putString("$widgetId", whole) }
    }

    /** Whether a widget goes by time and not in the order of one's own. That lasts for the day on which it was tapped. */
    fun isByTime(widgetId: Int, today: LocalDate): Boolean = saved.getLong(byTime(widgetId), NEVER) == today.toEpochDay()

    fun setByTime(widgetId: Int, isByTime: Boolean, today: LocalDate) =
        saved.edit { if (isByTime) putLong(byTime(widgetId), today.toEpochDay()) else remove(byTime(widgetId)) }

    fun remove(widgetIds: IntArray) = saved.edit { widgetIds.forEach { remove("$it").remove(byTime(it)) } }

    /** After a restore on a new phone the widgets have new ids. */
    fun move(oldIds: IntArray, newIds: IntArray) {
        val looks = oldIds.map { saved.getString("$it", null) }
        saved.edit {
            oldIds.forEach { remove("$it").remove(byTime(it)) }
            newIds.zip(looks).forEach { (id, look) -> if (look != null) putString("$id", look) }
        }
    }

    private fun byTime(widgetId: Int) = "$widgetId by time"

    private fun read(key: String): WidgetLook? =
        saved.getString(key, null)?.let { runCatching { json.decodeFromString<WidgetLook>(it) }.getOrNull() }

    companion object {
        /** The look of the first widget. */
        val FIRST = Preset.GRAPHITE.on(WidgetLook())
        private const val LATEST = "latest"
        private const val NEVER = Long.MIN_VALUE
    }
}
