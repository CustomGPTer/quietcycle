// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle.logic

import uk.jj.quietcycle.data.DayLog
import uk.jj.quietcycle.data.Settings
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One chip that can be logged against a day. */
data class Item(val id: String, val label: String)

data class Category(val id: String, val title: String, val hint: String?, val items: List<Item>)

object Catalog {
    val flow = listOf("Light", "Medium", "Heavy")
    val pain = listOf("None", "Mild", "Moderate", "Severe")

    /** The signs the NHS lists for heavy periods, in plain words. */
    val heavy = Category(
        "heavy", "Signs of a heavy period", "Tick any that apply today.",
        listOf(
            Item("heavy.changes", "Changing a pad or tampon every 1 to 2 hours"),
            Item("heavy.double", "Using 2 products together"),
            Item("heavy.clots", "Clots larger than a 10p coin"),
            Item("heavy.leak", "Bled through to clothes or bedding"),
            Item("heavy.missed", "Had to miss work, school or plans"),
        ),
    )

    val symptoms = Category(
        "sym", "Body", null,
        listOf(
            Item("sym.cramps", "Cramps"), Item("sym.backache", "Backache"), Item("sym.headache", "Headache"),
            Item("sym.breasts", "Tender breasts"), Item("sym.bloating", "Bloating"), Item("sym.tired", "Tiredness"),
            Item("sym.spots", "Spots"), Item("sym.nausea", "Feeling sick"), Item("sym.cravings", "Cravings"),
            Item("sym.sleep", "Trouble sleeping"), Item("sym.diarrhoea", "Diarrhoea"), Item("sym.constipation", "Constipation"),
            Item("sym.aches", "Aching muscles or joints"), Item("sym.dizzy", "Dizziness"),
            Item("sym.flushes", "Hot flushes"), Item("sym.sweats", "Night sweats"),
        ),
    )

    val mood = Category(
        "mood", "Mood", null,
        listOf(
            Item("mood.calm", "Calm"), Item("mood.happy", "Happy"), Item("mood.energetic", "Energetic"),
            Item("mood.swings", "Mood swings"), Item("mood.irritable", "Irritable"), Item("mood.low", "Low"),
            Item("mood.anxious", "Anxious"), Item("mood.tearful", "Tearful"), Item("mood.overwhelmed", "Overwhelmed"),
            Item("mood.unfocused", "Hard to concentrate"),
        ),
    )

    val discharge = Category(
        "dis", "Discharge", "Discharge changes through the cycle. Around ovulation it is often clear and stretchy.",
        listOf(
            Item("dis.dry", "Dry or none"), Item("dis.sticky", "Sticky"), Item("dis.creamy", "Creamy"),
            Item("dis.watery", "Watery"), Item("dis.stretchy", "Clear and stretchy"), Item("dis.unusual", "Unusual colour or smell"),
        ),
    )

    val sex = Category(
        "sex", "Sex and intimacy", null,
        listOf(
            Item("sex.none", "No sex"), Item("sex.protected", "Protected sex"), Item("sex.unprotected", "Unprotected sex"),
            Item("sex.highdrive", "High sex drive"), Item("sex.lowdrive", "Low sex drive"), Item("sex.painful", "Pain during sex"),
        ),
    )

    val tests = Category(
        "test", "Tests", "A record for you. QuietCycle does not change its estimates from test results.",
        listOf(
            Item("test.ov_pos", "Ovulation test: positive"), Item("test.ov_neg", "Ovulation test: negative"),
            Item("test.preg_pos", "Pregnancy test: positive"), Item("test.preg_neg", "Pregnancy test: negative"),
        ),
    )

    /** Shown only in perimenopause mode. Each is on the NHS list of menopause and perimenopause symptoms. */
    val peri = Category(
        "peri", "Perimenopause", null,
        listOf(
            Item("peri.fog", "Brain fog"), Item("peri.palpitations", "Palpitations"), Item("peri.dryness", "Vaginal dryness"),
            Item("peri.bladder", "Needing to pee more often"), Item("peri.skin", "Dry or itchy skin"), Item("peri.libido", "Lower sex drive"),
        ),
    )

