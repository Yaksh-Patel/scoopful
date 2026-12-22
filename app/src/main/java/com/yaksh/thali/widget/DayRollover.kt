package com.yaksh.thali.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import com.yaksh.thali.log.Days
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Turns the home-screen widget over to the new day just after 04:00 ([Days.nextDayStart]). Without it
 * a widget in a living process kept showing yesterday until the next save. An inexact, non-waking
 * alarm: no exact-alarm permission, and a sleeping phone gets it when it wakes, which is when the
 * widget is next seen anyway. Armed only while a widget is placed; re-armed each time it fires,
 * on every app start, the widget's 30-minute tick, a reboot and an app update.
 */
class DayRollover : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        // A reboot or update only needs the alarm back: the widget host redraws then anyway.
        if (intent.action != ACTION_ROLLOVER) {
            arm(context)
            return
        }
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                // Bounded well inside the receiver's ~10 s: a slow start skips this redraw, never ANRs.
                withTimeoutOrNull(REFRESH_TIMEOUT_MS) {
                    runCatching { DayWidget.refresh(context) }.onFailure { Log.w("Thali", "widget rollover: $it") }
                }
                arm(context)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val ACTION_ROLLOVER = "com.yaksh.thali.WIDGET_ROLLOVER"
        /** A minute past 04:00, so the clock is surely on the new day when it runs. */
        private const val DELAY_MS = 60_000L
        /** How late the phone may deliver it, to batch it with other work. */
        private const val WINDOW_MS = 10 * 60_000L
        private const val REFRESH_TIMEOUT_MS = 8_000L

        /** Arms the next roll-over when a widget is placed, cancels it when none is. Idempotent: one request code. */
        fun arm(context: Context) {
            val alarms = context.getSystemService(AlarmManager::class.java) ?: return
            val pi = intent(context)
            if (!placed(context)) {
                alarms.cancel(pi)
                return
            }
            val at = Days.nextDayStart(LocalDateTime.now()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            alarms.setWindow(AlarmManager.RTC, at + DELAY_MS, WINDOW_MS, pi)
        }

        fun cancel(context: Context) {
            context.getSystemService(AlarmManager::class.java)?.cancel(intent(context))
        }

        /** Plain [AppWidgetManager], not Glance's: synchronous and cheap, so [arm] can run on any thread. */
        private fun placed(context: Context): Boolean = runCatching {
            AppWidgetManager.getInstance(context)
                .getAppWidgetIds(ComponentName(context, DayWidgetReceiver::class.java)).isNotEmpty()
        }.getOrDefault(false)

        private fun intent(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context, 0,
            Intent(context, DayRollover::class.java).setAction(ACTION_ROLLOVER),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
