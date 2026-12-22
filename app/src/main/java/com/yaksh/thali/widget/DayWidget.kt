package com.yaksh.thali.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.createBitmap
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider as GlanceColor
import com.yaksh.thali.AppGraph
import com.yaksh.thali.MainActivity
import com.yaksh.thali.R
import com.yaksh.thali.log.Amounts
import com.yaksh.thali.log.Days
import com.yaksh.thali.log.Water
import com.yaksh.thali.ui.theme.DarkThali
import com.yaksh.thali.ui.theme.LightThali
import com.yaksh.thali.ui.theme.colors
import com.yaksh.thali.ui.theme.Wallpaper
import com.yaksh.thali.ui.theme.ThaliColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The home-screen widget (chunk 31; redesigned 2026-10-29): today at a glance, laid out for the
 * size it's given, and the add hub's ways in. Every button opens the app at that action
 * ([WidgetAction]); anywhere else opens Today.
 *
 * - **Small** (2×2): the ring, what's eaten inside, what's left under it.
 * - **Tall, narrow**: protein, carbs and fat as rows under the ring; an Add button when there's room.
 * - **Wide** (4×2): the ring beside what's left and the three macros as tiles; the ways in below
 *   once there's height for them.
 * - **Large** (4×3 and up): fibre, cholesterol and water as well.
 *
 * [SizeMode.Exact]: every part is measured from the real size, so nothing floats in leftover space.
 * Glance can't draw, so the ring is two white masks tinted with day/night colours, and the card,
 * bars and buttons are a white rounded shape tinted the same way (rounded on every Android
 * version). The macros' bars are their share of the day's energy, as on Today, in their colours.
 * Numbers come from the log, like everywhere else; an unknown figure is "–".
 */
class DayWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Not just the first time: the 30-minute tick runs this again in a process that's still alive,
        // and a cached day from before 04:00 would keep showing yesterday until the next save.
        if (Days.isStale(state.value?.day, LocalDateTime.now())) state.value = load(context)
        val density = context.resources.displayMetrics.density
        provideContent {
            val day by state.collectAsState()
            day?.let { d -> CompositionLocalProvider(LocalColors provides (d.light to d.dark)) { Content(d, density) } }
        }
    }

    /** What the widget shows: today's numbers against today's target. */
    data class Day(
        /** The log day these numbers are for: a new day with the same totals (both empty) is still a change. */
        val day: LocalDate,
        val kcal: Double,
        val target: Int,
        val items: Int,
        val proteinG: Double,
        val carbG: Double,
        val fatG: Double,
        /** Each macro's share of the energy, %; null on an empty day. */
        val split: List<Int>?,
        /** Null when some item has no figure (the sum would be partial). */
        val fibreG: Double?,
        val cholesterolMg: Double?,
        val waterMl: Double,
        val glassMl: Double,
        /** The app's colours in light and dark (chunk 39): the widget follows the palette, its surfaces and contrast. */
        val light: ThaliColors = LightThali,
        val dark: ThaliColors = DarkThali,
    )

    companion object {
        /** Loaded in [provideGlance] when missing or from an earlier day, and replaced by [refresh]: an open session recomposes from it. */
        private val state = MutableStateFlow<Day?>(null)

        suspend fun load(context: Context): Day {
            val graph = AppGraph.get(context)
            graph.settings.awaitLoaded()
            val today = Days.logDay(LocalDateTime.now())
            val entries = graph.log.day(today).first()
            val total = Days.total(entries)
            val unknowns = Days.unknowns(entries)
            val look = graph.settings.appearance.value
            val wallpaper = if (look.matchWallpaper) Wallpaper.palette(context) else null
            return Day(
                day = today,
                kcal = total.kcal,
                target = graph.settings.targetHistory.value.on(today),
                items = entries.size,
                proteinG = total.proteinG,
                carbG = total.carbG,
                fatG = total.fatG,
                split = total.energySplit(),
                fibreG = total.fibreG.takeIf { unknowns.fibre == 0 } ?: 0.0.takeIf { entries.isEmpty() },
                cholesterolMg = total.cholesterolMg.takeIf { unknowns.cholesterol == 0 } ?: 0.0.takeIf { entries.isEmpty() },
                waterMl = graph.log.water(today).first(),
                glassMl = graph.settings.sizes.value["glass"] ?: 250.0,
                light = look.colors(dark = false, wallpaper),
                dark = look.colors(dark = true, wallpaper),
            )
        }

        /**
         * After a save, a glass of water, a target change, the app coming to the front, or the 04:00
         * roll-over ([DayRollover]). Nothing to do (no job queued) when no widget is placed or its day
         * and numbers haven't changed.
         */
        suspend fun refresh(context: Context) {
            if (GlanceAppWidgetManager(context).getGlanceIds(DayWidget::class.java).isEmpty()) return
            val day = load(context)
            if (day == state.value) return
            state.value = day
            DayWidget().updateAll(context)
        }
    }
}

class DayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DayWidget()

    /** The first widget placed: from now on it rolls over at 04:00 ([DayRollover]). */
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        DayRollover.arm(context)
    }

    /** Every 30-minute tick too: re-arms the roll-over after a force-stop cleared it. Idempotent. */
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        DayRollover.arm(context)
    }

    /** The last widget removed: no more 04:00 wake-ups for nothing. */
    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        DayRollover.cancel(context)
    }
}

/** Where a widget button lands; [MainActivity] reads it from the intent as [EXTRA]. [spoken]: what TalkBack says the button does. */
enum class WidgetAction(val label: String, val icon: Int, val spoken: String) {
    SAY("Say", R.drawable.widget_mic, "Say what you ate"),
    TYPE("Type", R.drawable.widget_keyboard, "Type what you ate"),
    SCAN("Scan", R.drawable.widget_scan, "Scan a barcode"),
    PHOTO("Photo", R.drawable.widget_camera, "Photo of your plate"),
    HUB("Add", R.drawable.widget_add, "Add food");

    companion object {
        const val EXTRA = "com.yaksh.thali.widget"
        fun of(name: String?) = entries.firstOrNull { it.name == name }
    }
}

private fun colors(light: Color, dark: Color) = ColorProvider(light, dark)

/** Screen pixels per dp, read once in [DayWidget.provideGlance]: the ring's masks are drawn at real size. */
private val LocalDensity = staticCompositionLocalOf { 2.625f }

/** The day's light and dark colours ([DayWidget.Day.light], [DayWidget.Day.dark]), provided in [Content]. */
private val LocalColors = staticCompositionLocalOf { LightThali to DarkThali }

/** One token as a day/night pair: the launcher picks by the phone's theme, as before. */
@Composable
private fun pair(token: (ThaliColors) -> Color): GlanceColor = LocalColors.current.let { (l, d) -> colors(token(l), token(d)) }

private val surface: GlanceColor @Composable get() = pair { it.surfaceRaised }
private val edge: GlanceColor @Composable get() = pair { it.surfaceEdge }
private val ink: GlanceColor @Composable get() = pair { it.textPrimary }
private val inkSoft: GlanceColor @Composable get() = pair { it.textSecondary }
private val accent: GlanceColor @Composable get() = pair { it.accent }
private val accentFill: GlanceColor @Composable get() = pair { it.accentFill }
private val onAccent: GlanceColor @Composable get() = pair { it.onAccentFill }

private enum class Macro(val label: String) { PROTEIN("Protein"), CARBS("Carbs"), FAT("Fat") }

private val Macro.color: GlanceColor @Composable get() = when (this) {
    Macro.PROTEIN -> pair { it.protein }
    Macro.CARBS -> pair { it.carbs }
    Macro.FAT -> pair { it.fat }
}

private fun DayWidget.Day.grams(m: Macro) = when (m) {
    Macro.PROTEIN -> proteinG
    Macro.CARBS -> carbG
    Macro.FAT -> fatG
}

