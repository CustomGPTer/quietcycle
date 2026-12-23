// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uk.jj.quietcycle.data.DayLog
import uk.jj.quietcycle.data.Mode
import uk.jj.quietcycle.data.Sealer
import uk.jj.quietcycle.data.Store
import uk.jj.quietcycle.data.ThemeMode
import uk.jj.quietcycle.logic.Dates
import uk.jj.quietcycle.logic.Pin
import uk.jj.quietcycle.ui.Links
import uk.jj.quietcycle.ui.LockGate
import uk.jj.quietcycle.ui.Nav
import uk.jj.quietcycle.ui.Platform
import uk.jj.quietcycle.ui.QuietRoot
import uk.jj.quietcycle.ui.Route
import java.io.File
import java.nio.file.Files
import java.time.LocalDate

class FakePlatform(private val day: Long) : Platform {
    val urls = mutableListOf<String>()
    var secure: Boolean? = null
    override fun openUrl(url: String) { urls += url }
    override fun applyLauncher(icon: String, name: String) {}
    override fun canUseBiometric() = false
    override fun askBiometric(onSuccess: () -> Unit) {}
    override fun setSecure(on: Boolean) { secure = on }
    override fun today() = day
    override val versionName = "1.0.0"

    val saved = mutableListOf<Triple<String, String, ByteArray>>()
    val shared = mutableListOf<Triple<String, String, ByteArray>>()
    var sharedText: String? = null
    var toOpen: ByteArray? = null
    var notifications = true
    var grantOnAsk = true
    var asked = 0
    var synced = 0
    override fun saveFile(name: String, mime: String, bytes: ByteArray, done: (Boolean) -> Unit) { saved += Triple(name, mime, bytes); done(true) }
    override fun openFile(done: (ByteArray?) -> Unit) = done(toOpen)
    override fun shareFile(name: String, mime: String, bytes: ByteArray, text: String?) { shared += Triple(name, mime, bytes); sharedText = text }
    override fun notificationsAllowed() = notifications
    override fun askNotifications(done: (Boolean) -> Unit) { asked++; notifications = grantOnAsk; done(grantOnAsk) }
    override fun syncReminders() { synced++ }
}

private class PlainSealer : Sealer {
    override fun seal(plain: ByteArray) = plain
    override fun open(sealed: ByteArray) = sealed
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi", sdk = [35])
class ScreensTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val out = "build/shots"
    private val today = LocalDate.of(2026, 11, 21).toEpochDay()

    /** A diary with five completed cycles (29, 27, 28, 30 and 28 days) and the last period starting [lastStartAgo] days ago. */
    private fun store(onboarded: Boolean = true, seed: Boolean = true, theme: ThemeMode = ThemeMode.LIGHT, lastStartAgo: Int = 11, lastLength: Int = 5): Store {
        val s = Store(File(Files.createTempDirectory("q").toFile(), "quietcycle.dat"), PlainSealer())
        s.updateSettings { it.copy(onboarded = onboarded, theme = theme, reduceMotion = true) }
        if (seed) {
            val starts = startsFor(today - lastStartAgo, listOf(29, 27, 28, 30, 28))
            starts.forEachIndexed { i, st ->
                val len = if (i == starts.lastIndex) lastLength else 5
                (0 until len).filter { st + it <= today }.forEach { d -> s.saveDay(DayLog(st + d, period = true, flow = if (d < 2) 3 else if (d < 4) 2 else 1)) }
            }
            s.saveDay(s.day(today - 2).copy(tags = setOf("sym.tired", "mood.calm"), note = "Slept well."))
            s.saveDay(s.day(today).copy(tags = setOf("sym.backache", "mood.energetic")))
        }
        return s
    }

    private fun show(s: Store, nav: Nav = Nav(), gate: LockGate = LockGate(), splash: Boolean = false): FakePlatform {
        val p = FakePlatform(today)
        uk.jj.quietcycle.ui.PinGuard.untilElapsed = 0L
        compose.mainClock.autoAdvance = false
        compose.setContent { QuietRoot(s, p, gate, nav, showSplash = splash) }
        compose.mainClock.advanceTimeBy(1200)
        return p
    }

    private fun settle(ms: Long = 900) { compose.waitForIdle(); repeat(3) { compose.mainClock.advanceTimeByFrame() }; compose.waitForIdle(); compose.mainClock.advanceTimeBy(ms); compose.waitForIdle() }
    private fun shot(name: String) { settle(); compose.onRoot().captureRoboImage("$out/$name.png") }
    private fun tap(tag: String) { compose.onNodeWithTag(tag).performClick(); settle(300) }
    private fun day(d: Long) = compose.onNodeWithContentDescription(Dates.full(d), substring = true)