    /** The daily PMS diary. Each item is rated None, Mild, Moderate or Severe. The symptoms are those the NHS lists for PMS. */
    val pms = listOf(
        Item("pms.swings", "Mood swings"), Item("pms.low", "Low mood"), Item("pms.irritable", "Irritable"),
        Item("pms.anxious", "Anxious or on edge"), Item("pms.tired", "Tired"), Item("pms.sleep", "Trouble sleeping"),
        Item("pms.bloating", "Bloating or tummy pain"), Item("pms.breasts", "Sore breasts"), Item("pms.headache", "Headache"),
        Item("pms.appetite", "Appetite changes or cravings"), Item("pms.life", "Got in the way of daily life"),
    )
    val pmsScale = listOf("None", "Mild", "Moderate", "Severe")

    const val AFTER_SEX = "bleed.aftersex"

    /** The categories to offer, respecting what the user has chosen to hide. */
    fun visible(s: Settings): List<Category> = buildList {
        add(symptoms); add(mood)
        if (s.mode == uk.jj.quietcycle.data.Mode.PERI) add(peri)
        if (s.sexVisible) add(sex)
        add(discharge)
        if (!s.firstPeriods) add(if (s.hormonal) tests.copy(items = tests.items.filter { it.id.startsWith("test.preg") }) else tests)
    }

    private val all: Map<String, String> by lazy {
        (heavy.items + symptoms.items + mood.items + peri.items + discharge.items + sex.items + tests.items + Item(AFTER_SEX, "Bleeding after sex"))
            .associate { it.id to it.label }
    }

    fun label(id: String): String = all[id] ?: id

    /** A short, readable summary of a day for the Today and Calendar screens. */
    fun summary(log: DayLog, s: Settings): List<String> = buildList {
        if (log.period) add(if (log.flow in 1..3) "Period · ${flow[log.flow - 1].lowercase()}" else "Period")
        if (log.spotting) add("Spotting")
        if (log.pain >= 2) add("Pain · ${pain[log.pain - 1].lowercase()}")
        log.tags.sorted().forEach { t ->
            if (t.startsWith("sex.") && !s.sexVisible) return@forEach
            if (t == AFTER_SEX && s.firstPeriods) return@forEach
            // Tests are hidden in first-periods mode. Anything logged earlier is kept and shows again when the mode is off.
            if (t.startsWith("test.") && s.firstPeriods) return@forEach
            add(label(t))
        }
        if (s.wellbeing) {
            if (log.water > 0) add("Water · ${log.water}")
            if (log.sleep > 0) add("Sleep · ${Units.sleep(log.sleep)}")
            if (log.weight > 0) add(Units.weight(log.weight, s.stones))
        }
        if (log.pms.isNotEmpty()) add("PMS diary")
        if (log.note.isNotBlank()) add("Note")
    }
}

/** A published source the app's numbers and wording rest on. */
data class Source(val id: String, val publisher: String, val title: String, val reviewed: String, val used: String)

object Sources {
    /** The date every source below was last read and checked against the app. */
    const val CHECKED = "22 November 2026"
    const val CONTENT_VERSION = "2026.11.3"

