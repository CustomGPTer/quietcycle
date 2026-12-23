// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import uk.jj.quietcycle.data.DayLog
import uk.jj.quietcycle.data.Mode
import uk.jj.quietcycle.data.Settings
import uk.jj.quietcycle.data.Store
import uk.jj.quietcycle.logic.Catalog
import uk.jj.quietcycle.logic.Cycle
import uk.jj.quietcycle.logic.Dates
import uk.jj.quietcycle.logic.Forecast
import uk.jj.quietcycle.logic.Insights
import uk.jj.quietcycle.logic.Phase
import uk.jj.quietcycle.logic.Pms
import uk.jj.quietcycle.logic.Pregnancy
import uk.jj.quietcycle.logic.Units

// ---------------------------------------------------------------- What the app is used for

private data class ModeChoice(val mode: Mode, val title: String, val body: String)

private val modeChoices = listOf(
    ModeChoice(Mode.TRACK, "Track my cycle", "Periods, symptoms and what is likely next."),
    ModeChoice(Mode.PLAN, "Trying for a baby", "The same tracking, with the NHS advice on trying to get pregnant. It does not tell you which days to try."),
    ModeChoice(Mode.PREGNANT, "I'm pregnant", "Pauses period and fertile-day estimates and counts the weeks from your last period."),
    ModeChoice(Mode.PERI, "Perimenopause", "Adds symptoms such as brain fog and palpitations, and allows for periods becoming less regular."),
)

fun modeName(m: Mode) = modeChoices.first { it.mode == m }.title

