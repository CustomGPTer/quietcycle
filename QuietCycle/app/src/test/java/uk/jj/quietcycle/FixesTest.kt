// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uk.jj.quietcycle.data.DayLog
import uk.jj.quietcycle.data.Mode
import uk.jj.quietcycle.data.Sealer
import uk.jj.quietcycle.data.Settings
import uk.jj.quietcycle.data.Store
import uk.jj.quietcycle.logic.Advice
import uk.jj.quietcycle.logic.CardOptions
import uk.jj.quietcycle.logic.Catalog
import uk.jj.quietcycle.logic.Cycle
import uk.jj.quietcycle.logic.Csv
import uk.jj.quietcycle.logic.Pms
import uk.jj.quietcycle.logic.Pregnancy
import uk.jj.quietcycle.logic.ReportOptions
import uk.jj.quietcycle.logic.Reports
import uk.jj.quietcycle.logic.ShareCards
import uk.jj.quietcycle.logic.Units
import java.io.File
import java.nio.file.Files
import java.time.LocalDate

/** Checks for the fixes in 1.0.3, one or more per issue. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FixesTest {
    private val today = LocalDate.of(2026, 11, 21).toEpochDay()
    private val plain = Settings(onboarded = true)
    private fun dir() = Files.createTempDirectory("q").toFile()

    private class Xor : Sealer {
        override fun seal(plain: ByteArray) = plain.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
        override fun open(sealed: ByteArray) = seal(sealed)
    }
    private class Broken : Sealer {
        var fail = true
        override fun seal(plain: ByteArray): ByteArray { if (fail) error("no key"); return plain.map { (it.toInt() xor 0x5A).toByte() }.toByteArray() }
        override fun open(sealed: ByteArray) = sealed.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
    }
    private class FailOnceOpen : Sealer {
        var fail = true
        override fun seal(plain: ByteArray) = plain.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
        override fun open(sealed: ByteArray): ByteArray { if (fail) error("key not ready"); return seal(sealed) }
    }

    // QC-01: bleeding in pregnancy mode never resets the count of weeks.
    @Test fun pregnancyWeeksIgnoreBleedingLoggedDuringThePregnancy() {
        val lmp = today - 70
        val s = plain.copy(mode = Mode.PREGNANT, pregnantSince = today - 40)
        val d = diary(listOf(lmp)) + (today to DayLog(today, spotting = true))
        val f = Cycle.forecast(d, s, today)
        assertEquals(lmp, f.cycleStart); assertEquals(10, Pregnancy.weeks(f.cycleStart!!, today))
        // Even a period day logged during the pregnancy (as older versions did) does not move the date.
        val older = diary(listOf(lmp)) + (today to DayLog(today, period = true))
        assertEquals(lmp, Cycle.forecast(older, s, today).cycleStart)
        // The share card and the bleeding card agree.
        assertEquals("10", ShareCards.build(Cycle.forecast(older, s, today), s, CardOptions()).big)
        assertTrue(Advice.prompts(older, Cycle.forecast(older, s, today), s).any { it.id == "pregbleed" })
    }

    // QC-02: a failed seal never writes the diary in plain text, and the old copy stays.
    @Test fun aFailedSealKeepsTheOldEncryptedCopy() {
        val f = File(dir(), "q.dat")
        val sealer = Broken().apply { fail = false }
        val st = Store(f, sealer)
        st.saveDay(DayLog(today, note = "first")); st.flush()
        val before = f.readBytes()
        sealer.fail = true
        st.saveDay(DayLog(today, note = "secret note")); st.flush()
        assertTrue(st.saveFailed.value)
        assertTrue(before.contentEquals(f.readBytes()))
        assertFalse(String(f.readBytes()).contains("secret"))
        assertFalse(File(f.parentFile, "q.dat.tmp").exists())
        sealer.fail = false
        assertTrue(st.retrySave()); assertFalse(st.saveFailed.value)
        assertEquals("secret note", Store(f, Broken().apply { fail = false }).days.value[today]!!.note)
    }

    // QC-02: an older plain file is sealed again once the key works.
    @Test fun anOldPlainFileIsSealedAgain() {
        val f = File(dir(), "q.dat")
        Store(f, null).apply { saveDay(DayLog(today, note = "plain")); flush() }
        assertEquals('P'.code.toByte(), f.readBytes()[0])
        Store(f, Xor()).flush()
        assertEquals('E'.code.toByte(), f.readBytes()[0])
    }

    // QC-03: a diary that cannot be read is not treated as a new one, and nothing is written over it.
    @Test fun anUnreadableDiaryIsNotMistakenForANewInstall() {
        val f = File(dir(), "q.dat")
        Store(f, Xor()).apply { saveDay(DayLog(today, note = "keep me")); updateSettings { it.copy(onboarded = true, lockEnabled = true) }; flush() }
        val bytes = f.readBytes()
        val sealer = FailOnceOpen()
        val st = Store(f, sealer)
        assertTrue(st.loadFailed.value)
        st.updateSettings { it.copy(onboarded = true) }; st.saveDay(DayLog(today, note = "new")); st.flush()
        assertTrue(bytes.contentEquals(f.readBytes()))
        sealer.fail = false
        assertTrue(st.retryLoad())
        assertEquals("keep me", st.days.value[today]!!.note); assertTrue(st.settings.value.lockEnabled)
    }

    // QC-06: clearing removes recovery copies.
    @Test fun clearingRemovesRecoveryCopies() {
        val d = dir(); val f = File(d, "q.dat")
        f.writeBytes(byteArrayOf('E'.code.toByte(), 1, 2, 3))
        val st = Store(f, FailOnceOpen())
        assertTrue(d.listFiles()!!.any { it.name.startsWith("q.dat.unreadable-") })
        st.clearAll()
        assertFalse(d.listFiles()!!.any { it.name.startsWith("q.dat.unreadable-") })
        assertFalse(st.loadFailed.value)
    }

    // QC-07: setup records only the start day it was given.
    @Test fun anUnconfirmedStartDayIsLeftOutOfTheUsualLength() {
        val start = today - 14
        val s = plain.copy(typicalPeriod = 0, unconfirmedStart = start)
        val f = Cycle.forecast(mapOf(start to DayLog(start, period = true)), s, today)
        assertEquals(5, f.stats.periodLength)
        assertEquals(1, f.episodes.single().length)
    }

    // QC-08: a restore that cannot be saved is undone and reported.
    @Test fun aRestoreThatCannotBeSavedLeavesTheDiaryAlone() {
        val f = File(dir(), "q.dat")
        val sealer = Broken().apply { fail = false }
        val st = Store(f, sealer)
        st.saveDay(DayLog(today, note = "mine")); st.flush()
        val backup = Store(File(dir(), "b.dat"), null).apply { saveDay(DayLog(today - 3, note = "theirs")) }.exportJson()
        sealer.fail = true
        try { st.importJson(backup); fail("should not report success") } catch (_: java.io.IOException) {}
        assertEquals("mine", st.days.value[today]!!.note); assertNull(st.days.value[today - 3])
    }

    // QC-04, QC-05, QC-30: bleeding prompts.
    @Test fun bleedingAfterSexInPregnancyGetsTheUrgentCard() {
        val s = plain.copy(mode = Mode.PREGNANT, pregnantSince = today - 30)
        val d = diary(listOf(today - 60)) + (today to DayLog(today, tags = setOf(Catalog.AFTER_SEX)))
        val p = Advice.prompts(d, Cycle.forecast(d, s, today), s).single { it.id == "pregbleed" }
        assertTrue(p.body.contains("feel sick"))
        assertTrue("pregbleed" in Advice.ALWAYS_SHOWN)
    }

    @Test fun spottingAloneAfterAYearShowsTheDedicatedCard() {
        val s = plain.copy(mode = Mode.PERI, hiddenPrompts = mapOf("meno12" to today - 1))
        val d = diary(listOf(today - 374)) + (today to DayLog(today, spotting = true))
        assertTrue(Advice.prompts(d, Cycle.forecast(d, s, today), s).any { it.id == "postmeno" })
        assertFalse(Advice.prompts(diary(listOf(today - 374)), Cycle.forecast(diary(listOf(today - 374)), s, today), s).any { it.id == "postmeno" })
    }

    @Test fun oneSpottingDayShowsTheBetweenCardWithTheRightSource() {
        val d = diary(startsFor(today - 10, listOf(28, 28))) + (today - 20 to DayLog(today - 20, spotting = true))
        val p = Advice.prompts(d, Cycle.forecast(d, plain, today), plain).single { it.id == "between" }
        assertTrue(p.source.contains("between periods"))
        assertFalse(p.body.contains("1 days"))
    }

    // QC-11: the same rules for a period day from every screen.
    @Test fun periodOnAndOffFollowTheSameRulesEverywhere() {
        val st = Store(File(dir(), "q.dat"), null)
        st.saveDay(DayLog(today, spotting = true))
        st.setPeriod(today, true)
        assertFalse(st.day(today).spotting); assertTrue(st.day(today).period)
        st.saveDay(st.day(today).copy(tags = setOf("heavy.clots", "sym.cramps"), flow = 3))
        st.setPeriodDays(emptySet(), setOf(today))
        assertEquals(DayLog(today, tags = setOf("sym.cramps")), st.day(today))
    }

    // QC-12, QC-13: the report.
    @Test fun aReportWithOnlyPainIsNotCalledEmpty() {
        val d = mapOf(today - 3 to DayLog(today - 3, pain = 4))
        val r = Reports.build(d, plain, today, ReportOptions(3))
        assertFalse(r.isEmpty); assertEquals(1, r.loggedDays)
        assertTrue(Reports.build(emptyMap(), plain, today, ReportOptions(3)).isEmpty)
    }

    @Test fun aPeriodThatCrossesTheStartOfTheReportIsShown() {
        val from = LocalDate.ofEpochDay(today).minusMonths(3).toEpochDay()
        val d = diary(listOf(from - 2), 5)
        val r = Reports.build(d, plain, today, ReportOptions(3))
        val periods = r.tables.first { it.title == "Periods" }
        assertTrue(periods.rows.single()[0].endsWith("*"))
    }

    // QC-14, QC-15: PMS comparisons.
    @Test fun pmsNeedsRatingsOnBothSidesOfTheSamePeriod() {
        val starts = startsFor(today - 30, listOf(28, 28))
        var d = diary(starts)
        d = d + (starts[1] - 3 to DayLog(starts[1] - 3, pms = mapOf("pms.low" to 3)))
        d = d + (starts[2] + 7 to DayLog(starts[2] + 7, pms = mapOf("pms.low" to 0)))
        val sum = Pms.summary(d, Cycle.episodes(d.values.filter { it.period }.map { it.day }), starts[0], today)
        assertEquals(0, sum.comparisons); assertTrue(sum.rows.isEmpty()); assertTrue(sum.elapsed >= 2)
    }

    @Test fun anItemNotRatedIsNotCountedAsNone() {
        val starts = startsFor(today - 30, listOf(28))
        var d = diary(starts)
        d = d + (starts[1] - 3 to DayLog(starts[1] - 3, pms = mapOf("pms.low" to 3)))
        d = d + (starts[1] - 2 to DayLog(starts[1] - 2, pms = mapOf("pms.low" to 1, "pms.tired" to 2)))
        d = d + (starts[1] + 6 to DayLog(starts[1] + 6, pms = mapOf("pms.low" to 1, "pms.tired" to 2)))
        val sum = Pms.summary(d, Cycle.episodes(d.values.filter { it.period }.map { it.day }), starts[0], today)
        val low = sum.rows.first { it.id == "pms.low" }
        assertEquals(2f, low.before, 0.001f)
        val tired = sum.rows.first { it.id == "pms.tired" }
        assertEquals(2f, tired.before, 0.001f)   // averaged over the one day it was rated, not two
        assertFalse(sum.rows.any { it.id == "pms.headache" })
    }

    // QC-16: tests stay hidden in first-periods mode.
    @Test fun firstPeriodsModeHidesTestsInSummariesAndTheSpreadsheet() {
        val d = mapOf(today to DayLog(today, tags = setOf("test.preg_neg")))
        val young = plain.copy(firstPeriods = true)
        assertTrue(Catalog.summary(d[today]!!, young).isEmpty())
        assertFalse(Csv.build(d, young).contains("Tests"))
        assertTrue(Catalog.summary(d[today]!!, plain).isNotEmpty())
        assertTrue(Csv.build(d, plain).contains("Tests"))
    }

    // QC-17: the share card.
    @Test fun theShareCardOnlyShowsWhatIsSwitchedOn() {
        val s = plain.copy(mode = Mode.PREGNANT, pregnantSince = today - 10)
        val d = diary(listOf(today - 70))
        val off = ShareCards.build(Cycle.forecast(d, s, today), s, CardOptions(day = false, next = false))
        assertEquals("Update", off.heading)
        val inPeriod = diary(startsFor(today - 1, listOf(28, 28)))
        val card = ShareCards.build(Cycle.forecast(inPeriod, plain, today), plain, CardOptions(day = false, next = true))
        assertFalse(card.lines.any { it.startsWith("Period day") })
        val withBleed = ShareCards.build(Cycle.forecast(inPeriod, plain, today), plain, CardOptions(day = false, next = true, bleeding = true))
        assertTrue(withBleed.lines.any { it.startsWith("Period day") })
    }

    // QC-18: decimal commas and invalid values.
    @Test fun weightReadsADecimalCommaAndRejectsNonsense() {
        assertEquals(65500, Units.parseKg("65,5")); assertEquals(65500, Units.parseKg("65.5"))
        assertNull(Units.parseKg("655")); assertNull(Units.parseKg("6.5.5")); assertNull(Units.parseKg("abc"))
    }
}
