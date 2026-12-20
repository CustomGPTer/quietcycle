// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle.logic

import uk.jj.quietcycle.data.DayLog
import uk.jj.quietcycle.data.Settings
import uk.jj.quietcycle.data.Wording
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/*
 * Reminders. All of this is plain date arithmetic so it can be tested; ReminderReceiver does the Android part.
 *
 * There are two: one a few days before the next period is likely, and one daily nudge to log. There is deliberately
 * no fertile-days or ovulation reminder. The app is a diary and must not prompt anyone about fertility.
 *
 * By default a reminder gives nothing away to someone glancing at the phone.
 */

enum class ReminderKind { PERIOD, LOG }

data class Notice(val title: String, val text: String)

object Reminders {
    const val DISCREET_PERIOD = "A date in your diary is coming up."
    const val DISCREET_LOG = "Time for a quick check-in."

    fun time(minutes: Int): LocalTime = LocalTime.of((minutes / 60).coerceIn(0, 23), (minutes % 60).coerceIn(0, 59))
    fun clock(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)

    /** The day a period reminder is due for each coming period, earliest first. */
    private fun periodDays(f: Forecast, s: Settings): List<Long> =
        if (f.paused) emptyList() else f.upcoming.map { it.likely - s.remindPeriodDays }

    /** When the next period reminder should fire, or null if there is nothing to remind about. */
    fun nextPeriod(f: Forecast, s: Settings, now: LocalDateTime): LocalDateTime? {
        if (!s.remindPeriod) return null
        return periodDays(f, s).map { LocalDate.ofEpochDay(it).atTime(time(s.remindPeriodTime)) }.firstOrNull { it.isAfter(now) }
    }

    /** When the next log reminder should fire: today if the time has not passed, otherwise tomorrow. */
    fun nextLog(s: Settings, now: LocalDateTime): LocalDateTime? {
        if (!s.remindLog) return null
        val today = now.toLocalDate().atTime(time(s.remindLogTime))
        return if (today.isAfter(now)) today else today.plusDays(1)
    }

    /**
     * Decided at the moment the alarm goes off, from the diary as it is then. A period reminder is dropped if the
     * period has already started or the dates have moved. A log reminder is dropped if today is already logged.
     */
    fun due(kind: ReminderKind, days: Map<Long, DayLog>, f: Forecast, s: Settings): Notice? = when (kind) {
        ReminderKind.PERIOD -> {
            val p = if (s.remindPeriod && !f.inPeriod && !f.paused) f.upcoming.firstOrNull { it.likely - s.remindPeriodDays == f.today } else null
            p?.let { notice(kind, s, "${if (s.hormonal) "Your next bleed" else "Your period"} is likely around ${Dates.short(it.likely)}. Most likely ${Dates.range(it.early, it.late)}.") }
        }
        ReminderKind.LOG -> if (s.remindLog && days[f.today] == null) notice(kind, s, "Nothing is logged for today yet.") else null
    }

    /** The words on the notification. [clear] is what it says when the person has chosen plain wording. */
    fun notice(kind: ReminderKind, s: Settings, clear: String): Notice {
        val discreet = if (kind == ReminderKind.PERIOD) DISCREET_PERIOD else DISCREET_LOG
        val text = when (s.remindWording) {
            Wording.DISCREET -> discreet
            Wording.CLEAR -> clear
            Wording.OWN -> s.remindOwnText.trim().ifEmpty { discreet }
        }
        return Notice("Reminder", text)
    }

    /** What the reminders screen shows as an example. */
    fun example(kind: ReminderKind, s: Settings): Notice =
        notice(kind, s, if (kind == ReminderKind.PERIOD) "${if (s.hormonal) "Your next bleed" else "Your period"} is likely around 8 Dec. Most likely 6 to 10 Dec." else "Nothing is logged for today yet.")
}