@Composable
fun ModeScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState()
    Column(Modifier.fillMaxSize()) {
        TopBar("What you use it for", onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding()) {
            Text("You can change this at any time. Nothing you have logged is lost when you switch.", style = Type.body, color = p.inkSoft)
            Gap(14.dp)
            modeChoices.forEach { c ->
                val on = s.mode == c.mode
                SoftCard(
                    Modifier.fillMaxWidth().testTag("mode_${c.mode.name}"), border = if (on) p.ink else null,
                    onClick = { store.updateSettings { it.copy(mode = c.mode, pregnantSince = if (c.mode == Mode.PREGNANT && it.mode != Mode.PREGNANT) platform.today() else it.pregnantSince) } },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(c.title, style = Type.heading, color = p.ink)
                            Gap(2.dp)
                            Text(c.body, style = Type.small, color = p.inkSoft)
                        }
                        Spacer(Modifier.width(12.dp))
                        Box(Modifier.size(26.dp).clip(CircleShape).background(if (on) p.ink else Color.Transparent).border(1.5.dp, if (on) p.ink else p.inkFaint, CircleShape), contentAlignment = Alignment.Center) {
                            if (on) Icon(Icons.Outlined.Check, "Selected", tint = p.onInk, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Gap(12.dp)
            }
            if (s.firstPeriods) Text("\"My periods started recently\" is on in Settings, so fertility features stay hidden in every mode.", style = Type.small, color = p.inkFaint)
            Gap(20.dp)
        }
    }
}

// ---------------------------------------------------------------- Today cards for each mode

/** Pregnancy mode: the ring counts weeks from the last period, with the 37 to 42 week window dotted. */
fun pregnancyRing(f: Forecast): RingModel? {
    val lmp = f.cycleStart ?: return null
    val total = Pregnancy.LATE_WEEKS * 7
    return RingModel(total, ((f.today - lmp).toInt() + 1).coerceIn(1, total), 0, 0, null, null, Pregnancy.EARLY_WEEKS * 7 + 1)
}

@Composable
fun PregnancyCard(f: Forecast, onEnd: () -> Unit, onCalendar: () -> Unit) {
    val p = LocalPalette.current
    val lmp = f.cycleStart
    SoftCard(Modifier.fillMaxWidth().testTag("pregnancyCard")) {
        Text("Estimates are paused", style = Type.heading, color = p.ink)
        Gap(6.dp)
        if (lmp == null) {
            Text("Add the first day of your last period in the calendar and the weeks will be counted from there.", style = Type.small, color = p.inkSoft)
            Gap(8.dp)
            TextAction("Open the calendar", modifier = Modifier.offset(x = (-16).dp), color = p.ink, onClick = onCalendar)
        } else {
            val w = Pregnancy.weeks(lmp, f.today); val d = Pregnancy.extraDays(lmp, f.today)
            Text("$w ${if (w == 1) "week" else "weeks"}${if (d > 0) " and ${Dates.days(d)}" else ""}, counted from the first day of your last period, ${Dates.shortYear(lmp)}.", style = Type.body, color = p.ink)
            Gap(8.dp)
            Text("Pregnancy normally lasts from 37 to 42 weeks from the first day of your last period. For you that is ${Dates.range(Pregnancy.windowStart(lmp), Pregnancy.windowEnd(lmp))}${if (Dates.date(Pregnancy.windowEnd(lmp)).year != Dates.date(f.today).year) " ${Dates.date(Pregnancy.windowEnd(lmp)).year}" else ""}.",
                style = Type.small, color = p.inkSoft)
            Gap(8.dp)
            Text("A scan at around 12 weeks gives a more accurate date than counting from your period. Go by what your midwife tells you.", style = Type.small, color = p.inkSoft)
        }
        Gap(8.dp)
        Text("NHS: Pregnancy due date calculator", style = Type.small.copy(fontSize = Type.small.fontSize * 0.9f), color = p.inkFaint)
        Gap(6.dp)
        TextAction("Go back to tracking my cycle", modifier = Modifier.offset(x = (-16).dp).testTag("endPause"), color = p.ink, onClick = onEnd)
    }
}

/** Trying for a baby: the NHS advice in full, and nothing that picks days. */
@Composable
fun ConceiveCard() {
    val p = LocalPalette.current
    SoftCard(Modifier.fillMaxWidth().testTag("conceiveCard")) {
        Text("Trying for a baby", style = Type.heading, color = p.ink)
        Gap(6.dp)
        Text("The NHS advice is simple: have sex without contraception every 2 to 3 days. If you are 39 or under and do this, it is likely you will get pregnant within a year.",
            style = Type.small, color = p.inkSoft)
        Gap(8.dp)
        Text("The estimated fertile days are a guide from your dates only and can be wrong, so this app does not pick days for you. Speak to a GP if you have been trying for 1 year or more.",
            style = Type.small, color = p.inkSoft)
        Gap(8.dp)
        Text("NHS: Trying to get pregnant", style = Type.small.copy(fontSize = Type.small.fontSize * 0.9f), color = p.inkFaint)
    }
}

// ---------------------------------------------------------------- Logging: wellbeing and the PMS diary

@Composable
private fun CountRow(label: String, value: String, canLess: Boolean, tag: String, onLess: () -> Unit, onMore: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = Type.bodyMedium, color = p.ink, modifier = Modifier.weight(1f))
        Box(Modifier.size(44.dp).clip(CircleShape).border(1.5.dp, p.line, CircleShape).clickable(enabled = canLess, onClick = onLess), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Remove, "Less $label", tint = if (canLess) p.ink else p.inkFaint)
        }
        Text(value, style = Type.bodyMedium, color = p.ink, textAlign = TextAlign.Center, modifier = Modifier.width(96.dp))
        Box(Modifier.size(44.dp).clip(CircleShape).border(1.5.dp, p.line, CircleShape).clickable(onClick = onMore).testTag(tag), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Add, "More $label", tint = p.ink)
        }
    }
}

