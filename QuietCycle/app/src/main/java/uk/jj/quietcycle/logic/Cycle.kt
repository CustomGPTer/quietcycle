// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle.logic

import uk.jj.quietcycle.data.DayLog
import uk.jj.quietcycle.data.Mode
import uk.jj.quietcycle.data.Settings
import kotlin.math.ceil

/*
 * How QuietCycle works out its estimates. Every number here comes from a published source, listed in Sources.kt.
 *
 *  - A cycle runs from the first day of one period to the day before the next (NHS).
 *  - The next period is estimated from the person's own recent cycles (the middle value of the last six),
 *    never from an assumed 28 days once there is data. Only about 13% of cycles are exactly 28 days
 *    (Bull et al. 2019, 612,613 cycles).
 *  - Every estimate is a range. With little data the range is wide; it narrows as cycles are logged.
 *  - Ovulation is "around 10 to 16 days before the next period" (NHS), so it is shown as a range, not a day.
 *  - Sperm can survive "up to 7 days" (NHS) and an egg for about a day, so the estimated fertile days run
 *    from 7 days before the earliest likely ovulation to 1 day after the latest.
 *
 * These are estimates from dates alone. They are not contraception and they cannot confirm ovulation.
 */

/** A run of period days. Days are epoch days (LocalDate.toEpochDay). */
data class Episode(val start: Long, val end: Long) {
    val length: Int get() = (end - start + 1).toInt()
}

enum class Confidence { LOW, MEDIUM, HIGH, VARIES }

data class Stats(
    /** Completed cycle lengths the estimate rests on, oldest first, six at most. */
    val lengths: List<Int>,
    val centre: Int,
    val lo: Int,
    val hi: Int,
    /** Days either side of the likely date. */
    val halfWidth: Int,
    val periodLength: Int,
    val confidence: Confidence,
    /** True when the person's own "usual cycle" answer is part of the estimate. */
    val usedTypical: Boolean,
    /** True when nothing is known yet and the population average (28) is used. */
    val usedDefault: Boolean,
) {
    val n: Int get() = lengths.size
    val spread: Int get() = hi - lo
}

data class PredictedPeriod(val likely: Long, val early: Long, val late: Long, val days: Int)

data class FertileEstimate(val start: Long, val end: Long, val ovEarly: Long, val ovLate: Long)

data class Forecast(
    val today: Long,
    val episodes: List<Episode>,
    val stats: Stats,
    val cycleStart: Long?,
    val cycleDay: Int?,
    val inPeriod: Boolean,
    val periodDay: Int?,
    val next: PredictedPeriod?,
    /** Days past the likely date, counted only once the whole range has passed. 0 when not late. */
    val lateBy: Int,
    val upcoming: List<PredictedPeriod>,
    val fertile: List<FertileEstimate>,
    /** While a period is under way: the day it would end if it ran to the usual length. */
    val expectedPeriodEnd: Long?,
    /** Pregnancy mode: nothing is predicted. */
    val paused: Boolean = false,
)

data class DayMarks(val period: Boolean, val predicted: Boolean, val fertile: Boolean, val ovulation: Boolean)

object Cycle {
    /** Period days separated by up to this many clear days still count as one period. */
    const val MERGE_GAP = 2
    const val AVERAGE_CYCLE = 28
    const val AVERAGE_PERIOD = 5
    const val LUTEAL_MIN = 10
    const val LUTEAL_MAX = 16
    const val SPERM_DAYS = 7
    const val EGG_DAYS = 1
    const val CYCLES_USED = 6
    const val MONTHS_AHEAD = 6
    /** Gaps outside this range are far more likely to be a missed log than a real cycle, so they are left out of the estimate. */
    val PLAUSIBLE = 10..60

    fun episodes(periodDays: Collection<Long>): List<Episode> {
        val sorted = periodDays.toSortedSet()
        if (sorted.isEmpty()) return emptyList()
        val out = ArrayList<Episode>()
        var start = sorted.first()
        var prev = start
        for (d in sorted.drop(1)) {
            if (d - prev > MERGE_GAP + 1) { out += Episode(start, prev); start = d }
            prev = d
        }
        out += Episode(start, prev)
        return out
    }

    /** First day of one period to the first day of the next. */
    fun cycleLengths(episodes: List<Episode>): List<Int> = episodes.zipWithNext { a, b -> (b.start - a.start).toInt() }

    fun median(values: List<Int>): Int {
        require(values.isNotEmpty())
        val s = values.sorted()
        val m = s.size / 2
        return if (s.size % 2 == 1) s[m] else (s[m - 1] + s[m] + 1) / 2
    }