private fun DayWidget.Day.share(m: Macro): Int = split?.get(m.ordinal) ?: 0

/**
 * The whole widget for TalkBack (the root's description stands in for every text in it): "Scoopful
 * today: 1,240 of 1,800 kcal, 560 left. Protein 47 g, carbs 150 g, fat 40 g."
 */
private fun DayWidget.Day.spoken(): String {
    val head = if (items == 0) "Scoopful today: nothing logged yet, target ${Amounts.kcal(target.toDouble())} kcal"
    else "Scoopful today: ${Amounts.kcal(kcal)} of ${Amounts.kcal(target.toDouble())} kcal, ${status().replaceFirstChar { it.lowercase() }}"
    val macros = Macro.entries.joinToString(", ") { m ->
        (if (m == Macro.PROTEIN) m.label else m.label.lowercase()) + " ${Amounts.grams(grams(m))} g"
    }
    return if (items == 0) "$head." else "$head. $macros."
}

/** "1,240 left", "120 over", "Right on target". */
private fun DayWidget.Day.status(): String {
    val left = target - kcal
    return when {
        left >= 0.5 -> "${Amounts.kcal(left)} left"
        left <= -0.5 -> "${Amounts.kcal(abs(left))} over"
        else -> "Right on target"
    }
}

private fun open(action: WidgetAction?) = actionStartActivity<MainActivity>(
    action?.let { actionParametersOf(ActionParameters.Key<String>(WidgetAction.EXTRA) to it.name) } ?: actionParametersOf(),
)

// ---- Layout ------------------------------------------------------------------------------------

/** Room each part needs, dp: kept here so the size rules below read as arithmetic. */
private object Room {
    const val STATUS = 22f
    const val MACRO_ROW = 34f
    const val ACTIONS = 44f
    /** Icon over its label: once the widget is tall enough to spare the height. */
    const val ACTIONS_TALL = 60f
    const val MORE = 44f
    const val HEADER = 20f
    /** Status, its line underneath and the gap before the macros. */
    const val HEAD_BLOCK = 54f
    const val GAP = 12f
    const val MIN_RING = 64f
}

@Composable
private fun Content(day: DayWidget.Day, density: Float) {
    val size = LocalSize.current
    val pad = if (size.width < 160.dp || size.height < 140.dp) 12f else 16f
    val w = size.width.value - 2 * pad
    val h = size.height.value - 2 * pad
    Box(
        GlanceModifier.fillMaxSize().clickable(open(null))
            .semantics { contentDescription = day.spoken() },
    ) {
        Image(ImageProvider(R.drawable.widget_card), null, GlanceModifier.fillMaxSize(), contentScale = ContentScale.FillBounds, colorFilter = ColorFilter.tint(surface))
        Box(GlanceModifier.fillMaxSize().padding(pad.dp)) {
            CompositionLocalProvider(LocalDensity provides density) {
                if (w < 170f) Narrow(day, w, h) else Wide(day, w, h)
            }
        }
    }
}

/** 2×2 and tall-narrow sizes: everything stacked and centred. */
@Composable
private fun Narrow(day: DayWidget.Day, w: Float, h: Float) {
    val belowRing = Room.STATUS + 4
    val macros = h - belowRing - 3 * Room.MACRO_ROW - Room.GAP >= 72f
    val add = macros && h - belowRing - 3 * Room.MACRO_ROW - 2 * Room.GAP - Room.ACTIONS >= 72f
    val used = belowRing + (if (macros) Room.GAP + 3 * Room.MACRO_ROW else 0f) + (if (add) Room.GAP + Room.ACTIONS else 0f)
    val ring = minOf(w, h - used, 132f).coerceAtLeast(Room.MIN_RING)
    Column(GlanceModifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
        Ring(day, ring)
        Spacer(GlanceModifier.height(4.dp))
        Text(day.status(), style = TextStyle(color = ink, fontSize = 14.sp, fontWeight = FontWeight.Medium), maxLines = 1)
        if (macros) {
            Spacer(GlanceModifier.height(Room.GAP.dp))
            Macro.entries.forEach { MacroRow(day, it, w) }
        }
        if (add) {
            Spacer(GlanceModifier.height(Room.GAP.dp))
            ActionButton(WidgetAction.HUB, w, modifier = GlanceModifier.fillMaxWidth())
        }
    }
}