@Composable
fun WellbeingCard(log: DayLog, s: Settings, save: (DayLog) -> Unit) {
    val p = LocalPalette.current
    SoftCard(Modifier.fillMaxWidth()) {
        Text("Wellbeing", style = Type.heading, color = p.ink)
        Gap(8.dp)
        CountRow("Water", if (log.water == 0) "–" else "${log.water} ${if (log.water == 1) "glass" else "glasses"}", log.water > 0, "waterMore",
            { save(log.copy(water = log.water - 1)) }, { save(log.copy(water = (log.water + 1).coerceAtMost(30))) })
        CountRow("Sleep", if (log.sleep == 0) "–" else Units.sleep(log.sleep), log.sleep > 0, "sleepMore",
            { save(log.copy(sleep = (log.sleep - 30).coerceAtLeast(0))) }, { save(log.copy(sleep = if (log.sleep == 0) 420 else (log.sleep + 30).coerceAtMost(960))) })
        Gap(6.dp)
        // What is typed is kept as typed. Only a valid value is saved; an empty box clears the weight; anything else
        // shows a message and leaves the last saved weight as it was.
        var error by remember(log.day, s.stones) { mutableStateOf(false) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Weight", style = Type.bodyMedium, color = p.ink, modifier = Modifier.weight(1f))
            val colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.ink, unfocusedBorderColor = p.line, cursorColor = p.ink)
            if (s.stones) {
                val (st0, lb0) = if (log.weight > 0) Units.stones(log.weight) else 0 to 0
                var st by remember(log.day) { mutableStateOf(if (log.weight > 0) "$st0" else "") }
                var lb by remember(log.day) { mutableStateOf(if (log.weight > 0) "$lb0" else "") }
                fun push() {
                    if (st.isEmpty() && lb.isEmpty()) { error = false; save(log.copy(weight = 0)); return }
                    val a = st.toIntOrNull(); val b = if (lb.isEmpty()) 0 else lb.toIntOrNull()
                    if (a != null && b != null && a in 3..50 && b in 0..13) { error = false; save(log.copy(weight = Units.fromStones(a, b))) } else error = true
                }
                OutlinedTextField(st, { st = it.filter(Char::isDigit).take(2); push() }, singleLine = true, modifier = Modifier.width(84.dp), shape = RoundedCornerShape(16.dp),
                    textStyle = Type.body.copy(color = p.ink), suffix = { Text("st", style = Type.small, color = p.inkSoft) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), colors = colors, isError = error)
                Spacer(Modifier.width(8.dp))
                OutlinedTextField(lb, { lb = it.filter(Char::isDigit).take(2); push() }, singleLine = true, modifier = Modifier.width(84.dp), shape = RoundedCornerShape(16.dp),
                    textStyle = Type.body.copy(color = p.ink), suffix = { Text("lb", style = Type.small, color = p.inkSoft) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), colors = colors, isError = error)
            } else {
                var kg by remember(log.day) { mutableStateOf(if (log.weight > 0) "%.1f".format(java.util.Locale.UK, log.weight / 1000.0) else "") }
                OutlinedTextField(
                    kg, { v ->
                        // A decimal comma ("65,5") is read the same as a point.
                        kg = v.filter { it.isDigit() || it == '.' || it == ',' }.take(6)
                        if (kg.isEmpty()) { error = false; save(log.copy(weight = 0)) }
                        else {
                            val n = Units.parseKg(kg)
                            if (n != null) { error = false; save(log.copy(weight = n)) } else error = true
                        }
                    },
                    singleLine = true, modifier = Modifier.width(132.dp).testTag("weight"), shape = RoundedCornerShape(16.dp), textStyle = Type.body.copy(color = p.ink),
                    suffix = { Text("kg", style = Type.small, color = p.inkSoft) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), colors = colors, isError = error,
                )
            }
        }
        if (error) Text(if (s.stones) "Use 3 to 50 stones and 0 to 13 pounds. Your last saved weight is kept." else "Use a weight from 20 to 300 kg. Your last saved weight is kept.",
            style = Type.small, color = p.danger, modifier = Modifier.testTag("weightError"))
    }
}

