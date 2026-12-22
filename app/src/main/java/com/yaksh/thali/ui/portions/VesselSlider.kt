package com.yaksh.thali.ui.portions

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yaksh.thali.Settings
import com.yaksh.thali.log.Amounts
import com.yaksh.thali.ui.RoundButton
import com.yaksh.thali.ui.springClick
import com.yaksh.thali.ui.theme.Thali
import kotlin.math.cbrt

/**
 * How big the user's katori, bowl, glass or cup is (chunk 25): the vessel drawn to scale as the
 * slider moves, the ml it holds, and the old Small / Medium / Large as tick marks that can be tapped.
 * The slider snaps to round numbers ([Settings.snapSize]); [onSet] is called once a drag ends, not
 * on every step, since a size change rewrites the open entry. Settings, onboarding and the item
 * sheet all use this one control.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VesselSlider(
    unit: String,
    ml: Double,
    onSet: (Double) -> Unit,
    modifier: Modifier = Modifier,
    drawingHeight: Dp = 104.dp,
    showName: Boolean = true,
) {
    val range = Settings.SIZE_RANGES.getValue(unit)
    val ticks = Settings.SIZE_CHOICES.getValue(unit)
    // The size while dragging; the saved one otherwise (a new [ml] from outside resets it).
    var value by remember(unit, ml) { mutableDoubleStateOf(ml) }
    val shown by animateFloatAsState(value.toFloat(), spring(dampingRatio = 0.8f, stiffness = 900f), label = "vessel")
    val haptics = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }

    fun moveTo(next: Double) {
        if (next == value) return
        // A tick under the finger, as it passes Small, Medium or Large.
        if (ticks.any { it == next || (it - value) * (it - next) < 0 }) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        value = next
    }

    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (showName) Text(unit.replaceFirstChar(Char::uppercase), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            else Box(Modifier.weight(1f))
            // − and + for an exact size: a drag moves 5 ml in a few pixels.
            fun nudge(up: Boolean) {
                val next = Settings.nudgeSize(unit, value, up)
                if (next != value) { moveTo(next); onSet(next) }
            }
            // 34 dp bubbles in 48 dp of room for the finger; the ml's padding gives back the 7 dp each side gains.
            RoundButton(
                Icons.Rounded.Remove, "Smaller $unit", { nudge(false) }, Modifier.minimumInteractiveComponentSize(),
                size = 34.dp, background = Thali.surfaceEdge, enabled = value > range.start,
            )
            Row(Modifier.padding(horizontal = 3.dp), verticalAlignment = Alignment.Bottom) {
                Text(Amounts.grams(value), style = MaterialTheme.typography.headlineSmall)
                Text(" ml", style = MaterialTheme.typography.labelLarge, color = Thali.textSecondary, modifier = Modifier.padding(bottom = 3.dp))
            }
            RoundButton(
                Icons.Rounded.Add, "Bigger $unit", { nudge(true) }, Modifier.minimumInteractiveComponentSize(),
                size = 34.dp, background = Thali.surfaceEdge, enabled = value < range.endInclusive,
            )
        }
        Vessel(unit, shown.toDouble(), ticks[1], Modifier.fillMaxWidth().height(drawingHeight).padding(top = 6.dp))
        Slider(
            value = value.toFloat(),
            onValueChange = { moveTo(Settings.snapSize(unit, it.toDouble())) },
            onValueChangeFinished = { if (value != ml) onSet(value) },
            valueRange = range.start.toFloat()..range.endInclusive.toFloat(),
            interactionSource = source,
            thumb = { Thumb(source) },
            track = { state -> Track(ticks.map { fraction(it, range) }, state.coercedValueAsFraction) },
            modifier = Modifier.semantics {
                contentDescription = "${unit.replaceFirstChar(Char::uppercase)} size"
                stateDescription = "${Amounts.grams(value)} ml"
            },
        )
        TickLabels(ticks.map { fraction(it, range) }) {
            ticks.zip(listOf("Small", "Medium", "Large")).forEach { (t, label) ->
                val on = t == value
                Column(
                    Modifier
                        .semantics { selected = on }
                        .springClick(role = Role.RadioButton) { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick); value = t; if (t != ml) onSet(t) }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(label, style = MaterialTheme.typography.labelMedium, color = if (on) Thali.accentText else Thali.textPrimary, textAlign = TextAlign.Center)
                    Text("${Amounts.grams(t)} ml", style = MaterialTheme.typography.labelSmall, color = Thali.textSecondary, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

private fun fraction(ml: Double, range: ClosedFloatingPointRange<Double>) =
    ((ml - range.start) / (range.endInclusive - range.start)).toFloat()

private val THUMB = 26.dp

/** The volume drawn at full size: the top of the widest range (a 1 l bowl). */
private val REFERENCE_ML = Settings.SIZE_RANGES.values.maxOf { it.endInclusive }