/**
 * 4×2 and larger: the ring beside the numbers, then fibre/cholesterol/water and the ways in as the
 * height allows. Tall sizes get a header, macros as full rows, labelled buttons, and any height
 * left over is shared evenly between the sections rather than pooling in one gap.
 */
@Composable
private fun Wide(day: DayWidget.Day, w: Float, h: Float) {
    val tall = h >= 300f
    val actionsH = if (tall) Room.ACTIONS_TALL else Room.ACTIONS
    val actions = h >= 96f + Room.GAP + Room.ACTIONS
    val more = h >= 96f + Room.GAP + Room.MORE + (if (actions) Room.GAP + actionsH else 0f)
    val header = tall
    val below = (if (more) Room.GAP + Room.MORE else 0f) + (if (actions) Room.GAP + actionsH else 0f)
    val topRoom = h - below - (if (header) Room.HEADER + Room.GAP else 0f)
    val ring = minOf(topRoom, w * (if (tall) 0.44f else 0.4f), 168f).coerceAtLeast(Room.MIN_RING)
    val gap = 16f
    val right = w - ring - gap
    val rows = topRoom >= Room.HEAD_BLOCK + 3 * Room.MACRO_ROW && right >= 140f
    // Tiles need ~56 dp each to show "Protein" and "10.0 g" whole (4×2 has ~60); narrower (3×2), plain lines.
    val tiles = right >= 188f
    val sub = rows || tiles || top0(topRoom, ring) >= 112f
    val top = maxOf(ring, if (rows) Room.HEAD_BLOCK + 3 * Room.MACRO_ROW else 96f).coerceAtMost(topRoom)
    Column(GlanceModifier.fillMaxSize()) {
        if (header) {
            Header(day.day)
            Spacer(GlanceModifier.height(Room.GAP.dp))
            Spacer(GlanceModifier.defaultWeight())
        }
        Row(GlanceModifier.fillMaxWidth().height(top.dp), verticalAlignment = Alignment.CenterVertically) {
            Ring(day, ring)
            Spacer(GlanceModifier.width(gap.dp))
            Column(GlanceModifier.width(right.dp)) {
                Text(day.status(), style = TextStyle(color = ink, fontSize = (if (tall) 21 else 19).sp, fontWeight = FontWeight.Bold), maxLines = 1)
                if (sub) {
                    Text(
                        "of ${Amounts.kcal(day.target.toDouble())} kcal · ${itemsText(day.items)}",
                        style = TextStyle(color = inkSoft, fontSize = 12.sp), maxLines = 1,
                    )
                }
                when {
                    rows -> {
                        Spacer(GlanceModifier.height(12.dp))
                        Macro.entries.forEach { MacroRow(day, it, right) }
                    }
                    top < 84f -> Unit
                    tiles -> {
                        Spacer(GlanceModifier.height(10.dp))
                        MacroTiles(day, right)
                    }
                    else -> {
                        Spacer(GlanceModifier.height(6.dp))
                        Macro.entries.forEach { MacroLine(day, it, right) }
                    }
                }
            }
        }
        if (more) {
            Spacer(GlanceModifier.height(Room.GAP.dp))
            Spacer(GlanceModifier.defaultWeight())
            MoreRow(day, w)
        }
        if (actions) {
            Spacer(GlanceModifier.height(Room.GAP.dp))
            if (!more) Spacer(GlanceModifier.defaultWeight())
            Actions(w, actionsH)
        }
    }
}

private fun top0(topRoom: Float, ring: Float) = maxOf(ring, 96f).coerceAtMost(topRoom)