    fun stats(episodes: List<Episode>, typicalCycle: Int, typicalPeriod: Int, today: Long, unconfirmedStart: Long = 0): Stats {
        val recent = cycleLengths(episodes).filter { it in PLAUSIBLE }.takeLast(CYCLES_USED)
        val typical = typicalCycle.takeIf { it in 15..60 }
        val useTypical = recent.size < 3 && typical != null
        val pool = if (useTypical) recent + typical!! else recent
        val centre = if (pool.isEmpty()) AVERAGE_CYCLE else median(pool)
        val n = recent.size
        val lo = if (n >= 3) recent.min() else centre
        val hi = if (n >= 3) recent.max() else centre
        val spread = hi - lo
        val halfWidth = when {
            n == 0 -> 4
            n < 3 -> 3
            else -> ceil(spread / 2.0).toInt().coerceIn(1, 7)
        }
        val confidence = when {
            n < 3 -> Confidence.LOW
            spread >= 8 -> Confidence.VARIES
            n >= CYCLES_USED && spread <= 4 -> Confidence.HIGH
            else -> Confidence.MEDIUM
        }
        // A period that could still be going is left out of the usual-length sum.
        // So is the single start day given during setup, whose length was never confirmed.
        val finished = episodes.filter { it.end < today - 1 && !(it.start == unconfirmedStart && it.length == 1) }.map { it.length }.takeLast(CYCLES_USED)
        val periodLength = when {
            finished.isNotEmpty() -> median(finished)
            typicalPeriod in 1..10 -> typicalPeriod
            else -> AVERAGE_PERIOD
        }.coerceIn(1, 10)
        return Stats(recent, centre, lo, hi, halfWidth, periodLength, confidence, useTypical, pool.isEmpty())
    }

    fun forecast(days: Map<Long, DayLog>, settings: Settings, today: Long): Forecast {
        val periodDays = days.values.filter { it.period && it.day <= today }.map { it.day }
        val eps = episodes(periodDays)
        val st = stats(eps, settings.typicalCycle, settings.typicalPeriod, today, settings.unconfirmedStart)
        if (settings.mode == Mode.PREGNANT) {
            // Weeks are counted from the last period that began before pregnancy mode was switched on. Bleeding logged
            // during the pregnancy never moves that date.
            val lmp = pregnancyStart(eps, settings)
            return Forecast(
                today, eps, st, lmp?.start, lmp?.let { (today - it.start + 1).toInt() }, false, null,
                null, 0, emptyList(), emptyList(), null, paused = true,
            )
        }
        val last = eps.lastOrNull()
            ?: return Forecast(today, eps, st, null, null, false, null, null, 0, emptyList(), emptyList(), null)

        val inPeriod = days[today]?.period == true
        val likely = last.start + st.centre
        val next = PredictedPeriod(likely, likely - st.halfWidth, likely + st.halfWidth, st.periodLength)
        val late = today > next.late
        val lateBy = if (late) (today - likely).toInt() else 0

        val upcoming = if (late) listOf(next) else (1..MONTHS_AHEAD).map { k ->
            val l = last.start + k.toLong() * st.centre
            val hw = (st.halfWidth + (k - 1)).coerceAtMost(10)
            PredictedPeriod(l, l - hw, l + hw, st.periodLength)
        }

        val fertile = if (!settings.fertileVisible) emptyList() else (0 until if (late) 1 else MONTHS_AHEAD).map { k ->
            val cs = last.start + k.toLong() * st.centre
            val ovEarly = (cs + st.lo - LUTEAL_MAX).coerceAtLeast(cs)
            val ovLate = (cs + st.hi - LUTEAL_MIN).coerceAtLeast(ovEarly)
            FertileEstimate((ovEarly - SPERM_DAYS).coerceAtLeast(cs), ovLate + EGG_DAYS, ovEarly, ovLate)
        }

        val expectedEnd = (last.start + st.periodLength - 1).takeIf { inPeriod && it > today }

        return Forecast(
            today = today, episodes = eps, stats = st,
            cycleStart = last.start, cycleDay = (today - last.start + 1).toInt(),
            inPeriod = inPeriod, periodDay = if (inPeriod) (today - last.start + 1).toInt() else null,
            next = next, lateBy = lateBy, upcoming = upcoming, fertile = fertile, expectedPeriodEnd = expectedEnd,
        )
    }

    /** The period a pregnancy is counted from: the last one that started on or before the day pregnancy mode began. */
    fun pregnancyStart(episodes: List<Episode>, settings: Settings): Episode? =
        if (settings.pregnantSince > 0) episodes.lastOrNull { it.start <= settings.pregnantSince } else episodes.lastOrNull()

    fun marks(f: Forecast, days: Map<Long, DayLog>, day: Long): DayMarks {
        val period = days[day]?.period == true
        val predicted = !period && day > f.today && (
            f.upcoming.any { day >= it.likely && day < it.likely + it.days } ||
                (f.expectedPeriodEnd != null && day <= f.expectedPeriodEnd)
            )
        val fertile = !period && f.fertile.any { day in it.start..it.end }
        val ovulation = !period && f.fertile.any { day in it.ovEarly..it.ovLate }
        return DayMarks(period, predicted, fertile, ovulation)
    }

    /** Which day of its cycle a date falls on, or null before the first logged period. */
    fun cycleDayOf(episodes: List<Episode>, day: Long): Int? =
        episodes.lastOrNull { it.start <= day }?.let { (day - it.start + 1).toInt() }

    /**
     * True when yesterday was a period day, today has not been logged as one, and the user has not already
     * said that the period ended. Used for the gentle "Is your period still going?" question.
     */
    fun shouldAskStillGoing(f: Forecast, settings: Settings): Boolean {
        val last = f.episodes.lastOrNull() ?: return false
        return !f.paused && !f.inPeriod && last.end == f.today - 1 && settings.periodEndAck != last.end
    }
}
