// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle.logic

import uk.jj.quietcycle.data.DayLog
import uk.jj.quietcycle.data.Mode
import uk.jj.quietcycle.data.Settings
import java.time.LocalDate

/*
 * The report for a GP appointment. It sets out what was logged and nothing else: no estimates, no fertile days and no
 * diagnosis. The NHS suggests keeping a diary of symptoms before seeing a GP about period problems; this is that diary
 * on one or two sheets of paper.
 *
 * Reports.build is pure, so every figure is tested. Drawing it as a PDF is done in ui/Documents.kt.
 */

data class ReportOptions(val months: Int = 6, val notes: Boolean = false, val name: String = "")

/** [widths] are shares of the page width and add up to 1. */
data class ReportTable(val title: String, val head: List<String>, val rows: List<List<String>>, val widths: List<Float>, val note: String? = null)

data class Report(
    val title: String,
    val name: String,
    val made: String,
    val covers: String,
    val facts: List<Pair<String, String>>,
    /** Plain counts of things the NHS says are worth mentioning to a GP. Empty when there are none. */
    val counts: List<String>,
    val tables: List<ReportTable>,
    val notes: List<Pair<String, String>>,
    val footer: String,
) {
    val isEmpty: Boolean get() = tables.isEmpty() && notes.isEmpty()
}

object Reports {
    val MONTHS = listOf(3, 6, 12)
    const val FOOTER = "Recorded by the person themselves in a diary app on their own phone. It lists what was logged. It is not a diagnosis."

    private fun range(values: List<Int>, unit: String = "days"): String = when {
        values.isEmpty() -> "Not enough logged yet"
        values.min() == values.max() -> "${values.min()} $unit"
        else -> "${Cycle.median(values)} $unit (from ${values.min()} to ${values.max()})"
    }

    fun build(days: Map<Long, DayLog>, s: Settings, today: Long, o: ReportOptions): Report {
        val from = LocalDate.ofEpochDay(today).minusMonths(o.months.toLong()).toEpochDay()
        val all = Cycle.episodes(days.values.filter { it.period }.map { it.day })
        val eps = all.filter { it.start in from..today }
        val inRange = days.values.filter { it.day in from..today }.sortedBy { it.day }
        // A period still under way has no final length yet.
        val finished = eps.filter { it.end < today - Cycle.MERGE_GAP }
        val gaps = all.zipWithNext().filter { it.second.start in from..today }.map { (a, b) -> (b.start - a.start).toInt() }
        val usable = gaps.filter { it in Cycle.PLAUSIBLE }

        val facts = buildList {
            add("Periods recorded" to eps.size.toString())
            add("Cycle length (first day to first day)" to if (usable.isEmpty()) "Not enough logged yet" else range(usable) + if (usable.size > 1) " over ${usable.size} cycles" else "")
            add("Period length" to range(finished.map { it.length }))
            all.lastOrNull()?.let { add("Most recent period started" to Dates.shortYear(it.start) + if (it.start < from) " (before this report starts)" else "") }
            if (s.hormonal) add("Hormonal contraception" to "Yes")
            when (s.mode) {
                Mode.PREGNANT -> if (s.pregnantSince > 0) add("Pregnancy recorded from" to Dates.shortYear(s.pregnantSince))
                Mode.PERI -> all.lastOrNull()?.let { add("Days since last period ended" to (today - it.end).coerceAtLeast(0).toString()) }
                else -> {}
            }
        }

        val heavyDays = inRange.filter { d -> d.tags.any { it.startsWith("heavy.") } }
        val counts = buildList {
            val long = finished.count { it.length > 7 }
            if (long > 0) add("Periods lasting more than 7 days: $long of ${finished.size}")
            val short = usable.count { it < 21 }; val wide = usable.count { it > 35 }
            if (short > 0) add("Cycles shorter than 21 days: $short of ${usable.size}")
            if (wide > 0) add("Cycles longer than 35 days: $wide of ${usable.size}")
            if (heavyDays.isNotEmpty()) {
                val signs = Catalog.heavy.items.mapNotNull { item -> heavyDays.count { item.id in it.tags }.takeIf { it > 0 }?.let { "${item.label.lowercase()} ($it)" } }
                add("Days with a sign of heavy bleeding ticked: ${heavyDays.size}. ${signs.joinToString(", ").replaceFirstChar { it.uppercase() }}")
            }
            val severe = inRange.count { it.pain == 4 }; val moderate = inRange.count { it.pain == 3 }
            if (severe > 0 || moderate > 0) add("Days with pain logged as severe: $severe. As moderate: $moderate")
            val spotting = inRange.count { it.spotting && !it.period }
            if (spotting > 0) add("Days with bleeding or spotting between periods: $spotting")
            val afterSex = inRange.count { Catalog.AFTER_SEX in it.tags }
            if (afterSex > 0 && !s.firstPeriods) add("Days with bleeding after sex: $afterSex")
        }

        val tables = ArrayList<ReportTable>()
        if (eps.isNotEmpty()) {
            val rows = eps.map { e ->
                val next = all.firstOrNull { it.start > e.start }
                val logs = (e.start..e.end).mapNotNull { days[it] }
                listOf(
                    Dates.shortYear(e.start),
                    if (e.end >= today - Cycle.MERGE_GAP) "Under way" else e.length.toString(),
                    next?.let { (it.start - e.start).toString() } ?: "",
                    Catalog.flow.getOrNull((logs.maxOfOrNull { it.flow } ?: 0) - 1) ?: "",
                    Catalog.pain.getOrNull((logs.maxOfOrNull { it.pain } ?: 0) - 1) ?: "",
                    logs.count { d -> d.tags.any { it.startsWith("heavy.") } }.takeIf { it > 0 }?.toString() ?: "",
                )
            }
            tables += ReportTable("Periods", listOf("Started", "Days", "Days to next", "Heaviest flow", "Worst pain", "Heavy-sign days"), rows,
                listOf(0.22f, 0.12f, 0.16f, 0.18f, 0.16f, 0.16f), "\"Days to next\" is counted from the first day of one period to the first day of the next.")
        }

        val patterns = Insights.patterns(days, all).associateBy { it.id }
        val tagDays = HashMap<String, Int>()
        for (d in inRange) for (t in d.tags) if (t.startsWith("sym.") || t.startsWith("mood.") || t.startsWith("peri.") || t == "dis.unusual") tagDays[t] = (tagDays[t] ?: 0) + 1
        if (tagDays.isNotEmpty()) {
            val rows = tagDays.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { Catalog.label(it.key) }).take(14).map { (id, n) ->
                listOf(Catalog.label(id), n.toString(), patterns[id]?.reading?.takeIf { it != "No clear pattern yet" }?.replace("your period", "a period") ?: "")
            }
            tables += ReportTable("Symptoms and mood", listOf("Logged", "Days", "When in the cycle"), rows, listOf(0.42f, 0.14f, 0.44f),
                "\"When in the cycle\" is filled in only where the same thing was logged in at least 2 cycles.")
        }

