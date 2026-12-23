// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle.logic

import uk.jj.quietcycle.data.DayLog
import kotlin.math.roundToInt

/** Where in a cycle a day falls, for spotting patterns. */
enum class Phase { PERIOD, BEFORE, OTHER }

/** How one symptom or mood has fallen across completed cycles. Counts are cycles, not days. */
data class Pattern(val id: String, val label: String, val cycles: Int, val total: Int, val byPhase: Map<Phase, Int>) {
    /** A plain reading of the counts. It describes what was logged; it does not explain why. */
    val reading: String
        get() {
            val before = byPhase[Phase.BEFORE] ?: 0
            val period = byPhase[Phase.PERIOD] ?: 0
            val other = byPhase[Phase.OTHER] ?: 0
            return when {
                before * 2 > total && before > other && before >= period -> "Mostly in the week before your period"
                period * 2 > total && period > other -> "Mostly during your period"
                else -> "No clear pattern yet"
            }
        }
}

object Insights {
    const val PAIN = "pain.strong"
    /** The week before a period: the 7 days before the next period starts. */
    const val BEFORE_DAYS = 7
    const val MIN_CYCLES = 2

    /** The completed cycles patterns are read from: the last six of plausible length. */
    fun completed(episodes: List<Episode>): List<Pair<Episode, Episode>> =
        episodes.zipWithNext().filter { (a, b) -> (b.start - a.start).toInt() in Cycle.PLAUSIBLE }.takeLast(Cycle.CYCLES_USED)

    fun phase(day: Long, cycle: Pair<Episode, Episode>): Phase = when {
        day <= cycle.first.end -> Phase.PERIOD
        day >= cycle.second.start - BEFORE_DAYS -> Phase.BEFORE
        else -> Phase.OTHER
    }

    /** Symptoms and moods logged in at least two completed cycles, the most frequent first. */
    fun patterns(days: Map<Long, DayLog>, episodes: List<Episode>): List<Pattern> {
        val cycles = completed(episodes)
        if (cycles.size < MIN_CYCLES) return emptyList()
        // id -> one set of phases per cycle in which it was logged
        val seen = HashMap<String, MutableList<Set<Phase>>>()
        for (c in cycles) {
            val inCycle = HashMap<String, MutableSet<Phase>>()
            for (d in c.first.start until c.second.start) {
                val log = days[d] ?: continue
                val ph = phase(d, c)
                val ids = log.tags.filter { it.startsWith("sym.") || it.startsWith("mood.") || it.startsWith("peri.") } + if (log.pain >= 3) listOf(PAIN) else emptyList()
                for (id in ids) inCycle.getOrPut(id) { HashSet() } += ph
            }
            for ((id, phases) in inCycle) seen.getOrPut(id) { ArrayList() } += phases
        }
        return seen.filter { it.value.size >= MIN_CYCLES }.map { (id, list) ->
            Pattern(id, if (id == PAIN) "Moderate or severe pain" else Catalog.label(id), list.size, cycles.size,
                Phase.entries.associateWith { ph -> list.count { ph in it } })
        }.sortedWith(compareByDescending<Pattern> { it.cycles }.thenBy { it.label })
    }
}

/** One PMS diary item compared between the week before a period and the week after it ends. */
data class PmsRow(val id: String, val label: String, val before: Float, val after: Float, val beforeDays: Int = 0, val afterDays: Int = 0) {
    val higherBefore: Boolean get() = before - after >= Pms.CLEAR_GAP
}

data class PmsSummary(
    /** Periods with ratings on both sides: at least one rated day in the week before it and one in the week after it ended. */
    val comparisons: Int,
    val daysRecorded: Int,
    val rows: List<PmsRow>,
    /** Periods whose two weeks have both passed while the diary was on, rated or not. */
    val elapsed: Int = comparisons,
    /** Rated days the averages are taken from, before and after. */
    val beforeDays: Int = 0,
    val afterDays: Int = 0,
) {
    val ready: Boolean get() = comparisons >= Pms.CYCLES_NEEDED
}

