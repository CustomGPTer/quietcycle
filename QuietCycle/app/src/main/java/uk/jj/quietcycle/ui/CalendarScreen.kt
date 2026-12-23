// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Text
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import uk.jj.quietcycle.data.Store
import uk.jj.quietcycle.logic.Catalog
import uk.jj.quietcycle.logic.Cycle
import uk.jj.quietcycle.logic.Dates
import uk.jj.quietcycle.logic.DayMarks
import java.time.LocalDate
import java.time.YearMonth

private val weekdays = listOf("M", "T", "W", "T", "F", "S", "S")

/** One month laid out Monday first, the way UK calendars are. */
@Composable
fun MonthGrid(month: YearMonth, cell: @Composable (LocalDate) -> Unit) {
    val first = month.atDay(1)
    val blanks = first.dayOfWeek.value - 1
    val total = blanks + month.lengthOfMonth()
    Column {
        for (week in 0 until (total + 6) / 7) {
            Row(Modifier.fillMaxWidth()) {
                for (col in 0 until 7) {
                    val n = week * 7 + col - blanks + 1
                    Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                        if (n in 1..month.lengthOfMonth()) cell(month.atDay(n))
                    }
                }
            }
        }
    }
}

@Composable
fun WeekdayHeader() {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth()) {
        weekdays.forEach { Text(it, style = Type.label, color = p.inkFaint, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) }
    }
}

@Composable
fun DayCell(
    date: LocalDate,
    marks: DayMarks,
    isToday: Boolean,
    selected: Boolean,
    hasLog: Boolean,
    future: Boolean,
    /** null when not editing; otherwise whether this day is ticked as a period day. */
    editing: Boolean?,
    onClick: (() -> Unit)?,
) {
    val p = LocalPalette.current
    val reduce = LocalReduceMotion.current
    val filled = editing ?: marks.period
    val fill by animateColorAsState(if (filled) p.period else Color.Transparent, if (reduce) snap() else tween(180), label = "fill")
    val pop by animateFloatAsState(if (filled) 1f else 0.86f, if (reduce) snap() else spring(dampingRatio = 0.55f, stiffness = 500f), label = "pop")
    val what = buildString {
        append(Dates.full(date.toEpochDay()))
        if (filled) append(", period day")
        if (editing == null) {
            if (marks.predicted) append(", period likely")
            if (marks.ovulation) append(", estimated ovulation range") else if (marks.fertile) append(", estimated fertile day")
        }
    }
    Box(
        Modifier.fillMaxSize().padding(1.dp).semantics { contentDescription = what }
            .then(if (onClick != null) Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (editing == null && selected) Box(Modifier.size(44.dp).clip(CircleShape).background(p.inset))
        Box(
            Modifier.size(38.dp).scale(if (filled) pop else 1f).clip(CircleShape).background(fill)
                .then(if (editing != null && !filled && !future) Modifier.border(1.5.dp, p.line, CircleShape) else Modifier),
        )
        if (editing == null && marks.predicted) {
            val c = p.period
            Canvas(Modifier.size(38.dp)) {
                drawCircle(c, size.minDimension / 2 - 1.5.dp.toPx(), style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()))))
            }
        }
        if (isToday) Box(Modifier.size(44.dp).border(2.dp, p.ink, CircleShape))
        Text(
            "${date.dayOfMonth}", style = if (isToday || filled) Type.bodyMedium else Type.body,
            color = when { filled -> p.onPeriod; future && editing != null -> p.inkFaint.copy(alpha = 0.5f); future -> p.inkSoft; else -> p.ink },
        )
        // Fertile days are marked quietly under the number: a bar for the ovulation range, a dot for the days around it.
        if (editing == null && marks.ovulation) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp).width(14.dp).height(3.dp).clip(CircleShape).background(p.fertile))
        else if (editing == null && marks.fertile) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp).size(5.dp).clip(CircleShape).background(p.fertile.copy(alpha = 0.55f)))
        if (editing == null && hasLog) Box(Modifier.align(Alignment.TopEnd).padding(top = 5.dp, end = 7.dp).size(5.dp).clip(CircleShape).background(if (filled) p.onPeriod else p.ink))
    }
}

