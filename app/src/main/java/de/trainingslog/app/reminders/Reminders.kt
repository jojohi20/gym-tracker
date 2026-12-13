package de.trainingslog.app.reminders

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
import de.trainingslog.app.MainActivity
import de.trainingslog.app.R
import de.trainingslog.app.data.StreakSource
import de.trainingslog.app.widget.StreakWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import de.trainingslog.app.domain.Streaks
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

data class ReminderSettings(
    val enabled: Boolean = false,
    val hour: Int = 18,
    val minute: Int = 0,
) {
    val localTime: LocalTime get() = LocalTime.of(hour, minute)

    /** Reminder times on [date]: Wed/Fri/Sat/Sun at the chosen time, plus Sunday 10:00. */
    fun times(date: LocalDate): List<LocalDateTime> {
        val t = buildSet {
            if (date.dayOfWeek in Streaks.REMINDER_DAYS) add(localTime)
            if (date.dayOfWeek == DayOfWeek.SUNDAY) add(Streaks.SUNDAY_MORNING)
        }
        return t.sorted().map { date.atTime(it) }
    }

    /** Next reminder check strictly after [now]. */
    fun next(now: LocalDateTime): LocalDateTime? =
        (0..7L).asSequence().flatMap { times(now.toLocalDate().plusDays(it)) }.firstOrNull { it.isAfter(now) }

    val time: String get() = "%02d:%02d".format(hour, minute)
}

object Reminders {
    private const val PREFS = "trainingslog"
    private const val CHANNEL = "reminders"
    private const val NOTIFICATION_ID = 1

    fun load(context: Context): ReminderSettings {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val def = ReminderSettings()
        return ReminderSettings(
            enabled = p.getBoolean("rem_on", def.enabled),
            hour = p.getInt("rem_hour", def.hour),
            minute = p.getInt("rem_min", def.minute),
        )
    }

    fun save(context: Context, s: ReminderSettings) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("rem_on", s.enabled).putInt("rem_hour", s.hour).putInt("rem_min", s.minute)
            .apply()
        schedule(context)
    }

    fun canNotify(context: Context): Boolean {
        val granted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /** (Re)schedules the next alarm, or cancels it when reminders are off. Inexact, needs no special permission. */
    fun schedule(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            context, 0, Intent(context, ReminderReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        am.cancel(pi)
        val s = load(context)
        if (!s.enabled) return
        val next = s.next(LocalDateTime.now()) ?: return
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), pi)
    }

    /** Posts the reminder if a training is still missing this week (always, when [force]). Returns false if nothing was posted. */
    suspend fun notifyIfNeeded(context: Context, force: Boolean = false): Boolean {
        if (!canNotify(context)) return false
        val now = LocalDateTime.now()
        val today = now.toLocalDate()
        // The Sunday 10:00 reminder is the "morning" one if the chosen time is later in the day.
        val morning = today.dayOfWeek == DayOfWeek.SUNDAY && now.toLocalTime().isBefore(load(context).localTime)
        val (info, names) = StreakSource.load(context, today)
        val (title, text) = de.trainingslog.app.domain.Streaks.reminderText(info, names, today, force, morning) ?: return false
        ensureChannel(context)
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFFD4231B.toInt())
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, n)
        } catch (_: SecurityException) {
            return false
        }
        return true
    }

    private fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Trainings-Erinnerungen", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Erinnert dich, wenn in dieser Woche noch ein Training für deine Serie fehlt."
                },
            )
        }
    }
}

private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/** Fires at the reminder time: notify if needed, refresh the widget, schedule the next one. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        receiverScope.launch {
            try {
                Reminders.notifyIfNeeded(context)
                StreakWidget.updateAll(context)
            } finally {
                Reminders.schedule(context)
                pending.finish()
            }
        }
    }
}

/** Alarms are cleared on reboot and app updates; set them again. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Reminders.schedule(context)
        val pending = goAsync()
        receiverScope.launch {
            try { StreakWidget.updateAll(context) } finally { pending.finish() }
        }
    }
}