/** "Today · Thu 29 Oct" over the large sizes: the day the numbers are for, so the two never disagree. */
@Composable
private fun Header(today: LocalDate) {
    Row(GlanceModifier.fillMaxWidth().height(Room.HEADER.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Today", style = TextStyle(color = ink, fontSize = 15.sp, fontWeight = FontWeight.Bold), maxLines = 1)
        Text("  ·  " + today.format(HEADER_DATE), style = TextStyle(color = inkSoft, fontSize = 13.sp), maxLines = 1)
    }
}

private val HEADER_DATE = DateTimeFormatter.ofPattern("EEE d MMM")

private fun itemsText(n: Int) = when (n) {
    0 -> "nothing yet"
    1 -> "1 item"
    else -> "$n items"
}

// ---- Parts -------------------------------------------------------------------------------------

/** The ring: what's eaten inside, the arc how much of the target. */
@Composable
private fun Ring(day: DayWidget.Day, sizeDp: Float) {
    val density = LocalDensity.current
    val px = (sizeDp * density).roundToInt().coerceAtLeast(1)
    val fraction = if (day.target > 0) (day.kcal / day.target).toFloat().coerceIn(0f, 1f) else 0f
    Box(GlanceModifier.size(sizeDp.dp), contentAlignment = Alignment.Center) {
        Image(ImageProvider(Rings.track(px, fraction, BAR_GAP_DP * density)), null, GlanceModifier.fillMaxSize(), colorFilter = ColorFilter.tint(edge))
        if (fraction > 0f) {
            Image(ImageProvider(Rings.arc(px, fraction)), null, GlanceModifier.fillMaxSize(), colorFilter = ColorFilter.tint(accent))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                Amounts.kcal(day.kcal),
                style = TextStyle(color = ink, fontSize = (sizeDp * 0.22f).coerceIn(15f, 30f).sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
            Text("kcal", style = TextStyle(color = inkSoft, fontSize = (sizeDp * 0.1f).coerceIn(10f, 13f).sp), maxLines = 1)
        }
    }
}

/** The app's BAR_GAP (ui/Kit.kt): the card between a fill and the rest of its track, so a fill never touches it. */
private const val BAR_GAP_DP = 2f

/** A bar: filled to [fraction] in [color], then a [BAR_GAP_DP] of card, then the rest of the rounded track. */
@Composable
private fun Bar(fraction: Float, color: GlanceColor, widthDp: Float, heightDp: Float = 5f) {
    val f = fraction.coerceIn(0f, 1f)
    if (f <= 0f) {
        Pill(edge, GlanceModifier.width(widthDp.dp).height(heightDp.dp))
        return
    }
    // A sliver shorter than the bar is tall would lose its round ends; show at least a dot.
    val filled = maxOf(widthDp * f, heightDp).coerceAtMost(widthDp)
    val rest = widthDp - filled - BAR_GAP_DP
    Row(GlanceModifier.width(widthDp.dp).height(heightDp.dp)) {
        Pill(color, GlanceModifier.width(filled.dp).height(heightDp.dp))
        // Too short for a dot of its own: the card shows instead.
        if (rest >= heightDp) {
            Spacer(GlanceModifier.width(BAR_GAP_DP.dp))
            Pill(edge, GlanceModifier.width(rest.dp).height(heightDp.dp))
        }
    }
}

@Composable
private fun Pill(color: GlanceColor, modifier: GlanceModifier) =
    Image(ImageProvider(R.drawable.widget_pill), null, modifier, contentScale = ContentScale.FillBounds, colorFilter = ColorFilter.tint(color))

@Composable
private fun Dot(color: GlanceColor) = Pill(color, GlanceModifier.size(7.dp))

/** Narrow sizes: "● Protein ······ 47 g" over its bar. */
@Composable
private fun MacroRow(day: DayWidget.Day, m: Macro, widthDp: Float) {
    Column(GlanceModifier.width(widthDp.dp).height(Room.MACRO_ROW.dp)) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Dot(m.color)
            Spacer(GlanceModifier.width(6.dp))
            Text(m.label, style = TextStyle(color = inkSoft, fontSize = 12.sp), maxLines = 1, modifier = GlanceModifier.defaultWeight())
            Text("${Amounts.grams(day.grams(m))} g", style = TextStyle(color = ink, fontSize = 13.sp, fontWeight = FontWeight.Medium), maxLines = 1)
        }
        Spacer(GlanceModifier.height(5.dp))
        Bar(day.share(m) / 100f, m.color, widthDp)
    }
}

