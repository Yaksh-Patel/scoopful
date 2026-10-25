package com.yaksh.thali.ui.today

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yaksh.thali.ui.Pill
import com.yaksh.thali.ui.LocalReduceMotion
import com.yaksh.thali.ui.springClick
import com.yaksh.thali.ui.theme.Thali
import kotlin.math.sin

/** Things to try, tapped into the input bar. Written as people say them, Hinglish included. */
private val SUGGESTIONS = listOf("2 roti, dal tadka", "1 bowl poha", "masala chai, kam cheeni", "aadha katori rajma chawal")

/**
 * An empty day: a thali drawn in the app's colours with steam rising, and a few sentences to try.
 * Without a parser, typing searches the food list, so it says that instead and offers nothing to try.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmptyPlate(parserReady: Boolean, onSuggestion: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        ThaliDrawing(Modifier.size(190.dp).clearAndSetSemantics { })
        Text("Your plate is empty", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 8.dp))
        Text(
            if (parserReady) "Say or type what you ate, the way you'd tell a friend." else "Type a food to find it in the food list.",
            style = MaterialTheme.typography.bodyMedium,
            color = Thali.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp, start = 24.dp, end = 24.dp),
        )
        if (parserReady) {
            FlowRow(
                Modifier.padding(top = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SUGGESTIONS.forEach { s ->
                    Pill(
                        s,
                        modifier = Modifier.springClick { onSuggestion(s) },
                        color = Thali.surfaceRaised,
                        textColor = Thali.textPrimary,
                        icon = Icons.Rounded.AutoAwesome,
                    )
                }
            }
        }
    }
}

/** The thali: a rimmed plate, three katoris, a roti and rice, steam drifting up. Decoration only. */
@Composable
internal fun ThaliDrawing(modifier: Modifier) {
    // Animations removed (system setting): the steam holds still, mid-rise.
    val still = LocalReduceMotion.current
    val t = rememberInfiniteTransition(label = "steam")
    val drift by t.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart), label = "phase")
    val phase = if (still) 0.35f else drift
    val plate = Thali.surfaceRaised
    val rim = Thali.surfaceEdge
    val ink = Thali.textSecondary
    val saffron = Thali.accent
    val wash = Thali.accentWash
    val dim = Thali.accentDim
    val green = Thali.carbs
    val dark = Thali.dark
    Canvas(modifier) {
        val c = Offset(size.width / 2, size.height * 0.58f)
        val r = size.minDimension * 0.4f
        // Plate and rim.
        drawCircle(rim, r, c)
        drawCircle(plate, r * 0.9f, c)
        drawCircle(ink.copy(alpha = 0.10f), r * 0.9f, c, style = Stroke(1.dp.toPx()))
        // Rice, a roti, three katoris.
        drawCircle(if (dark) Color(0xFFE9E4DA) else Color.White, r * 0.26f, c + Offset(r * 0.18f, r * 0.34f))
        drawCircle(dim.copy(alpha = 0.55f), r * 0.28f, c + Offset(-r * 0.38f, r * 0.24f))
        listOf(Offset(-0.36f, 0.20f), Offset(-0.44f, 0.30f), Offset(-0.30f, 0.32f)).forEach { o ->
            drawCircle(dim, r * 0.025f, c + Offset(o.x * r, o.y * r))
        }
        katori(c + Offset(-r * 0.42f, -r * 0.32f), r * 0.22f, rim, saffron.copy(alpha = 0.85f))
        katori(c + Offset(r * 0.06f, -r * 0.46f), r * 0.22f, rim, green.copy(alpha = 0.55f))
        katori(c + Offset(r * 0.50f, -r * 0.18f), r * 0.22f, rim, wash)
        // Steam: three soft waves rising and fading on a loop.
        listOf(-0.42f, 0.06f, 0.50f).forEachIndexed { i, x ->
            val p = (phase + i / 3f) % 1f
            val alpha = sin(p * Math.PI).toFloat() * 0.5f
            val base = Offset(c.x + x * r, c.y - r * 0.62f - p * r * 0.5f)
            val path = Path().apply {
                moveTo(base.x, base.y)
                cubicTo(base.x - 6.dp.toPx(), base.y - 8.dp.toPx(), base.x + 6.dp.toPx(), base.y - 14.dp.toPx(), base.x, base.y - 22.dp.toPx())
            }
            drawPath(path, ink.copy(alpha = alpha), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        }
    }
}

private fun DrawScope.katori(at: Offset, r: Float, rim: Color, fill: Color) {
    drawCircle(rim, r, at)
    drawCircle(fill, r * 0.78f, at)
}
