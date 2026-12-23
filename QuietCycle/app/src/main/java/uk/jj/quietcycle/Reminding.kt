// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle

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
import uk.jj.quietcycle.logic.Cycle
import uk.jj.quietcycle.logic.Notice
import uk.jj.quietcycle.logic.ReminderKind
import uk.jj.quietcycle.logic.Reminders
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Sets and shows the two reminders. Alarms are inexact on purpose: no "exact alarm" permission is asked for, and a
 * reminder that arrives a few minutes late does no harm. Nothing here uses the internet.
 */
object Reminding {
    private const val CHANNEL = "reminders"
    private const val ACTION = "uk.jj.quietcycle.REMIND"
    private const val KIND = "kind"

    private fun pending(context: Context, kind: ReminderKind): PendingIntent =
        PendingIntent.getBroadcast(
            context, kind.ordinal,
            Intent(context, ReminderReceiver::class.java).setAction(ACTION).putExtra(KIND, kind.name),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun allowed(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    /** How long a reminder that is due but has not arrived yet is left alone. Android may deliver inexact alarms late. */
    private const val GRACE_MS = 2 * 60 * 60 * 1000L

    private fun prefs(context: Context) = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)

    /**
     * Works out both reminders afresh from the diary and sets or clears their alarms. Safe to call at any time.
     * Each alarm is only replaced when its time changes, and one that is due but not yet delivered is left to arrive.
     */
    fun sync(context: Context) {
        val app = context.applicationContext as QuietCycleApp
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val s = app.store.settings.value
        val now = LocalDateTime.now()
        val nowMs = System.currentTimeMillis()
        val f = Cycle.forecast(app.store.days.value, s, LocalDate.now().toEpochDay())
        val times = mapOf(ReminderKind.PERIOD to Reminders.nextPeriod(f, s, now), ReminderKind.LOG to Reminders.nextLog(s, now))
        val saved = prefs(context)
        for ((kind, at) in times) {
            val key = kind.name
            val set = saved.getLong(key, 0L)
            val enabled = if (kind == ReminderKind.PERIOD) s.remindPeriod else s.remindLog
            // Due but not delivered yet: leave it, and it is decided afresh (Reminders.due) when it arrives.
            if (enabled && set in (nowMs - GRACE_MS)..nowMs) continue
            val atMs = at?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
            if (atMs != null && atMs == set) continue
            val pi = pending(context, kind)
            alarms.cancel(pi)
            if (atMs != null) {
                runCatching { alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi) }
                saved.edit().putLong(key, atMs).apply()
            } else saved.edit().remove(key).apply()
        }
    }

    private fun channel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        // The channel has a plain name, so nothing in the phone's notification settings gives the app's purpose away.
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
            setShowBadge(false)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
        })
    }

    fun show(context: Context, kind: ReminderKind, notice: Notice) {
        if (!allowed(context)) return
        channel(context)
        val open = PendingIntent.getActivity(
            context, 100 + kind.ordinal,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // What a locked phone shows never says more than the discreet wording.
        val discreet = if (kind == ReminderKind.PERIOD) Reminders.DISCREET_PERIOD else Reminders.DISCREET_LOG
        val hidden = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_note).setContentTitle(notice.title).setContentText(discreet).build()
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_note)
            .setContentTitle(notice.title)
            .setContentText(notice.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(notice.text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(hidden)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(kind.ordinal + 1, n) }
    }

    /** Forgets which alarms were set, so the next sync sets them all again. */
    fun forget(context: Context) { prefs(context).edit().clear().apply() }

    fun handle(context: Context, intent: Intent) {
        val app = context.applicationContext as QuietCycleApp
        if (intent.action == ACTION) {
            val kind = runCatching { ReminderKind.valueOf(intent.getStringExtra(KIND).orEmpty()) }.getOrNull()
            if (kind != null) {
                // This one has arrived, so the next can be set.
                prefs(context).edit().remove(kind.name).apply()
                val s = app.store.settings.value
                val days = app.store.days.value
                val f = Cycle.forecast(days, s, LocalDate.now().toEpochDay())
                Reminders.due(kind, days, f, s)?.let { show(context, kind, it) }
            }
        }
        // Whatever woke us (an alarm, a restart, an update), set the next ones.
        sync(context)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            "uk.jj.quietcycle.REMIND" -> runCatching { Reminding.handle(context, intent) }
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                // After a restart, an update or a clock change the old alarm times no longer hold, so every one is set again.
                Reminding.forget(context)
                runCatching { Reminding.handle(context, intent) }
            }
        }
    }
}