@Composable
fun PmsCard(log: DayLog, save: (DayLog) -> Unit) {
    val p = LocalPalette.current
    SoftCard(Modifier.fillMaxWidth().testTag("pmsCard")) {
        Text("PMS diary", style = Type.heading, color = p.ink)
        Gap(2.dp)
        Text("Rate today: 0 none, 1 mild, 2 moderate, 3 severe. Rate what you can; anything left blank is not counted.", style = Type.small, color = p.inkSoft)
        Gap(10.dp)
        Catalog.pms.forEach { item ->
            val v = log.pms[item.id]
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
                Text(item.label, style = Type.body, color = p.ink, modifier = Modifier.weight(1f))
                (0..3).forEach { n ->
                    val on = v == n
                    Box(
                        Modifier.padding(start = 6.dp).size(38.dp).clip(CircleShape).background(if (on) p.ink else Color.Transparent).border(1.5.dp, if (on) p.ink else p.line, CircleShape)
                            // Only the item tapped is recorded. Items not rated stay blank rather than being counted as "none".
                            .selectable(selected = on, role = Role.RadioButton) { save(log.copy(pms = log.pms + (item.id to n))) }
                            .semantics { contentDescription = "${item.label}: ${Catalog.pmsScale[n]}" },
                        contentAlignment = Alignment.Center,
                    ) { Text("$n", style = Type.smallMedium, color = if (on) p.onInk else p.inkSoft) }
                }
            }
        }
        Gap(8.dp)
        Row {
            TextAction("None of these today", modifier = Modifier.offset(x = (-16).dp).testTag("pmsNone"), color = p.ink) { save(log.copy(pms = Catalog.pms.associate { it.id to 0 })) }
            if (log.pms.isNotEmpty()) TextAction("Clear") { save(log.copy(pms = emptyMap())) }
        }
    }
}

@Composable
fun PmsScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState()
    val days by store.days.collectAsState()
    val today = rememberToday(platform)
    val reduce = LocalReduceMotion.current
    val grow = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) { if (!reduce) grow.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }
    val sum = remember(days, s) { Pms.summary(days, Cycle.episodes(days.values.filter { it.period }.map { it.day }), s.pmsStart, today) }
    Column(Modifier.fillMaxSize()) {
        TopBar("PMS diary", onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding()) {
            Text("PMS is the name for symptoms that come in the weeks before a period. The NHS suggests keeping a symptom diary for at least 2 cycles and taking it to a GP appointment.", style = Type.body, color = p.inkSoft)
            Gap(14.dp)
            SoftCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Daily diary", style = Type.heading, color = p.ink)
                        Text(if (s.pmsDiary) "On since ${Dates.shortYear(s.pmsStart)}. It takes about 20 seconds a day." else "Adds eleven quick ratings to each day's log.", style = Type.small, color = p.inkSoft)
                    }
                    Box(Modifier.testTag("pmsSwitch")) {
                        Toggle(s.pmsDiary) { on -> store.updateSettings { it.copy(pmsDiary = on, pmsStart = if (on && it.pmsStart == 0L) today else it.pmsStart) } }
                    }
                }
                if (s.pmsDiary) {
                    Gap(12.dp)
                    PrimaryButton("Fill in today", Modifier.fillMaxWidth().testTag("pmsToday")) { nav.go(Route.Log(today)) }
                }
            }
            if (s.pmsStart > 0) {
                SectionLabel("Progress")
                SoftCard(Modifier.fillMaxWidth().testTag("pmsProgress")) {
                    Text("${sum.comparisons.coerceAtMost(Pms.CYCLES_NEEDED)} of ${Pms.CYCLES_NEEDED} periods rated before and after · ${Dates.days(sum.daysRecorded)} recorded", style = Type.bodyMedium, color = p.ink)
                    Gap(10.dp)
                    Box(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(p.inset)) {
                        Box(Modifier.fillMaxWidth((sum.comparisons.coerceAtMost(Pms.CYCLES_NEEDED)).toFloat() / Pms.CYCLES_NEEDED * grow.value).fillMaxHeight().clip(CircleShape).background(p.accent))
                    }
                    Gap(10.dp)
                    Text("A period counts once you have rated at least one day in the week before it and one day in the week after it ends." +
                        if (sum.elapsed > sum.comparisons) " ${sum.elapsed - sum.comparisons} more ${if (sum.elapsed - sum.comparisons == 1) "period has" else "periods have"} passed without ratings on both sides." else "",
                        style = Type.small, color = p.inkSoft)
                }
            }
            if (sum.rows.isNotEmpty()) {
                SectionLabel(if (sum.ready) "What your diary shows" else "So far")
                SoftCard(Modifier.fillMaxWidth().testTag("pmsRows")) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { LegendDot(p.period, "Week before a period"); LegendDot(p.fertile, "Week after it ends") }
                    Gap(12.dp)
                    sum.rows.forEach { r ->
                        Text(r.label, style = Type.smallMedium, color = p.ink)
                        Gap(4.dp)
                        ScoreBar(r.before, p.period, grow.value, "%.1f".format(r.before))
                        Gap(3.dp)
                        ScoreBar(r.after, p.fertile, grow.value, "%.1f".format(r.after))
                        Gap(12.dp)
                    }
                    val higher = sum.rows.count { it.higherBefore }
                    Text(
                        "Average rating on the 0 to 3 scale, from ${sum.beforeDays} rated ${if (sum.beforeDays == 1) "day" else "days"} before and ${sum.afterDays} after, " +
                            "across ${sum.comparisons} ${if (sum.comparisons == 1) "period" else "periods"}. " + when (higher) {
                            0 -> "Nothing scored clearly higher in the week before your period than in the week after."
                            1 -> "1 item scored clearly higher in the week before your period than in the week after."
                            else -> "$higher items scored clearly higher in the week before your period than in the week after."
                        },
                        style = Type.small, color = p.inkSoft,
                    )
                }
            }
            SectionLabel("Good to know")
            SoftCard(Modifier.fillMaxWidth()) {
                Text("This diary is a record to show a GP. It cannot diagnose PMS or the more severe form, PMDD.", style = Type.small, color = p.inkSoft)
                Gap(8.dp)
                Text("NHS advice is to see a GP if the things you have tried have not helped, or your symptoms are affecting your daily life.", style = Type.small, color = p.inkSoft)
                Gap(8.dp)
                Text("If you ever feel you might harm yourself, call 999 or go to A&E. You can call Samaritans free on 116 123 at any time.", style = Type.smallMedium, color = p.ink)
                Gap(8.dp)
                Text("NHS: PMS (premenstrual syndrome)", style = Type.small.copy(fontSize = Type.small.fontSize * 0.9f), color = p.inkFaint)
            }
            Gap(24.dp)
        }
    }
}