    @Test fun splash() {
        val s = store()
        val p = FakePlatform(today)
        compose.mainClock.autoAdvance = false
        compose.setContent { QuietRoot(s, p, LockGate(), Nav(), showSplash = true) }
        compose.mainClock.advanceTimeBy(200); compose.waitForIdle()
        compose.onRoot().captureRoboImage("$out/00_splash.png")
        compose.mainClock.advanceTimeBy(1500); settle()
        compose.onNodeWithTag("logToday").assertExists()
    }

    @Test fun today() { val p = show(store()); shot("01_today"); assertEquals(true, p.secure) }

    @Test fun todayDark() { show(store(theme = ThemeMode.DARK)); shot("02_today_dark") }

    @Config(qualifiers = "w411dp-h2000dp-xxhdpi")
    @Test fun todayTall() { show(store()); shot("03_today_tall") }

    @Test fun todayEmpty() {
        val nav = Nav(); show(store(seed = false), nav); shot("04_today_empty")
        tap("addFirst")
        assertEquals(1, nav.tab)
        shot("05_first_period_edit")
    }

    @Test fun todayInPeriod() {
        val s = store(lastStartAgo = 1, lastLength = 2)
        show(s); shot("06_today_period")
        tap("periodToday")
        s.flush(); assertFalse(s.days.value[today]?.period == true)
        tap("periodToday")
        s.flush(); assertTrue(s.days.value[today]!!.period)
    }

    @Config(qualifiers = "w411dp-h1500dp-xxhdpi")
    @Test fun todayStillGoingQuestion() {
        val s = store(lastStartAgo = 3, lastLength = 3)
        show(s); shot("07_today_still_going")
        tap("stillNo")
        s.flush(); assertEquals(today - 1, s.settings.value.periodEndAck)
        compose.onNodeWithTag("stillNo").assertDoesNotExist()
    }

    @Config(qualifiers = "w411dp-h1700dp-xxhdpi")
    @Test fun todayLate() { show(store(lastStartAgo = 36)); shot("08_today_late") }

    @Config(qualifiers = "w411dp-h2000dp-xxhdpi")
    @Test fun todayHormonalAndGpCard() {
        val s = store()
        s.updateSettings { it.copy(hormonal = true) }
        // Heavy-period signs in the last two periods.
        s.saveDay(s.day(today - 11).copy(tags = setOf("heavy.clots", "heavy.leak")))
        s.saveDay(s.day(today - 38).copy(tags = setOf("heavy.changes")))
        show(s); shot("09_today_gp_card")
        compose.onNodeWithTag("prompt_heavy").assertExists()
        tap("hide_heavy")
        compose.onNodeWithTag("prompt_heavy").assertDoesNotExist()
        s.flush(); assertEquals(today, s.settings.value.hiddenPrompts["heavy"])
    }

    @Config(qualifiers = "w411dp-h2600dp-xxhdpi")
    @Test fun onboarding() {
        val s = store(onboarded = false, seed = false)
        show(s)
        shot("10_onb_welcome")
        tap("begin"); shot("11_onb_about")
        day(today - 6).performClick(); settle(300)
        tap("sex")
        shot("12_onb_about_filled")
        tap("continue"); shot("13_onb_honest")
        tap("understand"); shot("14_after_onboarding")
        s.flush()
        assertTrue(s.settings.value.onboarded); assertTrue(s.settings.value.sexLogging)
        // Only the start day given is recorded; the rest of that period is not guessed.
        assertEquals(setOf(today - 6), s.days.value.values.filter { it.period }.map { it.day }.toSet())
        assertEquals(today - 6, s.settings.value.unconfirmedStart)
    }

    @Test fun onboardingCanBeSkippedEntirely() {
        val s = store(onboarded = false, seed = false)
        show(s)
        tap("skip"); tap("understand")
        s.flush()
        assertTrue(s.settings.value.onboarded); assertTrue(s.days.value.isEmpty())
        compose.onNodeWithTag("addFirst").assertExists()
    }

    @Config(qualifiers = "w411dp-h3000dp-xxhdpi")
    @Test fun logADay() {
        val s = store(lastStartAgo = 20)
        val nav = Nav(); show(s, nav)
        compose.runOnIdle { nav.go(Route.Log(today)) }
        shot("20_log")
        tap("periodSwitch")
        compose.onNodeWithText("Heavy").performClick(); settle(300)
        compose.onNodeWithText("Clots larger than a 10p coin").performClick(); settle(300)
        compose.onNodeWithText("Severe").performClick(); settle(300)
        compose.onNodeWithText("Cramps").performClick(); settle(300)
        compose.onNodeWithText("Low").performClick(); settle(300)
        compose.onNodeWithTag("note").performTextInput("Stayed in.")
        shot("21_log_filled")
        s.flush()
        val log = s.days.value[today]!!
        assertTrue(log.period); assertEquals(3, log.flow); assertEquals(4, log.pain)
        assertEquals(setOf("sym.backache", "mood.energetic", "heavy.clots", "sym.cramps", "mood.low"), log.tags)
        assertEquals("Stayed in.", log.note)
        compose.onNodeWithText("Sex and intimacy").assertDoesNotExist()   // off until the user switches it on
        tap("prevDay"); shot("22_log_yesterday")
        tap("done")
        compose.onNodeWithTag("logToday").assertExists()
    }

