// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle.logic

import uk.jj.quietcycle.data.DayLog
import uk.jj.quietcycle.data.Mode
import uk.jj.quietcycle.data.Settings

/** A gentle "worth mentioning to a GP" card. Each one restates published NHS advice; none is a diagnosis. */
data class Prompt(val id: String, val title: String, val body: String, val source: String)

object Advice {
    /** A hidden card stays hidden for this long. */
    const val SNOOZE_DAYS = 60L
    private const val LOOK_BACK = 90L
    private const val YEAR = 365L
    private const val RECENT = 14L

    /** Cards about bleeding that should always be seen: urgent rather than routine, shown first and never hidden. */
    val ALWAYS_SHOWN = setOf("pregbleed", "postmeno")

    /** Every card that applies, whether or not it has been hidden. Pure, so it can be tested. */
    fun all(days: Map<Long, DayLog>, f: Forecast, s: Settings): List<Prompt> {
        val out = ArrayList<Prompt>()
        val today = f.today
        val eps = f.episodes

        if (s.mode == Mode.PREGNANT) {
            // While pregnant the period cards do not apply. Any bleeding of any kind gets one clear, urgent card.
            if (days.values.any { it.day >= maxOf(s.pregnantSince, today - RECENT) && it.day <= today && bled(it) }) out += pregnancyBleeding()
            return out
        }
        // A period that ended at least two days ago is treated as finished.
        val finished = eps.filter { it.end < today - 1 }
        val lastTwo = eps.takeLast(2)

        if (finished.size >= 2 && finished.takeLast(2).all { it.length > 7 }) out += Prompt(
            "long", "Periods longer than 7 days",
            "Your last two periods each lasted more than 7 days. NHS advice is to see a GP if your periods last longer than 7 days. " +
                "A GP can look for a cause and talk through what could help.",
            "NHS: Irregular periods",
        )

        if (s.mode == Mode.PERI) {
            val last = eps.lastOrNull()
            if (last != null && today - last.end >= YEAR) out += Prompt(
                "meno12", "12 months without a period",
                "It has been 12 months or more since your last logged period. The NHS describes menopause as when you have not had a period for 12 months. " +
                    "If you have any bleeding from now on, even once or only a little, NHS advice is to see a GP.",
                "NHS: Menopause symptoms",
            )
            if (bleedingAfterAYear(days, today)) out += Prompt(
                "postmeno", "Bleeding after 12 months without a period",
                "You have logged bleeding after 12 months or more without a period. NHS advice is to see a GP about any bleeding after the menopause, " +
                    "even if it has only happened once or there is only a small amount of blood.",
                "NHS: Postmenopausal bleeding",
            )
        }

        if (!s.hormonal && !s.firstPeriods && s.mode != Mode.PERI) {
            val lengths = Cycle.cycleLengths(eps).takeLast(3)
            val short = lengths.count { it < 21 }
            val long = lengths.count { it > 35 }
            if (lengths.size >= 2 && short + long >= 2) out += Prompt(
                "irregular", "Cycles outside 21 to 35 days",
                "${short + long} of your last ${lengths.size} cycles were " +
                    (if (short > 0 && long > 0) "shorter than 21 days or longer than 35 days" else if (short > 0) "shorter than 21 days" else "longer than 35 days") +
                    ". The NHS describes periods as irregular when the gap between them is less than 21 days or more than 35 days, and suggests speaking to a GP. " +
                    "Irregular periods are not usually a sign of a problem.",
                "NHS: Irregular periods",
            )
            val last = eps.lastOrNull()
            if (last != null && today - last.start > 3L * f.stats.centre + f.stats.halfWidth) out += Prompt(
                "missed", "No period logged for a while",
                "It has been ${today - last.start} days since your last logged period started. If you have missed your period 3 times in a row, " +
                    "NHS advice is to see a GP. If you have had periods and not logged them, you can add them in the calendar.",
                "NHS: Missed or late periods",
            )
        }

        if (lastTwo.size == 2 && lastTwo.all { e -> (e.start..e.end).any { d -> days[d]?.tags?.any { it.startsWith("heavy.") } == true } }) out += Prompt(
            "heavy", "Signs of heavy periods",
            "You have logged signs of a heavy period in each of your last two periods. Heavy periods are common and can be normal for you, " +
                "but the NHS says to see a GP if they are affecting your life or you have had them for some time. Treatment can help.",
            "NHS: Heavy periods",
        )

        if (lastTwo.size == 2 && lastTwo.all { e -> (e.start..e.end).any { d -> days[d]?.pain == 4 } }) out += Prompt(
            "pain", "Severe period pain",
            "You have logged severe pain during each of your last two periods. NHS advice is to see a GP if you have severe pain during your periods.",
            "NHS: Heavy periods",
        )

        val recent = days.values.filter { it.day in (today - LOOK_BACK)..today }
        val between = recent.count { it.spotting && !it.period }
        val afterSex = !s.firstPeriods && recent.any { Catalog.AFTER_SEX in it.tags }
        if (between >= 1 || afterSex) out += Prompt(
            "between", if (afterSex) "Bleeding after sex" else "Bleeding between periods",
            (if (afterSex) "You have logged bleeding after sex in the last three months. "
            else if (between == 1) "You have logged bleeding between periods. "
            else "You have logged bleeding between periods on $between days in the last three months. ") +
                "NHS advice is to see a GP if you bleed between periods or after sex, so that the cause can be checked.",
            "NHS: What causes bleeding between periods?",
        )
        return out
    }

    /** Any kind of bleeding logged on a day: a period, spotting or bleeding after sex. */
    fun bled(d: DayLog): Boolean = d.period || d.spotting || Catalog.AFTER_SEX in d.tags

    /** The words used wherever bleeding in pregnancy is logged, the same on Today and on the logging screen. */
    const val PREGNANCY_URGENT = "Call 999 if the bleeding is heavy, or if you are bleeding and have severe tummy pain, shoulder pain, or feel sick, faint or dizzy."

    fun pregnancyBleeding() = Prompt(
        "pregbleed", "Bleeding in pregnancy",
        "You have logged bleeding in the last two weeks while pregnancy mode is on. Bleeding in pregnancy is not always serious, but the NHS says it is important to get advice from a healthcare professional. " +
            "Call your maternity unit if you have the number, or an early pregnancy unit if you are under 20 weeks. Call NHS 111 if you cannot reach either. " +
            PREGNANCY_URGENT,
        "NHS: Vaginal bleeding in pregnancy",
    )

    /**
     * True when bleeding of any kind (a period, spotting or bleeding after sex) has been logged in the last three months
     * after a gap of 12 months or more with no bleeding logged, and there was bleeding logged before that gap.
     */
    fun bleedingAfterAYear(days: Map<Long, DayLog>, today: Long): Boolean {
        val runs = Cycle.episodes(days.values.filter { it.day <= today && bled(it) }.map { it.day })
        if (runs.size < 2) return false
        val last = runs.last(); val prev = runs[runs.size - 2]
        return last.start - prev.end >= YEAR && today - last.start <= LOOK_BACK
    }

    /** The cards to show today: everything that applies and has not been hidden in the last 60 days. */
    fun prompts(days: Map<Long, DayLog>, f: Forecast, s: Settings): List<Prompt> =
        all(days, f, s).filter { p -> p.id in ALWAYS_SHOWN || s.hiddenPrompts[p.id]?.let { f.today - it >= SNOOZE_DAYS } ?: true }
}
