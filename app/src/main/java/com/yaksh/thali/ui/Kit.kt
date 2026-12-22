package com.yaksh.thali.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import com.yaksh.thali.ButtonStyle
import com.yaksh.thali.ui.theme.Thali
import com.yaksh.thali.ui.theme.hasEdge
import com.yaksh.thali.ui.theme.hasShadow

/**
 * The shared pieces of the redesign (2026-10-23): one motion vocabulary (springs, count-ups, a
 * press that gives), one card, one icon bubble. Screens use these instead of styling their own.
 */
object Motion {
    /**
     * Calm motion (You → Appearance, chunk 38): no give, no bounce, no count-ups. Set in MainActivity from the
     * setting; snapshot state, so composables reading a spec follow a change. The phone's "Remove animations"
     * goes further (Compose snaps everything) and doesn't need this.
     */
    var calm by mutableStateOf(false)

    /** Most movement: settles quickly with a hint of give. */
    fun <T> soft(): SpringSpec<T> =
        if (calm) spring(dampingRatio = 1f, stiffness = Spring.StiffnessMedium) else spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
    /** Things that arrive: a little bounce, never wobbly. */
    fun <T> bouncy(): SpringSpec<T> =
        if (calm) spring(dampingRatio = 1f, stiffness = Spring.StiffnessMedium) else spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow)
    /** Numbers counting to a new value. */
    const val COUNT_MS = 700
}

/** Shrinks a little while pressed and springs back: every tappable surface feels physical. */
fun Modifier.pressScale(source: MutableInteractionSource, pressed: Float = 0.96f): Modifier = composed {
    val down by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (down && !Motion.calm) pressed else 1f, Motion.bouncy(), label = "press")
    graphicsLayer { scaleX = scale; scaleY = scale }
}

/** [clickable] with [pressScale]. */
fun Modifier.springClick(enabled: Boolean = true, role: Role? = Role.Button, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    pressScale(source).clickable(source, indication = androidx.compose.material3.ripple(), enabled = enabled, role = role, onClick = onClick)
}

/**
 * A number that counts to its new value instead of jumping. Tabular figures keep it still. With [fit], the
 * size steps down until the final value fits that width (a wide font, a large font scale, a small ring);
 * measured on the final value, so it doesn't change size while counting.
 */
@Composable
fun CountUp(
    value: Double,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fit: Dp = Dp.Unspecified,
    format: (Double) -> String,
) {
    val shown by animateFloatAsState(value.toFloat(), if (Motion.calm) snap() else tween(Motion.COUNT_MS), label = "count")
    val fitted = if (fit.isSpecified) fitWidth(style, format(value), fit) else style
    Text(format(shown.toDouble()), style = fitted, color = color, modifier = modifier, maxLines = 1, softWrap = false)
}

@Composable
private fun fitWidth(style: TextStyle, text: String, width: Dp): TextStyle {
    val measurer = rememberTextMeasurer()
    val px = with(LocalDensity.current) { width.toPx() }
    return remember(style, text, px, measurer) {
        val w = measurer.measure(text, style, maxLines = 1, softWrap = false).size.width
        if (w <= px) style else (px / w).let { k -> style.copy(fontSize = style.fontSize * k, lineHeight = style.lineHeight * k) }
    }
}

/** A warm saffron light from the top of the screen. Decoration only: nothing is read off it. */
fun Modifier.glow(color: Color, strength: Float): Modifier = drawBehind {
    val r = size.width * 0.95f
    drawRect(
        Brush.radialGradient(
            listOf(color.copy(alpha = strength), color.copy(alpha = strength * 0.35f), Color.Transparent),
            center = Offset(size.width * 0.5f, -r * 0.2f),
            radius = r,
        ),
    )
}

/**
 * A shadow in the theme's ink with a warm tint, [ambient] and [spot] as alpha out of 255. Light only unless
 * [inDark]: on the dark surface a shadow doesn't read, a hairline does.
 */
