// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.EditCalendar
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import uk.jj.quietcycle.data.Settings
import uk.jj.quietcycle.data.Store
import uk.jj.quietcycle.logic.Advice
import uk.jj.quietcycle.logic.Catalog
import uk.jj.quietcycle.logic.Confidence
import uk.jj.quietcycle.logic.Cycle
import uk.jj.quietcycle.logic.Dates
import uk.jj.quietcycle.logic.Forecast
import uk.jj.quietcycle.logic.Library
import uk.jj.quietcycle.logic.Sources
import uk.jj.quietcycle.logic.Stats

/** Key in hiddenPrompts once the "New to periods?" card has been put away. */
const val START_HERE = "starthere"

@Composable
fun TodayScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    val reduce = LocalReduceMotion.current
    val s by store.settings.collectAsState()
    val days by store.days.collectAsState()
    val today = rememberToday(platform)
    val f = remember(days, s, today) { Cycle.forecast(days, s, today) }
    val model = remember(f) { if (f.paused) pregnancyRing(f) else ringModel(f) }
    val log = days[today]
    val reveal = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) { if (!reduce) reveal.animateTo(1f, tween(1100, easing = FastOutSlowInEasing)) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp)) {
        Gap(18.dp)
        Text(Dates.full(today).uppercase(), style = Type.label, color = p.inkSoft)
        Gap(4.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(s.appTitle, style = Type.display, color = p.ink, modifier = Modifier.weight(1f))
            if (f.cycleStart != null) androidx.compose.material3.IconButton(onClick = { nav.go(Route.Share) }, modifier = Modifier.testTag("todayShare")) {
                Icon(Icons.Outlined.IosShare, "Share an update", tint = p.inkSoft)
            }
        }
        Gap(10.dp)

        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            CycleRing(model, Modifier.size(312.dp), reveal = reveal.value, description = ringDescription(f)) {
                RingCentre(f, s.hormonal)
            }
        }
        Gap(4.dp)
        if (model != null && !f.paused) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { RingLegend(model.fertile != null) }
        if (model != null && f.paused) Text("The dotted part marks 37 to 42 weeks", style = Type.small.copy(fontSize = Type.small.fontSize * 0.9f), color = p.inkSoft, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Gap(18.dp)

        // Urgent cards come first and stand apart from the routine ones further down.
        val prompts = remember(days, f, s) { Advice.prompts(days, f, s) }
        val urgent = prompts.filter { it.id in Advice.ALWAYS_SHOWN }
        urgent.forEach { pr -> UrgentCard(pr, nav); Gap(14.dp) }

        if (f.paused) {
            PrimaryButton("Log today", Modifier.fillMaxWidth().testTag("logToday"), icon = Icons.Outlined.Add) { nav.go(Route.Log(today)) }
            Gap(14.dp)
            PregnancyCard(f, onEnd = { store.updateSettings { it.copy(mode = uk.jj.quietcycle.data.Mode.TRACK) } }, onCalendar = { nav.editPeriods() })
        } else if (f.cycleStart == null) {
            PrimaryButton("Add your last period", Modifier.fillMaxWidth().testTag("addFirst"), icon = Icons.Outlined.EditCalendar) { nav.editPeriods() }
            Gap(10.dp)
            Text("Pick the days of your most recent period and ${s.appTitle} will start from there. You can add older ones too.",
                style = Type.small, color = p.inkSoft, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton("Log today", Modifier.weight(1f).testTag("logToday"), icon = Icons.Outlined.Add) { nav.go(Route.Log(today)) }
                SecondaryButton(
                    if (f.inPeriod) "Period logged" else "Period today",
                    Modifier.weight(1f).testTag("periodToday"), icon = if (f.inPeriod) Icons.Outlined.Check else Icons.Outlined.WaterDrop,
                ) { store.setPeriod(today, !store.day(today).period) }
            }
        }

        if (Cycle.shouldAskStillGoing(f, s)) {
            Gap(14.dp)
            SoftCard(Modifier.fillMaxWidth(), border = p.period.copy(alpha = 0.5f)) {
                Text("Is your period still going today?", style = Type.heading, color = p.ink)
                Gap(4.dp)
                Text("Yesterday was logged as a period day.", style = Type.small, color = p.inkSoft)
                Gap(14.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton("Yes", Modifier.weight(1f).testTag("stillYes")) { store.setPeriod(today, true) }
                    SecondaryButton("No, it has ended", Modifier.weight(1.4f).testTag("stillNo")) {
                        store.updateSettings { it.copy(periodEndAck = f.episodes.last().end) }
                    }
                }
            }
        }

        if (f.lateBy > 0 && !s.hormonal) {
            Gap(14.dp)
            SoftCard(Modifier.fillMaxWidth()) {
                Text("Your period is ${Dates.days(f.lateBy)} later than the estimate", style = Type.heading, color = p.ink)
                Gap(6.dp)
                Text(
                    if (s.firstPeriods) "This is common. Periods are often irregular in the first couple of years. If it has come and you have not logged it, add it in the calendar."
                    else "Periods can be late for many reasons, including pregnancy, stress, changes in weight, a lot of exercise and some health conditions. " +
                        "If it has come and you have not logged it, add it in the calendar.",
                    style = Type.small, color = p.inkSoft,
                )
                Gap(10.dp)
                Row(Modifier.offset(x = (-16).dp)) {
                    TextAction("Add period days", color = p.ink) { nav.editPeriods() }
                    TextAction("Read more", modifier = Modifier.testTag("lateMore")) { nav.go(Route.Article("period-missed")) }
                }
            }
        }

        if (s.firstPeriods && START_HERE !in s.hiddenPrompts) {
            Gap(20.dp)
            StartHereCard(nav) { store.updateSettings { it.copy(hiddenPrompts = it.hiddenPrompts + (START_HERE to today)) } }
        }

        if (f.next != null) {
            SectionLabel("Coming up")
            ComingUp(f, s) { nav.go(Route.How) }
            if (s.mode == uk.jj.quietcycle.data.Mode.PLAN && !s.firstPeriods) { Gap(12.dp); ConceiveCard() }
        }

        SectionLabel("Today")
        val summary = log?.let { Catalog.summary(it, s) }.orEmpty()
        SoftCard(Modifier.fillMaxWidth(), onClick = { nav.go(Route.Log(today)) }) {
            if (summary.isEmpty()) Text("Nothing logged yet today. Tap to add how you are feeling.", style = Type.body, color = p.inkSoft)
            else ChipFlow { summary.forEach { Pill(it, p.ink) } }
        }

        val visibleGuides = remember(s.firstPeriods) { Library.visible(s) }
        val routine = prompts.filter { it.id !in Advice.ALWAYS_SHOWN }
        if (routine.isNotEmpty()) {
            SectionLabel("Worth mentioning to a GP")
            routine.forEach { pr ->
                SoftCard(Modifier.fillMaxWidth().testTag("prompt_${pr.id}")) {
                    Text(pr.title, style = Type.heading, color = p.ink)
                    Gap(6.dp)
                    Text(pr.body, style = Type.small, color = p.inkSoft)
                    Gap(8.dp)
                    Text(pr.source, style = Type.small.copy(fontSize = Type.small.fontSize * 0.9f), color = p.inkFaint)
                    Gap(6.dp)
                    val guide = Library.forPrompt[pr.id]?.takeIf { id -> visibleGuides.any { it.id == id } }
                    Row(Modifier.offset(x = (-16).dp)) {
                        if (guide != null) TextAction("Read more", modifier = Modifier.testTag("more_${pr.id}"), color = p.ink) { nav.go(Route.Article(guide)) }
                        if (pr.id !in Advice.ALWAYS_SHOWN) TextAction("Hide for now", modifier = Modifier.testTag("hide_${pr.id}")) {
                            store.updateSettings { it.copy(hiddenPrompts = it.hiddenPrompts + (pr.id to today)) }
                        }
                    }
                }
                Gap(12.dp)
            }
        }
        Gap(28.dp)
    }
}