/** A saffron knob with a light rim that swells a little while held. */
@Composable
private fun Thumb(source: MutableInteractionSource) {
    val dragged by source.collectIsDraggedAsState()
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (dragged || pressed) 1.18f else 1f, spring(dampingRatio = 0.6f, stiffness = 600f), label = "thumb")
    Box(
        Modifier
            .size(THUMB)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .shadow(4.dp, CircleShape)
            .background(Thali.accentFill, CircleShape)
            .border(3.dp, Thali.surfaceRaised, CircleShape),
    )
}

/** The track: filled up to the thumb, a dot at each tick. */
@Composable
private fun Track(ticks: List<Float>, at: Float) {
    val active = Thali.accent
    val rest = Thali.surfaceEdge
    val onActive = Thali.surfaceRaised   // tick dots on the filled part: >= 3:1 on the accent everywhere
    val tick = Thali.textSecondary
    Canvas(Modifier.fillMaxWidth().height(8.dp)) {
        val y = size.height / 2
        val h = size.height
        drawRoundRect(rest, Offset(0f, 0f), size, CornerRadius(h / 2))
        drawRoundRect(active, Offset(0f, 0f), Size(size.width * at, h), CornerRadius(h / 2))
        ticks.forEach { f ->
            drawCircle(if (f <= at) onActive else tick, radius = 2.dp.toPx(), center = Offset(size.width * f, y))
        }
    }
}

/**
 * Lays its children out centred under [fractions] of the track, which the slider insets by half a
 * thumb at each end. Labels that would touch (a bowl's ticks are close together) are spread apart
 * around their ticks' middle; all stay inside the row.
 */
@Composable
private fun TickLabels(fractions: List<Float>, content: @Composable () -> Unit) {
    Layout(content, Modifier.fillMaxWidth()) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0)) }
        val inset = THUMB.toPx() / 2
        val width = constraints.maxWidth
        val track = width - 2 * inset
        val xs = spreadApart(
            centres = fractions.map { inset + track * it },
            widths = placeables.map { it.width.toFloat() },
            gap = 6.dp.toPx(),
            width = width.toFloat(),
        )
        layout(width, placeables.maxOfOrNull { it.height } ?: 0) {
            placeables.forEachIndexed { i, p -> p.place(xs[i].toInt(), 0) }
        }
    }
}

/**
 * Left edges for boxes of [widths] wanting to be centred on [centres] (in order), no closer than
 * [gap]: touching boxes join a cluster centred on its boxes' wanted centres, then the whole lot is
 * kept within [width].
 */
internal fun spreadApart(centres: List<Float>, widths: List<Float>, gap: Float, width: Float): List<Float> {
    // Each cluster: first box, last box, left edge.
    val clusters = ArrayList<Triple<Int, Int, Float>>()
    fun span(a: Int, b: Int) = (a..b).sumOf { widths[it].toDouble() }.toFloat() + gap * (b - a)
    fun wantedLeft(a: Int, b: Int): Float {
        // The cluster's middle at the mean of its boxes' wanted centres.
        val mid = (a..b).map { centres[it] }.average().toFloat()
        return mid - span(a, b) / 2
    }
    for (i in centres.indices) {
        var c = Triple(i, i, centres[i] - widths[i] / 2)
        while (clusters.isNotEmpty()) {
            val last = clusters.last()
            if (last.third + span(last.first, last.second) + gap <= c.third) break
            clusters.removeAt(clusters.lastIndex)
            c = Triple(last.first, c.second, wantedLeft(last.first, c.second))
        }
        clusters += c
    }
    val xs = FloatArray(centres.size)
    for ((a, b, left) in clusters) {
        var x = left
        for (k in a..b) { xs[k] = x; x += widths[k] + gap }
    }
    // Inside the row: in from the left edge, then from the right, keeping the gaps.
    for (i in xs.indices) xs[i] = maxOf(xs[i], if (i == 0) 0f else xs[i - 1] + widths[i - 1] + gap)
    for (i in xs.indices.reversed()) xs[i] = minOf(xs[i], if (i == xs.lastIndex) width - widths[i] else xs[i + 1] - gap - widths[i])
    return xs.toList()
}

/** A body's height for its width, and how much wider than the body the whole drawing is (a cup's handle). */
private enum class Shape(val heightPerWidth: Float, val widthPerWidth: Float) {
    KATORI(0.52f, 1f), BOWL(0.74f, 1f), GLASS(1.42f, 1f), CUP(0.9f, 1.12f);

    companion object {
        fun of(unit: String) = when (unit) {
            "bowl" -> BOWL
            "glass" -> GLASS
            "cup" -> CUP
            else -> KATORI
        }
    }
}