@Composable
private fun ScoreBar(value: Float, color: Color, grow: Float, label: String) {
    val p = LocalPalette.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(10.dp).clip(CircleShape).background(p.inset)) {
            Box(Modifier.fillMaxWidth((value / 3f).coerceIn(0f, 1f) * grow).fillMaxHeight().clip(CircleShape).background(color))
        }
        Text(label, style = Type.small, color = p.inkSoft, textAlign = TextAlign.End, modifier = Modifier.width(36.dp))
    }
}

// ---------------------------------------------------------------- Patterns and trends

@Composable
fun PatternsTab(days: Map<Long, DayLog>, f: Forecast, grow: Float) {
    val p = LocalPalette.current
    val patterns = remember(days, f.episodes) { Insights.patterns(days, f.episodes) }
    val total = remember(f.episodes) { Insights.completed(f.episodes).size }
    if (patterns.isEmpty()) {
        Gap(16.dp)
        SoftCard(Modifier.fillMaxWidth()) {
            Text("No patterns to show yet", style = Type.heading, color = p.ink)
            Gap(6.dp)
            Text(
                if (total < Insights.MIN_CYCLES) "Patterns appear once two full cycles are logged. Each time you log a symptom or mood, it is placed in its cycle: during your period, in the week before the next one, or on other days."
                else "Nothing has been logged in two or more cycles yet. Log symptoms and moods as they happen and they will be compared here.",
                style = Type.body, color = p.inkSoft,
            )
        }
        return
    }
    Gap(14.dp)
    Text("From your last $total full cycles. Each bar counts the cycles in which it was logged at least once.", style = Type.small, color = p.inkSoft)
    Gap(12.dp)
    patterns.forEach { pt ->
        SoftCard(Modifier.fillMaxWidth().testTag("pattern_${pt.id}")) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(pt.label, style = Type.heading, color = p.ink, modifier = Modifier.weight(1f))
                Text("${pt.cycles} of ${pt.total} cycles", style = Type.small, color = p.inkSoft)
            }
            Gap(2.dp)
            Text(pt.reading, style = Type.smallMedium, color = if (pt.reading.startsWith("No")) p.inkSoft else p.accent)
            Gap(12.dp)
            listOf(Phase.PERIOD to "During your period", Phase.BEFORE to "Week before your period", Phase.OTHER to "Other days").forEach { (ph, name) ->
                val n = pt.byPhase[ph] ?: 0
                Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(name, style = Type.small, color = p.inkSoft, modifier = Modifier.width(152.dp))
                    Box(Modifier.weight(1f).height(10.dp).clip(CircleShape).background(p.inset)) {
                        Box(Modifier.fillMaxWidth(n.toFloat() / pt.total * grow).fillMaxHeight().clip(CircleShape).background(if (ph == Phase.PERIOD) p.period else if (ph == Phase.BEFORE) p.accent else p.inkFaint))
                    }
                    Text("$n", style = Type.smallMedium, color = p.ink, textAlign = TextAlign.End, modifier = Modifier.width(24.dp))
                }
            }
        }
        Gap(12.dp)
    }
    Text("This shows what you logged and when. It cannot tell you the cause. If a pattern is affecting your daily life, it is worth showing a GP.", style = Type.small, color = p.inkFaint)
}