        if (s.pmsDiary && s.pmsStart > 0) {
            val sum = Pms.summary(days, all, s.pmsStart, today)
            if (sum.rows.isNotEmpty()) {
                val rows = sum.rows.filter { it.before > 0f || it.after > 0f }.map { listOf(it.label, "%.1f".format(java.util.Locale.UK, it.before), "%.1f".format(java.util.Locale.UK, it.after)) }
                if (rows.isNotEmpty()) tables += ReportTable("PMS diary", listOf("Rated daily", "Week before a period", "Week after it ended"), rows, listOf(0.46f, 0.27f, 0.27f),
                    "Average rating: 0 none, 1 mild, 2 moderate, 3 severe. From ${Dates.shortYear(s.pmsStart)}, across ${sum.comparisons} ${if (sum.comparisons == 1) "period" else "periods"} and ${sum.daysRecorded} rated days.")
            }
        }

        if (!s.firstPeriods) {
            val tests = inRange.flatMap { d -> d.tags.filter { it.startsWith("test.") }.sorted().map { listOf(Dates.shortYear(d.day), Catalog.label(it)) } }
            if (tests.isNotEmpty()) tables += ReportTable("Tests logged", listOf("Date", "Result"), tests, listOf(0.3f, 0.7f))
        }

        val notes = if (o.notes) inRange.filter { it.note.isNotBlank() }.map { Dates.shortYear(it.day) to it.note.trim() } else emptyList()

        return Report(
            title = "Period and cycle record",
            name = o.name.trim().take(60),
            made = "Made on ${Dates.shortYear(today)}",
            covers = "Covers ${Dates.shortYear(from)} to ${Dates.shortYear(today)} (${o.months} months)",
            facts = facts, counts = counts, tables = tables, notes = notes, footer = FOOTER,
        )
    }
}
