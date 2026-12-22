package com.yaksh.thali.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.minimumInteractiveComponentSize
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
import com.yaksh.thali.ui.IconBubble
import com.yaksh.thali.ui.Pill
import com.yaksh.thali.ui.Segmented
import com.yaksh.thali.ui.ThaliButton
import com.yaksh.thali.ui.ThaliCard
import com.yaksh.thali.ui.theme.Thali
import com.yaksh.thali.Headline
import com.yaksh.thali.MacroStyle
import com.yaksh.thali.Tracker
import com.yaksh.thali.Preset
import com.yaksh.thali.TodayCard
import com.yaksh.thali.TodayLayout
import com.yaksh.thali.ui.theme.LookSample
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.zIndex
import com.yaksh.thali.log.Meal
import com.yaksh.thali.log.Sitting
import java.time.LocalTime
import com.yaksh.thali.ui.Track
import com.yaksh.thali.ui.theme.SegFont
import com.yaksh.thali.ui.today.DayTracker
import com.yaksh.thali.ui.today.MacroBar
import com.yaksh.thali.ui.today.MacroTiles
import com.yaksh.thali.ui.today.dayFigures
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer

/**
 * You → Appearance (chunk 38): the theme and the look's knobs, under a preview drawn by the real pieces
 * (the ring, the macro tiles, a card, a button, a pill) with sample numbers, so every tap shows what it does.
 * Tracker (40) sits first: the preview draws the chosen style at a small size with the same composables as Today.
 */
@Composable
internal fun ColumnScope.AppearancePage(vm: SettingsViewModel) {
    val theme by vm.theme.collectAsStateWithLifecycle()
    val look by vm.appearance.collectAsStateWithLifecycle()

    Preview(look)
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
    Label("Look")
    LookPicker(look) { p ->
        vm.setAppearance { p.applyTo(it) }
        // Night is a dark look: it would be warm paper by day otherwise.
        if (p == Preset.NIGHT) vm.setTheme(ThemeChoice.DARK)
    }
    Hint(look.preset?.hint() ?: "Custom: your own mix of the knobs below. Pick a look to start again from it.")

    Label("Tracker")
    TrackerPicker(look.tracker) { t -> vm.setAppearance { it.copy(tracker = t) } }
    Hint(look.tracker.hint())
    Knob("The big number counts", Headline.entries, look.headline) { h -> vm.setAppearance { it.copy(headline = h) } }
    Hint("Eaten counts up through the day. Left counts down to what's left, and past the target says how far over.")
    if (look.tracker.macros) {
        Hint("This tracker shows the macros itself, so there are no macro rows under it.")
    } else {
        Knob("Macros", MacroStyle.entries, look.macros) { m -> vm.setAppearance { it.copy(macros = m) } }
    }
    Spacer(Modifier.height(12.dp))
    SwitchCard("Protein goal track", "Under the macros, while a protein goal is set.", look.proteinTrack) { on ->
        vm.setAppearance { it.copy(proteinTrack = on) }
    }
    Spacer(Modifier.height(8.dp))
    SwitchCard("Fibre and cholesterol", "The row at the bottom of the day.", look.extras) { on ->
        vm.setAppearance { it.copy(extras = on) }
    }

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

    Label("Today")
    TodayArranger(look.today) { t -> vm.setAppearance { it.copy(today = t) } }
    Hint("Drag a card by its handle to move it. The meal list always shows: it's where you fix something you logged.")

    if (look != Appearance()) {
        TextButton(onClick = { vm.setAppearance { Appearance() } }, modifier = Modifier.padding(top = 8.dp)) {
            Text("Back to the original look")
        }
    }
}

/**
 * A setting that's on or off: a title, a line on what it does, a switch. The whole row is the switch, so a screen
 * reader hears the title with it and the row takes the tap.
 */
