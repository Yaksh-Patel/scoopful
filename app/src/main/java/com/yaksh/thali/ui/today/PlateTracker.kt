package com.yaksh.thali.ui.today

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yaksh.thali.ui.BAR_GAP
import com.yaksh.thali.ui.ringTrack
import com.yaksh.thali.food.Nutrients
import com.yaksh.thali.log.Amounts
import com.yaksh.thali.ui.CountUp
import com.yaksh.thali.ui.Motion
import com.yaksh.thali.ui.theme.Thali
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The Thali tracker (chunk 42): a steel thali seen from above, in the style of the icon's katori (KatoriDrawing.kt):
 * flat shapes, a rim, a soft shine. The plate's rim fills with kcal like the Ring (dim to bright accent), and three
 * katoris along the top fill with protein, carbs and fat, the same fractions as the Rings ([innerRings]): each
 * katori's contents spread from its middle to its lip, by area, so half full looks half full. The number sits in
 * the open lower half of the plate; the macros' figures are under it. Every colour comes from the theme, so it
 * follows the palette, the light and dark variants and high contrast; the macros keep their own colours.
 */
@Composable
internal fun PlateTracker(f: DayFigures, total: Nutrients, proteinGoal: Int, small: Boolean, onTargetTap: (() -> Unit)?) {
    val type = MaterialTheme.typography
    val fills = innerRings(total, proteinGoal)
    if (small) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Plate(f.fraction, fills, 112.dp)
            CountUp(f.big, type.headlineMedium, Modifier.padding(top = 4.dp), fit = 150.dp) { Amounts.kcal(it) }
            Text(f.shortCaption(), style = type.labelMedium, color = Thali.textSecondary)
        }
        return
    }
    val size = Thali.space(248.dp, 212.dp)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(size)) {
            Plate(f.fraction, fills, size)
            // The open half of the plate, under the katoris: from 53% down to the plate's lip at 89%.
            Column(Modifier.align(Alignment.TopCenter).padding(top = size * 0.53f), horizontalAlignment = Alignment.CenterHorizontally) {
                CountUp(f.big, type.displaySmall, fit = size * 0.56f) { Amounts.kcal(it) }
                Caption(f.caption, type.labelMedium, onTargetTap)
            }
        }
        Spacer(Modifier.height(Thali.space(10.dp, 6.dp)))
        OtherPill(f)
        Spacer(Modifier.height(Thali.space(16.dp, 12.dp)))
        val colors = listOf(Thali.protein, Thali.carbs, Thali.fat)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            macroLegend(total, proteinGoal).forEachIndexed { i, m ->
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).background(colors[i], CircleShape))
                        Spacer(Modifier.width(6.dp))
                        Text(m.name, style = type.labelMedium, color = Thali.textSecondary)
                    }
                    Text(m.amount, style = type.titleMedium, modifier = Modifier.padding(top = 2.dp))
                    m.share?.let { Text(it, style = type.labelSmall, color = Thali.textSecondary) }
                }
            }
        }
    }
}

/** Where the katoris sit: angle (degrees, 0 = right, clockwise) and distance from the middle, in plate units (100). */
private val KATORIS = listOf(-155f, -90f, -25f)
private const val KATORI_AT = 24f
private const val KATORI_R = 11.5f
private const val KATORI_INSIDE = 9.6f

