// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EditCalendar
import androidx.compose.material.icons.outlined.Summarize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import uk.jj.quietcycle.data.Store
import uk.jj.quietcycle.logic.Cycle
import uk.jj.quietcycle.logic.Dates

/** The history of logged cycles, newest first, with the figures the estimates rest on. */
@Composable
fun CyclesScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    val reduce = LocalReduceMotion.current
    val s by store.settings.collectAsState()
    val days by store.days.collectAsState()
    val today = remember { platform.today() }
    val f = remember(days, s, today) { Cycle.forecast(days, s, today) }
    val st = f.stats
    val grow = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) { if (!reduce) grow.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp)) {
        Gap(18.dp)
        Text("Your cycles", style = Type.display, color = p.ink)

        if (f.episodes.isEmpty()) {
            Gap(28.dp)
            SoftCard(Modifier.fillMaxWidth()) {
                Text("Nothing here yet", style = Type.heading, color = p.ink)
                Gap(6.dp)
                Text("Once you have logged a period, each cycle will be listed here with its length. Add past periods too and the estimates start from your own pattern straight away.", style = Type.body, color = p.inkSoft)
                Gap(16.dp)
                PrimaryButton("Add period days", Modifier.fillMaxWidth(), icon = Icons.Outlined.EditCalendar) { nav.editPeriods() }
            }
            return@Column
        }

        Gap(14.dp)
        var view by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
        Segmented(listOf("History", "Patterns", "Trends"), view) { view = it }
        if (view == 1) { PatternsTab(days, f, grow.value); Gap(28.dp); return@Column }
        if (view == 2) { TrendsTab(days, f, s, grow.value); Gap(28.dp); return@Column }

        Gap(14.dp)
        SoftCard(Modifier.fillMaxWidth().testTag("reportEntry"), onClick = { nav.go(Route.Report) }, padding = androidx.compose.foundation.layout.PaddingValues(vertical = 2.dp)) {
            ListRow(Icons.Outlined.Summarize, "Report for a GP", "A PDF of what you have logged, to take to an appointment") { nav.go(Route.Report) }
        }

        SectionLabel("At a glance")
        SoftCard(Modifier.fillMaxWidth().testTag("glance")) {
            Row(Modifier.fillMaxWidth()) {
                Stat(if (st.n == 0) "–" else "${st.centre}", "days", "Usual cycle", Modifier.weight(1f))
                Stat("${st.periodLength}", "days", "Usual period", Modifier.weight(1f))
                Stat(if (st.n >= 3) "${st.spread}" else "–", "days", "Variation", Modifier.weight(1f))
            }
            Gap(14.dp)
            Text(
                when {
                    st.n == 0 -> "Cycle length appears once two periods are logged. The usual period is ${if (f.episodes.any { it.end < today - 1 }) "from your own log" else "the average until yours is known"}."
                    st.n < 3 -> "From ${st.n} completed ${if (st.n == 1) "cycle" else "cycles"}. Variation shows once three are logged."
                    else -> "From your last ${st.n} completed cycles. The usual cycle is the middle value, so one odd month does not throw it off."
                },
                style = Type.small, color = p.inkSoft,
            )
        }
        Gap(10.dp)
        Text("The NHS describes cycles of 21 to 35 days as normal, and says a period usually lasts 2 to 7 days.", style = Type.small, color = p.inkFaint)

        SectionLabel("History")
        val eps = f.episodes
        val longest = (Cycle.cycleLengths(eps) + (f.cycleDay ?: 0) + 35).max().coerceAtMost(60)
        eps.indices.reversed().forEach { i ->
            val e = eps[i]
            val next = eps.getOrNull(i + 1)
            val length = next?.let { (it.start - e.start).toInt() }
            val current = next == null
            SoftCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (current) "Current cycle" else "${Dates.short(e.start)} to ${Dates.short(next!!.start - 1)}", style = Type.bodyMedium, color = p.ink)
                        Text(if (current) "Started ${Dates.shortYear(e.start)}" else "${Dates.date(e.start).year}", style = Type.small, color = p.inkSoft)
                    }
                    Text(if (current) "Day ${f.cycleDay}" else "$length days", style = Type.heading, color = p.ink, textAlign = TextAlign.End)
                }
                Gap(12.dp)
                val shown = (length ?: f.cycleDay ?: 1).coerceAtMost(longest)
                Box(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(p.inset)) {
                    Box(Modifier.fillMaxWidth(shown.toFloat() / longest * grow.value).fillMaxHeight().clip(CircleShape).background(p.line))
                    Box(Modifier.fillMaxWidth(e.length.coerceAtMost(shown).toFloat() / longest * grow.value).fillMaxHeight().clip(CircleShape).background(p.period))
                }
                Gap(10.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Period ${Dates.days(e.length)}", p.period)
                    if (length != null) when {
                        length !in Cycle.PLAUSIBLE -> Pill("Possible gap in logging")
                        length < 21 -> Pill("Shorter than 21 days", p.mid)
                        length > 35 -> Pill("Longer than 35 days", p.mid)
                    }
                }
            }
            Gap(12.dp)
        }
        Gap(4.dp)
        SecondaryButton("Add or edit period days", Modifier.fillMaxWidth().testTag("editFromCycles"), icon = Icons.Outlined.EditCalendar) { nav.editPeriods() }
        Gap(28.dp)
    }
}

@Composable
private fun Stat(value: String, unit: String, label: String, modifier: Modifier) {
    val p = LocalPalette.current
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = Type.display, color = p.ink)
            if (value != "–") Text(" $unit", style = Type.small, color = p.inkSoft, modifier = Modifier.padding(bottom = 6.dp))
        }
        Text(label, style = Type.small, color = p.inkSoft)
    }
}
