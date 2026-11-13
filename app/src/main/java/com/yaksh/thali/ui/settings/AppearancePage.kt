package com.yaksh.thali.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import com.yaksh.thali.Palette
import com.yaksh.thali.SurfaceStyle
import com.yaksh.thali.ui.springClick
import com.yaksh.thali.ui.theme.Wallpaper
import com.yaksh.thali.ui.theme.thaliColors
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yaksh.thali.Appearance
import com.yaksh.thali.ButtonStyle
import com.yaksh.thali.CardStyle
import com.yaksh.thali.Corners
import com.yaksh.thali.Density
import com.yaksh.thali.FontChoice
import com.yaksh.thali.Labelled
import com.yaksh.thali.MotionChoice
import com.yaksh.thali.ThemeChoice
import com.yaksh.thali.food.Nutrients
import com.yaksh.thali.log.Amounts
import com.yaksh.thali.ui.CountUp
import com.yaksh.thali.ui.IconBubble
import com.yaksh.thali.ui.Pill
import com.yaksh.thali.ui.Segmented
import com.yaksh.thali.ui.ThaliButton
import com.yaksh.thali.ui.ThaliCard
import com.yaksh.thali.ui.theme.Thali
import com.yaksh.thali.ui.today.CalorieRing
import com.yaksh.thali.ui.today.MacroTiles
import com.yaksh.thali.ui.today.ringTextWidth

/**
 * You → Appearance (chunk 38): the theme and the look's knobs, under a preview drawn by the real pieces
 * (the ring, the macro tiles, a card, a button, a pill) with sample numbers, so every tap shows what it does.
 * Colour (39) and the tracker styles (40–42) add their sections here.
 */
@Composable
internal fun ColumnScope.AppearancePage(vm: SettingsViewModel) {
    val theme by vm.theme.collectAsStateWithLifecycle()
    val look by vm.appearance.collectAsStateWithLifecycle()

    Preview()
    // The knobs scroll under the preview, which stays in sight while they change it.
    Column(
        Modifier.weight(1f)
            // The knobs fade out as they pass under the preview instead of being cut off by its edge.
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent {
                drawContent()
                drawRect(Brush.verticalGradient(0f to Color.Transparent, 18.dp.toPx() / size.height to Color.Black), blendMode = BlendMode.DstIn)
            }
            .verticalScroll(rememberScrollState()).padding(top = 6.dp, bottom = 24.dp),
    ) {
        Knobs(vm, theme, look)
    }
}

@Composable
private fun Knobs(vm: SettingsViewModel, theme: ThemeChoice, look: Appearance) {
    Label("Theme")
    Segmented(ThemeChoice.entries, theme, { it.label }, vm::setTheme)
    Hint("System follows the phone's dark theme setting.")

    Label("Colour")
    Swatches(look, vm)
    if (Wallpaper.supported) {
        Spacer(Modifier.height(12.dp))
        SwitchCard(
            "Match wallpaper",
            "The palette nearest your wallpaper's colour, changing when the wallpaper does.",
            look.matchWallpaper,
        ) { on -> vm.setAppearance { it.copy(matchWallpaper = on) } }
    }
    Knob("Light theme", SurfaceStyle.entries.filter { !it.dark }, look.light) { l -> vm.setAppearance { it.copy(light = l) } }
    Knob("Dark theme", SurfaceStyle.entries.filter { it.dark }, look.dark) { d -> vm.setAppearance { it.copy(dark = d) } }
    Hint("Each theme keeps its own. True black saves battery on an OLED screen like the Pixel's.")
    Spacer(Modifier.height(12.dp))
    SwitchCard(
        "High contrast",
        "Darker text and edges, no tinted backgrounds behind words. Colours stay, a shade deeper.",
        look.highContrast,
    ) { on -> vm.setAppearance { it.copy(highContrast = on) } }

    Label("Shape")
    Knob("Corners", Corners.entries, look.corners) { c -> vm.setAppearance { it.copy(corners = c) } }
    Knob("Cards", CardStyle.entries, look.cards) { c -> vm.setAppearance { it.copy(cards = c) } }
    Knob("Buttons", ButtonStyle.entries, look.buttons) { b -> vm.setAppearance { it.copy(buttons = b) } }

    Label("Type and spacing")
    Knob("Font", FontChoice.entries, look.font) { f -> vm.setAppearance { it.copy(font = f) } }
    Knob("Density", Density.entries, look.density) { d -> vm.setAppearance { it.copy(density = d) } }
    Hint("Compact tightens the gaps so more of the day fits. Text stays the size the phone sets.")

    Label("Motion and touch")
    Knob("Motion", MotionChoice.entries, look.motion) { m -> vm.setAppearance { it.copy(motion = m) } }
    Hint("Calm: no bounce, numbers don't count up, nothing loops. The phone's Remove animations setting goes further and stops all of it.")
    Spacer(Modifier.height(12.dp))
    SwitchCard("Haptics", "Small taps as you pick, save and swipe. Try the preview's button.", look.haptics) { on ->
        vm.setAppearance { it.copy(haptics = on) }
    }

    if (look != Appearance()) {
        TextButton(onClick = { vm.setAppearance { Appearance() } }, modifier = Modifier.padding(top = 8.dp)) {
            Text("Back to the original look")
        }
    }
}