    @Config(qualifiers = "w411dp-h3200dp-xxhdpi")
    @Test fun logWithSexAndIntimacyOn() {
        val s = store()
        s.updateSettings { it.copy(sexLogging = true) }
        val nav = Nav(); show(s, nav)
        compose.runOnIdle { nav.go(Route.Log(today)) }
        shot("23_log_with_sex")
        compose.onNodeWithText("Sex and intimacy").assertExists()
    }

    @Test fun calendar() {
        val s = store()
        val nav = Nav(); show(s, nav)
        compose.runOnIdle { nav.tab = 1 }
        shot("30_calendar")
        day(today - 2).performClick(); shot("31_calendar_day")
        compose.onNodeWithTag("dayPanel").assertExists()
        day(today - 2).performClick(); settle(400)
        tap("editPeriods"); shot("32_calendar_edit")
        day(today - 20).performClick(); day(today - 19).performClick(); day(today - 11).performClick(); settle(300)
        shot("33_calendar_edit_picked")
        tap("saveEdit")
        s.flush()
        assertTrue(s.days.value[today - 20]!!.period); assertTrue(s.days.value[today - 19]!!.period)
        assertFalse(s.days.value[today - 11]?.period == true)
        shot("34_calendar_saved")
    }

    @Config(qualifiers = "w411dp-h2400dp-xxhdpi")
    @Test fun calendarTallDark() {
        val nav = Nav(); show(store(theme = ThemeMode.DARK), nav)
        compose.runOnIdle { nav.tab = 1 }
        shot("35_calendar_tall_dark")
    }

    @Config(qualifiers = "w411dp-h2200dp-xxhdpi")
    @Test fun cycles() {
        val nav = Nav(); show(store(), nav)
        compose.runOnIdle { nav.tab = 2 }
        shot("40_cycles")
    }

    @Test fun cyclesEmpty() {
        val nav = Nav(); show(store(seed = false), nav)
        compose.runOnIdle { nav.tab = 2 }
        shot("41_cycles_empty")
    }

    @Config(qualifiers = "w411dp-h3600dp-xxhdpi")
    @Test fun settings() {
        val s = store()
        val nav = Nav(); val p = show(s, nav)
        compose.runOnIdle { nav.tab = Nav.SETTINGS }
        shot("50_settings")
        tap("sexSwitch"); s.flush(); assertTrue(s.settings.value.sexLogging)
        compose.onNodeWithText("Block screenshots").performClick()
        compose.onNodeWithText("Website").performClick()
        compose.onNodeWithText("Check for updates").performClick()
        compose.onNodeWithText("More apps").performClick()
        compose.onNodeWithText("Privacy policy").performClick()
        compose.onNodeWithText("Email").performClick()
        assertEquals(listOf(Links.WEBSITE, Links.UPDATES, Links.MORE_APPS, Links.PRIVACY, "mailto:" + Links.EMAIL), p.urls)
        compose.onNodeWithText(Links.DEVELOPER).assertExists()
    }

    @Test fun settingsDark() {
        val nav = Nav(); show(store(theme = ThemeMode.DARK), nav)
        compose.runOnIdle { nav.tab = Nav.SETTINGS }
        shot("51_settings_dark")
    }

    @Config(qualifiers = "w411dp-h1400dp-xxhdpi")
    @Test fun nameAndIcon() {
        val nav = Nav(); show(store(), nav)
        compose.runOnIdle { nav.go(Route.AppIcon) }
        shot("52_app_icon")
        compose.onNodeWithText("Moon").performClick(); compose.onNodeWithText("Journal").performClick(); shot("53_app_icon_picked")
    }

    @Config(qualifiers = "w411dp-h2400dp-xxhdpi")
    @Test fun howAndSources() {
        val nav = Nav(); show(store(), nav)
        compose.runOnIdle { nav.go(Route.How) }
        shot("60_how")
        compose.runOnIdle { nav.go(Route.SourcesList) }
        shot("61_sources")
    }

    @Test fun lockScreen() {
        val s = store()
        val salt = Pin.newSalt()
        s.updateSettings { it.copy(lockEnabled = true, pinSalt = salt, pinHash = Pin.hash("1234", salt), pinLength = 4) }
        val gate = LockGate().apply { locked = true }
        show(s, gate = gate)
        shot("70_lock")
        listOf("1", "2", "3", "5").forEach { compose.onNodeWithText(it).performClick() }
        settle(600); assertTrue(gate.locked)
        listOf("1", "2", "3", "4").forEach { compose.onNodeWithText(it).performClick() }
        settle(500); assertFalse(gate.locked)
    }