    val all = listOf(
        Source("nhs-fertility", "NHS", "Periods and fertility in the menstrual cycle", "Reviewed 5 January 2023",
            "Cycles of 21 to 35 days are normal. Ovulation is around 10 to 16 days before the next period. Sperm can survive up to 7 days. Periods last around 2 to 7 days."),
        Source("nhs-irregular", "NHS", "Irregular periods", "Reviewed 26 July 2022",
            "Periods are irregular if the gap between them is less than 21 days or more than 35 days. See a GP if periods are irregular, last longer than 7 days, or there is bleeding between periods."),
        Source("nhs-heavy", "NHS", "Heavy periods", "Reviewed 19 September 2024",
            "The signs of heavy periods, and when to see a GP: heavy periods affecting your life or lasting some time, severe pain, bleeding between periods or after sex."),
        Source("nhs-missed", "NHS", "Missed or late periods", "Next review due 12 June 2029",
            "See a GP if you have missed your period 3 times in a row."),
        Source("nhs-problems", "NHS", "Period problems", "Reviewed 5 January 2023",
            "A period usually lasts 2 to 7 days, with the average lasting 5 days. Keeping a diary of symptoms helps a GP. Menstrual migraines usually come about 2 days before a period or in its first 3 days."),
        Source("nhs-pms", "NHS", "PMS (premenstrual syndrome)", "Reviewed 18 June 2024",
            "The symptoms of PMS. Keep a symptom diary for at least 2 menstrual cycles and take it to a GP. See a GP if things you have tried have not helped or symptoms are affecting your daily life."),
        Source("nhs-meno", "NHS", "Menopause: symptoms", "Reviewed 19 May 2026",
            "One of the first signs of perimenopause is usually a change to your periods. Menopause is when you have not had a period for 12 months. See a GP about any bleeding after that."),
        Source("nhs-pmb", "NHS", "Postmenopausal bleeding", "Read 22 November 2026",
            "Any bleeding after the menopause needs to be checked by a GP, even if it has only happened once."),
        Source("nhs-ttc", "NHS", "Trying to get pregnant", "Reviewed 2 June 2026",
            "If you are 39 or under and have sex without contraception every 2 to 3 days, it is likely you will get pregnant within a year. Speak to a GP if you have been trying for 1 year or more."),
        Source("nhs-due", "NHS", "Pregnancy due date calculator", "Reviewed 21 August 2024",
            "Pregnancy normally lasts from 37 weeks to 42 weeks from the first day of your last period. A scan at around 12 weeks estimates more accurately how many weeks pregnant you are."),
        Source("nhs-pregbleed", "NHS", "Vaginal bleeding in pregnancy", "Reviewed 17 February 2026",
            "Bleeding in pregnancy is not always serious, but it is important to get advice from a healthcare professional. Who to call, and when to call 999."),
        Source("nhs-start", "NHS", "Starting your periods", "Reviewed 5 January 2023",
            "Most periods start at around 12, between 8 and 17. They can take months to settle. Which products are safe, how to be ready, and when to see a GP."),
        Source("nhs-pain", "NHS", "Period pain", "Reviewed 18 March 2026",
            "What period pain feels like, what helps, and when to see a GP or get urgent help."),
        Source("nhs-ovpain", "NHS", "Ovulation pain", "Reviewed 17 July 2026",
            "One-sided lower tummy pain about 14 days before a period is common and usually nothing to worry about."),
        Source("nhs-discharge", "NHS", "Vaginal discharge", "Reviewed 15 February 2024",
            "What normal discharge is like, how to wash, and which changes need checking."),
        Source("nhs-tss", "NHS", "Toxic shock syndrome", "Reviewed 6 June 2023",
            "A rare, life-threatening infection that can follow tampon or menstrual cup use. The early signs and how to lower the risk."),
        Source("nhs-between", "NHS", "What causes bleeding between periods?", "Reviewed 9 October 2023",
            "Bleeding between periods is common in the first few months of hormonal contraception. See a GP or sexual health clinic about any unusual bleeding between periods."),
        Source("nhs-endo", "NHS", "Endometriosis", "Reviewed 27 August 2024",
            "What endometriosis is, its symptoms, and when to see a GP."),
        Source("nhs-pmos", "NHS", "Polyendocrine metabolic ovarian syndrome (PMOS)", "Reviewed 30 June 2026",
            "The condition that used to be called polycystic ovary syndrome (PCOS): its symptoms and when to see a GP."),
        Source("nhs-fibroids", "NHS", "Fibroids", "Reviewed 17 March 2026",
            "Common non-cancerous growths in or around the womb, their symptoms, and when to see a GP."),
        Source("nhs-adeno", "NHS", "Adenomyosis", "Reviewed 14 October 2026",
            "Where the womb lining grows into the muscle of the womb wall: symptoms and when to see a GP."),
        Source("nhs-iron", "NHS", "Iron deficiency anaemia", "Reviewed 26 January 2024",
            "Heavy periods are a very common cause. The symptoms, and treatment with iron tablets."),
        Source("nhs-thrush", "NHS", "Thrush", "Reviewed 28 July 2023",
            "The symptoms of thrush, when a pharmacist can help, and when to see a GP."),
        Source("nhs-bv", "NHS", "Bacterial vaginosis", "Reviewed 19 June 2026",
            "The symptoms of bacterial vaginosis and how it is treated."),
        Source("nhs-pid", "NHS", "Pelvic inflammatory disease", "Reviewed 17 December 2025",
            "An infection of the womb, fallopian tubes and ovaries: symptoms and when to get urgent help."),
        Source("nhs-ec", "NHS", "Emergency contraception", "Reviewed 31 January 2024",
            "The copper coil can be fitted within 5 days. Pills can be taken within 3 or 5 days depending on the type. The coil is the most effective."),
        Source("nhs-test", "NHS", "Doing a pregnancy test", "Reviewed 9 February 2022",
            "Tests are most reliable from the first day of a missed period, or at least 21 days after unprotected sex."),
        Source("nhs-sps", "NHS Specialist Pharmacy Service", "Choosing a medicine to delay periods", "Read 22 November 2026",
            "People taking the combined pill have a withdrawal bleed rather than a menstrual period."),
        Source("nhs-menotreat", "NHS", "Menopause: treatment", "Reviewed 19 May 2026",
            "HRT is the main treatment. Other options, and what the NHS says about herbal remedies."),
        Source("nhs-early", "NHS", "Early menopause", "Reviewed 11 March 2025",
            "Periods stopping before the age of 45: causes, when to see a GP, and treatment."),
        Source("samaritans", "Samaritans", "Contact a Samaritan", "Read 22 November 2026",
            "Call free on 116 123 at any time, day or night."),
        Source("nhs-conceive", "NHS", "How long it takes to get pregnant", "Read 22 November 2026",
            "Regular sex means having sex every 2 to 3 days throughout the month."),
        Source("tommys", "Tommy's", "Timing of sex for pregnancy", "Read 22 November 2026",
            "An egg lives for about 12 to 24 hours after it is released."),
        Source("bull-2019", "npj Digital Medicine", "Bull JR and others (2019). Real-world menstrual cycle characteristics of more than 600,000 menstrual cycles", "Published 27 August 2019",
            "Average cycle 29.3 days. Only about 13% of cycles are exactly 28 days. The time from ovulation to the next period varies from person to person."),
        Source("mhra", "MHRA", "Medical device stand-alone software including apps", "Read 22 November 2026",
            "Apps that simply replace a written diary to track a menstrual cycle are unlikely to be medical devices. Apps for contraception are. QuietCycle is built as a diary and is not for contraception."),
    )