@Composable
fun CalendarScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    val reduce = LocalReduceMotion.current
    val s by store.settings.collectAsState()
    val days by store.days.collectAsState()
    val today = rememberToday(platform)
    val f = remember(days, s, today) { Cycle.forecast(days, s, today) }
    val thisMonth = remember { YearMonth.from(LocalDate.ofEpochDay(today)) }
    val months = remember(days.keys.minOrNull()) {
        val earliest = days.keys.minOrNull()?.let { YearMonth.from(LocalDate.ofEpochDay(it)) }
        val start = listOfNotNull(thisMonth.minusMonths(12), earliest).min()
        generateSequence(start) { it.plusMonths(1) }.takeWhile { !it.isAfter(thisMonth.plusMonths(6)) }.toList()
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = months.indexOf(thisMonth).coerceAtLeast(0))
    var selected by remember { mutableStateOf<Long?>(null) }
    val original = remember(days) { days.values.filter { it.period }.map { it.day }.toSet() }
    var pending by remember { mutableStateOf<Set<Long>?>(null) }
    LaunchedEffect(nav.calendarEdit) {
        if (nav.calendarEdit) { pending = original; selected = null; nav.calendarEdit = false }
    }
    val editing = pending != null

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Gap(18.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (editing) "Edit period days" else "Calendar", style = Type.display, color = p.ink, modifier = Modifier.weight(1f))
                if (!editing) SecondaryButton("Edit", Modifier.height(44.dp).testTag("editPeriods"), icon = Icons.Outlined.Edit) { pending = original; selected = null }
            }
            Gap(8.dp)
            if (editing) Text("Tap each day you had your period, then save. Tap a day again to clear it.", style = Type.small, color = p.inkSoft)
            else CalendarLegend(s.fertileVisible)
            Gap(12.dp)
            WeekdayHeader()
            Gap(4.dp)
        }
        LazyColumn(Modifier.weight(1f).testTag("months"), state = listState, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
            items(months.size, key = { months[it].toString() }) { i ->
                val m = months[i]
                Column(Modifier.padding(bottom = 10.dp)) {
                    Text(Dates.monthYear(m.atDay(1)), style = Type.heading, color = p.ink, modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 6.dp))
                    MonthGrid(m) { date ->
                        val d = date.toEpochDay()
                        val future = d > today
                        DayCell(
                            date = date,
                            marks = Cycle.marks(f, days, d),
                            isToday = d == today,
                            selected = selected == d,
                            hasLog = days[d]?.let { it.copy(period = false, flow = 0).isEmpty.not() } == true,
                            future = future,
                            editing = pending?.contains(d),
                            onClick = when {
                                editing && future -> null
                                editing -> ({ pending = pending!!.let { if (d in it) it - d else it + d } })
                                else -> ({ selected = if (selected == d) null else d })
                            },
                        )
                    }
                }
            }
        }
        AnimatedVisibility(editing, enter = if (reduce) EnterTransition.None else fadeIn() + expandVertically(), exit = if (reduce) ExitTransition.None else fadeOut() + shrinkVertically()) {
            Row(Modifier.fillMaxWidth().background(p.bg).padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                // While the bar is closing, a second tap finds no draft and does nothing.
                SecondaryButton("Cancel", Modifier.weight(1f).testTag("cancelEdit"), enabled = editing) { pending = null }
                PrimaryButton("Save", Modifier.weight(1f).testTag("saveEdit"), color = p.period, enabled = editing) {
                    val now = pending ?: return@PrimaryButton
                    pending = null
                    store.setPeriodDays(on = now - original, off = original - now)
                }
            }
        }
        AnimatedVisibility(!editing && selected != null, enter = if (reduce) EnterTransition.None else fadeIn() + expandVertically(), exit = if (reduce) ExitTransition.None else fadeOut() + shrinkVertically()) {
            val d = selected ?: today
            val marks = Cycle.marks(f, days, d)
            val cycleDay = Cycle.cycleDayOf(f.episodes, d)
            SoftCard(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp).testTag("dayPanel")) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(Dates.full(d), style = Type.heading, color = p.ink, modifier = Modifier.weight(1f))
                    IconButton(onClick = { selected = null }, modifier = Modifier.testTag("dayPanelClose")) { Icon(Icons.Outlined.Close, "Close", tint = p.inkSoft) }
                }
                val lines = buildList {
                    if (cycleDay != null && d <= today) add("Cycle day $cycleDay")
                    if (marks.predicted) add("A period is likely around here")
                    if (marks.ovulation) add("In the estimated ovulation range") else if (marks.fertile) add("An estimated fertile day")
                }
                if (lines.isNotEmpty()) { Gap(2.dp); Text(lines.joinToString(" · "), style = Type.small, color = p.inkSoft) }
                val summary = days[d]?.let { Catalog.summary(it, s) }.orEmpty()
                // A busy day scrolls inside the panel, so the month above and the button below always keep their room.
                if (summary.isNotEmpty()) {
                    Gap(10.dp)
                    Box(Modifier.heightIn(max = 132.dp).verticalScroll(rememberScrollState())) { ChipFlow { summary.forEach { Pill(it, p.ink) } } }
                }
                if (d <= today) {
                    Gap(12.dp)
                    PrimaryButton(if (summary.isEmpty()) "Log this day" else "Edit this day", Modifier.fillMaxWidth().testTag("logDay")) { nav.go(Route.Log(d)) }
                } else if (lines.isEmpty()) { Gap(2.dp); Text("Nothing estimated for this day.", style = Type.small, color = p.inkSoft) }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun CalendarLegend(showFertile: Boolean) {
    val p = LocalPalette.current
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        LegendDot(p.period, "Period")
        Row(verticalAlignment = Alignment.CenterVertically) {
            val c = p.period
            Canvas(Modifier.size(12.dp)) { drawCircle(c, size.minDimension / 2 - 1.dp.toPx(), style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 2.5.dp.toPx())))) }
            Box(Modifier.width(6.dp))
            Text("Period likely", style = Type.small.copy(fontSize = Type.small.fontSize * 0.9f), color = p.inkSoft)
        }
        if (showFertile) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(p.fertile.copy(alpha = 0.55f)))
                Box(Modifier.width(6.dp))
                Text("Estimated fertile days", style = Type.small.copy(fontSize = Type.small.fontSize * 0.9f), color = p.inkSoft)
            }
            LegendBar(p.fertile, "Ovulation range")
        }
    }
}
