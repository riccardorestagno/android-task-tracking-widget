package com.riccardorestagno.lastdone.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.riccardorestagno.lastdone.domain.Item
import com.riccardorestagno.lastdone.domain.dayWords
import com.riccardorestagno.lastdone.domain.expected
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private const val MOST_DOTS = 6
private val DOT = 6.dp

/** The last times it was done as dots on a line, a ring for when it comes up again, and a bar for today. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RhythmLine(item: Item, today: LocalDate, modifier: Modifier = Modifier) {
    val times = item.resets.take(MOST_DOTS)
    val next = item.nextDue ?: item.expected() ?: return
    val start = minOf(times.last(), next)
    val days = ChronoUnit.DAYS.between(start, maxOf(today, next, times.first())).coerceAtLeast(1)
    fun place(day: LocalDate) = ChronoUnit.DAYS.between(start, day) / days.toFloat()

    val nextWords = (if (item.isOnlyTracked) "expected " else "due ") + dayWords(next, today)
    val ink = MaterialTheme.colorScheme.onSurface
    val soft = MaterialTheme.colorScheme.onSurfaceVariant
    val edge = MaterialTheme.colorScheme.outline
    val ground = MaterialTheme.colorScheme.surface
    val spoken = times.reversed().joinToString(prefix = "Done ", postfix = "; $nextWords") { dayWords(it, today) }

    Column(modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken }) {
        Canvas(Modifier.fillMaxWidth().height(28.dp)) {
            fun at(day: LocalDate) = Offset(DOT.toPx() + place(day) * (size.width - 2 * DOT.toPx()), center.y)
            drawLine(edge, Offset(0f, center.y), Offset(size.width, center.y), 1.dp.toPx())
            ring(at(next), soft, ground)
            for (day in times) drawCircle(ink, DOT.toPx(), at(day))
            bar(at(today), ink)
        }
        FlowRow(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.SpaceBetween) {
            SoftText(dayWords(start, today), Modifier.padding(end = 16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(DOT * 2)) { ring(center, soft, ground) }
                SoftText(nextWords, Modifier.padding(start = 8.dp, end = 16.dp))
                Canvas(Modifier.size(2.dp, 16.dp)) { bar(center, ink) }
                SoftText("today", Modifier.padding(start = 8.dp))
            }
        }
    }
}

private fun DrawScope.ring(at: Offset, color: Color, ground: Color) {
    drawCircle(ground, DOT.toPx(), at)
    drawCircle(color, DOT.toPx() - 1.dp.toPx(), at, style = Stroke(2.dp.toPx()))
}

private fun DrawScope.bar(at: Offset, color: Color) = (size.height / 2).let { half ->
    drawLine(color, at.copy(y = at.y - half), at.copy(y = at.y + half), 2.dp.toPx())
}