@Composable
fun TrendsTab(days: Map<Long, DayLog>, f: Forecast, s: Settings, grow: Float) {
    val p = LocalPalette.current
    val eps = f.episodes
    val lengths = Cycle.cycleLengths(eps).mapIndexed { i, l -> eps[i] to l }.filter { it.second in Cycle.PLAUSIBLE }.takeLast(12)
    Gap(16.dp)
    SoftCard(Modifier.fillMaxWidth().testTag("trendCycles")) {
        Text("Cycle length", style = Type.heading, color = p.ink)
        Text("Days from the start of one period to the start of the next", style = Type.small, color = p.inkSoft)
        Gap(14.dp)
        if (lengths.size < 2) Text("A chart appears once three periods are logged.", style = Type.body, color = p.inkSoft)
        else {
            Bars(lengths.map { it.second }, lengths.map { Dates.date(it.first.start).let { d -> "${d.dayOfMonth}/${d.monthValue}" } }, 21..35, p.accent, grow)
            Gap(8.dp)
            Text("The shaded band is 21 to 35 days, which the NHS describes as normal. Each bar is labelled with the date that cycle started.", style = Type.small, color = p.inkFaint)
        }
    }
    Gap(12.dp)
    val periods = eps.filter { it.end < f.today - 1 }.takeLast(12)
    SoftCard(Modifier.fillMaxWidth().testTag("trendPeriods")) {
        Text("Period length", style = Type.heading, color = p.ink)
        Text("Days of bleeding in each period", style = Type.small, color = p.inkSoft)
        Gap(14.dp)
        if (periods.size < 2) Text("A chart appears once two periods are logged.", style = Type.body, color = p.inkSoft)
        else {
            Bars(periods.map { it.length }, periods.map { Dates.date(it.start).let { d -> "${d.dayOfMonth}/${d.monthValue}" } }, 2..7, p.period, grow, floor = 0)
            Gap(8.dp)
            Text("The shaded band is 2 to 7 days, the usual length of a period according to the NHS.", style = Type.small, color = p.inkFaint)
        }
    }
    if (s.wellbeing) {
        val from = f.today - 89
        val recent = days.values.filter { it.day in from..f.today }.sortedBy { it.day }
        listOf(
            Triple("Weight", recent.filter { it.weight > 0 }.map { it.day to it.weight / 1000f }) { v: Float -> Units.weight(Math.round(v * 1000), s.stones) },
            Triple("Sleep", recent.filter { it.sleep > 0 }.map { it.day to it.sleep / 60f }) { v: Float -> Units.sleep(Math.round(v * 60)) },
            Triple("Water", recent.filter { it.water > 0 }.map { it.day to it.water.toFloat() }) { v: Float -> "${Math.round(v)} glasses" },
        ).forEach { (title, pts, fmt) ->
            Gap(12.dp)
            SoftCard(Modifier.fillMaxWidth().testTag("trend$title")) {
                Text(title, style = Type.heading, color = p.ink)
                Text("Last 90 days", style = Type.small, color = p.inkSoft)
                Gap(12.dp)
                if (pts.size < 2) Text("A line appears once it has been logged on two days.", style = Type.body, color = p.inkSoft)
                else Line(pts, from, f.today, fmt, p.accent, grow)
            }
        }
    }
}