    @Test fun lockSetup() {
        val s = store()
        val nav = Nav(); show(s, nav)
        compose.runOnIdle { nav.go(Route.LockSetup) }
        shot("71_lock_setup")
        repeat(2) {
            listOf("2", "4", "6", "8").forEach { compose.onNodeWithText(it).performClick() }
            settle(200); tap("lockNext")
        }
        s.flush()
        assertTrue(s.settings.value.lockEnabled); assertTrue(Pin.check("2468", s.settings.value.pinSalt, s.settings.value.pinHash))
    }

    // ---- Stage 2 ----

    @Config(qualifiers = "w411dp-h1500dp-xxhdpi")
    @Test fun choosingWhatItIsUsedFor() {
        val s = store()
        val nav = Nav(); show(s, nav)
        compose.runOnIdle { nav.go(Route.ModeSelect) }
        shot("81_modes")
        tap("mode_PLAN"); s.flush(); assertEquals(Mode.PLAN, s.settings.value.mode)
        tap("mode_PREGNANT"); s.flush()
        assertEquals(Mode.PREGNANT, s.settings.value.mode); assertEquals(today, s.settings.value.pregnantSince)
        shot("82_modes_pregnant")
    }

    @Config(qualifiers = "w411dp-h2100dp-xxhdpi")
    @Test fun tryingForABaby() {
        val s = store(); s.updateSettings { it.copy(mode = Mode.PLAN) }
        show(s); shot("83_today_trying")
        compose.onNodeWithTag("conceiveCard").assertExists()
    }

    @Config(qualifiers = "w411dp-h1700dp-xxhdpi")
    @Test fun pregnancyPause() {
        val s = store(lastStartAgo = 59); s.updateSettings { it.copy(mode = Mode.PREGNANT, pregnantSince = today - 20) }
        val nav = Nav(); show(s, nav); shot("84_today_pregnant")
        compose.onNodeWithTag("pregnancyCard").assertExists()
        compose.onNodeWithTag("comingUp").assertDoesNotExist()
        compose.onNodeWithTag("periodToday").assertDoesNotExist()
        s.saveDay(s.day(today - 1).copy(spotting = true)); settle()
        compose.onNodeWithTag("prompt_pregbleed").assertExists()
        shot("85_today_pregnant_bleed")
        compose.runOnIdle { nav.tab = 1 }; shot("86_calendar_pregnant")
        compose.runOnIdle { nav.tab = 0 }; settle()
        tap("endPause"); s.flush(); assertEquals(Mode.TRACK, s.settings.value.mode)
        compose.onNodeWithTag("comingUp").assertExists()
    }

    @Config(qualifiers = "w411dp-h2100dp-xxhdpi")
    @Test fun perimenopause() {
        val s = store(); s.updateSettings { it.copy(mode = Mode.PERI) }
        val nav = Nav(); show(s, nav); shot("87_today_peri")
        compose.runOnIdle { nav.go(Route.Log(today)) }; settle()
        compose.onNodeWithText("Brain fog").assertExists()
    }

    @Config(qualifiers = "w411dp-h4200dp-xxhdpi")
    @Test fun logWithWellbeingAndPmsDiary() {
        val s = store(); s.updateSettings { it.copy(wellbeing = true, pmsDiary = true, pmsStart = today - 5) }
        val nav = Nav(); show(s, nav)
        compose.runOnIdle { nav.go(Route.Log(today)) }; settle()
        repeat(3) { tap("waterMore") }
        tap("sleepMore"); tap("sleepMore")
        compose.onNodeWithTag("weight").performTextInput("61.5"); settle(300)
        compose.onNodeWithContentDescription("Low mood: Moderate").performClick(); settle(300)
        compose.onNodeWithContentDescription("Tired: Severe").performClick(); settle(300)
        shot("88_log_wellbeing_pms")
        s.flush()
        val log = s.days.value[today]!!
        assertEquals(3, log.water); assertEquals(450, log.sleep); assertEquals(61500, log.weight)
        assertEquals(2, log.pms["pms.low"]); assertEquals(3, log.pms["pms.tired"]); assertNull(log.pms["pms.headache"]); assertEquals(2, log.pms.size)   // items not rated stay blank
        tap("pmsNone"); s.flush(); assertTrue(s.days.value[today]!!.pms.values.all { it == 0 })
    }

    private fun rich(): Store {
        val s = store()
        s.updateSettings { it.copy(wellbeing = true) }
        val starts = startsFor(today - 11, listOf(29, 27, 28, 30, 28))
        for (i in 1..5) {
            for (k in 2..4) if (i != 2) s.saveDay(s.day(starts[i] - k).copy(tags = setOf("sym.headache", "mood.irritable")))
            s.saveDay(s.day(starts[i]).copy(pain = 3, tags = s.day(starts[i]).tags + "sym.cramps"))
            if (i % 2 == 0) s.saveDay(s.day(starts[i] - 14).copy(tags = setOf("mood.energetic")))
        }
        for (k in 0..40 step 3) s.saveDay(s.day(today - k).copy(weight = 61000 + (k % 5) * 200, sleep = 390 + (k % 4) * 30, water = 4 + k % 4))
        return s
    }

