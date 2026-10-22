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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.WeekFields
import java.util.Locale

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
            combine(graph.log.range(s.shift(-1).start, s.end), graph.settings.targetHistory, graph.log.firstDay()) {
                    entries, history, first ->
                Trends.of(s, entries, today(), history::on, first)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), empty(span.value))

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
