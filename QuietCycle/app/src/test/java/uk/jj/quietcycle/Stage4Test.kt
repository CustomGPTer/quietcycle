// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle

import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uk.jj.quietcycle.data.DayLog
import uk.jj.quietcycle.data.Mode
import uk.jj.quietcycle.data.Settings
import uk.jj.quietcycle.data.Store
import uk.jj.quietcycle.data.Wording
import uk.jj.quietcycle.logic.Backup
import uk.jj.quietcycle.logic.CardOptions
import uk.jj.quietcycle.logic.Csv
import uk.jj.quietcycle.logic.Cycle
import uk.jj.quietcycle.logic.ReminderKind
import uk.jj.quietcycle.logic.Reminders
import uk.jj.quietcycle.logic.ReportOptions
import uk.jj.quietcycle.logic.Reports
import uk.jj.quietcycle.logic.ShareCards
import uk.jj.quietcycle.ui.Documents
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class Stage4Test {
    private val today = LocalDate.of(2026, 11, 21).toEpochDay()
    private val starts = startsFor(today - 11, listOf(29, 27, 28, 30, 28))
    private val plain = Settings(onboarded = true)
    private fun store() = Store(File(Files.createTempDirectory("q").toFile(), "q.dat"), null)
    private fun at(day: Long, h: Int, m: Int = 0): LocalDateTime = LocalDate.ofEpochDay(day).atTime(h, m)

    /** Five cycles; the two most recent periods ran 9 days, with heavy signs, pain and a note. */
    private fun rich(): Map<Long, DayLog> {
        val d = diary(starts).toMutableMap()
        for (st in starts.takeLast(2)) for (k in 0 until 9) d[st + k] = DayLog(st + k, period = true, flow = if (k < 3) 3 else 2, pain = if (k == 0) 4 else if (k == 1) 3 else 0)
        val last = starts.last()
        d[last] = d[last]!!.copy(tags = setOf("heavy.changes", "heavy.clots", "sym.cramps"), note = "Had to leave work early.")
        d[last + 1] = d[last + 1]!!.copy(tags = setOf("heavy.changes", "sym.cramps", "mood.low"))
        d[last - 5] = DayLog(last - 5, spotting = true, tags = setOf("sym.headache", "bleed.aftersex", "test.preg_neg"))
        return d
    }

    // ---- Backup ----

    @Test fun aBackupOpensWithItsPasswordAndNothingElse() {
        val secret = "{\"days\":[{\"d\":1,\"n\":\"private words\"}]}".toByteArray()
        val file = Backup.seal(secret, "correct horse".toCharArray(), rounds = 12_000)
        assertTrue(Backup.looksLikeBackup(file))
        assertArrayEquals(secret, Backup.open(file, "correct horse".toCharArray()))
        assertThrows(Backup.WrongPassword::class.java) { Backup.open(file, "correct horsf".toCharArray()) }
        assertFalse(String(file, Charsets.ISO_8859_1).contains("private words"))
    }

    @Test fun aBackupThatHasBeenAlteredDoesNotOpen() {
        val file = Backup.seal("hello hello hello".toByteArray(), "password1".toCharArray(), rounds = 12_000)
        for (i in listOf(5, 12, 30, file.size - 1)) {
            val bad = file.copyOf().also { it[i] = (it[i].toInt() xor 1).toByte() }
            assertTrue("byte $i", runCatching { Backup.open(bad, "password1".toCharArray()) }.isFailure)
        }
        assertThrows(Backup.NotABackup::class.java) { Backup.open("not a backup at all, just some text here".toByteArray(), "password1".toCharArray()) }
        assertFalse(Backup.looksLikeBackup(ByteArray(10)))
    }

    @Test fun twoBackupsOfTheSameDiaryAreNeverTheSameBytes() {
        val a = Backup.seal("same".toByteArray(), "password1".toCharArray(), rounds = 12_000)
        val b = Backup.seal("same".toByteArray(), "password1".toCharArray(), rounds = 12_000)
        assertFalse(a.contentEquals(b))
        assertTrue(Backup.ROUNDS >= 200_000); assertEquals(8, Backup.MIN_PASSWORD)
    }

    @Test fun exportLeavesThePinOutAndRestoreKeepsThisPhonesLock() {
        val a = store()
        rich().values.forEach(a::saveDay)
        a.updateSettings { it.copy(onboarded = true, lockEnabled = true, pinHash = "HASH", pinSalt = "SALT", hormonal = true, remindLog = true, launcherIcon = "moon") }
        val json = a.exportJson()
        val text = String(json)
        assertFalse(text.contains("HASH")); assertFalse(text.contains("SALT"))

        val b = store()
        b.saveDay(DayLog(5, period = true))
        b.updateSettings { it.copy(lockEnabled = true, pinHash = "MINE", pinSalt = "S2", launcherIcon = "leaf", launcherName = "notes", appTitle = "Notes") }
        val n = b.importJson(Backup.open(Backup.seal(json, "password1".toCharArray(), rounds = 12_000), "password1".toCharArray()))
        assertEquals(a.days.value.size, n)
        assertEquals(a.days.value, b.days.value)
        assertNull(b.days.value[5])
        val s = b.settings.value
        assertTrue(s.hormonal); assertTrue(s.remindLog); assertTrue(s.onboarded)
        assertTrue(s.lockEnabled); assertEquals("MINE", s.pinHash); assertEquals("leaf", s.launcherIcon); assertEquals("Notes", s.appTitle)
        assertTrue(runCatching { b.importJson("{\"days\":[]}".toByteArray()) }.isFailure)
        assertEquals(n, b.days.value.size)
    }

    // ---- Spreadsheet ----

    @Test fun theSpreadsheetHasOneRowPerLoggedDay() {
        val d = rich()
        val csv = Csv.build(d, plain)
        assertTrue(csv.startsWith("﻿Date,Cycle day,Period,Flow,Spotting,"))
        val lines = csv.trimEnd().split("\r\n")
        assertEquals(d.size + 1, lines.size)
        val last = lines.first { it.startsWith(LocalDate.ofEpochDay(starts.last()).toString()) }
        assertTrue(last, last.startsWith("${LocalDate.ofEpochDay(starts.last())},1,Yes,Heavy,,Changing a pad or tampon every 1 to 2 hours; Clots larger than a 10p coin,Severe,Cramps,"))
        assertTrue(last.endsWith("Had to leave work early."))
        assertFalse(csv.contains("Sex and intimacy")); assertFalse(csv.contains("fertile", ignoreCase = true))
        assertTrue(Csv.build(d, plain.copy(sexLogging = true)).contains("Sex and intimacy,Bleeding after sex"))
    }

    @Test fun spreadsheetCellsAreQuotedAndCannotRunAsFormulas() {
        assertEquals("plain", Csv.cell("plain"))
        assertEquals("\"a, b\"", Csv.cell("a, b"))
        assertEquals("\"say \"\"hi\"\"\"", Csv.cell("say \"hi\""))
        assertEquals("'=SUM(A1)", Csv.cell("=SUM(A1)")); assertEquals("'+44", Csv.cell("+44")); assertEquals("'-1", Csv.cell("-1")); assertEquals("'@x", Csv.cell("@x"))
        val csv = Csv.build(mapOf(1L to DayLog(1, note = "=HYPERLINK(\"http://x\")\nsecond line")), plain)
        assertTrue(csv.contains("\"'=HYPERLINK(\"\"http://x\"\")\nsecond line\""))
    }

    // ---- Report ----

    @Test fun theReportStatesWhatWasLogged() {
        val r = Reports.build(rich(), plain, today, ReportOptions(6))
        val facts = r.facts.toMap()
        assertEquals("6", facts["Periods recorded"])
        assertEquals("28 days (from 27 to 30) over 5 cycles", facts["Cycle length (first day to first day)"])
        assertEquals("5 days (from 5 to 9)", facts["Period length"])
        assertEquals("Made on 21 Nov 2026", r.made)
        assertTrue(r.covers, r.covers.startsWith("Covers 21 May 2026 to 21 Nov 2026"))
        assertTrue(r.counts.contains("Periods lasting more than 7 days: 2 of 6"))
        assertTrue(r.counts.any { it.startsWith("Days with a sign of heavy bleeding ticked: 2. Changing a pad or tampon every 1 to 2 hours (2), clots larger than a 10p coin (1)") })
        assertTrue(r.counts.contains("Days with pain logged as severe: 2. As moderate: 2"))
        assertTrue(r.counts.contains("Days with bleeding or spotting between periods: 1"))
        assertTrue(r.counts.contains("Days with bleeding after sex: 1"))
        val periods = r.tables.first { it.title == "Periods" }
        assertEquals(6, periods.rows.size)
        assertEquals(listOf(Dates(starts.last()), "9", "", "Heavy", "Severe", "2"), periods.rows.last())
        assertEquals("28", periods.rows[4][2])
        assertTrue(r.tables.any { it.title == "Symptoms and mood" && it.rows.first()[0] == "Cramps" && it.rows.first()[1] == "2" })
        assertTrue(r.tables.any { it.title == "Tests logged" })
        assertTrue(r.notes.isEmpty())
        r.tables.forEach { t -> assertEquals(1f, t.widths.sum(), 0.001f); t.rows.forEach { assertEquals(t.head.size, it.size) } }
    }

    private fun Dates(day: Long) = uk.jj.quietcycle.logic.Dates.shortYear(day)

    @Test fun theReportNeverCarriesEstimatesAndNotesAreOptIn() {
        val d = rich()
        val r = Reports.build(d, plain, today, ReportOptions(12, notes = true, name = "  A. Example  "))
        assertEquals("A. Example", r.name)
        assertEquals(listOf(Dates(starts.last()) to "Had to leave work early."), r.notes)
        val all = (listOf(r.title, r.made, r.covers, r.footer) + r.facts.flatMap { listOf(it.first, it.second) } + r.counts + r.tables.flatMap { t -> t.head + t.rows.flatten() + listOfNotNull(t.note) }).joinToString(" ").lowercase()
        for (word in listOf("fertile", "ovulation", "estimate", "predict", "likely", "next period")) assertFalse(word, word in all)
        // First-periods mode leaves sex and tests out.
        val young = Reports.build(d, plain.copy(firstPeriods = true), today, ReportOptions(6))
        assertFalse(young.counts.any { "sex" in it }); assertFalse(young.tables.any { it.title == "Tests logged" })
    }

    @Test fun anEmptyDiaryStillMakesAReport() {
        val r = Reports.build(emptyMap(), plain, today, ReportOptions(3))
        assertTrue(r.isEmpty); assertEquals("0", r.facts.toMap()["Periods recorded"]); assertTrue(r.counts.isEmpty())
        // A period under way has no final length yet.
        val live = Reports.build(diary(listOf(today - 1), length = 2), plain, today, ReportOptions(3))
        assertEquals("Under way", live.tables.first().rows.first()[1])
        assertEquals("Not enough logged yet", live.facts.toMap()["Period length"])
    }

    @Test fun theReportDrawsAsPagesAndAsAPdf() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val d = rich().toMutableMap()
        for (k in 0 until 40) d[today - 200 + k] = (d[today - 200 + k] ?: DayLog(today - 200 + k)).copy(note = "A longer note for day $k, to push the report on to a second page and check that long text wraps properly at the edge of the paper.")
        val r = Reports.build(d, plain.copy(pmsDiary = false), today, ReportOptions(12, notes = true, name = "A. Example"))
        val pages = Documents.pages(context, r, 2f)
        assertTrue(pages.size >= 2)
        File("build/shots").mkdirs()
        pages.forEachIndexed { i, b -> File("build/shots/report_page_${i + 1}.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        val short = Documents.pages(context, Reports.build(rich(), plain, today, ReportOptions(6)), 2f)
        assertEquals(1, short.size)
        File("build/shots/report_short.png").outputStream().use { short[0].compress(Bitmap.CompressFormat.PNG, 100, it) }
        val pdf = runCatching { Documents.pdf(context, r) }
        pdf.onSuccess { bytes ->
            File("build/shots/report.pdf").writeBytes(bytes)
            assertEquals("%PDF", String(bytes, 0, 4, Charsets.US_ASCII))
        }.onFailure { println("PDF not drawn in this test environment: $it") }
        assertEquals(listOf("one two", "three"), Documents.wrap("one two three", android.graphics.Paint().apply { textSize = 10f }, android.graphics.Paint().apply { textSize = 10f }.measureText("one two t")))
    }

    // ---- Reminders ----

    @Test fun thePeriodReminderIsSetForTheRightMorning() {
        val s = plain.copy(remindPeriod = true, remindPeriodDays = 2, remindPeriodTime = 9 * 60)
        val f = Cycle.forecast(diary(starts), s, today)
        val likely = f.next!!.likely
        assertEquals(at(likely - 2, 9), Reminders.nextPeriod(f, s, at(today, 12)))
        // Once that moment has passed, the one for the period after is used.
        assertEquals(at(f.upcoming[1].likely - 2, 9), Reminders.nextPeriod(f, s, at(likely - 2, 9, 1)))
        assertNull(Reminders.nextPeriod(f, s.copy(remindPeriod = false), at(today, 12)))
        val pregnant = s.copy(mode = Mode.PREGNANT)
        assertNull(Reminders.nextPeriod(Cycle.forecast(diary(starts), pregnant, today), pregnant, at(today, 12)))
        assertNull(Reminders.nextPeriod(Cycle.forecast(emptyMap(), s, today), s, at(today, 12)))
    }

    @Test fun theLogReminderIsTodayOrTomorrow() {
        val s = plain.copy(remindLog = true, remindLogTime = 20 * 60 + 30)
        assertEquals(at(today, 20, 30), Reminders.nextLog(s, at(today, 8)))
        assertEquals(at(today + 1, 20, 30), Reminders.nextLog(s, at(today, 20, 30)))
        assertNull(Reminders.nextLog(plain, at(today, 8)))
        assertEquals("20:30", Reminders.clock(20 * 60 + 30)); assertEquals("09:00", Reminders.clock(540))
    }

    @Test fun aReminderIsDroppedWhenItNoLongerApplies() {
        val s = plain.copy(remindPeriod = true, remindPeriodDays = 2, remindLog = true, remindWording = Wording.CLEAR)
        val d = diary(starts)
        val due = Cycle.forecast(d, s, today).next!!.likely - 2
        val f = Cycle.forecast(d, s, due)
        val n = Reminders.due(ReminderKind.PERIOD, d, f, s)!!
        assertEquals("Reminder", n.title)
        assertTrue(n.text, n.text.startsWith("Your period is likely around ${uk.jj.quietcycle.logic.Dates.short(due + 2)}. Most likely "))
        assertNull(Reminders.due(ReminderKind.PERIOD, d, Cycle.forecast(d, s, due - 1), s))
        // The period came early and is under way: nothing is shown.
        val early = d + (due to DayLog(due, period = true))
        assertNull(Reminders.due(ReminderKind.PERIOD, early, Cycle.forecast(early, s, due), s))
        assertNull(Reminders.due(ReminderKind.PERIOD, d, f, s.copy(remindPeriod = false)))
        // Logging
        assertNotNull(Reminders.due(ReminderKind.LOG, d, f, s))
        assertNull(Reminders.due(ReminderKind.LOG, d + (due to DayLog(due, tags = setOf("mood.calm"))), f, s))
        assertTrue(Reminders.due(ReminderKind.PERIOD, d, Cycle.forecast(d, s.copy(hormonal = true), due), s.copy(hormonal = true))!!.text.startsWith("Your next bleed"))
    }

    @Test fun remindersGiveNothingAwayUnlessAsked() {
        assertEquals(Wording.DISCREET, Settings().remindWording); assertFalse(Settings().remindPeriod); assertFalse(Settings().remindLog)
        for (kind in ReminderKind.entries) {
            val n = Reminders.example(kind, plain)
            for (word in listOf("period", "cycle", "bleed", "QuietCycle")) assertFalse("$kind says $word", n.text.contains(word, ignoreCase = true) || n.title.contains(word, ignoreCase = true))
        }
        assertEquals("Vitamins", Reminders.example(ReminderKind.PERIOD, plain.copy(remindWording = Wording.OWN, remindOwnText = " Vitamins ")).text)
        assertEquals(Reminders.DISCREET_LOG, Reminders.example(ReminderKind.LOG, plain.copy(remindWording = Wording.OWN, remindOwnText = "  ")).text)
        assertTrue(Reminders.example(ReminderKind.PERIOD, plain.copy(remindWording = Wording.CLEAR)).text.contains("period"))
        // Settings survive being saved and read back.
        val s = plain.copy(remindPeriod = true, remindPeriodDays = 4, remindPeriodTime = 615, remindLog = true, remindLogTime = 1290, remindWording = Wording.OWN, remindOwnText = "Tea")
        assertEquals(s, Settings.fromJson(s.toJson()))
    }

    // ---- Share card ----

    @Test fun theShareCardShowsOnlyWhatIsTicked() {
        val f = Cycle.forecast(diary(starts), plain, today)
        val full = ShareCards.build(f, plain, CardOptions(note = "  See you Friday  "))
        assertEquals("Cycle update", full.heading); assertEquals("DAY", full.label); assertEquals("12", full.big)
        assertEquals(listOf("Next period around 8 Dec", "Most likely 6 to 10 Dec"), full.lines)
        assertEquals("See you Friday", full.note); assertNotNull(full.caveat)
        assertEquals("Day 12. Next period around 8 Dec. Most likely 6 to 10 Dec. See you Friday", full.text)
        val bare = ShareCards.build(f, plain, CardOptions(day = false, next = false))
        assertNull(bare.big); assertEquals(0f, bare.progress); assertTrue(full.progress > 0f); assertTrue(bare.lines.isEmpty()); assertNull(bare.caveat); assertEquals("", bare.text)
        assertEquals(ShareCards.NOTE_MAX, ShareCards.build(f, plain, CardOptions(note = "x".repeat(200))).note.length)
        for (spec in listOf(full, bare)) assertFalse((spec.lines + spec.heading + (spec.caveat ?: "")).joinToString(" ").contains("fertil", ignoreCase = true))
        val preg = plain.copy(mode = Mode.PREGNANT)
        val p = ShareCards.build(Cycle.forecast(diary(listOf(today - 70)), preg, today), preg, CardOptions())
        assertEquals("Pregnancy update", p.heading); assertEquals("WEEK", p.label); assertEquals("10", p.big); assertEquals(2, p.lines.size)
    }

    @Test fun theShareCardDraws() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val f = Cycle.forecast(diary(starts), plain, today)
        val b = Documents.card(context, ShareCards.build(f, plain, CardOptions(note = "Thought you would want to know")))
        assertEquals(Documents.CARD_W, b.width); assertEquals(Documents.CARD_H, b.height)
        File("build/shots").mkdirs()
        File("build/shots/share_card.png").writeBytes(Documents.png(b))
        File("build/shots/share_card_bare.png").writeBytes(Documents.png(Documents.card(context, ShareCards.build(f, plain, CardOptions(day = false, next = false, note = "Running late today")))))
    }

    // ---- The manifest ----

    @Test fun theAppAsksOnlyForWhatItNeeds() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        val asked = Regex("uses-permission android:name=\"([^\"]+)\"").findAll(manifest).map { it.groupValues[1] }.toSet()
        assertEquals(setOf("android.permission.USE_BIOMETRIC", "android.permission.POST_NOTIFICATIONS", "android.permission.RECEIVE_BOOT_COMPLETED"), asked)
        assertFalse(manifest.contains("android.permission.INTERNET")); assertFalse(manifest.contains("EXACT_ALARM")); assertFalse(manifest.contains("EXTERNAL_STORAGE"))
        assertTrue(manifest.contains("<receiver android:name=\".ReminderReceiver\" android:exported=\"false\">"))
        assertTrue(manifest.contains("android:authorities=\"uk.jj.quietcycle.share\" android:exported=\"false\""))
        assertEquals("<cache-path name=\"share\" path=\"share/\"/>", File("src/main/res/xml/share_paths.xml").readLines().first { it.contains("path=") }.trim())
    }
}