fun Modifier.lift(elevation: Dp, shape: Shape, ambient: Int, spot: Int = ambient, inDark: Boolean = false): Modifier = composed {
    if (Thali.dark && !inDark) Modifier
    else shadow(elevation, shape, ambientColor = Color.Black.copy(alpha = ambient / 255f), spotColor = SHADOW_TINT.copy(alpha = spot / 255f))
}

private val SHADOW_TINT = Color(0xFF5A3A00)

/**
 * The one card, in the look's style (chunk 38): Raised = a soft shadow in light and a hairline in dark
 * (today's), Outlined = a hairline in both, Flat = the raised tone alone. Corners from [ThaliShapes]:
 * pass [round], the radius as drawn in the Round look.
 */
@Composable
fun ThaliCard(
    modifier: Modifier = Modifier,
    round: Dp = 24.dp,
    color: Color = Thali.surfaceRaised,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val dark = Thali.dark
    val style = Thali.look.cards
    val shape = Thali.shapes.r(round)
    val border = if (style.hasEdge(dark)) BorderStroke(1.dp, Thali.surfaceEdge) else null
    val base = modifier.fillMaxWidth().then(if (style.hasShadow(dark)) Modifier.lift(6.dp, shape, 0x22, 0x1A) else Modifier)
    val inner: @Composable () -> Unit = { Column(content = content) }
    if (onClick != null) {
        val source = remember { MutableInteractionSource() }
        Surface(
            onClick = onClick, interactionSource = source,
            modifier = base.pressScale(source, 0.98f), shape = shape, color = color, contentColor = Thali.textPrimary,
            border = border, content = inner,
        )
    } else {
        Surface(modifier = base, shape = shape, color = color, contentColor = Thali.textPrimary, border = border, content = inner)
    }
}

/**
 * The main action button, in the look's style: Filled saffron (today's), Tonal (the accent wash with
 * accent text) or Outlined. Pill-shaped by [ThaliShapes.pill]. Text buttons stay Material's TextButton.
 */
@Composable
fun ThaliButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = Thali.shapes.pill
    when (Thali.look.buttons) {
        ButtonStyle.FILLED -> Button(onClick, modifier, enabled, shape, Thali.buttonColors(), contentPadding = contentPadding, content = content)
        ButtonStyle.TONAL -> Button(
            onClick, modifier, enabled, shape,
            ButtonDefaults.buttonColors(containerColor = Thali.accentWash, contentColor = Thali.accentText),
            contentPadding = contentPadding, content = content,
        )
        ButtonStyle.OUTLINED -> OutlinedButton(
            onClick, modifier, enabled, shape,
            ButtonDefaults.outlinedButtonColors(contentColor = Thali.accentText),
            border = BorderStroke(1.5.dp, if (enabled) Thali.accent else Thali.surfaceEdge),
            contentPadding = contentPadding, content = content,
        )
    }
}

/** An icon in a tinted circle: meal headers, settings sections, round buttons. */
@Composable
fun IconBubble(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    tint: Color = Thali.accentText,
    background: Color = Thali.accentWash,
    contentDescription: String? = null,
) {
    Box(modifier.size(size).background(background, Thali.shapes.bubble), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(size * 0.5f))
    }
}

/** A round icon button that gives when pressed. */
@Composable
fun RoundButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    tint: Color = Thali.textPrimary,
    background: Color = Thali.surfaceRaised,
    enabled: Boolean = true,
) {
    Box(
        modifier.size(size).springClick(enabled = enabled, onClick = onClick).background(background, Thali.shapes.bubble),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = if (enabled) tint else Thali.textSecondary.copy(alpha = 0.4f), modifier = Modifier.size(22.dp))
    }
}

/** A small rounded label: "1,436 left", "Your food". */
@Composable
fun Pill(text: String, modifier: Modifier = Modifier, color: Color = Thali.accentWash, textColor: Color = Thali.accentText, icon: ImageVector? = null) {
    Row(
        modifier.background(color, Thali.shapes.pill).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.let { Icon(it, contentDescription = null, tint = textColor, modifier = Modifier.size(16.dp).padding(end = 4.dp)) }
        Text(text, style = MaterialTheme.typography.labelMedium, color = textColor)
    }
}

