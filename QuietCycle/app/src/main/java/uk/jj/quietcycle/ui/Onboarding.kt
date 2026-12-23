// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PersonOff
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import uk.jj.quietcycle.data.Store
import uk.jj.quietcycle.logic.Cycle
import uk.jj.quietcycle.logic.Dates
import uk.jj.quietcycle.logic.DayMarks
import java.time.LocalDate
import java.time.YearMonth

/** Three short screens. Every question can be skipped, and nothing typed here leaves the phone. */
@Composable
fun Onboarding(store: Store, platform: Platform) {
    val p = LocalPalette.current
    val today = remember { platform.today() }
    var step by remember { mutableIntStateOf(0) }
    var lastStart by remember { mutableStateOf<Long?>(null) }
    var cycle by remember { mutableIntStateOf(0) }
    var period by remember { mutableIntStateOf(0) }
    var hormonal by remember { mutableStateOf(false) }
    var firstPeriods by remember { mutableStateOf(false) }
    var sex by remember { mutableStateOf(false) }

    fun finish(withAnswers: Boolean) {
        if (withAnswers) {
            // Only the start day the person picked is recorded. The rest of that period is not guessed at: its usual length
            // is kept as a setting, and the person can add the other days in the calendar.
            lastStart?.let { start -> store.setPeriodDays(on = setOf(start), off = emptySet()) }
            store.updateSettings { it.copy(onboarded = true, typicalCycle = cycle, typicalPeriod = period, hormonal = hormonal, firstPeriods = firstPeriods, sexLogging = sex && !firstPeriods, unconfirmedStart = lastStart ?: 0) }
        } else store.updateSettings { it.copy(onboarded = true) }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(72.dp)) {
                if (step > 0) IconButton(onClick = { step-- }) { Icon(Icons.Outlined.ChevronLeft, "Back", tint = p.ink) }
            }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                repeat(3) { i ->
                    val w by animateDpAsState(if (i == step) 22.dp else 8.dp, tween(260), label = "dot")
                    Box(Modifier.padding(horizontal = 3.dp).height(8.dp).width(w).clip(CircleShape).background(if (i == step) p.ink else p.line))
                }
            }
            Box(Modifier.width(72.dp), contentAlignment = Alignment.CenterEnd) {
                if (step < 2) TextAction("Skip", modifier = Modifier.testTag("skip")) { if (step == 0) step = 2 else step++ }
            }
        }
        AnimatedContent(
            step, modifier = Modifier.weight(1f),
            transitionSpec = { (fadeIn(tween(240)) + slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) { (if (targetState > initialState) it else -it) / 10 }) togetherWith fadeOut(tween(140)) },
            label = "onb",
        ) { st ->
            when (st) {
                0 -> Welcome { step = 1 }
                1 -> AboutYou(
                    today, lastStart, { lastStart = it }, cycle, { cycle = it }, period, { period = it },
                    hormonal, { hormonal = it }, firstPeriods, { firstPeriods = it }, sex, { sex = it },
                ) { step = 2 }
                else -> Honest { finish(true) }
            }
        }
    }
}

@Composable
private fun Welcome(onNext: () -> Unit) {
    val p = LocalPalette.current
    val reduce = LocalReduceMotion.current
    val a = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) { if (!reduce) a.animateTo(1f, tween(1500, easing = FastOutSlowInEasing)) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Gap(8.dp)
        CycleRing(RingModel(28, 9, 5, 0, 6..20, 13..19, 26), Modifier.size(210.dp), reveal = a.value, stroke = 15.dp) {}
        Gap(12.dp)
        Text("A period diary that keeps to itself", style = Type.display, color = p.ink, textAlign = TextAlign.Center)
        Gap(10.dp)
        Text("Log your periods and how you feel. See what is likely next, as an honest range. Nothing you enter ever leaves this phone.", style = Type.body, color = p.inkSoft, textAlign = TextAlign.Center)
        Gap(22.dp)
        SoftCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 6.dp)) {
            Promise(Icons.Outlined.CloudOff, "It cannot go online", "The app has no internet permission at all.")
            Divider()
            Promise(Icons.Outlined.PersonOff, "No account, no adverts", "No sign-up, no email address, no tracking.")
            Divider()
            Promise(Icons.Outlined.Lock, "Encrypted on this phone", "Add a PIN, or change the app's name and icon, in Settings.")
        }
        Gap(22.dp)
        PrimaryButton("Begin", Modifier.fillMaxWidth().testTag("begin"), onClick = onNext)
        Gap(20.dp)
    }
}

@Composable
private fun Promise(icon: ImageVector, title: String, sub: String) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = p.ink, modifier = Modifier.size(24.dp)); Spacer(Modifier.width(18.dp))
        Column { Text(title, style = Type.bodyMedium, color = p.ink); Text(sub, style = Type.small, color = p.inkSoft) }
    }
}

