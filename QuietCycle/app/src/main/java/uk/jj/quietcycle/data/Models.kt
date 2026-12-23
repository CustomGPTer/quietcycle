// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle.data

import org.json.JSONArray
import org.json.JSONObject

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** What the app is being used for. */
enum class Wording { DISCREET, CLEAR, OWN }

enum class Mode { TRACK, PLAN, PREGNANT, PERI }

/**
 * Everything logged for one calendar day. [day] is the number of days since 1 January 1970 (LocalDate.toEpochDay).
 * [tags] holds the chips from Catalog, each id prefixed by its category ("sym.cramps", "mood.calm").
 */
data class DayLog(
    val day: Long,
    val period: Boolean = false,
    /** 0 not set, 1 light, 2 medium, 3 heavy. Only meaningful on a period day. */
    val flow: Int = 0,
    /** Bleeding or spotting that is not part of a period. */
    val spotting: Boolean = false,
    /** 0 not set, 1 none, 2 mild, 3 moderate, 4 severe. */
    val pain: Int = 0,
    val tags: Set<String> = emptySet(),
    val note: String = "",
    /** Glasses or cups of fluid. 0 means not logged. */
    val water: Int = 0,
    /** Body weight in grams. 0 means not logged. */
    val weight: Int = 0,
    /** Sleep in minutes. 0 means not logged. */
    val sleep: Int = 0,
    /** PMS diary ratings for the day: item id to 0 (none) .. 3 (severe). Empty means the diary was not filled in. */
    val pms: Map<String, Int> = emptyMap(),
) {
    val isEmpty: Boolean get() = !period && flow == 0 && !spotting && pain == 0 && tags.isEmpty() && note.isBlank() &&
        water == 0 && weight == 0 && sleep == 0 && pms.isEmpty()

    fun has(tag: String) = tag in tags
    fun toggle(tag: String) = copy(tags = if (tag in tags) tags - tag else tags + tag)

    fun toJson(): JSONObject = JSONObject().apply {
        put("d", day)
        if (period) put("p", true)
        if (flow != 0) put("f", flow)
        if (spotting) put("s", true)
        if (pain != 0) put("pn", pain)
        if (tags.isNotEmpty()) put("t", JSONArray(tags.sorted()))
        if (note.isNotBlank()) put("n", note)
        if (water != 0) put("w", water)
        if (weight != 0) put("kg", weight)
        if (sleep != 0) put("sl", sleep)
        if (pms.isNotEmpty()) put("pms", JSONObject().apply { pms.forEach { (k, v) -> put(k, v) } })
    }

    companion object {
        fun fromJson(o: JSONObject) = DayLog(
            day = o.getLong("d"),
            period = o.optBoolean("p", false),
            flow = o.optInt("f", 0),
            spotting = o.optBoolean("s", false),
            pain = o.optInt("pn", 0),
            tags = o.optJSONArray("t")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }.orEmpty(),
            note = o.optString("n", ""),
            water = o.optInt("w", 0),
            weight = o.optInt("kg", 0),
            sleep = o.optInt("sl", 0),
            pms = o.optJSONObject("pms")?.let { h -> h.keys().asSequence().associateWith { h.getInt(it) } }.orEmpty(),
        )
    }
}