/** Between narrow and wide (3×2): "● Protein  10.0 g", no bar, so nothing is cut short. */
@Composable
private fun MacroLine(day: DayWidget.Day, m: Macro, widthDp: Float) {
    Row(GlanceModifier.width(widthDp.dp).height(20.dp), verticalAlignment = Alignment.CenterVertically) {
        Dot(m.color)
        Spacer(GlanceModifier.width(6.dp))
        Text(m.label, style = TextStyle(color = inkSoft, fontSize = 12.sp), maxLines = 1, modifier = GlanceModifier.defaultWeight())
        Text("${Amounts.grams(day.grams(m))} g", style = TextStyle(color = ink, fontSize = 13.sp, fontWeight = FontWeight.Medium), maxLines = 1)
    }
}

/** Wide sizes: three tiles side by side, as on Today. */
@Composable
private fun MacroTiles(day: DayWidget.Day, widthDp: Float) {
    val gap = 10f
    val tile = (widthDp - 2 * gap) / 3
    Row(GlanceModifier.width(widthDp.dp)) {
        Macro.entries.forEachIndexed { i, m ->
            if (i > 0) Spacer(GlanceModifier.width(gap.dp))
            Column(GlanceModifier.width(tile.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Dot(m.color)
                    Spacer(GlanceModifier.width(5.dp))
                    Text(m.label, style = TextStyle(color = inkSoft, fontSize = 11.sp), maxLines = 1)
                }
                Text("${Amounts.grams(day.grams(m))} g", style = TextStyle(color = ink, fontSize = 15.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                Spacer(GlanceModifier.height(4.dp))
                Bar(day.share(m) / 100f, m.color, tile)
            }
        }
    }
}

/** Large sizes: fibre, cholesterol and water, label over value. */
@Composable
private fun MoreRow(day: DayWidget.Day, widthDp: Float) {
    val gap = 10f
    val cell = (widthDp - 2 * gap) / 3
    val glasses = Water.glasses(day.waterMl, day.glassMl)
    val stats = listOf(
        "Fibre" to Amounts.fibre(day.fibreG),
        "Cholesterol" to Amounts.cholesterol(day.cholesterolMg),
        "Water" to if (day.waterMl <= 0) "0 glasses" else "$glasses ${if (glasses == 1) "glass" else "glasses"}",
    )
    Row(GlanceModifier.width(widthDp.dp).height(Room.MORE.dp), verticalAlignment = Alignment.CenterVertically) {
        stats.forEachIndexed { i, (label, value) ->
            if (i > 0) Spacer(GlanceModifier.width(gap.dp))
            Box(GlanceModifier.width(cell.dp).height(Room.MORE.dp)) {
                Pill(edge, GlanceModifier.fillMaxSize())
                Column(GlanceModifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, style = TextStyle(color = inkSoft, fontSize = 11.sp), maxLines = 1)
                    Text(value, style = TextStyle(color = ink, fontSize = 13.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                }
            }
        }
    }
}

/**
 * The ways in: as many as fit at 52 dp or more each, Add always last and filled. The buttons share
 * the row by weight, so they meet both edges exactly at any size. [heightDp] ≥ [Room.ACTIONS_TALL]: icon
 * over label; otherwise a label beside the icon only where a button is wide enough.
 */
@Composable
private fun Actions(widthDp: Float, heightDp: Float) {
    val gap = 8f
    val fit = ((widthDp + gap) / (52f + gap)).toInt().coerceIn(1, WidgetAction.entries.size)
    val shown = WidgetAction.entries.filter { it != WidgetAction.HUB }.take(fit - 1) + WidgetAction.HUB
    val each = (widthDp - gap * (shown.size - 1)) / shown.size
    Row(GlanceModifier.fillMaxWidth()) {
        shown.forEachIndexed { i, a ->
            if (i > 0) Spacer(GlanceModifier.width(gap.dp))
            ActionButton(a, each, heightDp, GlanceModifier.defaultWeight())
        }
    }
}

@Composable
private fun ActionButton(action: WidgetAction, widthDp: Float, heightDp: Float = Room.ACTIONS, modifier: GlanceModifier = GlanceModifier.width(widthDp.dp)) {
    val primary = action == WidgetAction.HUB
    val tint = if (primary) onAccent else ink
    val label = TextStyle(color = tint, fontSize = (if (heightDp >= Room.ACTIONS_TALL) 11 else 13).sp, fontWeight = FontWeight.Medium)
    Box(
        modifier.height(heightDp.dp).clickable(open(action))
            .semantics { contentDescription = action.spoken },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            ImageProvider(R.drawable.widget_button), null, GlanceModifier.fillMaxSize(), contentScale = ContentScale.FillBounds,
            colorFilter = ColorFilter.tint(if (primary) accentFill else edge),
        )
        if (heightDp >= Room.ACTIONS_TALL) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Image(ImageProvider(action.icon), null, GlanceModifier.size(22.dp), colorFilter = ColorFilter.tint(tint))
                Spacer(GlanceModifier.height(2.dp))
                Text(action.label, style = label, maxLines = 1)
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(ImageProvider(action.icon), null, GlanceModifier.size(20.dp), colorFilter = ColorFilter.tint(tint))
                if (widthDp >= 76f) {
                    Spacer(GlanceModifier.width(6.dp))
                    Text(action.label, style = label, maxLines = 1)
                }
            }
        }
    }
}

