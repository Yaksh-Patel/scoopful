package com.yaksh.thali.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import com.yaksh.thali.ui.theme.Thali
import kotlinx.coroutines.launch
import kotlin.math.sin

/**
 * The launcher icon's heaped katori (chunk 26), drawn in the app: a saffron disc, the katori heaped
 * with rice, a coriander leaf that sways a little and steam rising. Today's empty day and the
 * onboarding welcome use it. The shapes are the icon's own path strings (`res/drawable/ic_launcher_*`,
 * 108-unit box), so the two never drift apart. Decoration only: nothing is read off it.
 *
 * The steam and the leaf play for a few cycles when it appears, then settle: an endless loop kept a
 * debug build's main thread busy every frame while Today sat empty (chunk 27), and costs battery on
 * any build.
 */
@Composable
fun KatoriDrawing(modifier: Modifier) {
    // Animations removed (system setting): the steam holds mid-rise, the leaf still.
    val still = LocalReduceMotion.current
    // Steam: STEAM_CYCLES rises, ending mid-rise. Leaf: a few swings easing back to rest. At most
    // once a minute: coming back to Today from another tab shows it settled, not replaying.
    val play = remember { !still && System.currentTimeMillis() - lastPlayed > REPLAY_MS }
    val drift = remember { Animatable(if (play) 0f else STEAM_CYCLES + 0.35f) }
    val sway = remember { Animatable(0f) }
    LaunchedEffect(play) {
        if (!play) return@LaunchedEffect
        lastPlayed = System.currentTimeMillis()
        launch { drift.animateTo(STEAM_CYCLES + 0.35f, tween(((STEAM_CYCLES + 0.35f) * 2600).toInt(), easing = LinearEasing)) }
        launch {
            listOf(1f, -1f, 0.7f, -0.5f, 0.25f, 0f).forEach { sway.animateTo(it, tween(950)) }
        }
    }
    val steam = Thali.textSecondary
    // Read in the draw phase only, in its own layer: each frame redraws just this, nothing recomposes.
    Canvas(modifier.graphicsLayer()) {
        val phase = if (still) 0.35f else drift.value % 1f
        val leafTilt = if (still) 0f else sway.value * 6f
        val s = size.minDimension / 108f
        withTransform({
            translate((size.width - 108 * s) / 2, (size.height - 108 * s) / 2)
            scale(s, s, pivot = Offset.Zero)
        }) {
            drawCircle(Brush.linearGradient(listOf(MARIGOLD, SAFFRON), Offset(36f, 18f), Offset(60f, 90f)), 36f, Offset(54f, 54f))
            translate(top = -4f) {
                drawPath(HEAP, RICE)
                drawPath(HEAP_SHINE, Color.White.copy(alpha = 0.9f), style = Stroke(3f, cap = StrokeCap.Round))
                drawPath(GRAINS, GRAIN, style = Stroke(1.6f, cap = StrokeCap.Round))
                rotate(leafTilt, pivot = Offset(58f, 37f)) {
                    drawPath(LEAF, LEAF_GREEN)
                    drawPath(LEAF_VEIN, LEAF_DARK, style = Stroke(0.9f))
                }
                drawPath(BOWL, BOWL_INK)
                drawPath(RIM, BOWL_RIM)
                drawPath(SHEEN, BOWL_SHEEN, style = Stroke(2.2f, cap = StrokeCap.Round))
                drawPath(FOOT, BOWL_INK)
            }
            steam(phase, steam)
        }
    }
}

/** Three soft waves rising off the heap and fading, on a loop. */
private fun DrawScope.steam(phase: Float, ink: Color) {
    listOf(44f, 54f, 64f).forEachIndexed { i, x ->
        val p = (phase + i / 3f) % 1f
        val alpha = sin(p * Math.PI).toFloat() * 0.5f
        val y = 26f - p * 12f
        val path = Path().apply {
            moveTo(x, y)
            cubicTo(x - 3f, y - 4f, x + 3f, y - 7f, x, y - 11f)
        }
        drawPath(path, ink.copy(alpha = alpha), style = Stroke(1.6f, cap = StrokeCap.Round))
    }
}

private const val STEAM_CYCLES = 3
private const val REPLAY_MS = 60_000L
/** When the steam last played, in this process. */
private var lastPlayed = 0L

private fun path(d: String) = PathParser().parsePathString(d).toPath()

// The icon's colours: a brand mark, the same in both themes.
private val MARIGOLD = Color(0xFFFFC94F)
private val SAFFRON = Color(0xFFFF8A1A)
private val RICE = Color(0xFFFFF7EA)
private val GRAIN = Color(0xFFEADBC0)
private val LEAF_GREEN = Color(0xFF2E9E4F)
private val LEAF_DARK = Color(0xFF1F7A3A)
private val BOWL_INK = Color(0xFF2B1B0C)
private val BOWL_RIM = Color(0xFF5A3D1E)
private val BOWL_SHEEN = Color(0xFF6E4C26)

// Copied from res/drawable/ic_launcher_foreground.xml.
private val HEAP = path("M33,61 C33,44 43,34 54,34 C65,34 75,44 75,61 Z")
private val HEAP_SHINE = path("M40,52 C41,45 45,40 50,38")
private val GRAINS = path("M50,48 l3,-1.5 M58,44 l3,1 M62,53 l2.5,-1.8 M45,57 l3,0.6 M55,56 l2.6,1.4")
private val LEAF = path("M58,37 C61,31 67,30 70,31 C69,35 64,38 58,37 Z")
private val LEAF_VEIN = path("M58,37 C62,34 65,33 68,32")
private val BOWL = path("M29,60 C30,76 41,82 54,82 C67,82 78,76 79,60 Z")
private val RIM = path("M29,60.5 a25,3.2 0 1,0 50,0 a25,3.2 0 1,0 -50,0 z")
private val SHEEN = path("M33,66 C35,72 40,76 46,78")
private val FOOT = path("M47,81 h14 a2,2 0 0,1 0,4 h-14 a2,2 0 0,1 0,-4 z")
