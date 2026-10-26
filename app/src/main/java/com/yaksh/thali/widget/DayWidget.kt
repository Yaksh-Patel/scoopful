package com.yaksh.thali.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.yaksh.thali.AppGraph
import com.yaksh.thali.MainActivity
import com.yaksh.thali.R
import com.yaksh.thali.log.Amounts
import com.yaksh.thali.log.Days
import com.yaksh.thali.ui.theme.DarkThali
import com.yaksh.thali.ui.theme.LightThali
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import java.time.LocalDateTime
import kotlin.math.abs

/**
 * The home-screen widget (chunk 31): today's ring and total, and the add hub's ways in. Every
 * button opens the app at that action ([WidgetAction]); the ring opens Today.
 *
 * Glance can't draw, so the ring is two white masks (track, arc) tinted with day/night colours:
 * it follows the phone's theme without a redraw. Numbers come from the log, like everywhere else.
 */
class DayWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(setOf(SMALL, WIDE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        if (state.value == null) state.value = load(context)
        provideContent {
            val day by state.collectAsState()
            day?.let { Content(it) }
        }
    }

    /** What the widget shows: today's total against today's target. */
    data class Day(val kcal: Double, val target: Int, val items: Int)

    companion object {
        private val SMALL = DpSize(110.dp, 110.dp)
        private val WIDE = DpSize(250.dp, 110.dp)

        /** Read in [provideGlance] once, then replaced by [refresh]: an open session recomposes from it. */
        private val state = MutableStateFlow<Day?>(null)

        suspend fun load(context: Context): Day {
            val graph = AppGraph.get(context)
            graph.settings.awaitLoaded()
            val today = Days.logDay(LocalDateTime.now())
            val entries = graph.log.day(today).first()
            return Day(Days.total(entries).kcal, graph.settings.targetHistory.value.on(today), entries.size)
        }

        /**
         * After a save, a target change, or the 04:00 roll-over. Nothing to do (no job queued) when no
         * widget is placed or its numbers haven't changed.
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
}

/** Where a widget button lands; [MainActivity] reads it from the intent as [EXTRA]. */
enum class WidgetAction(val label: String, val icon: Int) {
    SAY("Say", R.drawable.widget_mic),
    TYPE("Type", R.drawable.widget_keyboard),
    SCAN("Scan", R.drawable.widget_scan),
    PHOTO("Photo", R.drawable.widget_camera),
    HUB("More", R.drawable.widget_add);

    companion object {
        const val EXTRA = "com.yaksh.thali.widget"
        fun of(name: String?) = entries.firstOrNull { it.name == name }
    }
}

private val surface = ColorProvider(LightThali.surfaceRaised, DarkThali.surfaceRaised)
private val edge = ColorProvider(LightThali.surfaceEdge, DarkThali.surfaceEdge)
private val ink = ColorProvider(LightThali.textPrimary, DarkThali.textPrimary)
private val inkSoft = ColorProvider(LightThali.textSecondary, DarkThali.textSecondary)
private val accent = ColorProvider(LightThali.accent, DarkThali.accent)
private val accentFill = ColorProvider(LightThali.accentFill, DarkThali.accentFill)
private val onAccent = ColorProvider(LightThali.onAccentFill, DarkThali.onAccentFill)

private fun open(action: WidgetAction?) = actionStartActivity<MainActivity>(
    action?.let { actionParametersOf(ActionParameters.Key<String>(WidgetAction.EXTRA) to it.name) } ?: actionParametersOf(),
)

@Composable
private fun Content(day: DayWidget.Day) {
    val wide = LocalSize.current.width >= 200.dp
    val left = day.target - day.kcal
    val status = when {
        left >= 0.5 -> "${Amounts.kcal(left)} left"
        left <= -0.5 -> "${Amounts.kcal(abs(left))} over"
        else -> "Right on target"
    }
    Row(
        GlanceModifier.fillMaxSize().background(surface).cornerRadius(24.dp).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = if (wide) Alignment.Start else Alignment.CenterHorizontally,
    ) {
        Ring(day, if (wide) 86.dp.value else 80.dp.value)
        if (wide) {
            Spacer(GlanceModifier.width(14.dp))
            Column(GlanceModifier.defaultWeight()) {
                Text("of ${Amounts.kcal(day.target.toDouble())} kcal", style = TextStyle(color = inkSoft, fontSize = 13.sp))
                Text(status, style = TextStyle(color = ink, fontSize = 15.sp, fontWeight = FontWeight.Medium))
                Spacer(GlanceModifier.height(10.dp))
                // As many ways in as fit beside the ring (44 dp each), More always last.
                val room = LocalSize.current.width - 86.dp - 14.dp - 24.dp
                val fit = (room.value / 44).toInt().coerceIn(1, WidgetAction.entries.size)
                val shown = WidgetAction.entries.filter { it != WidgetAction.HUB }.take(fit - 1) + WidgetAction.HUB
                Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.Bottom) {
                    shown.forEachIndexed { i, a ->
                        if (i > 0) Spacer(GlanceModifier.defaultWeight())
                        Button(a)
                    }
                }
            }
        }
    }
}

/** The ring with the total inside; a tap opens Today (on the small widget, the add hub). */
@Composable
private fun Ring(day: DayWidget.Day, sizeDp: Float) {
    val fraction = if (day.target > 0) (day.kcal / day.target).toFloat().coerceIn(0f, 1f) else 0f
    Box(
        GlanceModifier.size(sizeDp.dp).clickable(open(if (LocalSize.current.width >= 200.dp) null else WidgetAction.HUB))
            .semantics { contentDescription = "${Amounts.kcal(day.kcal)} of ${Amounts.kcal(day.target.toDouble())} kcal today" },
        contentAlignment = Alignment.Center,
    ) {
        Image(ImageProvider(Rings.track), null, GlanceModifier.fillMaxSize(), colorFilter = ColorFilter.tint(edge))
        if (fraction > 0f) {
            Image(ImageProvider(Rings.arc(fraction)), null, GlanceModifier.fillMaxSize(), colorFilter = ColorFilter.tint(accent))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(Amounts.kcal(day.kcal), style = TextStyle(color = ink, fontSize = 22.sp, fontWeight = FontWeight.Bold))
            Text("kcal", style = TextStyle(color = inkSoft, fontSize = 11.sp))
        }
    }
}

@Composable
private fun Button(action: WidgetAction) {
    val primary = action == WidgetAction.HUB
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = GlanceModifier.clickable(open(action))) {
        Box(
            GlanceModifier.size(38.dp).background(if (primary) accentFill else edge).cornerRadius(19.dp),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                ImageProvider(action.icon), action.label, GlanceModifier.size(20.dp),
                colorFilter = ColorFilter.tint(if (primary) onAccent else ink),
            )
        }
        Text(action.label, style = TextStyle(color = inkSoft, fontSize = 11.sp))
    }
}

/** White ring masks, tinted by the caller. Drawn at 3× the widget's 86 dp so they stay sharp. */
private object Rings {
    private const val PX = 258
    private const val STROKE = 24f

    private fun paint() = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = STROKE
        strokeCap = Paint.Cap.ROUND
        color = android.graphics.Color.WHITE
    }

    private fun bounds() = RectF(STROKE / 2, STROKE / 2, PX - STROKE / 2, PX - STROKE / 2)

    val track: Bitmap by lazy {
        Bitmap.createBitmap(PX, PX, Bitmap.Config.ARGB_8888).also { Canvas(it).drawOval(bounds(), paint()) }
    }

    /** Whole percent steps, so a widget update sends at most 101 different bitmaps. */
    fun arc(fraction: Float): Bitmap = Bitmap.createBitmap(PX, PX, Bitmap.Config.ARGB_8888).also {
        val sweep = (fraction * 100).toInt().coerceAtLeast(1) * 3.6f
        Canvas(it).drawArc(bounds(), -90f, sweep, false, paint())
    }
}
