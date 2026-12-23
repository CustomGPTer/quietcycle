// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uk.jj.quietcycle.data.DayLog
import uk.jj.quietcycle.data.Mode
import uk.jj.quietcycle.data.Sealer
import uk.jj.quietcycle.data.Settings
import uk.jj.quietcycle.data.Store
import uk.jj.quietcycle.data.ThemeMode
import uk.jj.quietcycle.logic.Advice
import uk.jj.quietcycle.logic.Catalog
import uk.jj.quietcycle.logic.Confidence
import uk.jj.quietcycle.logic.Cycle
import uk.jj.quietcycle.logic.Dates
import uk.jj.quietcycle.logic.Episode
import uk.jj.quietcycle.logic.Insights
import uk.jj.quietcycle.logic.Phase
import uk.jj.quietcycle.logic.Pms
import uk.jj.quietcycle.logic.Pregnancy
import uk.jj.quietcycle.logic.Units
import uk.jj.quietcycle.logic.Pin
import java.io.File
import java.nio.file.Files
import java.time.LocalDate

/** Builds a diary from period start days and a period length. */
fun diary(starts: List<Long>, length: Int = 5): Map<Long, DayLog> =
    starts.flatMap { s -> (0 until length).map { s + it } }.associateWith { DayLog(it, period = true) }