@Composable
private fun SwitchCard(title: String, body: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ThaliCard {
        Row(
            Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(body, style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary)
            }
            Switch(
                // No handler of its own (the row has it), so it keeps its 48 dp of room by hand: the row stays the same height.
                checked = checked, onCheckedChange = null, modifier = Modifier.minimumInteractiveComponentSize(),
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
    Row(Modifier.fillMaxWidth().selectableGroup()) {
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
        modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 8.dp).semantics { heading() },
    )
    Segmented(options, selected, { it.label }, onSelect)
}

private val SAMPLE = Nutrients(kcal = 1240.0, proteinG = 48.0, carbG = 160.0, fatG = 38.0, freeSugarG = null)
private const val SAMPLE_TARGET = 2000
private val SAMPLE_SITTINGS = listOf(
    Sitting(Meal.MORNING, LocalTime.of(8, 10), 310.0, 2),
    Sitting(Meal.AFTERNOON, LocalTime.of(13, 20), 560.0, 3),
    Sitting(Meal.EVENING, LocalTime.of(17, 30), 370.0, 2),
)

/** A small Today drawn with the real pieces; the screen reader hears what it is, not the sample numbers. */
@Composable
private fun Preview(look: Appearance) {
    val haptics = LocalHapticFeedback.current
    Text(
        "Preview", style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp).semantics { heading() },
    )
    ThaliCard(Modifier.semantics(mergeDescendants = true) { contentDescription = "Preview of the look, with sample numbers" }) {
        Column(Modifier.clearAndSetSemantics { }) {
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 16.dp, top = Thali.space(16.dp, 10.dp)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DayTracker(look.tracker, SAMPLE, SAMPLE_TARGET, look.headline, Modifier.width(156.dp), small = true, sittings = SAMPLE_SITTINGS)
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
                    Pill(dayFigures(SAMPLE.kcal, SAMPLE_TARGET, look.headline).other, modifier = Modifier.padding(top = 8.dp))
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
            val pad = Modifier.padding(start = 16.dp, end = 16.dp, top = Thali.space(12.dp, 8.dp), bottom = Thali.space(16.dp, 12.dp))
            when {
                look.tracker.macros || look.macros == MacroStyle.HIDDEN -> Spacer(Modifier.height(Thali.space(16.dp, 12.dp)))
                look.macros == MacroStyle.BAR -> MacroBar(SAMPLE, pad)
                else -> MacroTiles(SAMPLE, pad)
            }
        }
    }
}

private fun Preset.hint() = when (this) {
    Preset.THALI -> "The original: a saffron ring on warm paper, round and raised."
    Preset.MINIMAL -> "The number and nothing else: ink on cool white, square, flat, plain type."
    Preset.DATA -> "Bars on one scale in neel, outlined and tight, with monospace figures."
    Preset.NIGHT -> "Rings in haldi on true black, like a watch face. Turns the app's theme to Dark."
    Preset.PLATE -> "The thali plate in geru on warm paper."
}

/**
 * The looks, each tile drawn in its own look ([LookSample]): its colours, corners and type, its tracker's picture.
 * The one the knobs make now is ringed in ink; none is when they make a mix of their own.
 */
@Composable
private fun LookPicker(look: Appearance, onPick: (Preset) -> Unit) {
    val dark = Thali.dark
    val ink = Thali.textPrimary
    val current = look.preset
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Preset.entries.forEach { p ->
            val on = p == current
            val sample = remember(p, look) { p.applyTo(look) }
            val outer = Thali.shapes.r(18.dp)
            Box(
                Modifier.clip(outer)
                    .border(if (on) 2.dp else 0.dp, if (on) ink else Color.Transparent, outer)
                    .padding(if (on) 4.dp else 0.dp)
                    .springClick(role = Role.RadioButton) { onPick(p) }
                    .semantics { this.selected = on; contentDescription = "${p.label} look" },
            ) {
                LookSample(sample, dark) {
                    val shape = Thali.shapes.r(14.dp)
                    Column(
                        Modifier.width(96.dp).background(Thali.surface, shape).border(1.dp, Thali.surfaceEdge, shape).padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.size(width = 56.dp, height = 40.dp), contentAlignment = Alignment.Center) { TrackerIcon(p.tracker) }
                        Text(
                            p.label, style = MaterialTheme.typography.labelLarge, color = Thali.textPrimary, maxLines = 1, softWrap = false,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        Box(Modifier.padding(top = 6.dp).size(width = 28.dp, height = 6.dp).background(Thali.accentFill, Thali.shapes.pill))
                    }
                }
            }
        }
    }
}

/**
 * Today's cards in order, each with a handle to drag it by and a switch to hide it (the meal list has none). The
 * dragged card follows the finger and the others make room as it passes half of one; the new order is saved when it's
 * let go. A screen reader gets Move up and Move down instead.
 */