/** A card for bleeding that needs advice soon. It cannot be hidden and is never filed with the routine cards. */
@Composable
fun UrgentCard(pr: uk.jj.quietcycle.logic.Prompt, nav: Nav?) {
    val p = LocalPalette.current
    SoftCard(Modifier.fillMaxWidth().testTag("prompt_${pr.id}"), border = p.danger) {
        Text("PLEASE READ", style = Type.label, color = p.danger)
        Gap(4.dp)
        Text(pr.title, style = Type.heading, color = p.ink)
        Gap(6.dp)
        Text(pr.body, style = Type.small, color = p.ink)
        Gap(8.dp)
        Text(pr.source, style = Type.small.copy(fontSize = Type.small.fontSize * 0.9f), color = p.inkSoft)
        val guide = Library.forPrompt[pr.id]
        if (nav != null && guide != null) {
            Gap(6.dp)
            Row(Modifier.offset(x = (-16).dp)) {
                TextAction("Read more", modifier = Modifier.testTag("more_${pr.id}"), color = p.ink) { nav.go(Route.Article(guide)) }
            }
        }
    }
}

private fun ringDescription(f: Forecast): String = when {
    f.paused -> "Pregnancy mode"
    f.cycleStart == null -> "No period logged yet"
    f.inPeriod -> "Period day ${f.periodDay}"
    else -> "Cycle day ${f.cycleDay}"
}

