package com.yaksh.thali.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yaksh.thali.ui.theme.Thali

/**
 * The shared pieces of the redesign (2026-10-23): one motion vocabulary (springs, count-ups, a
 * press that gives), one card, one icon bubble. Screens use these instead of styling their own.
 */
object Motion {
    /** Most movement: settles quickly with a hint of give. */
    fun <T> soft() = spring<T>(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
    /** Things that arrive: a little bounce, never wobbly. */
    fun <T> bouncy() = spring<T>(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow)
    /** Numbers counting to a new value. */
    const val COUNT_MS = 700
}

/** Shrinks a little while pressed and springs back: every tappable surface feels physical. */
fun Modifier.pressScale(source: MutableInteractionSource, pressed: Float = 0.96f): Modifier = composed {
    val down by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (down) pressed else 1f, Motion.bouncy(), label = "press")
    graphicsLayer { scaleX = scale; scaleY = scale }
}

/** [clickable] with [pressScale]. */
fun Modifier.springClick(enabled: Boolean = true, role: Role? = Role.Button, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    pressScale(source).clickable(source, indication = androidx.compose.material3.ripple(), enabled = enabled, role = role, onClick = onClick)
}

/** A number that counts to its new value instead of jumping. Tabular figures keep it still. */
@Composable
fun CountUp(value: Double, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified, format: (Double) -> String) {
    val shown by animateFloatAsState(value.toFloat(), tween(Motion.COUNT_MS), label = "count")
    Text(format(shown.toDouble()), style = style, color = color, modifier = modifier)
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

/** The one card: raised surface, soft corners, a hairline edge in dark and a soft shadow in light. */
@Composable
fun ThaliCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    color: Color = Thali.surfaceRaised,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val dark = Thali.dark
    val edge = Thali.surfaceEdge
    val base = modifier.fillMaxWidth()
        .then(if (dark) Modifier else Modifier.shadow(6.dp, shape, ambientColor = Color(0x22000000), spotColor = Color(0x1A5A3A00)))
    val inner: @Composable () -> Unit = { Column(content = content) }
    if (onClick != null) {
        val source = remember { MutableInteractionSource() }
        Surface(
            onClick = onClick, interactionSource = source,
            modifier = base.pressScale(source, 0.98f), shape = shape, color = color, contentColor = Thali.textPrimary,
            border = if (dark) BorderStroke(1.dp, edge) else null, content = inner,
        )
    } else {
        Surface(
            modifier = base, shape = shape, color = color, contentColor = Thali.textPrimary,
            border = if (dark) BorderStroke(1.dp, edge) else null, content = inner,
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
    Box(modifier.size(size).background(background, CircleShape), contentAlignment = Alignment.Center) {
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
        modifier.size(size).springClick(enabled = enabled, onClick = onClick).background(background, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = if (enabled) tint else Thali.textSecondary.copy(alpha = 0.4f), modifier = Modifier.size(22.dp))
    }
}

/** A small rounded label: "1,436 left", "Your food". */
@Composable
fun Pill(text: String, modifier: Modifier = Modifier, color: Color = Thali.accentWash, textColor: Color = Thali.accentText, icon: ImageVector? = null) {
    Row(
        modifier.background(color, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.let { Icon(it, contentDescription = null, tint = textColor, modifier = Modifier.size(16.dp).padding(end = 4.dp)) }
        Text(text, style = MaterialTheme.typography.labelMedium, color = textColor)
    }
}

/** Section title above a card: quiet, with an optional icon. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    Row(modifier.padding(start = 4.dp, top = 22.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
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
        modifier.fillMaxWidth().height(44.dp).background(Thali.surfaceEdge, RoundedCornerShape(50)).padding(4.dp),
    ) {
        val w = maxWidth / options.size
        val x by animateDpAsState(w * index, Motion.soft(), label = "segment")
        Box(Modifier.offset(x = x).width(w).fillMaxHeight().shadow(2.dp, RoundedCornerShape(50)).background(pillColor, RoundedCornerShape(50)))
        Row(Modifier.fillMaxWidth().fillMaxHeight()) {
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

/** A thin rounded progress track, filled with a spring. */
@Composable
fun Track(fraction: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 6.dp) {
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), Motion.soft(), label = "track")
    val track = Thali.surfaceEdge
    Box(
        modifier.fillMaxWidth().height(height).drawBehind {
            val r = size.height / 2
            drawRoundRect(track, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r))
            if (f > 0f) drawRoundRect(color, size = size.copy(width = maxOf(size.width * f, size.height)), cornerRadius = androidx.compose.ui.geometry.CornerRadius(r))
        },
    )
}