@Composable
private fun TodayArranger(layout: TodayLayout, onChange: (TodayLayout) -> Unit) {
    val current by rememberUpdatedState(layout)
    var order by remember(layout) { mutableStateOf(layout.order) }
    var dragging by remember { mutableStateOf<TodayCard?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    val rowHeight = 60.dp
    val rowPx = with(LocalDensity.current) { rowHeight.toPx() }
    val haptics = LocalHapticFeedback.current
    val raised = Thali.surfaceRaised
    ThaliCard {
        Column(Modifier.padding(vertical = 4.dp)) {
            order.forEachIndexed { i, card ->
                key(card) {
                    val held = dragging == card
                    Row(
                        Modifier.fillMaxWidth().height(rowHeight)
                            .zIndex(if (held) 1f else 0f)
                            .graphicsLayer { translationY = if (held) offset else 0f; shadowElevation = if (held) 8f else 0f }
                            .background(if (held) raised else Color.Transparent)
                            .semantics(mergeDescendants = true) {
                                customActions = listOfNotNull(
                                    CustomAccessibilityAction("Move up") { onChange(current.copy(order = order).moved(card, i - 1)); true }.takeIf { i > 0 },
                                    CustomAccessibilityAction("Move down") { onChange(current.copy(order = order).moved(card, i + 1)); true }.takeIf { i < order.lastIndex },
                                )
                            }
                            .padding(start = 4.dp, end = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.DragHandle, contentDescription = null, tint = Thali.textSecondary,
                            modifier = Modifier.size(48.dp).pointerInput(card) {
                                detectDragGestures(
                                    onDragStart = { dragging = card; offset = 0f },
                                    onDrag = { change, delta ->
                                        change.consume()
                                        offset += delta.y
                                        val at = order.indexOf(card)
                                        val to = when {
                                            offset > rowPx / 2 && at < order.lastIndex -> at + 1
                                            offset < -rowPx / 2 && at > 0 -> at - 1
                                            else -> at
                                        }
                                        if (to != at) {
                                            order = order.toMutableList().apply { removeAt(at); add(to, card) }
                                            offset -= (to - at) * rowPx
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    },
                                    onDragEnd = { dragging = null; offset = 0f; onChange(current.copy(order = order)) },
                                    onDragCancel = { dragging = null; offset = 0f; onChange(current.copy(order = order)) },
                                )
                            }.padding(12.dp),
                        )
                        Text(card.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        if (card.canHide) {
                            Switch(
                                checked = card !in layout.hidden,
                                onCheckedChange = { on -> onChange(current.copy(order = order).showing(card, on)) },
                                // Its own stop for a screen reader (the row is for moving), so it says which card it shows.
                                modifier = Modifier.semantics { contentDescription = card.label },
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = Thali.accentFill, checkedThumbColor = Thali.onAccentFill, checkedBorderColor = Thali.accentFill,
                                    uncheckedTrackColor = Thali.surface, uncheckedThumbColor = Thali.textSecondary, uncheckedBorderColor = Thali.textSecondary,
                                ),
                            )
                        } else {
                            Text("Always shown", style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary)
                        }
                    }
                }
            }
        }
    }
}

private fun Tracker.hint() = when (this) {
    Tracker.RING -> "A ring that fills as you eat, the number inside it."
    Tracker.NUMBER -> "Just the number, a line that fills, and the rest in plain words."
    Tracker.BARS -> "kcal and the three macros on one scale, your target, so the macros add up to the kcal bar."
    Tracker.CALCULATOR -> "The day as a sum on a seven-segment display. The digits roll as you log."
    Tracker.CONCENTRIC -> "kcal outside; inside, protein, carbs and fat as shares of what you've eaten. With a protein goal, its ring follows the goal."
    Tracker.PLATE -> "A thali from above: the rim fills with kcal, three katoris with protein, carbs and fat."
    Tracker.TIMELINE -> "The day as one bar of your meals in the order you ate them, each as wide as its kcal, with what's left at the end."
}

/**
 * The tracker styles as small pictures of themselves, four to a row, in the theme's colours: pick by look, not by
 * name. The chosen one is ringed in ink, as the colour swatches are.
 */
@Composable
private fun TrackerPicker(selected: Tracker, onSelect: (Tracker) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Four to a row, or fewer when the names don't fit at the phone's font size: never a clipped name.
        val label = MaterialTheme.typography.labelMedium
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val widest = remember(label, density) {
            with(density) { Tracker.entries.maxOf { measurer.measure(it.label, label, maxLines = 1).size.width }.toDp() }
        }
        // Of the counts whose names fit: fewest rows, then fewest empty places (6 → 3 + 3, 7 → 4 + 3).
        val fits = (4 downTo 2).filter { n -> (maxWidth - 8.dp * (n - 1)) / n - 12.dp >= widest }.ifEmpty { listOf(2) }
        val n = Tracker.entries.size
        val columns = fits.minWith(compareBy({ c -> (n + c - 1) / c }, { c -> (c - n % c) % c }))
        Column(Modifier.selectableGroup()) {
            Tracker.entries.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { t -> TrackerTile(t, t == selected, label, Modifier.weight(1f)) { onSelect(t) } }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun TrackerTile(t: Tracker, on: Boolean, label: TextStyle, modifier: Modifier, onClick: () -> Unit) {
    val shape = Thali.shapes.r(16.dp)
    Column(
        modifier.clip(shape)
            .background(Thali.surfaceRaised, shape)
            .border(if (on) 2.dp else 1.dp, if (on) Thali.textPrimary else Thali.surfaceEdge, shape)
            .springClick(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = on; contentDescription = t.label }
            .padding(top = 12.dp, bottom = 8.dp, start = 6.dp, end = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(width = 56.dp, height = 40.dp), contentAlignment = Alignment.Center) { TrackerIcon(t) }
        Text(
            t.label, style = label, maxLines = 1, softWrap = false,
            color = if (on) Thali.textPrimary else Thali.textSecondary, modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/** Each style's picture: a ring, a number over a line, four bars, a little display. */
@Composable
private fun TrackerIcon(t: Tracker) {
    // Pictures, not text: sized in dp so they keep their shape at any font size.
    val density = LocalDensity.current
    fun fixed(dp: Float) = with(density) { dp.dp.toSp() }
    val accent = Thali.accent
    val dim = Thali.accentDim
    val plateTone = Thali.surface
    val edge = Thali.surfaceEdge
    val macros = listOf(Thali.protein, Thali.carbs, Thali.fat)
    when (t) {
        Tracker.RING -> Canvas(Modifier.size(38.dp)) {
            val w = 5.dp.toPx()
            val inset = w / 2
            drawCircle(edge, size.minDimension / 2 - inset, style = Stroke(w))
            drawArc(
                Brush.sweepGradient(listOf(dim, accent)), -90f, 223f, false,
                Offset(inset, inset), Size(size.width - w, size.height - w), style = Stroke(w, cap = StrokeCap.Round),
            )
        }
        Tracker.NUMBER -> Column(horizontalAlignment = Alignment.Start, modifier = Modifier.width(52.dp)) {
            Text("1,240", style = MaterialTheme.typography.titleLarge.copy(fontSize = fixed(19f), lineHeight = fixed(22f)), maxLines = 1, softWrap = false)
            Track(0.62f, accent, height = 2.dp)
        }
        Tracker.BARS -> Canvas(Modifier.size(width = 52.dp, height = 34.dp)) {
            val h = 4.dp.toPx()
            val step = (size.height - h) / 3
            listOf(0.62f to accent, 0.3f to macros[0], 0.75f to macros[1], 0.45f to macros[2]).forEachIndexed { i, (f, c) ->
                val y = i * step
                drawRoundRect(edge, Offset(0f, y), Size(size.width, h), CornerRadius(h / 2))
                drawRoundRect(c, Offset(0f, y), Size(size.width * f, h), CornerRadius(h / 2))
            }
        }
        Tracker.CONCENTRIC -> Canvas(Modifier.size(38.dp)) {
            val w = 4.dp.toPx()
            listOf(0.62f to accent, 0.5f to macros[0], 0.8f to macros[1], 0.4f to macros[2]).forEachIndexed { i, (f, c) ->
                val inset = w / 2 + i * (w + 1.5.dp.toPx())
                val box = Size(size.width - inset * 2, size.height - inset * 2)
                drawArc(edge, 0f, 360f, false, Offset(inset, inset), box, style = Stroke(w))
                drawArc(c, -90f, 360f * f, false, Offset(inset, inset), box, style = Stroke(w, cap = StrokeCap.Round))
            }
        }
        Tracker.PLATE -> Canvas(Modifier.size(40.dp)) {
            val u = size.minDimension / 100f
            drawCircle(plateTone, 48f * u)
            drawCircle(edge, 43f * u, style = Stroke(9f * u))
            drawArc(accent, -90f, 223f, false, Offset(7f * u, 7f * u), Size(86f * u, 86f * u), style = Stroke(9f * u, cap = StrokeCap.Round))
            listOf(-155f, -90f, -25f).forEachIndexed { i, a ->
                val r = Math.toRadians(a.toDouble())
                val p = center + Offset((kotlin.math.cos(r) * 20 * u).toFloat(), (kotlin.math.sin(r) * 20 * u).toFloat())
                drawCircle(edge, 11f * u, p)
                drawCircle(macros[i], 8f * u, p)
            }
        }
        Tracker.TIMELINE -> Canvas(Modifier.size(width = 52.dp, height = 14.dp)) {
            val h = size.height
            val gap = 2.dp.toPx()
            drawRoundRect(edge, cornerRadius = CornerRadius(h / 2))
            var x = 0f
            listOf(0.18f to dim, 0.34f to androidx.compose.ui.graphics.lerp(dim, accent, 0.5f), 0.16f to accent).forEach { (f, c) ->
                val w = size.width * f
                drawRoundRect(c, Offset(x, 0f), Size(w, h), CornerRadius(h / 2))
                x += w + gap
            }
        }
        Tracker.CALCULATOR -> {
            val shape = Thali.shapes.r(8.dp)
            Box(
                Modifier.size(width = 54.dp, height = 34.dp).background(Thali.surface, shape).border(1.dp, edge, shape).padding(end = 6.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text("760", style = TextStyle(fontFamily = SegFont, fontSize = fixed(15f)), color = Thali.textPrimary, maxLines = 1, softWrap = false)
            }
        }
    }
}