/** The plate itself, in a 100-unit square. Rim and katoris fill from empty when first drawn, with a soft spring. */
@Composable
private fun Plate(kcal: Float, fills: List<Float>, size: Dp) {
    val rim = remember { Animatable(0f) }
    LaunchedEffect(kcal) { rim.animateTo(kcal.coerceIn(0f, 1f), Motion.soft()) }
    val katoris = fills.map { target ->
        val a = remember { Animatable(0f) }
        LaunchedEffect(target) { a.animateTo(target.coerceIn(0f, 1f), Motion.soft()) }
        a
    }
    val dark = Thali.dark
    val plate = Thali.surface
    val track = Thali.surfaceEdge
    val lip = Thali.textSecondary.copy(alpha = if (dark) 0.35f else 0.22f)
    val low = Thali.accentDim
    val high = Thali.accent
    val bowl = Thali.surfaceRaised
    val inside = Thali.surfaceEdge
    val macros = listOf(Thali.protein, Thali.carbs, Thali.fat)
    val shine = Color.White.copy(alpha = if (dark) 0.10f else 0.55f)
    val shadow = if (dark) Color.Black.copy(alpha = 0.45f) else Color(0xFF5A3A00).copy(alpha = 0.10f)
    Canvas(Modifier.size(size)) {
        val u = this.size.minDimension / 100f
        val c = center
        // A soft shadow under the plate, and a smaller one under each katori.
        drawCircle(Brush.radialGradient(0.86f to shadow, 1f to Color.Transparent, center = c + Offset(0f, 1.6f * u), radius = 50f * u), 50f * u, c + Offset(0f, 1.6f * u))
        drawCircle(plate, 48f * u, c)
        // The rim: a band round the edge that fills with the day's kcal from the top, dim to bright.
        ringTrack(track, c, 44f * u, 6f * u, rim.value, BAR_GAP.toPx())
        rimFill(rim.value, c, 44f * u, 6f * u, low, high, plate)
        // The lip between rim and face, and the steel's shine across the top left of the face.
        drawCircle(lip, 40.4f * u, c, style = Stroke(0.6f * u))
        shineArc(c, 34f * u, 205f, 55f, 1.4f * u, shine)
        KATORIS.forEachIndexed { i, angle ->
            val a = Math.toRadians(angle.toDouble())
            val p = c + Offset((cos(a) * KATORI_AT * u).toFloat(), (sin(a) * KATORI_AT * u).toFloat())
            drawCircle(Brush.radialGradient(0.8f to shadow, 1f to Color.Transparent, center = p + Offset(0f, 1.1f * u), radius = (KATORI_R + 1.4f) * u), (KATORI_R + 1.4f) * u, p + Offset(0f, 1.1f * u))
            drawCircle(bowl, KATORI_R * u, p)
            drawCircle(lip, KATORI_R * u, p, style = Stroke(0.5f * u))
            drawCircle(inside, KATORI_INSIDE * u, p)
            // Contents by area: radius √fill, so a half-full katori covers half its inside.
            val fill = katoris[i].value
            // Flat, like the icon's rice: a shine on the contents made them read as marbles, not food.
            if (fill > 0.002f) drawCircle(macros[i], sqrt(fill) * KATORI_INSIDE * u, p)
            shineArc(p, (KATORI_R - 0.8f) * u, 200f, 50f, 0.7f * u, shine)
        }
    }
}

/**
 * The kcal along the rim, as the Ring draws it: a sweep from the dim to the bright accent with a round end of each
 * colour, and a marker in the plate's colour where it has got to. Full past the target, never red.
 */
private fun DrawScope.rimFill(f: Float, c: Offset, r: Float, w: Float, low: Color, high: Color, plate: Color) {
    if (f <= 0.001f) return
    rotate(-90f, c) {
        drawArc(
            Brush.sweepGradient(0f to low, f to high, 1f to high, center = c),
            0f, 360f * f, false, Offset(c.x - r, c.y - r), Size(r * 2, r * 2), style = Stroke(w, cap = StrokeCap.Butt),
        )
    }
    fun at(deg: Float) = Offset(c.x + r * cos(Math.toRadians(deg - 90.0)).toFloat(), c.y + r * sin(Math.toRadians(deg - 90.0)).toFloat())
    drawCircle(low, w / 2, at(0f))
    val end = at(360f * f)
    drawCircle(high, w / 2, end)
    drawCircle(plate, w * 0.2f, end)
}

private fun DrawScope.shineArc(c: Offset, r: Float, start: Float, sweep: Float, w: Float, color: Color) =
    drawArc(color, start, sweep, false, Offset(c.x - r, c.y - r), Size(r * 2, r * 2), style = Stroke(w, cap = StrokeCap.Round))