    @Config(qualifiers = "w411dp-h2600dp-xxhdpi")
    @Test fun patternsAndTrends() {
        val nav = Nav(); show(rich(), nav)
        compose.runOnIdle { nav.tab = 2 }; settle()
        compose.onNodeWithText("Patterns").performClick(); shot("89_patterns")
        compose.onNodeWithTag("pattern_sym.cramps").assertExists()
        compose.onNodeWithTag("pattern_sym.headache").assertExists()
        compose.onNodeWithText("Trends").performClick(); shot("90_trends")
        compose.onNodeWithTag("trendCycles").assertExists(); compose.onNodeWithTag("trendWeight").assertExists()
    }

    @Test fun patternsEmpty() {
        val nav = Nav(); show(store(), nav)
        compose.runOnIdle { nav.tab = 2 }; settle()
        compose.onNodeWithText("Patterns").performClick(); shot("91_patterns_empty")
    }

    @Config(qualifiers = "w411dp-h2600dp-xxhdpi")
    @Test fun pmsDiaryScreen() {
        val s = store(lastStartAgo = 20)
        val starts = startsFor(today - 20, listOf(29, 27, 28, 30, 28))
        s.updateSettings { it.copy(pmsDiary = true, pmsStart = starts[4] - 10) }
        for (s0 in starts.drop(4)) {
            for (k in 1..7) s.saveDay(s.day(s0 - k).copy(pms = mapOf("pms.low" to 2, "pms.irritable" to 3, "pms.tired" to 1, "pms.life" to 2)))
            for (k in 5..11) s.saveDay(s.day(s0 + k).copy(pms = mapOf("pms.low" to 0, "pms.irritable" to 1, "pms.tired" to 1, "pms.life" to 0)))
        }
        val nav = Nav(); show(s, nav)
        compose.runOnIdle { nav.go(Route.PmsDiary) }
        shot("92_pms_diary")
        compose.onNodeWithTag("pmsRows").assertExists()
        tap("pmsSwitch"); s.flush(); assertFalse(s.settings.value.pmsDiary)
    }

    @Test fun pmsDiaryStartsFromOff() {
        val s = store()
        val nav = Nav(); show(s, nav)
        compose.runOnIdle { nav.go(Route.PmsDiary) }
        shot("93_pms_off")
        tap("pmsSwitch"); s.flush()
        assertTrue(s.settings.value.pmsDiary); assertEquals(today, s.settings.value.pmsStart)
    }

    @Test fun firstPeriodsModeHidesFertility() {
        val s = store()
        s.updateSettings { it.copy(firstPeriods = true, sexLogging = true) }
        show(s); shot("80_today_first_periods")
        compose.onNodeWithText("Estimated fertile days").assertDoesNotExist()
    }

    // ---------------------------------------------------------------- Stage 3: the library

    @Config(qualifiers = "w411dp-h1500dp-xxhdpi")
    @Test fun learnTab() {
        val nav = Nav(); show(store(), nav)
        compose.runOnIdle { nav.tab = Nav.LEARN }
        shot("100_learn")
        compose.onNodeWithTag("section_PREGNANCY").assertExists()
        tap("section_PERIODS"); shot("101_learn_section")
        tap("article_period-heavy"); shot("102_article_top")
        compose.onNodeWithTag("articleHelp").assertExists()
        compose.onNodeWithTag("articleSources").assertExists()
        compose.onAllNodesWithText("Heavy periods").assertCountEquals(2)   // the title, and the NHS page it comes from
        compose.onNodeWithText("Reviewed 19 September 2024").assertExists()
    }

    @Test fun learnTabPhone() {
        val nav = Nav(); show(store(), nav)
        compose.runOnIdle { nav.tab = Nav.LEARN }
        shot("103_learn_phone")
    }

    @Test fun learnDark() {
        val nav = Nav(); show(store(theme = ThemeMode.DARK), nav)
        compose.runOnIdle { nav.tab = Nav.LEARN }
        shot("104_learn_dark")
        compose.runOnIdle { nav.go(Route.Article("period-tss")) }
        shot("105_article_dark")
        compose.onNodeWithTag("articleUrgent").assertExists()
    }

    @Config(qualifiers = "w411dp-h2400dp-xxhdpi")
    @Test fun articleLongWithUrgentBox() {
        val nav = Nav(); show(store(), nav)
        compose.runOnIdle { nav.go(Route.Article("period-pain")) }
        shot("106_article_pain")
        compose.onNodeWithTag("articleNext").performClick(); settle()
        compose.onAllNodesWithText("Heavy periods").assertCountEquals(2)
        assertEquals(2, nav.stack.size)
    }