/**
 * The vessel from the side, its size by the cube root of its volume (so 200 ml looks twice the
 * volume of 100 ml, not twice the size), standing on the bottom edge. Every vessel is scaled
 * against the same [REFERENCE_ML], so a 300 ml bowl never looks smaller than a 200 ml katori.
 * Medium is a dashed outline behind it, to compare against.
 */
@Composable
private fun Vessel(unit: String, ml: Double, mediumMl: Double, modifier: Modifier) {
    val shape = Shape.of(unit)
    val metal = Thali.textSecondary
    val food = Thali.accentFill
    val ghost = Thali.textSecondary.copy(alpha = 0.45f)
    Canvas(modifier) {
        val base = size.height - 2.dp.toPx()
        // The widest a body gets: at the top of the range it fills the height, rim included (or 70% of the width).
        val full = minOf(base / (shape.heightPerWidth + 0.08f), size.width * 0.7f / shape.widthPerWidth)
        fun widthAt(v: Double) = full * cbrt(v / REFERENCE_ML).toFloat()
        val dash = Stroke(1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
        val mw = widthAt(mediumMl)
        drawPath(outline(shape, (size.width - mw * shape.widthPerWidth) / 2, base, mw), ghost, style = dash)
        val w = widthAt(ml)
        drawVessel(shape, (size.width - w * shape.widthPerWidth) / 2, base, w, metal, food)
    }
}

/** The silhouette of the body, [w] wide, standing on [base]. */
private fun outline(shape: Shape, left: Float, base: Float, w: Float): Path = Path().apply {
    val h = w * shape.heightPerWidth
    val top = base - h
    when (shape) {
        Shape.KATORI, Shape.BOWL -> {
            val rim = top + w * 0.08f
            moveTo(left, rim)
            cubicTo(left + w * 0.03f, base + h * 0.22f, left + w * 0.97f, base + h * 0.22f, left + w, rim)
            close()
        }
        Shape.GLASS, Shape.CUP -> {
            val taper = w * if (shape == Shape.GLASS) 0.11f else 0.07f
            val r = w * 0.06f
            moveTo(left, top)
            lineTo(left + taper, base - r)
            quadraticTo(left + taper, base, left + taper + r, base)
            lineTo(left + w - taper - r, base)
            quadraticTo(left + w - taper, base, left + w - taper, base - r)
            lineTo(left + w, top)
            close()
        }
    }
}

private fun DrawScope.drawVessel(shape: Shape, left: Float, base: Float, w: Float, metal: Color, food: Color) {
    val h = w * shape.heightPerWidth
    val top = base - h
    val line = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round)
    val body = outline(shape, left, base, w)
    when (shape) {
        Shape.KATORI, Shape.BOWL -> {
            drawPath(body, metal.copy(alpha = 0.28f))
            drawPath(body, metal.copy(alpha = 0.55f), style = line)
            // The food's surface just under the rim, then the rim.
            val rim = top + w * 0.08f
            val rimH = w * 0.16f
            drawOval(food, Offset(left + w * 0.04f, rim - rimH / 2 + 1.dp.toPx()), Size(w * 0.92f, rimH))
            drawOval(metal.copy(alpha = 0.7f), Offset(left, rim - rimH / 2), Size(w, rimH), style = line)
        }
        Shape.GLASS -> {
            // Lassi most of the way up a clear tumbler.
            val level = top + h * 0.18f
            val inset = w * 0.11f * (level - top) / h
            clipPath(body) { drawRect(food.copy(alpha = 0.85f), Offset(left, level), Size(w, base - level)) }
            drawPath(body, metal.copy(alpha = 0.10f))
            drawPath(body, metal.copy(alpha = 0.55f), style = line)
            val surfaceH = w * 0.12f
            drawOval(food, Offset(left + inset, level - surfaceH / 2), Size(w - 2 * inset, surfaceH))
            drawOval(metal.copy(alpha = 0.7f), Offset(left, top - w * 0.07f), Size(w, w * 0.14f), style = line)
        }
        Shape.CUP -> {
            // The handle first, so the body covers its ends.
            val hr = w * 0.2f
            drawArc(
                metal.copy(alpha = 0.55f), -90f, 180f, false,
                topLeft = Offset(left + w - w * 0.12f - hr, top + h * 0.42f - hr), size = Size(2 * hr, 2 * hr),
                style = Stroke(w * 0.07f, cap = StrokeCap.Round),
            )
            drawPath(body, metal.copy(alpha = 0.28f))
            drawPath(body, metal.copy(alpha = 0.55f), style = line)
            val surfaceH = w * 0.14f
            drawOval(food, Offset(left + w * 0.04f, top - surfaceH / 2 + 2.dp.toPx()), Size(w * 0.92f, surfaceH))
            drawOval(metal.copy(alpha = 0.7f), Offset(left, top - surfaceH / 2), Size(w, surfaceH), style = line)
        }
    }
}