object Pms {
    const val CYCLES_NEEDED = 2
    /** A difference of half a step or more on the 0 to 3 scale is called out. Smaller gaps are shown but not remarked on. */
    const val CLEAR_GAP = 0.5f
    private const val WEEK = 7

    /**
     * Compares each rated item between the week before a period and the week after it ends. Only periods rated on both
     * sides are used, so the two averages always come from the same periods, and each item is averaged only over the days
     * on which it was actually rated.
     */
    fun summary(days: Map<Long, DayLog>, episodes: List<Episode>, start: Long, today: Long): PmsSummary {
        val recorded = days.values.filter { it.day >= start && it.day <= today && it.pms.isNotEmpty() }
        // A period's windows count once the week before it and the week after it both fall inside the diary.
        val elapsed = episodes.filter { it.start - WEEK >= start && it.end + WEEK <= today }
        fun before(e: Episode) = (e.start - WEEK until e.start).mapNotNull { days[it]?.pms?.takeIf { m -> m.isNotEmpty() } }
        fun after(e: Episode) = (e.end + 1..e.end + WEEK).mapNotNull { days[it]?.pms?.takeIf { m -> m.isNotEmpty() } }
        val paired = elapsed.filter { before(it).isNotEmpty() && after(it).isNotEmpty() }
        val beforeDays = paired.flatMap(::before)
        val afterDays = paired.flatMap(::after)
        fun avg(list: List<Map<String, Int>>, id: String): Pair<Float, Int> {
            val answered = list.mapNotNull { it[id] }
            return (if (answered.isEmpty()) 0f else answered.sum().toFloat() / answered.size) to answered.size
        }
        val rows = if (paired.isEmpty()) emptyList() else Catalog.pms.mapNotNull {
            val (b, nb) = avg(beforeDays, it.id); val (a, na) = avg(afterDays, it.id)
            if (nb == 0 || na == 0) null else PmsRow(it.id, it.label, b, a, nb, na)
        }
        return PmsSummary(paired.size, recorded.size, rows, elapsed.size, beforeDays.size, afterDays.size)
    }
}

/** Counting a pregnancy the way the NHS does: from the first day of the last period. */
object Pregnancy {
    /** "Normally lasts from 37 weeks to 42 weeks from the first day of your last period" (NHS). */
    const val EARLY_WEEKS = 37
    const val LATE_WEEKS = 42

    fun weeks(lmp: Long, today: Long): Int = ((today - lmp) / 7).toInt()
    fun extraDays(lmp: Long, today: Long): Int = ((today - lmp) % 7).toInt()
    fun windowStart(lmp: Long): Long = lmp + EARLY_WEEKS * 7L
    fun windowEnd(lmp: Long): Long = lmp + LATE_WEEKS * 7L
}

object Units {
    private const val LB = 453.59237
    fun kg(grams: Int): String = "%.1f kg".format(grams / 1000.0)
    /** Reads a typed weight in kilograms, with a point or a comma, into grams. Null unless it is a number from 20 to 300. */
    fun parseKg(text: String): Int? {
        val t = text.trim().replace(',', '.')
        if (t.count { it == '.' } > 1) return null
        val n = t.toDoubleOrNull() ?: return null
        return if (n in 20.0..300.0) Math.round(n * 1000).toInt() else null
    }
    fun stones(grams: Int): Pair<Int, Int> {
        val lb = (grams / LB).roundToInt()
        return lb / 14 to lb % 14
    }
    fun fromStones(st: Int, lb: Int): Int = ((st * 14 + lb) * LB).roundToInt()
    fun weight(grams: Int, stones: Boolean): String = if (stones) stones(grams).let { "${it.first} st ${it.second} lb" } else kg(grams)
    fun sleep(minutes: Int): String = if (minutes % 60 == 0) "${minutes / 60} h" else "${minutes / 60} h ${minutes % 60} min"
}