@Composable
private fun AboutYou(
    today: Long,
    lastStart: Long?, onStart: (Long?) -> Unit,
    cycle: Int, onCycle: (Int) -> Unit,
    period: Int, onPeriod: (Int) -> Unit,
    hormonal: Boolean, onHormonal: (Boolean) -> Unit,
    firstPeriods: Boolean, onFirst: (Boolean) -> Unit,
    sex: Boolean, onSex: (Boolean) -> Unit,
    onNext: () -> Unit,
) {
    val p = LocalPalette.current
    val thisMonth = remember { YearMonth.from(LocalDate.ofEpochDay(today)) }
    var month by remember { mutableStateOf(thisMonth) }
    var dialog by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Gap(6.dp)
        Text("A little about your cycle", style = Type.title, color = p.ink)
        Gap(6.dp)
        Text("Answer what you can and skip the rest. It only makes the first estimates better.", style = Type.body, color = p.inkSoft)

        SectionLabel("When did your last period start?")
        SoftCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 10.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { month = month.minusMonths(1) }, enabled = month > thisMonth.minusMonths(3), modifier = Modifier.testTag("monthBack")) {
                    Icon(Icons.Outlined.ChevronLeft, "Earlier month", tint = if (month > thisMonth.minusMonths(3)) p.ink else p.inkFaint.copy(alpha = 0.4f))
                }
                Text(Dates.monthYear(month.atDay(1)), style = Type.heading, color = p.ink, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                IconButton(onClick = { month = month.plusMonths(1) }, enabled = month < thisMonth) {
                    Icon(Icons.Outlined.ChevronRight, "Later month", tint = if (month < thisMonth) p.ink else p.inkFaint.copy(alpha = 0.4f))
                }
            }
            Gap(6.dp)
            WeekdayHeader()
            MonthGrid(month) { date ->
                val d = date.toEpochDay()
                DayCell(date, DayMarks(period = d == lastStart, predicted = false, fertile = false, ovulation = false), isToday = d == today, selected = false,
                    hasLog = false, future = d > today, editing = null, onClick = if (d > today) null else ({ onStart(if (lastStart == d) null else d) }))
            }
            Gap(4.dp)
            Text(lastStart?.let { "Started ${Dates.full(it)}" } ?: "Tap the first day, or leave it blank", style = Type.small, color = p.inkSoft, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }

        SectionLabel("Your usual pattern")
        SoftCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) {
            ListRow(Icons.Outlined.Straighten, "Cycle length", if (cycle == 0) "Not sure" else "About $cycle days") { dialog = "cycle" }
            Divider()
            ListRow(Icons.Outlined.Straighten, "Period length", if (period == 0) "Not sure" else "About ${Dates.days(period)}") { dialog = "period" }
        }

        SectionLabel("Make it fit you")
        SoftCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) {
            ListRow(null, "I use hormonal contraception", "The pill, patch, ring, implant, injection or hormonal coil. Ovulation will not be estimated.",
                trailing = { Box(Modifier.testTag("hormonal")) { Toggle(hormonal, onHormonal) } })
            Divider()
            ListRow(null, "My periods started recently", "Keeps things simple and hides sex and fertility features.",
                trailing = { Box(Modifier.testTag("first")) { Toggle(firstPeriods, onFirst) } })
            if (!firstPeriods) {
                Divider()
                ListRow(null, "Include sex and intimacy", "Adds sex and sex drive to what you can log. You can change this later.",
                    trailing = { Box(Modifier.testTag("sex")) { Toggle(sex, onSex) } })
            }
        }
        Gap(22.dp)
        PrimaryButton("Continue", Modifier.fillMaxWidth().testTag("continue"), onClick = onNext)
        Gap(20.dp)
    }
    dialog?.let { which ->
        val isCycle = which == "cycle"
        LengthDialog(
            title = if (isCycle) "Usual cycle length" else "Usual period length",
            body = if (isCycle) "Count from the first day of one period to the day before the next. The NHS describes 21 to 35 days as normal."
            else "How many days your period usually lasts. The NHS says a period usually lasts 2 to 7 days.",
            value = if (isCycle) cycle else period, range = if (isCycle) 15..60 else 1..10, start = if (isCycle) 28 else 5,
            onDone = { v -> if (isCycle) onCycle(v) else onPeriod(v); dialog = null }, onCancel = { dialog = null },
        )
    }
}

@Composable
private fun Honest(onDone: () -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
        Gap(6.dp)
        Text("What this app can and cannot do", style = Type.title, color = p.ink)
        Gap(16.dp)
        HonestPoint("It gives estimates, as ranges", "Bodies are not clocks, so you will see a most likely date with a range either side. The range narrows as you log more.")
        HonestPoint("It is not contraception", "The estimated fertile days come from dates alone. Do not rely on them to avoid pregnancy.")
        HonestPoint("It is a diary, not a doctor", "It is not a medical device and it does not diagnose anything. Where the NHS says something is worth mentioning to a GP, it will tell you, gently.")
        HonestPoint("It is yours alone", "There is no copy anywhere else unless you make one. If you delete the app or lose the phone, the diary goes with it. To keep a copy, use Settings, Back up and export: it saves a password-protected file wherever you choose.")
        Gap(18.dp)
        PrimaryButton("I understand", Modifier.fillMaxWidth().testTag("understand"), onClick = onDone)
        Gap(20.dp)
    }
}

@Composable
private fun HonestPoint(title: String, body: String) {
    val p = LocalPalette.current
    Row(Modifier.padding(vertical = 10.dp)) {
        Box(Modifier.padding(top = 8.dp).size(8.dp).clip(CircleShape).background(p.accent))
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, style = Type.heading, color = p.ink)
            Gap(2.dp)
            Text(body, style = Type.body, color = p.inkSoft)
        }
    }
}