/** A setting that's on or off: a title, a line on what it does, a switch. */
@Composable
private fun SwitchCard(title: String, body: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ThaliCard {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(body, style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary)
            }
            Switch(
                checked = checked, onCheckedChange = onChange,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = Thali.accentFill, checkedThumbColor = Thali.onAccentFill, checkedBorderColor = Thali.accentFill,
                    // Off: an outlined track that still reads on the dark raised surface.
                    uncheckedTrackColor = Thali.surface, uncheckedThumbColor = Thali.textSecondary, uncheckedBorderColor = Thali.textSecondary,
                ),
            )
        }
    }
}

/**
 * The five palettes, each drawn in its own colours for the theme showing now: the button fill with the ring's
 * colour as a dot inside it. With Match wallpaper on, the one it picked is marked, and tapping another turns it off.
 */
@Composable
private fun Swatches(look: Appearance, vm: SettingsViewModel) {
    val dark = Thali.dark
    val wallpaper = if (look.matchWallpaper) Thali.wallpaperPalette() else null
    val current = wallpaper ?: look.palette
    Row(Modifier.fillMaxWidth()) {
        Palette.entries.forEach { p ->
            val c = remember(p, dark, look.light, look.dark, look.highContrast) {
                thaliColors(p, if (dark) look.dark else look.light, look.highContrast)
            }
            val on = p == current
            Column(
                Modifier.weight(1f).clip(Thali.shapes.r(16.dp))
                    .springClick(role = Role.RadioButton) { vm.setAppearance { it.copy(palette = p, matchWallpaper = false) } }
                    .semantics { selected = on; contentDescription = p.label + if (on && wallpaper != null) ", from the wallpaper" else "" }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(44.dp)
                        .border(if (on) 2.5.dp else 0.dp, if (on) Thali.textPrimary else Color.Transparent, CircleShape)
                        .padding(if (on) 4.dp else 0.dp)
                        .background(c.accentFill, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (on) Icon(Icons.Rounded.Check, contentDescription = null, tint = c.onAccentFill, modifier = Modifier.size(18.dp))
                    else Box(Modifier.size(12.dp).background(c.accent, CircleShape))
                }
                Text(
                    p.label, style = MaterialTheme.typography.labelMedium,
                    color = if (on) Thali.textPrimary else Thali.textSecondary, modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
    if (wallpaper != null) Hint("${wallpaper.label}, from your wallpaper. Pick another to choose it yourself.")
}

/** One knob: its name, then its options in a [Segmented]. */
@Composable
private fun <T : Labelled> Knob(title: String, options: List<T>, selected: T, onSelect: (T) -> Unit) {
    Text(
        title, style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary,
        modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 8.dp),
    )
    Segmented(options, selected, { it.label }, onSelect)
}

private val SAMPLE = Nutrients(kcal = 1240.0, proteinG = 48.0, carbG = 160.0, fatG = 38.0, freeSugarG = null)
private const val SAMPLE_TARGET = 2000

/** A small Today drawn with the real pieces; the screen reader hears what it is, not the sample numbers. */
@Composable
private fun Preview() {
    val haptics = LocalHapticFeedback.current
    Text(
        "Preview", style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
    )
    ThaliCard(Modifier.semantics(mergeDescendants = true) { contentDescription = "Preview of the look, with sample numbers" }) {
        Column(Modifier.clearAndSetSemantics { }) {
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 16.dp, top = Thali.space(16.dp, 10.dp)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CalorieRing(fraction = (SAMPLE.kcal / SAMPLE_TARGET).toFloat(), size = 150.dp, stroke = 12.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CountUp(SAMPLE.kcal, MaterialTheme.typography.displaySmall, fit = ringTextWidth(150.dp, 12.dp)) { Amounts.kcal(it) }
                        Text("of 2,000", style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBubble(Icons.Rounded.Restaurant, size = 32.dp)
                        Text(
                            "Dinner", style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                    Text("Rajma chawal", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
                    Pill("760 left", modifier = Modifier.padding(top = 8.dp))
                    ThaliButton(
                        onClick = { haptics.performHapticFeedback(HapticFeedbackType.Confirm) },
                        modifier = Modifier.padding(top = 10.dp),
                        contentPadding = PaddingValues(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Ate this")
                    }
                }
            }
            MacroTiles(SAMPLE, Modifier.padding(start = 16.dp, end = 16.dp, top = Thali.space(12.dp, 8.dp), bottom = Thali.space(16.dp, 12.dp)))
        }
    }
}