/** Section title above a card: quiet, with an optional icon. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    Row(
        modifier.padding(start = 4.dp, top = Thali.space(22.dp, 14.dp), bottom = Thali.space(10.dp, 8.dp))
            .semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.let { Icon(it, contentDescription = null, tint = Thali.accentText, modifier = Modifier.size(18.dp).padding(end = 6.dp)) }
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

/**
 * Two to four options in one track, the selection a pill that slides between them (Week / Month
 * / Year, the theme). Equal widths, so the pill's position is just its index.
 */
@Composable
fun <T> Segmented(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val index = options.indexOf(selected).coerceAtLeast(0)
    val pillColor = Thali.accentFill
    BoxWithConstraints(
        modifier.fillMaxWidth().height(44.dp).background(Thali.surfaceEdge, Thali.shapes.pill).padding(4.dp),
    ) {
        val w = maxWidth / options.size
        val x by animateDpAsState(w * index, Motion.soft(), label = "segment")
        val inner = Thali.shapes.pill(4.dp)
        Box(Modifier.offset(x = x).width(w).fillMaxHeight().shadow(2.dp, inner).background(pillColor, inner))
        Row(Modifier.fillMaxWidth().fillMaxHeight().selectableGroup()) {
            options.forEachIndexed { i, o ->
                val color by animateColorAsState(if (i == index) Thali.onAccentFill else Thali.textSecondary, label = "segment text")
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .clickable(remember { MutableInteractionSource() }, indication = null) { onSelect(o) }
                        .semantics { this.selected = i == index; role = Role.Tab },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label(o), style = MaterialTheme.typography.labelLarge, color = color)
                }
            }
        }
    }
}

/**
 * The gap, in the card's colour, between a filled bar or arc and the rest of its edge-colour track (2026-12-22). The
 * track is only a little darker than the card, so a fill touching it could fall under 3:1 (carbs on Dim, the accent
 * in Haldi or Neel light); with the gap, every fill is read against the card, which palette_check holds at 3:1.
 */
val BAR_GAP = 2.dp

/**
 * The rest of a ring's track after a fill of [fraction] that starts at the top and has round ends [width] wide: an
 * arc in [track] from a [gap] past the fill's end to a [gap] before its start, with round ends of its own. No fill:
 * the whole circle. A full one: nothing.
 */
fun DrawScope.ringTrack(track: Color, center: Offset, radius: Float, width: Float, fraction: Float, gap: Float) {
    if (fraction <= 0.001f) {
        drawCircle(track, radius, center, style = Stroke(width))
        return
    }
    // Two round ends (half a width each) and the gap, as an angle on this circle.
    val clear = Math.toDegrees(((width + gap) / radius).toDouble()).toFloat()
    val start = 360f * fraction + clear
    val sweep = 360f - clear - start
    if (sweep <= 0f) return
    drawArc(
        track, start - 90f, sweep, false, Offset(center.x - radius, center.y - radius), Size(radius * 2, radius * 2),
        style = Stroke(width, cap = StrokeCap.Round),
    )
}

/** A thin rounded progress track, filled with a spring; a [BAR_GAP] of the card between the fill and the rest. */
@Composable
fun Track(fraction: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 6.dp) {
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), Motion.soft(), label = "track")
    val track = Thali.surfaceEdge
    Box(
        modifier.fillMaxWidth().height(height).drawBehind {
            val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
            val filled = if (f > 0f) maxOf(size.width * f, size.height) else 0f
            val from = if (f > 0f) filled + BAR_GAP.toPx() else 0f
            // The rest of the track, round at both ends; too short for a dot of its own, left out.
            if (size.width - from >= size.height) {
                drawRoundRect(track, Offset(from, 0f), Size(size.width - from, size.height), cornerRadius = r)
            }
            if (f > 0f) drawRoundRect(color, size = size.copy(width = filled), cornerRadius = r)
        },
    )
}
