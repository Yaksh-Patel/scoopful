package com.yaksh.thali.remind

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.yaksh.thali.AppGraph
import com.yaksh.thali.MainActivity
import com.yaksh.thali.R
import com.yaksh.thali.log.Days
import com.yaksh.thali.log.Meal
import com.yaksh.thali.widget.WidgetAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Meal reminders (chunk 32). An inexact alarm per meal that's on (a 15-minute window: no exact-alarm
 * permission, and the phone can batch it); when it fires, a notification only if that meal still
 * has nothing logged, then the next day's alarm. Re-armed after a reboot or an app update.
 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val graph = AppGraph.get(context)
                graph.settings.awaitLoaded()
                when (intent.action) {
                    ACTION_REMIND -> {
                        val meal = Meal.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_MEAL) } ?: return@launch
                        val now = LocalDateTime.now()
                        state(context).edit().putString(FIRED + meal.name, now.toLocalDate().toString()).apply()
                        val entries = graph.log.day(Days.logDay(now)).first()
                        if (graph.settings.reminders.value.getValue(meal).on && Reminders.due(meal, now, entries)) notify(context, meal)
                    }
                }
                schedule(context, graph.settings.reminders.value)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val ACTION_REMIND = "com.yaksh.thali.REMIND"
        private const val EXTRA_MEAL = "meal"
        private const val CHANNEL = "meal_reminders"
        private val WINDOW_MS = Reminders.GRACE.toMillis()
        /** When each reminder last fired. Device state, not a setting: not in backups. */
        private const val STATE = "reminder-state"
        private const val FIRED = "fired_"

        private fun state(context: Context) = context.getSharedPreferences(STATE, Context.MODE_PRIVATE)

        /** Arms every meal that's on for its next time, and cancels the rest. Idempotent: same request codes. */
        fun schedule(context: Context, reminders: Map<Meal, Reminder>) {
            val alarms = context.getSystemService(AlarmManager::class.java) ?: return
            val now = LocalDateTime.now()
            val fired = state(context)
            for ((meal, r) in reminders) {
                val pi = alarmIntent(context, meal)
                alarms.cancel(pi)
                if (!r.on) continue
                val firedOn = fired.getString(FIRED + meal.name, null)?.let(LocalDate::parse)
                val at = Reminders.nextAt(now, r.time, firedOn).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                alarms.setWindow(AlarmManager.RTC_WAKEUP, at, WINDOW_MS, pi)
            }
        }

        private fun alarmIntent(context: Context, meal: Meal): PendingIntent = PendingIntent.getBroadcast(
            context, meal.ordinal,
            Intent(context, ReminderReceiver::class.java).setAction(ACTION_REMIND).putExtra(EXTRA_MEAL, meal.name),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        /** Android 13+ asks for it on the first reminder switched on (Settings → Reminders). */
        fun canNotify(context: Context) = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

        private fun notify(context: Context, meal: Meal) {
            if (!canNotify(context)) return
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Meal reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "When a meal has nothing logged by its reminder time"
                },
            )
            fun open(action: WidgetAction, code: Int) = PendingIntent.getActivity(
                context, code,
                Intent(context, MainActivity::class.java).putExtra(WidgetAction.EXTRA, action.name)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val n = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle(Reminders.title(meal))
                .setContentText(Reminders.TEXT)
                .setContentIntent(open(WidgetAction.TYPE, 10 + meal.ordinal))
                .addAction(R.drawable.widget_mic, "Say it", open(WidgetAction.SAY, 20 + meal.ordinal))
                .setAutoCancel(true)
                .build()
            try {
                NotificationManagerCompat.from(context).notify(meal.ordinal, n)
            } catch (e: SecurityException) {
                // Permission withdrawn between the check and here: a missed reminder, not a crash.
            }
        }
    }
}