    private val byId = all.associateBy { it.id }
    fun get(id: String): Source? = byId[id]
}

/** Dates as people in the UK write them. */
object Dates {
    private val dayMonth = DateTimeFormatter.ofPattern("d MMM", Locale.UK)
    private val dayMonthYear = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.UK)
    private val full = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.UK)
    private val monthYear = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.UK)

    fun date(day: Long): LocalDate = LocalDate.ofEpochDay(day)
    fun short(day: Long): String = date(day).format(dayMonth)
    fun shortYear(day: Long): String = date(day).format(dayMonthYear)
    fun full(day: Long): String = date(day).format(full)
    fun monthYear(d: LocalDate): String = d.format(monthYear)

    /** "17 to 23 Dec" or "28 Nov to 4 Dec". */
    fun range(a: Long, b: Long): String {
        val x = date(a); val y = date(b)
        return when {
            a == b -> short(a)
            x.month == y.month && x.year == y.year -> "${x.dayOfMonth} to ${short(b)}"
            else -> "${short(a)} to ${short(b)}"
        }
    }

    fun relative(day: Long, today: Long): String = when (day - today) {
        0L -> "Today"; -1L -> "Yesterday"; 1L -> "Tomorrow"; else -> full(day)
    }

    fun days(n: Int): String = if (n == 1) "1 day" else "$n days"
}
