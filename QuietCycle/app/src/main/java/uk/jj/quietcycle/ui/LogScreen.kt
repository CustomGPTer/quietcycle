// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import uk.jj.quietcycle.data.DayLog
import uk.jj.quietcycle.data.Store
import uk.jj.quietcycle.logic.Advice
import uk.jj.quietcycle.logic.Catalog
import uk.jj.quietcycle.logic.Cycle
import uk.jj.quietcycle.logic.Dates

/** Logging for one day. Every tap is saved straight away, so there is nothing to lose by leaving. */
@Composable
fun LogScreen(store: Store, platform: Platform, nav: Nav, startDay: Long) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState()
    val days by store.days.collectAsState()
    val today = rememberToday(platform)
    var day by remember { mutableLongStateOf(startDay.coerceAtMost(today)) }
    val log = days[day] ?: DayLog(day)
    fun save(next: DayLog) = store.saveDay(next)
    val pregnant = s.mode == uk.jj.quietcycle.data.Mode.PREGNANT && day >= s.pregnantSince
    val cycleDay = remember(days, day) { Cycle.cycleDayOf(Cycle.episodes(days.values.filter { it.period }.map { it.day }), day) }

    Column(Modifier.fillMaxSize()) {
        TopBar(Dates.relative(day, today), onBack = { nav.back() })
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { day -= 1 }, modifier = Modifier.testTag("prevDay")) { Icon(Icons.Outlined.ChevronLeft, "Previous day", tint = p.ink) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(Dates.shortYear(day), style = Type.bodyMedium, color = p.ink)
                Text(if (pregnant) "Pregnancy mode" else cycleDay?.let { "Cycle day $it" } ?: "Before your first logged period", style = Type.small, color = p.inkSoft)
            }
            IconButton(onClick = { day += 1 }, enabled = day < today, modifier = Modifier.testTag("nextDay")) {
                Icon(Icons.Outlined.ChevronRight, "Next day", tint = if (day < today) p.ink else p.inkFaint.copy(alpha = 0.4f))
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Gap(10.dp)
            SoftCard(Modifier.fillMaxWidth()) {
                // In pregnancy mode the switch records bleeding, not a period, so it never restarts the count of weeks.
                val bleeding = if (pregnant) log.spotting || log.period else log.period
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (pregnant) "Bleeding" else "Period", style = Type.heading, color = p.ink)
                        Text(if (pregnant) "Switch on if you have any bleeding today" else if (log.period) "This is a period day" else "Switch on if you are bleeding today", style = Type.small, color = p.inkSoft)
                    }
                    Box(Modifier.testTag("periodSwitch")) {
                        Toggle(bleeding) { on ->
                            save(
                                if (pregnant) (if (on) log.copy(spotting = true) else Store.periodOff(log).copy(spotting = false))
                                else if (on) Store.periodOn(log) else Store.periodOff(log)
                            )
                        }
                    }
                }
                AnimatedVisibility(log.period && !pregnant) {
                    Column {
                        Gap(16.dp)
                        Text("Flow", style = Type.smallMedium, color = p.ink)
                        Gap(8.dp)
                        Segmented(Catalog.flow, log.flow - 1) { i -> save(log.copy(flow = if (log.flow == i + 1) 0 else i + 1)) }
                        Gap(18.dp)
                        Text(Catalog.heavy.title, style = Type.smallMedium, color = p.ink)
                        Text(Catalog.heavy.hint!!, style = Type.small, color = p.inkSoft)
                        Gap(6.dp)
                        Catalog.heavy.items.forEach { item -> CheckRow(item.label, log.has(item.id)) { save(log.toggle(item.id)) } }
                    }
                }
                Gap(16.dp)
                Text("Other bleeding", style = Type.smallMedium, color = p.ink)
                AnimatedVisibility(!log.period && !pregnant) {
                    Column {
                        CheckRow("Spotting or bleeding between periods", log.spotting, Modifier.testTag("spotting")) { save(log.copy(spotting = !log.spotting)) }
                    }
                }
                if (!s.firstPeriods) CheckRow("Bleeding after sex", log.has(Catalog.AFTER_SEX)) { save(log.toggle(Catalog.AFTER_SEX)) }
            }
            // Bleeding in pregnancy gets its advice right here, at the moment it is logged.
            if (pregnant && Advice.bled(log)) {
                Gap(12.dp)
                UrgentCard(Advice.pregnancyBleeding(), null)
            }
            Gap(12.dp)
            SoftCard(Modifier.fillMaxWidth()) {
                Text("Pain", style = Type.heading, color = p.ink)
                Gap(10.dp)
                Segmented(Catalog.pain, log.pain - 1) { i -> save(log.copy(pain = if (log.pain == i + 1) 0 else i + 1)) }
            }
            Catalog.visible(s).forEach { cat ->
                Gap(12.dp)
                SoftCard(Modifier.fillMaxWidth()) {
                    Text(cat.title, style = Type.heading, color = p.ink)
                    if (cat.hint != null) { Gap(2.dp); Text(cat.hint, style = Type.small, color = p.inkSoft) }
                    Gap(12.dp)
                    ChipFlow { cat.items.forEach { item -> SelectChip(item.label, log.has(item.id)) { save(log.toggle(item.id)) } } }
                }
            }
            if (s.pmsDiary) { Gap(12.dp); PmsCard(log, ::save) }
            if (s.wellbeing) { Gap(12.dp); WellbeingCard(log, s, ::save) }
            Gap(12.dp)
            SoftCard(Modifier.fillMaxWidth()) {
                Text("Note", style = Type.heading, color = p.ink)
                Gap(10.dp)
                // The field keeps its own text so typing is never interrupted by a save.
                var text by remember(day) { mutableStateOf(log.note) }
                OutlinedTextField(
                    text, { text = it.take(2000); save((store.day(day)).copy(note = text)) },
                    modifier = Modifier.fillMaxWidth().testTag("note"), shape = RoundedCornerShape(18.dp), minLines = 3,
                    textStyle = Type.body.copy(color = p.ink), placeholder = { Text("Anything you want to remember", style = Type.body, color = p.inkFaint) },
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.ink, unfocusedBorderColor = p.line, cursorColor = p.ink),
                )
            }
            Gap(8.dp)
            Text("Saved on this phone only.", style = Type.small, color = p.inkFaint, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Gap(16.dp)
        }
        Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp)) {
            PrimaryButton("Done", Modifier.fillMaxWidth().testTag("done")) { nav.back() }
        }
    }
}

/** A full-width tick row, for choices too long to fit a chip. */
@Composable
fun CheckRow(text: String, checked: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    val fill by animateColorAsState(if (checked) p.ink else Color.Transparent, tween(160), label = "tick")
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).toggleable(value = checked, role = Role.Checkbox, onValueChange = { onClick() }).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(fill).border(1.5.dp, if (checked) p.ink else p.inkFaint, CircleShape), contentAlignment = Alignment.Center) {
            if (checked) Icon(Icons.Outlined.Check, null, tint = p.onInk, modifier = Modifier.size(15.dp))
        }
        Spacer(Modifier.width(14.dp))
        Text(text, style = Type.body, color = p.ink, modifier = Modifier.weight(1f))
    }
}