@Composable
private fun RingCentre(f: Forecast, hormonal: Boolean) {
    val p = LocalPalette.current
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(190.dp)) {
        when {
            f.paused && f.cycleStart != null -> {
                val w = uk.jj.quietcycle.logic.Pregnancy.weeks(f.cycleStart, f.today); val d = uk.jj.quietcycle.logic.Pregnancy.extraDays(f.cycleStart, f.today)
                Text("WEEKS", style = Type.label, color = p.inkSoft)
                Text("$w", style = Type.bigNumber, color = p.ink)
                Text(if (d == 0) "exactly" else "and ${Dates.days(d)}", style = Type.smallMedium, color = p.inkSoft)
            }
            f.cycleStart == null -> {
                Text("WELCOME", style = Type.label, color = p.inkSoft)
                Gap(8.dp)
                Text("Your cycle will appear here", style = Type.title, color = p.ink, textAlign = TextAlign.Center)
            }
            f.inPeriod -> {
                Text("PERIOD DAY", style = Type.label, color = p.period)
                Text("${f.periodDay}", style = Type.bigNumber, color = p.ink)
                if (f.expectedPeriodEnd != null) Text("Usually about ${Dates.days(f.stats.periodLength)}", style = Type.small, color = p.inkSoft, textAlign = TextAlign.Center)
                else Text("Cycle day ${f.cycleDay}", style = Type.small, color = p.inkSoft)
            }
            else -> {
                val n = f.next!!
                Text("CYCLE DAY", style = Type.label, color = p.inkSoft)
                Text("${f.cycleDay}", style = Type.bigNumber, color = p.ink)
                val left = (n.likely - f.today).toInt()
                Text(
                    when {
                        f.lateBy > 0 -> "Later than estimated"
                        f.today >= n.early -> if (hormonal) "Bleed could start any day" else "Period could start any day"
                        else -> "${if (hormonal) "Bleed" else "Period"} likely in ${Dates.days(left)}"
                    },
                    style = Type.smallMedium, color = if (f.today >= n.early) p.period else p.inkSoft, textAlign = TextAlign.Center,
                )
            }
        }
    }
}

fun confidenceLabel(c: Confidence) = when (c) {
    Confidence.LOW -> "Early estimate"
    Confidence.MEDIUM -> "Good estimate"
    Confidence.HIGH -> "Strong estimate"
    Confidence.VARIES -> "Your cycles vary"
}

fun confidenceText(st: Stats): String = when {
    st.usedDefault -> "A first estimate using the average cycle of 28 days. It will follow your own pattern once you have logged a few periods."
    st.confidence == Confidence.LOW && st.usedTypical && st.n == 0 -> "Based on the cycle length you gave. It will follow your logged cycles as they build up."
    st.confidence == Confidence.LOW && st.usedTypical -> "Based on the cycle length you gave and ${st.n} logged ${if (st.n == 1) "cycle" else "cycles"}. The range narrows as you log more."
    st.confidence == Confidence.LOW -> "Based on ${st.n} logged ${if (st.n == 1) "cycle" else "cycles"}. The range narrows as you log more."
    st.confidence == Confidence.VARIES -> "Your last ${st.n} cycles ranged from ${st.lo} to ${st.hi} days, so the range is wide."
    st.lo == st.hi -> "Based on your last ${st.n} cycles, each ${st.lo} days long."
    else -> "Based on your last ${st.n} cycles, which ranged from ${st.lo} to ${st.hi} days."
}

