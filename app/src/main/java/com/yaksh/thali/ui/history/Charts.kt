package com.yaksh.thali.ui.history

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yaksh.thali.ui.BAR_GAP
import com.yaksh.thali.ui.ringTrack
import com.yaksh.thali.log.Amounts
import com.yaksh.thali.log.Bar
import com.yaksh.thali.log.Days
import com.yaksh.thali.log.Span
import com.yaksh.thali.ui.theme.Thali
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

/**
 * Columns from one baseline (dataviz marks: ≤ 24 dp, 4 dp rounded tip, square at the base), one
 * hue, and each bar's own target as a hairline across its slot, so a target change shows as a
 * step. No value on every bar: tapping one selects it and the line above reads it out, with a way
 * to open it. Partial days are the dim step of the same hue and say so in the legend.
 */
@Composable
fun BarChart(
    bars: List<Bar>,
    today: LocalDate,
    /** Selection resets when this changes (another week or year). */
    key: Any,
    axisLabel: (LocalDate) -> String,
    caption: (Bar) -> String,
    /** The whole chart in a sentence, for TalkBack: it stands in for the axis letters. */
    summary: String,
    openLabel: String,
    onOpen: (LocalDate) -> Unit,
) {
    val reachable = bars.filter { it.key <= today }
    var selected by remember(key) {
        mutableStateOf((reachable.lastOrNull { it.kcal != null } ?: reachable.lastOrNull())?.key)
    }
    val current = bars.firstOrNull { it.key == selected }
    val top = (bars.mapNotNull { it.kcal } + bars.map { it.target }).maxOrNull()?.times(1.1)?.coerceAtLeast(1.0) ?: 1.0
    // Bars grow from the baseline, left to right, each time another week or year opens.
    val grow = remember(key) { Animatable(0f) }
    LaunchedEffect(key) { grow.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }

    // Read the theme here: drawBehind isn't composable.
    val fill = Thali.accent
    val partialFill = Thali.accentDim
    val targetLine = Thali.textSecondary
    val baseline = Thali.surfaceEdge
    val selectedSlot = Thali.surfaceEdge

    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            current?.let(caption) ?: "",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f).padding(start = 4.dp),
        )
        if (current != null) TextButton(onClick = { onOpen(current.key) }) { Text(openLabel) }
    }
    Row(Modifier.fillMaxWidth().height(170.dp)) {
        bars.forEachIndexed { i, b ->
            val isSelected = b.key == selected
            Box(
                Modifier.weight(1f).fillMaxHeight()
                    .clip(Thali.shapes.r(8.dp))
                    .then(if (isSelected) Modifier.background(selectedSlot) else Modifier)
                    .clickable(enabled = b.key <= today, onClickLabel = "Select") { selected = b.key }
                    .semantics {
                        contentDescription = aloud(caption(b))
                        this.selected = isSelected
                    }
                    .drawBehind {
                        val h = size.height
                        b.kcal?.let { kcal ->
                            val stagger = 0.5f
                            val p = (grow.value * (1 + stagger) - stagger * i / bars.size).coerceIn(0f, 1f)
                            val barW = minOf(24.dp.toPx(), size.width * 0.6f)
                            val barH = (kcal / top).toFloat() * h * p
                            if (barH <= 0f) return@let
                            val left = (size.width - barW) / 2
                            val r = minOf(4.dp.toPx(), barH)
                            val path = Path().apply {
                                addRoundRect(
                                    RoundRect(
                                        left, h - barH, left + barW, h,
                                        topLeftCornerRadius = CornerRadius(r), topRightCornerRadius = CornerRadius(r),
                                    ),
                                )
                            }
                            drawPath(path, if (b.partial) partialFill else fill)
                        }
                        val y = h - (b.target / top).toFloat() * h
                        drawLine(targetLine, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                        drawLine(baseline, Offset(0f, h), Offset(size.width, h), strokeWidth = 1.dp.toPx())
                    },
            )
        }
    }
    // The axis letters say nothing the bars don't: TalkBack reads the chart's summary here instead.
    Row(Modifier.fillMaxWidth().padding(top = 6.dp).clearAndSetSemantics { contentDescription = summary }) {
        bars.forEach { b ->
            Text(
                axisLabel(b.key),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (b.key == selected) FontWeight.Bold else null,
                color = when {
                    b.key == selected -> Thali.textPrimary
                    b.key > today -> Thali.textSecondary.copy(alpha = 0.4f)
                    else -> Thali.textSecondary
                },
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
        }
    }
    Row(Modifier.padding(start = 4.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(14.dp).height(1.dp).background(targetLine))
        Text("  Target", style = MaterialTheme.typography.labelSmall, color = Thali.textSecondary)
        if (bars.any { it.partial }) {
            Spacer(Modifier.width(16.dp))
            Box(Modifier.size(8.dp).background(partialFill, RoundedCornerShape(2.dp)))
            Text("  Partial day, left out of averages", style = MaterialTheme.typography.labelSmall, color = Thali.textSecondary)
        }
    }
}

/**
 * The month as a grid, one ring per day for the share of that day's target eaten. No red and no
 * green: past the target is a full ring, and a quiet day is a shorter, dimmer ring. Tap to open.
 */
@Composable
fun MonthGrid(
    span: Span,
    bars: List<Bar>,
    today: LocalDate,
    /** The month in a sentence, for TalkBack: it stands in for the weekday letters. */
    summary: String,
    onDay: (LocalDate) -> Unit,
) {
    val locale = Locale.getDefault()
    val firstDay = remember(locale) { WeekFields.of(locale).firstDayOfWeek }
    val cells = remember(span, firstDay) { Days.monthGrid(YearMonth.from(span.start), firstDay) }
    val byDay = remember(bars) { bars.associateBy { it.key } }
    val grow = remember(span) { Animatable(0f) }
    LaunchedEffect(span) { grow.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }

    Column {
        Row(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = summary }) {
            for (i in 0 until 7) {
                Text(
                    firstDay.plus(i.toLong()).getDisplayName(TextStyle.NARROW, locale),
                    style = MaterialTheme.typography.labelSmall,
                    color = Thali.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { date ->
                    Box(Modifier.weight(1f).aspectRatio(1f)) {
                        if (date != null) DayCell(date, byDay[date], today, onDay) { grow.value }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(date: LocalDate, bar: Bar?, today: LocalDate, onTap: (LocalDate) -> Unit, grow: () -> Float) {
    val future = date > today
    val kcal = bar?.kcal
    val target = bar?.target ?: 1.0
    val fraction = kcal?.let { (it / target).toFloat().coerceIn(0f, 1f) }
    val label = date.format(DAY_MONTH_LONG) + (if (date == today) ", today" else "") + when {
        kcal != null -> ", ${Amounts.kcal(kcal)} of ${Amounts.kcal(target)} kcal" + if (bar?.partial == true) ", partial day" else ""
        future -> ""
        else -> ", nothing logged"
    }
    // Read the theme here: drawBehind isn't composable.
    val track = Thali.surfaceEdge
    val ringLow = Thali.accentDim
    val ringHigh = Thali.accent
    Box(
        Modifier.fillMaxSize().padding(2.dp).clip(CircleShape)
            .then(if (date == today) Modifier.background(Thali.accentWash) else Modifier)
            .clickable(enabled = !future, onClickLabel = "Open day", role = Role.Button) { onTap(date) }
            .semantics(mergeDescendants = true) { contentDescription = label }
            .drawBehind {
                if (fraction == null && date != today) return@drawBehind
                val stroke = 3.dp.toPx()
                val inset = 4.dp.toPx() + stroke / 2
                val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                val topLeft = Offset(inset, inset)
                val f = fraction?.times(grow())
                // The rest of the track, a BAR_GAP of the cell clear of the arc's round ends.
                ringTrack(track, center, arcSize.width / 2, stroke, f ?: 0f, BAR_GAP.toPx())
                if (f != null && f > 0f) {
                    // One hue: more of the target is a longer and stronger ring (sequential; in light
                    // mode stronger is darker, so the pair is per theme).
                    drawArc(
                        lerp(ringLow, ringHigh, fraction!!), -90f, 360f * f, false, topLeft, arcSize,
                        style = Stroke(stroke, cap = StrokeCap.Round),
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            date.dayOfMonth.toString(),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (date == today) FontWeight.Bold else null,
            color = when {
                future -> Thali.textSecondary.copy(alpha = 0.4f)
                kcal == null -> Thali.textSecondary
                else -> Thali.textPrimary
            },
        )
    }
}

private val DAY_MONTH_LONG = DateTimeFormatter.ofPattern("d MMMM")
