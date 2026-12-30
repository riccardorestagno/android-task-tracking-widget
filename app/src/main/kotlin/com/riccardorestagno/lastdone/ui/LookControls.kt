package com.riccardorestagno.lastdone.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.riccardorestagno.lastdone.widget.Preset
import com.riccardorestagno.lastdone.widget.Shown
import com.riccardorestagno.lastdone.widget.WidgetLook
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LookControls(look: WidgetLook, onChange: (WidgetLook) -> Unit, onCancel: () -> Unit, onSave: () -> Unit) {
    var picking by rememberSaveable { mutableStateOf<LookColor?>(null) }

    Column(Modifier.navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            TextButton(onCancel) { Text("Cancel") }
            Text("Widget look", style = MaterialTheme.typography.titleMedium)
            Button(onSave) { Text("Save") }
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            SectionTitle("Start from")
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                Preset.entries.forEach { preset ->
                    val target = preset.on(look)
                    FilterChip(look == target, { onChange(target) }, { Text(preset.words) }, leadingIcon = { Swatch(target.background, 16) })
                }
            }

            SectionTitle("Colors")
            SwitchLine("Use my wallpaper's colors", look.usesWallpaper, { onChange(look.copy(usesWallpaper = it)) })
            if (!look.usesWallpaper) LookColor.entries.forEach { part ->
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Button) { picking = part }.heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(part.words, Modifier.weight(1f))
                    SoftText(hexOf(part.of(look)), Modifier.padding(end = 12.dp))
                    Swatch(part.of(look), 32)
                }
            }
            ValueSlider("Transparency", 100 - look.opacity, 0..100, 5, "%") { onChange(look.copy(opacity = 100 - it)) }

            SectionTitle("Shape and size")
            ValueSlider("Rounded corners", look.corners, WidgetLook.CORNERS, 4, " dp") { onChange(look.copy(corners = it)) }
            ValueSlider("Text size", look.textSize, WidgetLook.TEXT_SIZES, 10, "%") { onChange(look.copy(textSize = it)) }

            SectionTitle("What it shows")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Shown.entries.forEach { FilterChip(look.shown == it, { onChange(look.copy(shown = it)) }, { Text(it.words) }) }
            }
            SwitchLine("Title and + button", look.hasHeader, { onChange(look.copy(hasHeader = it)) })
            SwitchLine("Bars", look.hasBars, { onChange(look.copy(hasBars = it)) })
            SwitchLine("Due date, repeat and note", look.hasDetails, { onChange(look.copy(hasDetails = it)) })
        }
    }

    picking?.let { part ->
        ColorDialog(part.words, part.of(look), onPick = { onChange(part.on(look, it)) }, onClose = { picking = null })
    }
}

private enum class LookColor(val words: String, val of: (WidgetLook) -> Int, val on: (WidgetLook, Int) -> WidgetLook) {
    BACKGROUND("Background", { it.background }, { look, color -> look.copy(background = color) }),
    TEXT("Text", { it.text }, { look, color -> look.copy(text = color) }),
    ACCENT("What's due", { it.accent }, { look, color -> look.copy(accent = color) }),
}

@Composable
private fun Swatch(color: Int, size: Int) =
    Box(Modifier.size(size.dp).clip(CircleShape).background(Color(color)).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))

/** A slider with its name and value. It moves in [step]s. */
@Composable
private fun ValueSlider(label: String, value: Int, range: IntRange, step: Int, unit: String, onChange: (Int) -> Unit) = Column(Modifier.padding(top = 8.dp)) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Text(label)
        SoftText("$value$unit")
    }
    PlainSlider(label, value.toFloat(), range.first.toFloat()..range.last.toFloat(), (range.last - range.first) / step - 1) { onChange(it.roundToInt()) }
}

/** A slider that shows a value which is kept elsewhere. */
@Composable
private fun PlainSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int = 0, onChange: (Float) -> Unit) {
    val state = remember(range, steps) { SliderState(value, steps, range) }
    state.value = value
    Slider(state, onChange, Modifier.semantics { contentDescription = label })
}

/** Any color: from the swatches, by hue, strength and brightness, or typed. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorDialog(title: String, start: Int, onPick: (Int) -> Unit, onClose: () -> Unit) {
    var hsv by remember { mutableStateOf(hsvOf(start)) }
    var hex by remember { mutableStateOf(hexOf(start)) }
    val color = colorOf(hex)

    fun set(newColor: Int, newHsv: List<Float> = hsvOf(newColor)) {
        hsv = newHsv
        hex = hexOf(newColor)
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SWATCHES.forEach { swatch ->
                        Box(
                            Modifier.size(48.dp).clickable(role = Role.Button) { set(swatch) }.semantics { contentDescription = hexOf(swatch) },
                            Alignment.Center,
                        ) { Swatch(swatch, 36) }
                    }
                }
                listOf("Hue" to 360f, "Strength" to 1f, "Brightness" to 1f).forEachIndexed { index, (label, most) ->
                    Text(label, Modifier.padding(top = 8.dp))
                    PlainSlider(label, hsv[index], 0f..most) { part ->
                        val changed = hsv.toMutableList().also { it[index] = part }
                        set(android.graphics.Color.HSVToColor(changed.toFloatArray()), changed)
                    }
                }
                Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                    Swatch(color ?: start, 48)
                    OutlinedTextField(
                        hex,
                        { text ->
                            hex = text.take(7)
                            colorOf(hex)?.let { hsv = hsvOf(it) }
                        },
                        label = { Text("Color code") },
                        isError = color == null,
                        singleLine = true,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                {
                    color?.let(onPick)
                    onClose()
                },
                enabled = color != null,
            ) { Text("OK") }
        },
        dismissButton = { TextButton(onClose) { Text("Cancel") } },
    )
}

private val SWATCHES = listOf(
    0xFFFFFFFF, 0xFFFAF7F0, 0xFF9AA0A6, 0xFF1F2421, 0xFF000000,
    0xFF03642B, 0xFF1F6F43, 0xFF00695C, 0xFF0B57D0, 0xFF1A237E,
    0xFF5B1A3A, 0xFF8E24AA, 0xFFB3261E, 0xFFE65100, 0xFF5D4037,
    0xFFEFDD71, 0xFFFFE082, 0xFFFFB3C7, 0xFF8AB4F8, 0xFFA8DAB5,
).map { it.toInt() }

private fun hsvOf(color: Int): List<Float> = FloatArray(3).also { android.graphics.Color.colorToHSV(color, it) }.toList()

fun hexOf(color: Int): String = "#%06X".format(color and 0xFFFFFF)

/** The color of "#03642B" or "03642b", or null. */
fun colorOf(text: String): Int? =
    text.removePrefix("#").takeIf { it.length == 6 && it.all { sign -> sign.digitToIntOrNull(16) != null } }?.let { it.toInt(16) or 0xFF000000.toInt() }