    @Config(qualifiers = "w411dp-h2400dp-xxhdpi")
    @Test fun articleBulletsAndTwoSources() {
        val nav = Nav(); show(store(), nav)
        compose.runOnIdle { nav.go(Route.Article("help-urgent")) }
        shot("107_article_urgent_help")
        compose.runOnIdle { nav.back(); nav.go(Route.Article("meno-symptoms")) }
        shot("108_article_meno")
    }

    @Test fun learnSearch() {
        val nav = Nav(); show(store(), nav)
        compose.runOnIdle { nav.tab = Nav.LEARN }; settle()
        compose.onNodeWithTag("learnSearch").performTextInput("pain")
        shot("109_learn_search")
        compose.onNodeWithTag("article_period-pain").assertExists()
        compose.runOnIdle { nav.learnQuery = "zzzz" }
        shot("110_learn_search_none")
        compose.onNodeWithTag("learnNone").assertExists()
        compose.onNodeWithContentDescription("Clear search").performClick(); settle()
        compose.onNodeWithTag("section_CYCLE").assertExists()
    }

    @Config(qualifiers = "w411dp-h1500dp-xxhdpi")
    @Test fun learnInFirstPeriodsMode() {
        val s = store()
        s.updateSettings { it.copy(firstPeriods = true) }
        val nav = Nav(); show(s, nav)
        compose.onNodeWithTag("startHere").assertExists()
        shot("111_today_start_here")
        compose.onNodeWithText("Start here").performClick(); settle()
        shot("112_first_section")
        compose.onNodeWithTag("article_first-start").assertExists()
        compose.runOnIdle { nav.home(); nav.tab = Nav.LEARN }
        shot("113_learn_first_periods")
        compose.onNodeWithTag("section_FIRST").assertExists()
        compose.onNodeWithTag("section_PREGNANCY").assertDoesNotExist()
        compose.onNodeWithTag("section_MENOPAUSE").assertDoesNotExist()
        compose.runOnIdle { nav.go(Route.Article("period-heavy")) }; settle()
        compose.onNodeWithText("you bleed between periods").assertExists()
        compose.onNodeWithText("you bleed between periods or after sex").assertDoesNotExist()
    }

    @Test fun startHereCanBeHidden() {
        val s = store()
        s.updateSettings { it.copy(firstPeriods = true) }
        show(s)
        tap("startHereHide"); s.flush()
        compose.onNodeWithTag("startHere").assertDoesNotExist()
        assertTrue("starthere" in s.settings.value.hiddenPrompts)
    }

    @Config(qualifiers = "w411dp-h2600dp-xxhdpi")
    @Test fun gpCardLinksToItsGuide() {
        val s = store()
        val starts = startsFor(today - 11, listOf(29, 27, 28, 30, 28))
        for (st in starts.takeLast(2)) for (d in 0 until 9) s.saveDay(DayLog(st + d, period = true, flow = 2))
        val nav = Nav(); show(s, nav)
        compose.onNodeWithTag("prompt_long").assertExists()
        shot("114_today_gp_card_read_more")
        tap("more_long")
        assertEquals(Route.Article("period-irregular"), nav.top)
        compose.onAllNodesWithText("Irregular periods").assertCountEquals(2)
    }

    @Test fun sourcesListIncludesTheLibrarySources() {
        val nav = Nav(); show(store(), nav)
        compose.runOnIdle { nav.tab = Nav.LEARN }; settle()
        compose.runOnIdle { nav.go(Route.SourcesList) }; settle()
        compose.onNodeWithText("Starting your periods").assertExists()
    }

    // ---------------------------------------------------------------- Stage 4: report, backup, reminders, share

    @Config(qualifiers = "w411dp-h2300dp-xxhdpi")
    @Test fun reportScreen() {
        val s = store()
        val nav = Nav(); val p = show(s, nav)
        compose.runOnIdle { nav.tab = 2 }; settle()
        tap("reportEntry")
        assertEquals(Route.Report, nav.top)
        // The preview is drawn in the background a moment after the screen opens.
        repeat(60) { if (compose.onAllNodesWithTag("reportPage0").fetchSemanticsNodes().isEmpty()) { compose.mainClock.advanceTimeBy(200); Thread.sleep(50); compose.waitForIdle() } }
        shot("120_report")
        compose.onNodeWithTag("reportPage0").assertExists()
        compose.onNodeWithText("12 months").performClick(); settle(300)
        tap("reportShare"); tap("reportSave")
        if (p.saved.isNotEmpty()) {
            assertEquals("cycle-record-2026-11-21.pdf", p.saved[0].first); assertEquals("application/pdf", p.saved[0].second)
            assertEquals("%PDF", String(p.saved[0].third, 0, 4)); assertEquals(1, p.shared.size)
            compose.onNodeWithText("Saved.").assertExists()
        }
    }

