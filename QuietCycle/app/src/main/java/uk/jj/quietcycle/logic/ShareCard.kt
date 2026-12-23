// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle.logic

import uk.jj.quietcycle.data.Settings

/**
 * What goes on the card a person can send to someone they choose, through their own messaging app. The app itself
 * sends nothing. The card never shows fertile days or ovulation, only what is ticked here.
 */
/** What goes on the card. Being on a period is its own choice, off unless the person turns it on. */
data class CardOptions(val day: Boolean = true, val next: Boolean = true, val note: String = "", val bleeding: Boolean = false)

data class CardSpec(
    val heading: String,
    /** The small label and large figure in the middle of the ring, or null for a plain ring. */
    val label: String?,
    val big: String?,
    /** How far round the ring to draw, 0 to 1. Nothing is drawn unless the day or week is being shown. */
    val progress: Float,
    val lines: List<String>,
    val note: String,
    val caveat: String?,
) {
    /** The same thing as plain words, sent alongside the picture for apps that show text. */
    val text: String get() = (listOfNotNull(if (label != null && big != null) "${label.lowercase().replaceFirstChar { it.uppercase() }} $big" else null) + lines + listOfNotNull(note.ifBlank { null })).joinToString(". ")
}

object ShareCards {
    const val NOTE_MAX = 80

    fun build(f: Forecast, s: Settings, o: CardOptions): CardSpec {
        val note = o.note.trim().take(NOTE_MAX)
        if (f.paused) {
            val lmp = f.cycleStart
            val w = lmp?.let { Pregnancy.weeks(it, f.today) }
            // With both details off, the heading says nothing about a pregnancy.
            val anyDetail = (o.day || o.next) && lmp != null
            return CardSpec(
                if (anyDetail) "Pregnancy update" else "Update", if (o.day && w != null) "WEEK" else null, if (o.day && w != null) "$w" else null,
                if (o.day && lmp != null) ((f.today - lmp).toFloat() / (Pregnancy.LATE_WEEKS * 7)).coerceIn(0.02f, 1f) else 0f,
                if (o.next && lmp != null) listOf("Counted from ${Dates.shortYear(lmp)}", "37 to 42 weeks: ${Dates.range(Pregnancy.windowStart(lmp), Pregnancy.windowEnd(lmp))}") else emptyList(),
                note, if (o.next && lmp != null) "Counted from the last period. A scan gives a more accurate date." else null,
            )
        }
        val day = f.cycleDay
        val showDay = o.day && day != null
        val what = if (s.hormonal) "bleed" else "period"
        val lines = buildList {
            if (o.bleeding && f.inPeriod && f.periodDay != null) add("${what.replaceFirstChar { it.uppercase() }} day ${f.periodDay}")
            val n = f.next
            if (o.next && n != null) {
                if (f.lateBy > 0) add("The estimate was around ${Dates.short(n.likely)}")
                else { add("Next $what around ${Dates.short(n.likely)}"); add("Most likely ${Dates.range(n.early, n.late)}") }
            }
        }
        val anyDetail = showDay || lines.isNotEmpty()
        return CardSpec(
            if (anyDetail) "Cycle update" else "Update", if (showDay) "DAY" else null, if (showDay) "$day" else null,
            if (showDay && day != null) (day.toFloat() / f.stats.centre).coerceIn(0.02f, 1f) else 0f,
            lines, note, if (o.next && f.next != null) "An estimate from dates. It can be wrong." else null,
        )
    }
}