/** White ring masks at the ring's own pixel size, tinted by the caller. */
private object Rings {
    private fun paint(stroke: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        strokeCap = Paint.Cap.ROUND
        color = android.graphics.Color.WHITE
    }

    private fun stroke(px: Int) = (px * 0.095f).coerceAtLeast(4f)

    private fun bounds(px: Int, stroke: Float) = RectF(stroke / 2, stroke / 2, px - stroke / 2, px - stroke / 2)

    private val tracks = HashMap<Int, Bitmap>()

    /**
     * The track: the whole ring when nothing is eaten, else only the rest after [arc]'s sweep, [gapPx] of card clear of
     * both its round ends (the app's ringTrack), so the arc never touches the track. Full: nothing.
     */
    fun track(px: Int, fraction: Float, gapPx: Float): Bitmap {
        if (fraction <= 0f) return synchronized(tracks) {
            tracks.getOrPut(px) {
                val s = stroke(px)
                createBitmap(px, px).also { Canvas(it).drawOval(bounds(px, s), paint(s)) }
            }
        }
        return createBitmap(px, px).also {
            val s = stroke(px)
            val radius = (px - s) / 2
            val clear = Math.toDegrees(((s + gapPx) / radius).toDouble()).toFloat()
            val start = sweep(fraction) + clear
            val rest = 360f - clear - start
            if (rest > 0f) Canvas(it).drawArc(bounds(px, s), start - 90f, rest, false, paint(s))
        }
    }

    /** Whole percent steps, so the same day never makes two different bitmaps. */
    private fun sweep(fraction: Float) = (fraction * 100).toInt().coerceAtLeast(1) * 3.6f

    fun arc(px: Int, fraction: Float): Bitmap = createBitmap(px, px).also {
        val s = stroke(px)
        Canvas(it).drawArc(bounds(px, s), -90f, sweep(fraction), false, paint(s))
    }
}
