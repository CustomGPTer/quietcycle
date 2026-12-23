// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle.logic

import uk.jj.quietcycle.data.DayLog
import uk.jj.quietcycle.data.Settings
import java.time.LocalDate

/**
 * The diary as a plain spreadsheet file (CSV), one row per logged day, oldest first. It opens in Excel, Google Sheets
 * and Numbers. It is not protected in any way, and the screen that makes it says so.
 */
object Csv {
    private const val BOM = "﻿"

    /** Quotes a cell, and stops a note that starts with = + - or @ being run as a formula by a spreadsheet. */
    fun cell(v: String): String {
        val safe = if (v.isNotEmpty() && v[0] in "=+-@\t\r") "'$v" else v
        return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }

    private fun labels(log: DayLog, prefix: String) = log.tags.filter { it.startsWith(prefix) }.map { Catalog.label(it) }.sorted().joinToString("; ")

    fun build(days: Map<Long, DayLog>, s: Settings): String {
        val episodes = Cycle.episodes(days.values.filter { it.period }.map { it.day })
        val sex = s.sexVisible
        // What is hidden in first-periods mode is left out of the spreadsheet too, the same as in the report.
        val tests = !s.firstPeriods
        val head = buildList {
            add("Date"); add("Cycle day"); add("Period"); add("Flow"); add("Spotting"); add("Signs of a heavy period"); add("Pain")
            add("Body"); add("Mood"); add("Perimenopause"); add("Discharge")
            if (sex) { add("Sex and intimacy"); add("Bleeding after sex") }
            if (tests) add("Tests")
            add("Water (glasses)"); add("Weight (kg)"); add("Sleep (hours)")
            Catalog.pms.forEach { add("PMS diary: ${it.label}") }
            add("Note")
        }
        val out = StringBuilder(BOM)
        out.append(head.joinToString(",") { cell(it) }).append("\r\n")
        for (log in days.values.sortedBy { it.day }) {
            val row = buildList {
                add(LocalDate.ofEpochDay(log.day).toString())
                add(Cycle.cycleDayOf(episodes, log.day)?.toString().orEmpty())
                add(if (log.period) "Yes" else "")
                add(Catalog.flow.getOrNull(log.flow - 1).orEmpty())
                add(if (log.spotting) "Yes" else "")
                add(labels(log, "heavy."))
                add(Catalog.pain.getOrNull(log.pain - 1).orEmpty())
                add(labels(log, "sym.")); add(labels(log, "mood.")); add(labels(log, "peri.")); add(labels(log, "dis."))
                if (sex) { add(labels(log, "sex.")); add(if (Catalog.AFTER_SEX in log.tags) "Yes" else "") }
                if (tests) add(labels(log, "test."))
                add(if (log.water > 0) log.water.toString() else "")
                add(if (log.weight > 0) "%.1f".format(java.util.Locale.UK, log.weight / 1000.0) else "")
                add(if (log.sleep > 0) "%.2f".format(java.util.Locale.UK, log.sleep / 60.0) else "")
                Catalog.pms.forEach { add(log.pms[it.id]?.let { v -> Catalog.pmsScale.getOrNull(v) }.orEmpty()) }
                add(log.note)
            }
            out.append(row.joinToString(",") { cell(it) }).append("\r\n")
        }
        return out.toString()
    }
}
