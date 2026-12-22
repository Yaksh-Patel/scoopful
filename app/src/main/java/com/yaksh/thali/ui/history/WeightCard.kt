package com.yaksh.thali.ui.history

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.yaksh.thali.log.Amounts.plural
import com.yaksh.thali.log.Period
import com.yaksh.thali.log.WeightPoint
import com.yaksh.thali.log.WeightView
import com.yaksh.thali.log.Weights
import com.yaksh.thali.ui.ThaliCard
import com.yaksh.thali.ui.theme.Thali
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/**
 * The span's weight: the trend (a 7-day mean, [Weights]) as the headline and the line, each
 * weigh-in as a dim dot behind it. One hue; the two marks are told apart by shape and the legend,
 * not colour (a year shows the line alone). Tap or drag across the chart to read a day; "Log
 * weight" writes today's.
 */
@Composable
fun WeightCard(
    view: WeightView,
    period: Period,
    /** "this month", "in March": what the span is called in a sentence. */
    inSpan: String,
    /** Selection and the draw-in animation reset when this changes. */
    key: Any,
    /** Any weigh-in at all, in any span: false is a new user, told what the card is for. */
    everWeighed: Boolean = true,
    onLog: () -> Unit,
    onEdit: (WeightPoint) -> Unit,
) = ThaliCard {
    Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp)) {
        var selected by remember(key, view.points.size) { mutableStateOf(view.latest?.day) }
        val point = view.points.firstOrNull { it.day == selected }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                val latest = view.latest
                if (latest == null && !everWeighed) {
                    Text("No weigh-ins yet.", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Log one and your ${Weights.WINDOW_DAYS}-day trend starts here.",
                        style = MaterialTheme.typography.labelMedium,
                        color = Thali.textSecondary,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                } else if (latest == null) {
                    Text("No weigh-ins $inSpan.", style = MaterialTheme.typography.bodyMedium, color = Thali.textSecondary)
                } else {
                    Row(Modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.Bottom) {
                        Text(Weights.kg(latest.trend), style = MaterialTheme.typography.headlineMedium)
                        Text(" kg trend", style = MaterialTheme.typography.bodyMedium, color = Thali.textSecondary, modifier = Modifier.padding(bottom = 4.dp))
                    }
                    view.change?.let { c ->
                        Text(
                            when {
                                c >= 0.05 -> "↑ ${Weights.kg(c)} kg $inSpan"
                                c <= -0.05 -> "↓ ${Weights.kg(abs(c))} kg $inSpan"
                                else -> "Steady $inSpan"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = Thali.textSecondary,
                            // Words, not arrows, for TalkBack.
                            modifier = Modifier.semantics {
                                contentDescription = when {
                                    c >= 0.05 -> "Up ${Weights.kg(c)} kg $inSpan"
                                    c <= -0.05 -> "Down ${Weights.kg(abs(c))} kg $inSpan"
                                    else -> "Steady $inSpan"
                                }
                            },
                        )
                    }
                }
            }
            TextButton(onClick = onLog) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(" Log weight")
            }
        }
        if (view.points.isEmpty()) return@Column

        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                point?.let { "${it.day.format(DAY)} · ${Weights.kg(it.kg)} kg · trend ${Weights.kg(it.trend)}" } ?: "",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            if (point != null) {
                val spokenDay = point.day.format(DAY)
                TextButton(onClick = { onEdit(point) }, modifier = Modifier.semantics { contentDescription = "Edit weigh-in, $spokenDay" }) { Text("Edit") }
            }
        }
        WeightChart(view, period, key, selected) { selected = it }
        Row(Modifier.padding(top = 10.dp, start = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            if (period != Period.YEAR) {
                Box(Modifier.size(8.dp).background(Thali.accentDim, CircleShape))
                Text("  Weigh-in", style = MaterialTheme.typography.labelSmall, color = Thali.textSecondary)
                Spacer(Modifier.width(16.dp))
            }
            Box(Modifier.width(14.dp).height(2.dp).background(Thali.accent))
            Text("  ${Weights.WINDOW_DAYS}-day average", style = MaterialTheme.typography.labelSmall, color = Thali.textSecondary)
        }
    }
}