/** Period starts that give the listed cycle lengths, the last one starting [lastStart]. */
fun startsFor(lastStart: Long, lengths: List<Int>): List<Long> {
    val out = ArrayList<Long>(); var s = lastStart; out += s
    for (l in lengths.reversed()) { s -= l; out += s }
    return out.sorted()
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LogicTest {
    private val today = LocalDate.of(2026, 11, 21).toEpochDay()
    private val plain = Settings(onboarded = true)

    // ---- Episodes and cycle lengths ----

    @Test fun periodDaysTwoClearDaysApartAreOnePeriod() {
        val e = Cycle.episodes(listOf(100, 101, 102, 105))
        assertEquals(listOf(Episode(100, 105)), e)
    }

    @Test fun periodDaysThreeClearDaysApartAreTwoPeriods() {
        val e = Cycle.episodes(listOf(100, 101, 105, 106))
        assertEquals(listOf(Episode(100, 101), Episode(105, 106)), e)
    }

    @Test fun cycleLengthRunsFromStartToStart() {
        assertEquals(listOf(28, 30), Cycle.cycleLengths(listOf(Episode(0, 4), Episode(28, 33), Episode(58, 60))))
        assertEquals(5, Episode(10, 14).length)
    }

    @Test fun medianTakesTheMiddleAndRoundsHalvesUp() {
        assertEquals(28, Cycle.median(listOf(31, 27, 28)))
        assertEquals(29, Cycle.median(listOf(27, 28, 29, 31)))   // 28.5 rounds up
        assertEquals(28, Cycle.median(listOf(28)))
    }

    // ---- Statistics ----

    @Test fun withNothingLoggedTheAverageIsUsedAndFlagged() {
        val st = Cycle.stats(emptyList(), 0, 0, today)
        assertEquals(28, st.centre); assertEquals(4, st.halfWidth); assertEquals(5, st.periodLength)
        assertEquals(Confidence.LOW, st.confidence); assertTrue(st.usedDefault); assertFalse(st.usedTypical)
    }

    @Test fun theUsersOwnAnswerIsUsedUntilThereIsData() {
        val st = Cycle.stats(emptyList(), 31, 4, today)
        assertEquals(31, st.centre); assertEquals(4, st.periodLength); assertTrue(st.usedTypical); assertFalse(st.usedDefault)
    }

    @Test fun theUsersAnswerStopsCountingOnceThreeCyclesAreLogged() {
        val eps = Cycle.episodes(diary(startsFor(today - 40, listOf(27, 28, 31))).keys)
        val st = Cycle.stats(eps, 40, 0, today)
        assertEquals(listOf(27, 28, 31), st.lengths)
        assertEquals(28, st.centre); assertFalse(st.usedTypical)
        assertEquals(27, st.lo); assertEquals(31, st.hi); assertEquals(2, st.halfWidth)
        assertEquals(Confidence.MEDIUM, st.confidence)
    }

    @Test fun sixSteadyCyclesGiveAStrongEstimate() {
        val eps = Cycle.episodes(diary(startsFor(today - 40, listOf(28, 29, 28, 27, 28, 29))).keys)
        val st = Cycle.stats(eps, 0, 0, today)
        assertEquals(Confidence.HIGH, st.confidence); assertEquals(28, st.centre); assertEquals(1, st.halfWidth)
    }

    @Test fun onlyTheLastSixCyclesCount() {
        val eps = Cycle.episodes(diary(startsFor(today - 40, listOf(40, 40, 28, 28, 28, 28, 28, 28))).keys)
        val st = Cycle.stats(eps, 0, 0, today)
        assertEquals(6, st.n); assertEquals(28, st.lo); assertEquals(28, st.hi); assertEquals(1, st.halfWidth)
    }

    @Test fun cyclesThatVaryWidelyAreSaidToVary() {
        val eps = Cycle.episodes(diary(startsFor(today - 40, listOf(24, 34, 29))).keys)
        val st = Cycle.stats(eps, 0, 0, today)
        assertEquals(Confidence.VARIES, st.confidence); assertEquals(10, st.spread); assertEquals(5, st.halfWidth); assertEquals(29, st.centre)
    }

    @Test fun theRangeIsNeverWiderThanSevenDaysEitherSide() {
        val eps = Cycle.episodes(diary(startsFor(today - 40, listOf(21, 45, 30))).keys)
        assertEquals(7, Cycle.stats(eps, 0, 0, today).halfWidth)
    }

    @Test fun aGapThatLooksLikeMissedLoggingIsLeftOut() {
        val eps = Cycle.episodes(diary(startsFor(today - 40, listOf(28, 95, 29, 27))).keys)
        val st = Cycle.stats(eps, 0, 0, today)
        assertEquals(listOf(28, 29, 27), st.lengths); assertEquals(28, st.centre)
    }

    @Test fun usualPeriodLengthComesFromFinishedPeriodsOnly() {
        val days = diary(listOf(today - 60), 6) + diary(listOf(today - 32), 4) + diary(listOf(today - 1), 2)
        val st = Cycle.stats(Cycle.episodes(days.keys), 0, 0, today)
        assertEquals(5, st.periodLength)   // middle of 6 and 4; the period still under way is not counted
    }

    // ---- Forecast ----

    @Test fun nothingIsForecastBeforeTheFirstPeriod() {
        val f = Cycle.forecast(emptyMap(), plain, today)
        assertNull(f.next); assertNull(f.cycleDay); assertTrue(f.fertile.isEmpty()); assertFalse(f.inPeriod)
    }

    @Test fun nextPeriodIsLastStartPlusTheUsualCycleWithARange() {
        val start = today - 11
        val f = Cycle.forecast(diary(startsFor(start, listOf(27, 28, 31))), plain, today)
        assertEquals(12, f.cycleDay); assertFalse(f.inPeriod)
        val n = f.next!!
        assertEquals(start + 28, n.likely); assertEquals(start + 26, n.early); assertEquals(start + 30, n.late)
        assertEquals(0, f.lateBy); assertEquals(6, f.upcoming.size)
        assertEquals(start + 56, f.upcoming[1].likely)
        assertTrue(f.upcoming[1].late - f.upcoming[1].early > n.late - n.early)   // further ahead is less certain
    }

    @Test fun ovulationAndFertileDaysFollowTheNhsFigures() {
        // One steady 28-day pattern: ovulation 10 to 16 days before the next period, sperm up to 7 days, egg about a day.
        val start = today - 3
        val f = Cycle.forecast(diary(startsFor(start, listOf(28, 28, 28))), plain, today)
        val e = f.fertile.first()
        assertEquals(start + 28 - 16, e.ovEarly)   // cycle day 13
        assertEquals(start + 28 - 10, e.ovLate)    // cycle day 19
        assertEquals(e.ovEarly - 7, e.start)       // cycle day 6
        assertEquals(e.ovLate + 1, e.end)          // cycle day 20
    }

    @Test fun variedCyclesWidenTheFertileEstimate() {
        val start = today - 3
        val f = Cycle.forecast(diary(startsFor(start, listOf(26, 32, 29))), plain, today)
        val e = f.fertile.first()
        assertEquals(start + 26 - 16, e.ovEarly)   // from the shortest cycle
        assertEquals(start + 32 - 10, e.ovLate)    // to the longest
    }

    @Test fun veryShortCyclesNeverPutFertileDaysBeforeTheCycleStarts() {
        val start = today - 2
        val f = Cycle.forecast(diary(startsFor(start, listOf(15, 15, 15)), 3), plain, today)
        val e = f.fertile.first()
        assertTrue(e.start >= start); assertTrue(e.ovEarly >= start); assertTrue(e.ovLate >= e.ovEarly)
    }

    @Test fun noFertileEstimateOnHormonalContraceptionOrInFirstPeriodsMode() {
        val d = diary(startsFor(today - 3, listOf(28, 28, 28)))
        assertTrue(Cycle.forecast(d, plain.copy(hormonal = true), today).fertile.isEmpty())
        assertTrue(Cycle.forecast(d, plain.copy(firstPeriods = true), today).fertile.isEmpty())
        assertTrue(Cycle.forecast(d, plain.copy(showFertile = false), today).fertile.isEmpty())
        assertNotNull(Cycle.forecast(d, plain.copy(hormonal = true), today).next)   // the next bleed is still estimated
    }

    @Test fun aPeriodIsOnlyCalledLateOnceTheWholeRangeHasPassed() {
        val steady = listOf(28, 28, 28)
        val due = Cycle.forecast(diary(startsFor(today - 29, steady)), plain, today)      // range is 27 to 29 days
        assertEquals(0, due.lateBy); assertEquals(6, due.upcoming.size)
        val late = Cycle.forecast(diary(startsFor(today - 33, steady)), plain, today)
        assertEquals(5, late.lateBy); assertEquals(1, late.upcoming.size); assertEquals(1, late.fertile.size)
    }

    @Test fun periodDayAndExpectedEndWhileAPeriodIsUnderWay() {
        val d = diary(startsFor(today - 30, listOf(28, 28))) + diary(listOf(today - 1), 2)
        val f = Cycle.forecast(d, plain, today)
        assertTrue(f.inPeriod); assertEquals(2, f.periodDay); assertEquals(2, f.cycleDay)
        assertEquals(today - 1 + 5 - 1, f.expectedPeriodEnd)
        val m = Cycle.marks(f, d, today + 1)
        assertTrue(m.predicted); assertFalse(m.period)
        assertFalse(Cycle.marks(f, d, today + 4).predicted)
    }

    @Test fun periodDaysInTheFutureAreIgnored() {
        val d = diary(listOf(today - 10)) + (today + 5 to DayLog(today + 5, period = true))
        val f = Cycle.forecast(d, plain, today)
        assertEquals(1, f.episodes.size); assertEquals(11, f.cycleDay)
    }

    @Test fun calendarMarksForPredictedAndFertileDays() {
        val start = today - 3
        val d = diary(startsFor(start, listOf(28, 28, 28)))
        val f = Cycle.forecast(d, plain, today)
        assertTrue(Cycle.marks(f, d, start).period)
        assertFalse(Cycle.marks(f, d, start).fertile)
        assertTrue(Cycle.marks(f, d, start + 28).predicted)
        assertTrue(Cycle.marks(f, d, start + 32).predicted)
        assertFalse(Cycle.marks(f, d, start + 33).predicted)
        assertTrue(Cycle.marks(f, d, start + 12).ovulation)
        assertTrue(Cycle.marks(f, d, start + 7).fertile); assertFalse(Cycle.marks(f, d, start + 7).ovulation)
        assertFalse(Cycle.marks(f, d, start + 22).fertile)
        assertEquals(4, Cycle.cycleDayOf(f.episodes, today))
        assertNull(Cycle.cycleDayOf(f.episodes, start - 200))
    }

    @Test fun stillGoingIsAskedOnceAndNotAfterTheAnswer() {
        val d = diary(listOf(today - 3), 3)   // ended yesterday
        val f = Cycle.forecast(d, plain, today)
        assertTrue(Cycle.shouldAskStillGoing(f, plain))
        assertFalse(Cycle.shouldAskStillGoing(f, plain.copy(periodEndAck = today - 1)))
        val going = Cycle.forecast(d + (today to DayLog(today, period = true)), plain, today)
        assertFalse(Cycle.shouldAskStillGoing(going, plain))
        assertFalse(Cycle.shouldAskStillGoing(Cycle.forecast(diary(listOf(today - 9), 3), plain, today), plain))
    }

    // ---- Advice cards ----

    private fun ids(days: Map<Long, DayLog>, s: Settings = plain) = Advice.prompts(days, Cycle.forecast(days, s, today), s).map { it.id }

    @Test fun aNormalDiaryShowsNoCards() {
        assertEquals(emptyList<String>(), ids(diary(startsFor(today - 10, listOf(28, 29, 27, 28)))))
    }

    @Test fun twoPeriodsLongerThanSevenDaysShowTheCard() {
        assertTrue("long" in ids(diary(startsFor(today - 20, listOf(28, 28)), 8)))
        assertFalse("long" in ids(diary(startsFor(today - 20, listOf(28, 28)), 7)))
    }

    @Test fun cyclesOutsideTwentyOneToThirtyFiveDaysShowTheCard() {
        assertTrue("irregular" in ids(diary(startsFor(today - 10, listOf(19, 28, 20)))))
        assertTrue("irregular" in ids(diary(startsFor(today - 10, listOf(36, 40)))))
        assertFalse("irregular" in ids(diary(startsFor(today - 10, listOf(21, 35, 28)))))
        assertFalse("irregular" in ids(diary(startsFor(today - 10, listOf(19, 28, 28)))))   // one short cycle alone is not enough
        assertFalse("irregular" in ids(diary(startsFor(today - 10, listOf(19, 28, 20))), plain.copy(firstPeriods = true)))
        assertFalse("irregular" in ids(diary(startsFor(today - 10, listOf(19, 28, 20))), plain.copy(hormonal = true)))
    }

    @Test fun aLongSilenceShowsTheMissedPeriodsCard() {
        val quiet = diary(startsFor(today - 95, listOf(28, 28, 28)))
        assertTrue("missed" in ids(quiet))
        assertFalse("missed" in ids(diary(startsFor(today - 80, listOf(28, 28, 28)))))
        assertFalse("missed" in ids(quiet, plain.copy(hormonal = true)))
    }

    @Test fun heavySignsInTwoPeriodsRunningShowTheCard() {
        val base = diary(startsFor(today - 10, listOf(28, 28)))
        val one = base + (today - 10 to DayLog(today - 10, period = true, tags = setOf("heavy.clots")))
        assertFalse("heavy" in ids(one))
        val two = one + (today - 37 to DayLog(today - 37, period = true, tags = setOf("heavy.changes")))
        assertTrue("heavy" in ids(two))
    }

    @Test fun severePainInTwoPeriodsRunningShowsTheCard() {
        val base = diary(startsFor(today - 10, listOf(28, 28)))
        val two = base + (today - 9 to DayLog(today - 9, period = true, pain = 4)) + (today - 38 to DayLog(today - 38, period = true, pain = 4))
        assertTrue("pain" in ids(two))
        assertFalse("pain" in ids(base + (today - 9 to DayLog(today - 9, period = true, pain = 3)) + (today - 38 to DayLog(today - 38, period = true, pain = 4))))
    }

    @Test fun bleedingBetweenPeriodsOrAfterSexShowsTheCard() {
        val base = diary(startsFor(today - 10, listOf(28, 28)))
        // The first spotting day is enough (NHS advice has no two-day threshold).
        assertFalse("between" in ids(base))
        assertTrue("between" in ids(base + (today - 20 to DayLog(today - 20, spotting = true))))
        assertTrue("between" in ids(base + (today - 20 to DayLog(today - 20, spotting = true)) + (today - 50 to DayLog(today - 50, spotting = true))))
        assertTrue("between" in ids(base + (today - 2 to DayLog(today - 2, tags = setOf(Catalog.AFTER_SEX)))))
        assertFalse("between" in ids(base + (today - 100 to DayLog(today - 100, tags = setOf(Catalog.AFTER_SEX)))))
    }

    @Test fun aHiddenCardStaysHiddenForSixtyDaysThenReturns() {
        val d = diary(startsFor(today - 20, listOf(28, 28)), 8)
        assertFalse("long" in ids(d, plain.copy(hiddenPrompts = mapOf("long" to today - 59))))
        assertTrue("long" in ids(d, plain.copy(hiddenPrompts = mapOf("long" to today - 60))))
    }

    // ---- Storage, PIN and wording ----

    private class XorSealer : Sealer {
        override fun seal(plain: ByteArray) = plain.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
        override fun open(sealed: ByteArray) = seal(sealed)
    }

    @Test fun theDiaryIsSealedOnDiskAndReadsBackExactly() {
        val f = File(Files.createTempDirectory("q").toFile(), "quietcycle.dat")
        val s = Store(f, XorSealer())
        val log = DayLog(today, period = true, flow = 3, pain = 4, tags = setOf("sym.cramps", "mood.low", "heavy.clots"), note = "Rough day",
            water = 6, weight = 61500, sleep = 450, pms = mapOf("pms.low" to 2, "pms.tired" to 3))
        s.saveDay(log); s.saveDay(DayLog(today - 1, spotting = true))
        s.updateSettings { it.copy(onboarded = true, theme = ThemeMode.DARK, hormonal = true, typicalCycle = 30, hiddenPrompts = mapOf("long" to 5L), pinLength = 6,
            mode = Mode.PERI, wellbeing = true, stones = true, pmsDiary = true, pmsStart = 20000, pregnantSince = 20100) }
        s.flush()
        val raw = f.readBytes()
        assertEquals('E'.code.toByte(), raw[0])
        assertFalse(String(raw).contains("Rough day"))
        val back = Store(f, XorSealer())
        assertEquals(log, back.days.value[today]); assertTrue(back.days.value[today - 1]!!.spotting)
        assertEquals(s.settings.value, back.settings.value)
    }

    @Test fun anEmptyDayIsRemovedRatherThanStored() {
        val s = Store(File(Files.createTempDirectory("q").toFile(), "q.dat"), null)
        s.saveDay(DayLog(today, period = true)); s.saveDay(DayLog(today))
        assertTrue(s.days.value.isEmpty())
    }

    @Test fun editingPeriodDaysKeepsEverythingElseOnTheDay() {
        val s = Store(File(Files.createTempDirectory("q").toFile(), "q.dat"), null)
        s.saveDay(DayLog(today, period = true, flow = 2, tags = setOf("sym.cramps")))
        s.saveDay(DayLog(today - 1, period = true))
        s.setPeriodDays(on = setOf(today - 5), off = setOf(today, today - 1))
        assertEquals(DayLog(today, tags = setOf("sym.cramps")), s.days.value[today])
        assertNull(s.days.value[today - 1]); assertTrue(s.days.value[today - 5]!!.period)
    }

    @Test fun clearingKeepsOnlyTheHomeScreenIcon() {
        val s = Store(File(Files.createTempDirectory("q").toFile(), "q.dat"), null)
        s.saveDay(DayLog(today, period = true)); s.updateSettings { it.copy(launcherIcon = "moon", launcherName = "notes", sexLogging = true, lockEnabled = true) }
        s.clearAll()
        assertTrue(s.days.value.isEmpty())
        assertEquals(Settings(onboarded = true, launcherIcon = "moon", launcherName = "notes"), s.settings.value)
    }

    @Test fun aFileThatCannotBeReadIsKeptNotOverwritten() {
        val dir = Files.createTempDirectory("q").toFile()
        val f = File(dir, "q.dat"); f.writeBytes(byteArrayOf('P'.code.toByte()) + "not json".toByteArray())
        Store(f, null)
        assertTrue(dir.listFiles()!!.any { it.name.startsWith("q.dat.unreadable-") })
    }

    @Test fun pinIsCheckedAgainstASaltedHash() {
        val salt = Pin.newSalt(); val h = Pin.hash("4821", salt)
        assertTrue(Pin.check("4821", salt, h)); assertFalse(Pin.check("4822", salt, h)); assertFalse(Pin.check("4821", "", ""))
        assertFalse(h.contains("4821"))
    }

    @Test fun sexAndFertilityStayHiddenInFirstPeriodsMode() {
        val young = Settings(firstPeriods = true, sexLogging = true)
        assertFalse(young.sexVisible); assertFalse(young.fertileVisible)
        assertFalse(Catalog.visible(young).any { it.id == "sex" || it.id == "test" })
        assertTrue(Catalog.visible(Settings(sexLogging = true)).any { it.id == "sex" })
        assertFalse(Catalog.visible(Settings()).any { it.id == "sex" })
        assertEquals(listOf("test.preg_pos", "test.preg_neg"), Catalog.visible(Settings(hormonal = true)).first { it.id == "test" }.items.map { it.id })
        val log = DayLog(today, tags = setOf("sex.protected", "sym.cramps"))
        assertEquals(listOf("Cramps"), Catalog.summary(log, Settings()))
        assertEquals(listOf("Protected sex", "Cramps"), Catalog.summary(log, Settings(sexLogging = true)))
    }

    @Test fun datesReadTheWayTheyAreWrittenInTheUk() {
        val a = LocalDate.of(2026, 12, 17).toEpochDay()
        assertEquals("17 to 23 Dec", Dates.range(a, a + 6))
        assertEquals("28 Nov to 4 Dec", Dates.range(LocalDate.of(2026, 11, 28).toEpochDay(), LocalDate.of(2026, 12, 4).toEpochDay()))
        assertEquals("17 Dec", Dates.range(a, a))
        assertEquals("Saturday 21 November", Dates.full(today))
        assertEquals("1 day", Dates.days(1)); assertEquals("3 days", Dates.days(3))
    }

    // ---- Stage 2: modes, patterns, PMS diary, wellbeing ----

    @Test fun pregnancyModePausesEveryEstimate() {
        val d = diary(startsFor(today - 40, listOf(28, 28, 28)))
        val f = Cycle.forecast(d, plain.copy(mode = Mode.PREGNANT), today)
        assertTrue(f.paused); assertNull(f.next); assertTrue(f.upcoming.isEmpty()); assertTrue(f.fertile.isEmpty()); assertEquals(0, f.lateBy)
        assertEquals(today - 40, f.cycleStart)
        assertFalse(Cycle.marks(f, d, today + 10).predicted)
        assertTrue(Cycle.forecast(emptyMap(), plain.copy(mode = Mode.PREGNANT), today).paused)
        assertFalse(Cycle.forecast(d, plain.copy(mode = Mode.PLAN), today).paused)
    }

    @Test fun pregnancyIsCountedFromTheFirstDayOfTheLastPeriod() {
        val lmp = today - 59
        assertEquals(8, Pregnancy.weeks(lmp, today)); assertEquals(3, Pregnancy.extraDays(lmp, today))
        assertEquals(lmp + 37 * 7, Pregnancy.windowStart(lmp)); assertEquals(lmp + 42 * 7, Pregnancy.windowEnd(lmp))
        assertEquals(0, Pregnancy.weeks(lmp, lmp + 6)); assertEquals(1, Pregnancy.weeks(lmp, lmp + 7))
    }

    @Test fun bleedingLoggedInPregnancyModeShowsOneCardAndNoOthers() {
        val preg = plain.copy(mode = Mode.PREGNANT, pregnantSince = today - 20)
        val base = diary(startsFor(today - 60, listOf(19, 20)), 8)   // would trigger period cards in tracking mode
        assertEquals(emptyList<String>(), ids(base, preg))
        assertEquals(listOf("pregbleed"), ids(base + (today - 3 to DayLog(today - 3, spotting = true)), preg))
        assertEquals(listOf("pregbleed"), ids(base + (today to DayLog(today, period = true)), preg))
        assertEquals(emptyList<String>(), ids(base + (today - 15 to DayLog(today - 15, spotting = true)), preg))   // more than two weeks ago
        assertEquals(listOf("pregbleed"), ids(base + (today - 3 to DayLog(today - 3, spotting = true)), preg.copy(hiddenPrompts = mapOf("pregbleed" to today))))   // cannot be hidden
        assertTrue("irregular" in ids(base))
    }

    @Test fun perimenopauseModeDropsTheIrregularCardsAndWatchesForTwelveMonths() {
        val peri = plain.copy(mode = Mode.PERI)
        assertFalse("irregular" in ids(diary(startsFor(today - 10, listOf(19, 45, 20))), peri))
        assertFalse("missed" in ids(diary(startsFor(today - 120, listOf(28, 28))), peri))
        val quiet = diary(startsFor(today - 370, listOf(40, 60)))            // last period ended 366 days ago
        assertTrue("meno12" in ids(quiet, peri))
        assertFalse("meno12" in ids(diary(startsFor(today - 368, listOf(40, 60))), peri))   // ended 364 days ago
        assertFalse("meno12" in ids(quiet))                                                    // only in perimenopause mode
        // A bleed after 12 months or more without one. The earlier period ended 376 days before it.
        val bleed = diary(startsFor(today - 382, listOf(40, 60))) + (today - 2 to DayLog(today - 2, period = true))
        assertFalse("postmeno" in ids(quiet + (today - 2 to DayLog(today - 2, period = true)), peri))   // only 364 days clear
        assertTrue("postmeno" in ids(bleed, peri)); assertFalse("meno12" in ids(bleed, peri))
    }

    @Test fun perimenopauseModeAddsItsOwnSymptoms() {
        assertTrue(Catalog.visible(Settings(mode = Mode.PERI)).any { it.id == "peri" })
        assertFalse(Catalog.visible(Settings()).any { it.id == "peri" })
        assertEquals("Brain fog", Catalog.label("peri.fog"))
    }

    @Test fun daysArePlacedInTheRightPartOfTheCycle() {
        val c = Episode(100, 104) to Episode(128, 132)
        assertEquals(Phase.PERIOD, Insights.phase(100, c)); assertEquals(Phase.PERIOD, Insights.phase(104, c))
        assertEquals(Phase.OTHER, Insights.phase(105, c)); assertEquals(Phase.OTHER, Insights.phase(120, c))
        assertEquals(Phase.BEFORE, Insights.phase(121, c)); assertEquals(Phase.BEFORE, Insights.phase(127, c))
    }

    @Test fun patternsCountCyclesNotDays() {
        val starts = startsFor(today - 5, listOf(28, 28, 28, 28))
        var d = diary(starts)
        // Headache in the week before the period in three of four cycles; cramps during every period; one stray tired day.
        for (i in 1..3) for (k in 2..4) d = d + (starts[i] - k to DayLog(starts[i] - k, tags = setOf("sym.headache")))
        for (i in 0..3) d = d + (starts[i] to DayLog(starts[i], period = true, pain = 3, tags = setOf("sym.cramps")))
        d = d + (starts[1] + 10 to DayLog(starts[1] + 10, tags = setOf("sym.tired")))
        val ps = Insights.patterns(d, Cycle.episodes(d.values.filter { it.period }.map { it.day }))
        val head = ps.first { it.id == "sym.headache" }
        assertEquals(3, head.cycles); assertEquals(4, head.total); assertEquals(3, head.byPhase[Phase.BEFORE]); assertEquals(0, head.byPhase[Phase.PERIOD])
        assertEquals("Mostly in the week before your period", head.reading)
        val cramps = ps.first { it.id == "sym.cramps" }
        assertEquals(4, cramps.cycles); assertEquals("Mostly during your period", cramps.reading)
        assertEquals("Moderate or severe pain", ps.first { it.id == Insights.PAIN }.label)
        assertFalse(ps.any { it.id == "sym.tired" })   // logged in one cycle only
        assertEquals("sym.cramps", ps.first().id)
    }

    @Test fun patternsNeedTwoFullCycles() {
        val starts = startsFor(today - 5, listOf(28))
        val d = diary(starts) + (starts[0] to DayLog(starts[0], period = true, tags = setOf("sym.cramps"))) + (starts[1] to DayLog(starts[1], period = true, tags = setOf("sym.cramps")))
        assertTrue(Insights.patterns(d, Cycle.episodes(d.values.filter { it.period }.map { it.day })).isEmpty())
    }

    @Test fun pmsDiaryComparesTheWeekBeforeWithTheWeekAfter() {
        val starts = startsFor(today - 20, listOf(28, 28))
        var d = diary(starts)
        val begin = starts[1] - 10
        for (s0 in starts.drop(1)) {
            for (k in 1..7) d = d + (s0 - k to DayLog(s0 - k, pms = mapOf("pms.low" to 2, "pms.tired" to 1)))
            for (k in 5..11) d = d + (s0 + k to DayLog(s0 + k, pms = mapOf("pms.low" to 0, "pms.tired" to 1)))
        }
        val sum = Pms.summary(d, Cycle.episodes(d.values.filter { it.period }.map { it.day }), begin, today)
        assertEquals(2, sum.comparisons); assertTrue(sum.ready); assertEquals(28, sum.daysRecorded)
        val low = sum.rows.first { it.id == "pms.low" }
        assertEquals(2f, low.before, 0.001f); assertEquals(0f, low.after, 0.001f); assertTrue(low.higherBefore)
        val tired = sum.rows.first { it.id == "pms.tired" }
        assertEquals(1f, tired.before, 0.001f); assertFalse(tired.higherBefore)
        // A period whose week before fell outside the diary is not counted.
        assertEquals(1, Pms.summary(d, Cycle.episodes(d.values.filter { it.period }.map { it.day }), starts[1] - 3, today).comparisons)
        assertFalse(Pms.summary(d, emptyList(), begin, today).ready)
    }

    @Test fun weightAndSleepConvertCorrectly() {
        assertEquals("61.5 kg", Units.kg(61500))
        assertEquals(9 to 10, Units.stones(61689))            // 136 lb
        assertEquals(61689, Units.fromStones(9, 10))
        assertEquals("9 st 10 lb", Units.weight(61689, true))
        assertEquals("7 h 30 min", Units.sleep(450)); assertEquals("8 h", Units.sleep(480))
        val s = Settings(wellbeing = true)
        assertEquals(listOf("Water · 6", "Sleep · 7 h 30 min", "61.5 kg", "PMS diary"), Catalog.summary(DayLog(today, water = 6, sleep = 450, weight = 61500, pms = mapOf("pms.low" to 1)), s))
        assertEquals(emptyList<String>(), Catalog.summary(DayLog(today, water = 6), Settings()))
        assertFalse(DayLog(today, water = 1).isEmpty); assertFalse(DayLog(today, pms = mapOf("pms.low" to 0)).isEmpty)
    }

    @Test fun theAppAsksForNoInternetPermission() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertFalse(manifest.contains("android.permission.INTERNET"))
        assertFalse(manifest.contains("ACCESS_NETWORK_STATE"))
        assertTrue(manifest.contains("android:allowBackup=\"false\""))
    }
}