    @Config(qualifiers = "w411dp-h2100dp-xxhdpi")
    @Test fun backupAndRestore() {
        val s = store()
        val before = s.days.value
        val nav = Nav(); val p = show(s, nav)
        compose.runOnIdle { nav.go(Route.Backup) }
        shot("121_backup")
        compose.onNodeWithTag("backupPw").performTextInput("short")
        settle(200); compose.onNodeWithTag("backupHint").assertExists()
        compose.onNodeWithTag("backupPw").performTextInput("er password")
        compose.onNodeWithTag("backupPw2").performTextInput("shorter password")
        settle(200); compose.onNodeWithTag("backupHint").assertDoesNotExist()
        compose.onNodeWithTag("backupSave").performClick()
        compose.mainClock.autoAdvance = true
        compose.waitUntil(20_000) { p.saved.isNotEmpty() }
        compose.mainClock.autoAdvance = false
        assertEquals("diary-backup-2026-11-21.qcbackup", p.saved[0].first)
        val file = p.saved[0].third
        assertTrue(uk.jj.quietcycle.logic.Backup.looksLikeBackup(file))
        assertFalse(String(file, Charsets.ISO_8859_1).contains("Slept well"))
        shot("122_backup_saved")

        // Spreadsheet
        tap("csvSave")
        assertEquals("diary-2026-11-21.csv", p.saved[1].first); assertEquals("text/csv", p.saved[1].second)
        assertTrue(String(p.saved[1].third).contains("Slept well."))

        // Wipe, then restore from the file: first with the wrong password, then the right one.
        s.clearAll(); s.flush(); assertTrue(s.days.value.isEmpty())
        p.toOpen = "this is not a backup file, it is a text file".toByteArray()
        tap("restorePick"); compose.onNodeWithText("That is not a backup made by this app.").assertExists()
        p.toOpen = file
        tap("restorePick")
        compose.onNodeWithTag("restorePw").performTextInput("wrong password")
        compose.onNodeWithTag("restoreGo").performClick()
        compose.mainClock.autoAdvance = true
        compose.waitUntil(20_000) { compose.onAllNodesWithText("That password does not open this file.").fetchSemanticsNodes().isNotEmpty() }
        assertTrue(s.days.value.isEmpty())
        compose.onNodeWithTag("restorePw").performTextClearance()
        compose.onNodeWithTag("restorePw").performTextInput("shorter password")
        compose.onNodeWithTag("restoreGo").performClick()
        compose.waitUntil(20_000) { s.days.value.isNotEmpty() && p.synced > 0 }
        compose.mainClock.autoAdvance = false
        assertEquals(before, s.days.value)
        assertEquals(1, p.synced)
        shot("123_backup_restored")
        compose.onNodeWithTag("restoreStatus").assertExists()
    }

    @Config(qualifiers = "w411dp-h1900dp-xxhdpi")
    @Test fun remindersScreen() {
        val s = store()
        val nav = Nav(); val p = show(s, nav)
        p.notifications = false
        compose.runOnIdle { nav.go(Route.Reminders) }
        shot("124_reminders_off")
        compose.onNodeWithText("A date in your diary is coming up.").assertExists()
        // Refused the first time: nothing is switched on and the reason is shown.
        p.grantOnAsk = false
        compose.onNodeWithTag("remindPeriod").performClick(); settle(300)
        assertEquals(1, p.asked); s.flush(); assertFalse(s.settings.value.remindPeriod)
        compose.onNodeWithTag("remindBlocked").assertExists()
        p.grantOnAsk = true
        compose.onNodeWithTag("remindPeriod").performClick(); settle(300)
        compose.onNodeWithTag("remindLog").performClick(); settle(300)
        s.flush()
        assertTrue(s.settings.value.remindPeriod); assertTrue(s.settings.value.remindLog); assertTrue(p.synced >= 2)
        compose.onNodeWithTag("remindBlocked").assertDoesNotExist()
        compose.onAllNodesWithContentDescription("Later")[0].performClick(); settle(200)
        s.flush(); assertEquals(9 * 60 + 30, s.settings.value.remindPeriodTime)
        compose.onNodeWithText("Clear").performClick(); settle(300)
        shot("125_reminders_on_clear")
        compose.onNodeWithText("Your period is likely around 8 Dec. Most likely 6 to 10 Dec.").assertExists()
        compose.onNodeWithText("My words").performClick(); settle(300)
        compose.onNodeWithTag("remindOwn").performTextInput("Vitamins"); settle(300)
        s.flush(); assertEquals("Vitamins", s.settings.value.remindOwnText)
        compose.onAllNodesWithText("Vitamins").assertCountEquals(3)
    }