data class Settings(
    val onboarded: Boolean = false,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    /** Index into Accents. 3 is Rose, QuietCycle's own colour. */
    val accent: Int = 3,
    val reduceMotion: Boolean = false,
    val appTitle: String = "QuietCycle",
    val launcherIcon: String = "ring",
    val launcherName: String = "quietcycle",
    val lockEnabled: Boolean = false,
    val lockBiometric: Boolean = false,
    val pinHash: String = "",
    val pinSalt: String = "",
    val pinLength: Int = 4,
    /** Stops screenshots and hides the app's contents in the recent-apps view. */
    val blockScreenshots: Boolean = true,
    val mode: Mode = Mode.TRACK,
    /** On the pill, patch, ring, implant, injection or hormonal coil: ovulation is not estimated. */
    val hormonal: Boolean = false,
    /** Periods started recently: hides sex and fertility features and softens irregular-cycle messages. */
    val firstPeriods: Boolean = false,
    val showFertile: Boolean = true,
    val sexLogging: Boolean = false,
    /** The user's own idea of their usual cycle length, used until enough cycles are logged. 0 means not given. */
    val typicalCycle: Int = 0,
    val typicalPeriod: Int = 0,
    /** The last period-end day the user confirmed, so "Is your period still going?" is not asked twice. */
    val periodEndAck: Long = 0,
    /** Prompt id to the day it was hidden. */
    val hiddenPrompts: Map<String, Long> = emptyMap(),
    /** Optional water, weight and sleep logs. */
    val wellbeing: Boolean = false,
    /** Show weight in stones and pounds rather than kilograms. */
    val stones: Boolean = false,
    val pmsDiary: Boolean = false,
    /** The day the PMS diary was switched on. */
    val pmsStart: Long = 0,
    /** The day pregnancy mode was switched on. */
    val pregnantSince: Long = 0,
    /** A reminder a few days before the next period is likely. */
    val remindPeriod: Boolean = false,
    val remindPeriodDays: Int = 2,
    /** Minutes after midnight. */
    val remindPeriodTime: Int = 9 * 60,
    /** A daily nudge to log, skipped on days already logged. */
    val remindLog: Boolean = false,
    val remindLogTime: Int = 20 * 60,
    /** What a reminder says: DISCREET gives nothing away, CLEAR says what it is about, OWN uses the person's own words. */
    val remindWording: Wording = Wording.DISCREET,
    val remindOwnText: String = "",
    /** Wrong PIN entries in a row, and the wall-clock time until which entry is paused. Kept here so restarting does not reset them. */
    val pinFails: Int = 0,
    val pinWaitUntil: Long = 0,
    /**
     * The start date given during setup when its length was not confirmed. Only that first day is recorded, and the period
     * it began is left out of the usual period length until more of its days are logged. 0 when not set.
     */
    val unconfirmedStart: Long = 0,
) {
    /** Sex logging and fertility estimates are never shown in first-periods mode. */
    val sexVisible: Boolean get() = sexLogging && !firstPeriods
    val fertileVisible: Boolean get() = showFertile && !hormonal && !firstPeriods && mode != Mode.PREGNANT

    fun toJson(): JSONObject = JSONObject().apply {
        put("onboarded", onboarded); put("theme", theme.name); put("accent", accent); put("reduceMotion", reduceMotion)
        put("appTitle", appTitle); put("launcherIcon", launcherIcon); put("launcherName", launcherName)
        put("lockEnabled", lockEnabled); put("lockBiometric", lockBiometric); put("pinHash", pinHash)
        put("pinSalt", pinSalt); put("pinLength", pinLength)
        put("blockScreenshots", blockScreenshots); put("mode", mode.name); put("hormonal", hormonal)
        put("firstPeriods", firstPeriods); put("showFertile", showFertile); put("sexLogging", sexLogging)
        put("typicalCycle", typicalCycle); put("typicalPeriod", typicalPeriod); put("periodEndAck", periodEndAck)
        put("hiddenPrompts", JSONObject().apply { hiddenPrompts.forEach { (k, v) -> put(k, v) } })
        put("wellbeing", wellbeing); put("stones", stones); put("pmsDiary", pmsDiary); put("pmsStart", pmsStart); put("pregnantSince", pregnantSince)
        put("remindPeriod", remindPeriod); put("remindPeriodDays", remindPeriodDays); put("remindPeriodTime", remindPeriodTime)
        put("remindLog", remindLog); put("remindLogTime", remindLogTime); put("remindWording", remindWording.name); put("remindOwnText", remindOwnText)
        put("pinFails", pinFails); put("pinWaitUntil", pinWaitUntil); put("unconfirmedStart", unconfirmedStart)
    }

    companion object {
        fun fromJson(o: JSONObject): Settings {
            val d = Settings()
            return Settings(
                onboarded = o.optBoolean("onboarded", false),
                theme = runCatching { ThemeMode.valueOf(o.optString("theme", "SYSTEM")) }.getOrDefault(ThemeMode.SYSTEM),
                accent = o.optInt("accent", d.accent),
                reduceMotion = o.optBoolean("reduceMotion", false),
                appTitle = o.optString("appTitle", d.appTitle),
                launcherIcon = o.optString("launcherIcon", d.launcherIcon),
                launcherName = o.optString("launcherName", d.launcherName),
                lockEnabled = o.optBoolean("lockEnabled", false),
                lockBiometric = o.optBoolean("lockBiometric", false),
                pinHash = o.optString("pinHash", ""),
                pinSalt = o.optString("pinSalt", ""),
                pinLength = o.optInt("pinLength", 4),
                blockScreenshots = o.optBoolean("blockScreenshots", true),
                mode = runCatching { Mode.valueOf(o.optString("mode", "TRACK")) }.getOrDefault(Mode.TRACK),
                hormonal = o.optBoolean("hormonal", false),
                firstPeriods = o.optBoolean("firstPeriods", false),
                showFertile = o.optBoolean("showFertile", true),
                sexLogging = o.optBoolean("sexLogging", false),
                typicalCycle = o.optInt("typicalCycle", 0),
                typicalPeriod = o.optInt("typicalPeriod", 0),
                periodEndAck = o.optLong("periodEndAck", 0),
                hiddenPrompts = o.optJSONObject("hiddenPrompts")?.let { h -> h.keys().asSequence().associateWith { h.getLong(it) } }.orEmpty(),
                wellbeing = o.optBoolean("wellbeing", false),
                stones = o.optBoolean("stones", false),
                pmsDiary = o.optBoolean("pmsDiary", false),
                pmsStart = o.optLong("pmsStart", 0),
                pregnantSince = o.optLong("pregnantSince", 0),
                remindPeriod = o.optBoolean("remindPeriod", false),
                remindPeriodDays = o.optInt("remindPeriodDays", d.remindPeriodDays).coerceIn(1, 7),
                remindPeriodTime = o.optInt("remindPeriodTime", d.remindPeriodTime).coerceIn(0, 1439),
                remindLog = o.optBoolean("remindLog", false),
                remindLogTime = o.optInt("remindLogTime", d.remindLogTime).coerceIn(0, 1439),
                remindWording = runCatching { Wording.valueOf(o.optString("remindWording", "DISCREET")) }.getOrDefault(Wording.DISCREET),
                remindOwnText = o.optString("remindOwnText", ""),
                pinFails = o.optInt("pinFails", 0).coerceAtLeast(0),
                pinWaitUntil = o.optLong("pinWaitUntil", 0),
                unconfirmedStart = o.optLong("unconfirmedStart", 0),
            )
        }
    }
}