@Composable
private fun ComingUp(f: Forecast, s: Settings, onHow: () -> Unit) {
    val p = LocalPalette.current
    val n = f.next ?: return
    SoftCard(Modifier.fillMaxWidth().testTag("comingUp"), padding = PaddingValues(20.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            IconBubble(Icons.Outlined.WaterDrop, tint = p.period, bg = p.periodSoft)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(if (s.hormonal) "Next bleed" else "Next period", style = Type.small, color = p.inkSoft)
                Text(if (f.lateBy > 0) "Was likely around ${Dates.short(n.likely)}" else "Around ${Dates.short(n.likely)}", style = Type.heading, color = p.ink)
                Text("Most likely ${Dates.range(n.early, n.late)}", style = Type.small, color = p.inkSoft)
            }
        }
        Gap(12.dp)
        Pill(confidenceLabel(f.stats.confidence), if (f.stats.confidence == Confidence.VARIES) p.mid else p.accent)
        Gap(8.dp)
        Text(confidenceText(f.stats), style = Type.small, color = p.inkSoft)
        if (s.mode == uk.jj.quietcycle.data.Mode.PERI) {
            Gap(8.dp)
            Text("One of the first signs of perimenopause is usually a change to your periods, so treat these dates as a rough guide.", style = Type.small, color = p.inkSoft)
        }

        // The current cycle's estimate while it is still ahead, otherwise the next one.
        val est = f.fertile.firstOrNull { it.end >= f.today }
        if (est != null) {
            Gap(16.dp)
            Row(verticalAlignment = Alignment.Top) {
                IconBubble(Icons.Outlined.Spa, tint = p.fertile, bg = p.fertileSoft)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Estimated fertile days", style = Type.small, color = p.inkSoft)
                    Text(Dates.range(est.start, est.end), style = Type.heading, color = p.ink)
                    Text("Ovulation most likely ${Dates.range(est.ovEarly, est.ovLate)}", style = Type.small, color = p.inkSoft)
                }
            }
            Gap(10.dp)
            Text("An estimate from your dates only. It is not a method of contraception, and pregnancy is possible on other days.", style = Type.small, color = p.inkSoft)
        } else if (s.hormonal) {
            Gap(12.dp)
            Text("Ovulation and fertile days are not estimated while you use hormonal contraception.", style = Type.small, color = p.inkSoft)
        }
        Gap(8.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Info, null, tint = p.inkSoft, modifier = Modifier.size(18.dp))
            TextAction("How this is worked out", modifier = Modifier.testTag("how"), onClick = onHow)
        }
    }
}

@Composable
fun HowScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState()
    val days by store.days.collectAsState()
    val today = rememberToday(platform)
    val f = remember(days, s, today) { Cycle.forecast(days, s, today) }
    Column(Modifier.fillMaxSize()) {
        TopBar("How this is worked out", onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding()) {
            HowBlock("Your next period",
                "${s.appTitle} looks at your own last cycles, up to six of them, and takes the middle value. A cycle runs from the first day of one period to the day before the next. " +
                    "Right now that middle value is ${f.stats.centre} days. " + confidenceText(f.stats))
            HowBlock("Why you see a range",
                "Bodies are not clocks. In a study of more than 600,000 cycles, only about 13 in 100 were exactly 28 days long. " +
                    "So ${s.appTitle} gives a most likely date and a range either side. The range is wider when there is little to go on or when your cycles vary, and it narrows as you log more.")
            if (s.fertileVisible) HowBlock("Ovulation and fertile days",
                "The NHS says ovulation usually happens around 10 to 16 days before the next period, and that it is difficult to pinpoint. " +
                    "So ovulation is shown as a range of days, not a single day. Sperm can survive for up to 7 days and an egg for about a day, " +
                    "so the estimated fertile days start 7 days before the earliest likely ovulation and end the day after the latest.")
            HowBlock("What this cannot do",
                "These are estimates from dates alone. They cannot confirm that ovulation has happened, they are not a method of contraception, and they are not medical advice. " +
                    "${s.appTitle} is a private diary, not a medical device. If something about your periods worries you, speak to a GP or call NHS 111.")
            HowBlock("Left out of the sums",
                "A gap of less than 10 days or more than 60 days between periods is more likely to be a missed entry than a real cycle, so it is left out of the estimate. It still shows in your history.")
            Gap(6.dp)
            SecondaryButton("See the sources", Modifier.fillMaxWidth()) { nav.go(Route.SourcesList) }
            Gap(28.dp)
        }
    }
}

@Composable
private fun HowBlock(title: String, body: String) {
    val p = LocalPalette.current
    Gap(18.dp)
    Text(title, style = Type.heading, color = p.ink)
    Gap(6.dp)
    Text(body, style = Type.body, color = p.inkSoft)
}

@Composable
fun SourcesScreen(nav: Nav) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize()) {
        TopBar("Sources", onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding()) {
            Text("Every health statement in this app rests on one of these. They were last read and checked on ${Sources.CHECKED}. Health information version ${Sources.CONTENT_VERSION}.",
                style = Type.body, color = p.inkSoft)
            Gap(14.dp)
            Sources.all.forEach { src ->
                SoftCard(Modifier.fillMaxWidth()) {
                    Text(src.publisher.uppercase(), style = Type.label, color = p.inkSoft)
                    Gap(6.dp)
                    Text(src.title, style = Type.bodyMedium, color = p.ink)
                    Gap(2.dp)
                    Text(src.reviewed, style = Type.small, color = p.inkFaint)
                    Gap(8.dp)
                    Text(src.used, style = Type.small, color = p.inkSoft)
                }
                Gap(12.dp)
            }
            Gap(20.dp)
        }
    }
}