    @Config(qualifiers = "w411dp-h1500dp-xxhdpi")
    @Test fun shareScreen() {
        val nav = Nav(); val p = show(store(), nav)
        tap("todayShare")
        assertEquals(Route.Share, nav.top)
        shot("126_share")
        compose.onNodeWithTag("shareCard").assertExists()
        compose.onNodeWithTag("shareNote").performTextInput("See you Friday"); settle(300)
        tap("shareGo")
        assertEquals("update.png", p.shared[0].first); assertEquals("image/png", p.shared[0].second)
        assertEquals(0x89.toByte(), p.shared[0].third[0])
        assertEquals("Day 12. Next period around 8 Dec. Most likely 6 to 10 Dec. See you Friday", p.sharedText)
        compose.onNodeWithTag("shareDay").performClick(); compose.onNodeWithTag("shareNext").performClick(); settle(300)
        shot("127_share_bare")
        tap("shareGo"); assertEquals("See you Friday", p.sharedText)
    }

    @Config(qualifiers = "w411dp-h3300dp-xxhdpi")
    @Test fun settingsHasTheStage4Rows() {
        val nav = Nav(); show(store(), nav)
        compose.runOnIdle { nav.tab = Nav.SETTINGS }
        shot("128_settings_full")
        compose.onNodeWithText("Reminders").performClick(); settle(); assertEquals(Route.Reminders, nav.top)
        compose.runOnIdle { nav.back() }; settle()
        compose.onNodeWithText("Back up and export").performClick(); settle(); assertEquals(Route.Backup, nav.top)
        compose.runOnIdle { nav.back() }; settle()
        compose.onNodeWithText("Report for a GP").performClick(); settle(); assertEquals(Route.Report, nav.top)
    }

    // ---- 1.0.3 fixes ----

    @Test fun turningTheLockOffNeedsThePin() {
        val s = store()
        val salt = Pin.newSalt()
        s.updateSettings { it.copy(lockEnabled = true, pinSalt = salt, pinHash = Pin.hash("1234", salt), pinLength = 4) }
        val nav = Nav(); show(s, nav)
        compose.runOnIdle { nav.go(Route.LockOff) }; settle()
        tap("lockCancel"); s.flush()
        assertTrue(s.settings.value.lockEnabled)
        compose.runOnIdle { nav.go(Route.LockOff) }; settle()
        listOf("1", "2", "3", "4").forEach { compose.onNodeWithText(it).performClick() }
        settle(400); s.flush()
        assertFalse(s.settings.value.lockEnabled)
    }

    @Test fun wrongPinsArePausedAndTheCountSurvives() {
        val s = store()
        val salt = Pin.newSalt()
        s.updateSettings { it.copy(lockEnabled = true, pinSalt = salt, pinHash = Pin.hash("1234", salt), pinLength = 4) }
        show(s, gate = LockGate().apply { locked = true })
        repeat(5) { listOf("9", "9", "9", "9").forEach { compose.onNodeWithText(it).performClick() }; settle(200) }
        s.flush()
        assertEquals(5, s.settings.value.pinFails); assertTrue(s.settings.value.pinWaitUntil > 0)
        compose.onNodeWithText("Too many tries", substring = true).assertExists()
    }

    @Test fun anUnreadableDiaryShowsRecoveryNotSetup() {
        val f = File(Files.createTempDirectory("q").toFile(), "quietcycle.dat")
        f.writeBytes(byteArrayOf('E'.code.toByte(), 9, 9, 9))
        val s = Store(f, PlainSealer())
        show(s)
        settle()
        compose.onNodeWithTag("recoverRetry").assertExists()
        shot("130_recovery")
    }

    @Test fun bleedingInPregnancyIsWarnedAboutWhereItIsLogged() {
        val s = store()
        s.updateSettings { it.copy(mode = uk.jj.quietcycle.data.Mode.PREGNANT, pregnantSince = today - 20) }
        val nav = Nav(); show(s, nav)
        compose.runOnIdle { nav.go(Route.Log(today)) }; settle()
        compose.onNodeWithTag("periodSwitch").performClick(); settle(400)
        s.flush()
        assertTrue(s.day(today).spotting); assertFalse(s.day(today).period)
        compose.onNodeWithTag("prompt_pregbleed").assertExists()
        shot("131_pregnancy_bleeding_log")
    }

    @Config(qualifiers = "w320dp-h480dp-xhdpi")
    @Test fun thePinPadFitsASmallWindow() {
        val s = store()
        val salt = Pin.newSalt()
        s.updateSettings { it.copy(lockEnabled = true, pinSalt = salt, pinHash = Pin.hash("1234", salt), pinLength = 4) }
        val gate = LockGate().apply { locked = true }
        show(s, gate = gate)
        shot("132_lock_small")
        listOf("1", "2", "3", "4").forEach { compose.onNodeWithText(it).performClick() }
        settle(500); assertFalse(gate.locked)
    }
}