@Composable
private fun WeightChart(view: WeightView, period: Period, key: Any, selected: LocalDate?, onSelect: (LocalDate) -> Unit) {
    val points = view.points
    val days = ChronoUnit.DAYS.between(view.from, view.to).toFloat() + 1
    // A y range of at least 2 kg, so a flat week isn't drawn as a cliff, on whole-kilo gridlines.
    val lo = points.minOf { minOf(it.kg, it.trend) }
    val hi = points.maxOf { maxOf(it.kg, it.trend) }
    val mid = (lo + hi) / 2
    val half = maxOf((hi - lo) / 2 + 0.3, 1.0)
    val step = gridStep(half * 2)
    val bottom = floor((mid - half) / step) * step
    val top = ceil((mid + half) / step) * step
    val grid = generateSequence(bottom) { it + step }.takeWhile { it <= top + 1e-9 }.toList()

    val draw = remember(key) { Animatable(0f) }
    LaunchedEffect(key) { draw.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }

    // Read the theme here: drawBehind isn't composable.
    val line = Thali.accent
    val dot = Thali.accentDim
    val ring = Thali.surfaceRaised
    val gridColor = Thali.surfaceEdge
    val ink = Thali.textSecondary
    val labelStyle = MaterialTheme.typography.labelSmall.merge(TextStyle(color = ink))
    val measurer = rememberTextMeasurer()
    // A year of daily dots would bury the line: a year shows the trend alone.
    val dots = period != Period.YEAR
    val labelW = 34.dp

    fun xOf(d: LocalDate, width: Float) = (ChronoUnit.DAYS.between(view.from, d) + 0.5f) / days * width
    fun nearest(x: Float, width: Float) = points.minBy { abs(xOf(it.day, width) - x) }.day

    val summary = "Weight, ${plural(points.size, "weigh-in")}, trend from ${Weights.kg(points.first().trend)} to ${Weights.kg(points.last().trend)} kg"
    Box(
        Modifier.fillMaxWidth().height(160.dp).semantics { contentDescription = summary }
            .pointerInput(points) {
                val plotW = size.width - labelW.toPx()
                detectTapGestures { onSelect(nearest(it.x, plotW)) }
            }
            .pointerInput(points) {
                val plotW = size.width - labelW.toPx()
                detectHorizontalDragGestures { change, _ -> onSelect(nearest(change.position.x, plotW)) }
            }
            .drawBehind {
                val plotW = size.width - labelW.toPx()
                val h = size.height - 18.dp.toPx() // room for the date labels below
                val pad = 8.dp.toPx()
                fun y(kg: Double) = pad + ((top - kg) / (top - bottom)).toFloat() * (h - 2 * pad)

                grid.forEach { g ->
                    val gy = y(g)
                    drawLine(gridColor, Offset(0f, gy), Offset(plotW, gy), strokeWidth = 1.dp.toPx())
                    val t = measurer.measure("%.0f".format(g), labelStyle)
                    drawText(t, topLeft = Offset(plotW + 6.dp.toPx(), gy - t.size.height / 2))
                }
                val first = measurer.measure(view.from.format(if (period == Period.YEAR) MONTH else SHORT), labelStyle)
                drawText(first, topLeft = Offset(0f, size.height - first.size.height))
                val last = measurer.measure(view.to.format(if (period == Period.YEAR) MONTH else SHORT), labelStyle)
                drawText(last, topLeft = Offset(plotW - last.size.width, size.height - last.size.height))

                selected?.let { s ->
                    val sx = xOf(s, plotW)
                    drawLine(ink.copy(alpha = 0.5f), Offset(sx, pad / 2), Offset(sx, h), strokeWidth = 1.dp.toPx())
                }
                val r = 4.dp.toPx()
                if (dots) points.forEach { p ->
                    val c = Offset(xOf(p.day, plotW), y(p.kg))
                    drawCircle(ring, r + 2.dp.toPx(), c)
                    drawCircle(dot, r, c)
                }
                if (points.size >= 2) {
                    val path = Path().apply {
                        points.forEachIndexed { i, p ->
                            val px = xOf(p.day, plotW)
                            val py = y(p.trend)
                            if (i == 0) moveTo(px, py) else lineTo(px, py)
                        }
                    }
                    val measure = PathMeasure().apply { setPath(path, false) }
                    val shown = Path()
                    measure.getSegment(0f, measure.length * draw.value, shown, true)
                    drawPath(shown, line, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                points.firstOrNull { it.day == selected }?.let { p ->
                    val c = Offset(xOf(p.day, plotW), y(p.trend))
                    drawCircle(ring, 6.dp.toPx(), c)
                    drawCircle(line, 4.dp.toPx(), c)
                }
            },
    )
}

/** 1 kg lines up to a 5 kg range, then 2, then 5. */
private fun gridStep(range: Double) = when {
    range <= 5 -> 1.0
    range <= 12 -> 2.0
    else -> 5.0
}

private val DAY = DateTimeFormatter.ofPattern("EEE d MMM")
private val SHORT = DateTimeFormatter.ofPattern("d MMM")
private val MONTH = DateTimeFormatter.ofPattern("MMM")
