package com.riccardorestagno.lastdone.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.riccardorestagno.lastdone.R
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Black on white by day and the other way round by night, with one color, for what is due. */
@Composable
fun AppTheme(content: @Composable () -> Unit) = MaterialTheme(if (isSystemInDarkTheme()) NIGHT else DAY, content = content)

private val DAY = lightColorScheme().plain(
    ground = Color.White, raised = Color(0xFFF2F3F4), high = Color(0xFFE3E6E8), line = Color(0xFFE1E4E6),
    edge = Color(0xFF858B8F), soft = Color(0xFF5E6367), ink = Color(0xFF1B1D1F), due = Color(0xFFB3361E),
)
private val NIGHT = darkColorScheme().plain(
    ground = Color(0xFF1A1C1D), raised = Color(0xFF26292A), high = Color(0xFF393D3F), line = Color(0xFF2F3335),
    edge = Color(0xFF7E8589), soft = Color(0xFFA5AAAD), ink = Color(0xFFEDEEEE), due = Color(0xFFF0A08A),
)

private fun ColorScheme.plain(ground: Color, raised: Color, high: Color, line: Color, edge: Color, soft: Color, ink: Color, due: Color) = copy(
    primary = ink, onPrimary = ground, primaryContainer = high, onPrimaryContainer = ink, inversePrimary = ground,
    secondary = ink, onSecondary = ground, secondaryContainer = high, onSecondaryContainer = ink,
    tertiary = ink, onTertiary = ground, tertiaryContainer = high, onTertiaryContainer = ink,
    background = ground, onBackground = ink, surface = ground, onSurface = ink, surfaceVariant = raised, onSurfaceVariant = soft,
    surfaceTint = ink, inverseSurface = ink, inverseOnSurface = ground,
    error = due, onError = ground, errorContainer = raised, onErrorContainer = due, outline = edge, outlineVariant = line,
    surfaceBright = raised, surfaceDim = ground, surfaceContainerLowest = ground, surfaceContainerLow = raised,
    surfaceContainer = raised, surfaceContainerHigh = raised, surfaceContainerHighest = high,
)

@Composable
fun AppIcon(@DrawableRes icon: Int, description: String?, modifier: Modifier = Modifier) =
    Icon(painterResource(icon), description, modifier)

/** A page with a back arrow and a title. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Page(
    title: String,
    onBack: () -> Unit,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    actions: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) = Scaffold(
    topBar = {
        TopAppBar(
            title = { Text(title) },
            navigationIcon = { IconButton(onBack) { AppIcon(R.drawable.ic_back, "Back") } },
            actions = { actions() },
        )
    },
    snackbarHost = { SnackbarHost(snackbar) },
    content = content,
)

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) = Text(
    text,
    modifier.padding(top = 24.dp, bottom = 8.dp).semantics { heading() },
    color = MaterialTheme.colorScheme.primary,
    style = MaterialTheme.typography.titleSmall,
)

/** A line with a switch, of which the whole line can be tapped. */
@Composable
fun SwitchLine(text: String, isOn: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, about: String? = null) = Row(
    modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(isOn, role = Role.Switch, onValueChange = onChange),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f).padding(end = 16.dp)) {
        Text(text, style = MaterialTheme.typography.bodyLarge)
        if (about != null) SoftText(about)
    }
    Switch(isOn, onCheckedChange = null)
}

@Composable
fun SoftText(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)

/** How far back a day can be picked. */
const val MOST_YEARS_AGO = 30L

/** How far ahead a due date can be set. */
const val MOST_YEARS_AHEAD = 30L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayDialog(start: LocalDate, days: ClosedRange<LocalDate>, onPick: (LocalDate) -> Unit, onClose: () -> Unit) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = start.toUtcMillis(),
        yearRange = days.start.year..days.endInclusive.year,
        selectableDates = remember(days) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis.toUtcDay() in days
                override fun isSelectableYear(year: Int) = year in days.start.year..days.endInclusive.year
            }
        },
    )
    val picked = state.selectedDateMillis?.toUtcDay()?.takeIf { it in days }
    DatePickerDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(
                onClick = {
                    picked?.let(onPick)
                    onClose()
                },
                enabled = picked != null,
            ) { Text("OK") }
        },
        dismissButton = { TextButton(onClose) { Text("Cancel") } },
    ) { DatePicker(state) }
}

/** The date picker counts its days in UTC, whatever the phone's time zone. */
private fun LocalDate.toUtcMillis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toUtcDay(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
