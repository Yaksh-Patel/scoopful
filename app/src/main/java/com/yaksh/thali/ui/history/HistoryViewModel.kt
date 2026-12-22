package com.yaksh.thali.ui.history

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yaksh.thali.AppGraph
import com.yaksh.thali.log.Days
import com.yaksh.thali.log.Period
import com.yaksh.thali.log.Span
import com.yaksh.thali.log.Trend
import com.yaksh.thali.log.Trends
import com.yaksh.thali.log.WeightEntry
import com.yaksh.thali.log.WeightView
import com.yaksh.thali.log.Weights
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.roundToInt

/** The History tab: one week, month or year at a time, never past the current one. */
@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(app: Application) : AndroidViewModel(app) {

    private val graph = AppGraph.get(app)
    private val firstDayOfWeek = WeekFields.of(Locale.getDefault()).firstDayOfWeek

    private val span = MutableStateFlow(Span.of(Period.MONTH, today(), firstDayOfWeek))

    /** Recomputed when the span, the log or the target history changes. */
    val trend: StateFlow<Trend> = span
        .flatMapLatest { s ->
            // The span before is read too: Trend.change compares against it.
            combine(
                graph.log.range(s.shift(-1).start, s.end), graph.settings.targetHistory, graph.log.firstDay(),
                graph.log.waterRange(s.start, s.end),
            ) { entries, history, first, water ->
                Trends.of(s, entries, today(), history::on, first, water)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), empty(span.value))

    /** Anything ever logged: false shows a new user's empty History, not a span of "not logged" days. True until known, so it never flashes. */
    val everLogged: StateFlow<Boolean> = graph.log.firstDay().map { it != null }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    /** Every weigh-in, oldest first: the dialog starts from the last one. */
    val weights: StateFlow<List<WeightEntry>> = graph.log.weights()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The shown span's weigh-ins with their trend. */
    val weight: StateFlow<WeightView> = combine(span, weights) { s, w -> Weights.view(s.start, s.end, w) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Weights.view(span.value.start, span.value.end, emptyList()))

    /** To one decimal, as a scale reads. Replaces that day's weigh-in, if any. */
    fun setWeight(day: LocalDate, kg: Double) {
        viewModelScope.launch { graph.log.setWeight(day, (kg * 10).roundToInt() / 10.0) }
    }

    fun deleteWeight(day: LocalDate) {
        viewModelScope.launch { graph.log.deleteWeight(day) }
    }

    fun canGoNext(s: Span) = s.end < today()

    fun previous() = span.update { it.shift(-1) }

    fun next() = span.update { if (canGoNext(it)) it.shift(1) else it }

    /** Switching period keeps roughly the same place: the new period around the old one's last shown day. */
    fun show(period: Period) = span.update { s -> Span.of(period, minOf(s.end, today()), firstDayOfWeek) }

    /** A year's bar opens its month. */
    fun openMonth(firstDay: LocalDate) = span.update { Span.of(Period.MONTH, firstDay, firstDayOfWeek) }

    private fun empty(s: Span) = Trends.of(s, emptyList(), today(), graph.settings.targetHistory.value::on)

    private fun today() = Days.logDay(LocalDateTime.now())
}