/** Simple rounded bars with the value above each and a label below. [band] is shaded behind them. */
@Composable
private fun Bars(values: List<Int>, labels: List<String>, band: IntRange, color: Color, grow: Float, floor: Int? = null) {
    val p = LocalPalette.current
    val lo = floor ?: (minOf(values.min(), band.first) - 4).coerceAtLeast(0)
    val hi = maxOf(values.max(), band.last) + 2
    val h = 132.dp
    Row(
        Modifier.fillMaxWidth().height(h + 44.dp).drawBehind {
            val top = 22.dp.toPx(); val area = h.toPx()
            val y1 = top + area * (1f - (band.last - lo).toFloat() / (hi - lo))
            val y2 = top + area * (1f - (band.first - lo).toFloat() / (hi - lo))
            drawRoundRect(p.inset, Offset(0f, y1), Size(size.width, y2 - y1), CornerRadius(10.dp.toPx()))
        }.semantics { contentDescription = values.joinToString(", ") { "$it days" } },
        horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom,
    ) {
        values.forEachIndexed { i, v ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$v", style = Type.small.copy(fontSize = Type.small.fontSize * 0.88f), color = p.ink)
                Gap(3.dp)
                val frac = ((v - lo).toFloat() / (hi - lo)).coerceIn(0.03f, 1f)
                Box(Modifier.width(if (values.size > 8) 12.dp else 18.dp).height(h * frac * grow.coerceAtLeast(0.02f)).clip(RoundedCornerShape(7.dp)).background(if (v in band) color else p.mid))
                Gap(5.dp)
                Text(labels[i], style = Type.small.copy(fontSize = Type.small.fontSize * 0.72f), color = p.inkFaint, maxLines = 1)
            }
        }
    }
}

/** A line over a fixed date range, with the lowest and highest values named. */
@Composable
private fun Line(points: List<Pair<Long, Float>>, from: Long, to: Long, fmt: (Float) -> String, color: Color, grow: Float) {
    val p = LocalPalette.current
    val min = points.minOf { it.second }; val max = points.maxOf { it.second }
    val span = (max - min).takeIf { it > 0f } ?: 1f
    Text("Lowest ${fmt(min)} · highest ${fmt(max)} · latest ${fmt(points.last().second)}", style = Type.small, color = p.inkSoft)
    Gap(10.dp)
    Canvas(Modifier.fillMaxWidth().height(110.dp)) {
        val pad = 8.dp.toPx()
        fun at(pt: Pair<Long, Float>) = Offset(
            pad + (size.width - 2 * pad) * (pt.first - from).toFloat() / (to - from).coerceAtLeast(1),
            pad + (size.height - 2 * pad) * (1f - (pt.second - min) / span),
        )
        drawLine(p.line, Offset(0f, size.height - 1f), Offset(size.width, size.height - 1f), 1.dp.toPx())
        val shown = points.take((points.size * grow).toInt().coerceAtLeast(1))
        val path = Path().apply { shown.forEachIndexed { i, pt -> val o = at(pt); if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } }
        drawPath(path, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        shown.forEach { drawCircle(color, 3.5.dp.toPx(), at(it)); drawCircle(p.surface, 1.5.dp.toPx(), at(it)) }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(Dates.short(from), style = Type.small.copy(fontSize = Type.small.fontSize * 0.85f), color = p.inkFaint)
        Text("Today", style = Type.small.copy(fontSize = Type.small.fontSize * 0.85f), color = p.inkFaint)
    }
}

