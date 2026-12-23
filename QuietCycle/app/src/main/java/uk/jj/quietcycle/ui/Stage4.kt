// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import kotlinx.coroutines.delay
import androidx.compose.runtime.produceState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.jj.quietcycle.data.Mode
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
import java.time.LocalDate

@Composable
private fun fieldColors() = LocalPalette.current.let { p ->
    OutlinedTextFieldDefaults.colors(
        focusedBorderColor = p.ink, unfocusedBorderColor = p.line, cursorColor = p.ink, focusedTextColor = p.ink, unfocusedTextColor = p.ink,
        focusedContainerColor = p.surface, unfocusedContainerColor = p.surface, focusedLabelColor = p.inkSoft, unfocusedLabelColor = p.inkSoft,
    )
}

@Composable
private fun Field(value: String, label: String, tag: String, password: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth().testTag(tag), singleLine = true, shape = RoundedCornerShape(18.dp), textStyle = Type.body,
        label = { Text(label, style = Type.small) }, colors = fieldColors(),
        visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = if (password) KeyboardOptions(keyboardType = KeyboardType.Password) else KeyboardOptions.Default,
    )
}

/** One line of feedback under a button: what just happened, in plain words. */
@Composable
private fun Status(text: String?, bad: Boolean = false, tag: String = "status") {
    val p = LocalPalette.current
    if (text != null) { Gap(10.dp); Text(text, style = Type.small, color = if (bad) p.danger else p.low, modifier = Modifier.testTag(tag)) }
}

private fun stamp(day: Long) = LocalDate.ofEpochDay(day).toString()

// ---------------------------------------------------------------- Report for a GP

@Composable
fun ReportScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val s by store.settings.collectAsState()
    val days by store.days.collectAsState()
    val today = rememberToday(platform)
    var range by remember { mutableIntStateOf(1) }
    var notes by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    val report = remember(days, s, range, notes, name, today) { Reports.build(days, s, today, ReportOptions(Reports.MONTHS[range], notes, name)) }
    // The preview is drawn away from the screen's own thread, a moment after typing stops, and only its first pages are kept.
    val preview by produceState<Pair<List<android.graphics.Bitmap>, Int>?>(null, report) {
        delay(300)
        value = withContext(Dispatchers.Default) { runCatching { Documents.preview(context, report, 1.2f, 6) }.getOrElse { emptyList<android.graphics.Bitmap>() to -1 } }
    }
    val file = "cycle-record-${stamp(today)}.pdf"

    Column(Modifier.fillMaxSize()) {
        TopBar("Report for a GP", onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding()) {
            Text("One or two pages setting out what you have logged, to take to an appointment. It lists facts only. Estimates and fertile days are never included.",
                style = Type.body, color = p.inkSoft)
            SectionLabel("How far back")
            Segmented(Reports.MONTHS.map { "$it months" }, range) { range = it; status = null }
            Gap(14.dp)
            SoftCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) {
                ListRow(Icons.Outlined.EditNote, "Include my notes", "The words you typed on each day", trailing = { Toggle(notes) { notes = it; status = null } })
            }
            Gap(14.dp)
            Field(name, "Name to print at the top (optional)", "reportName") { name = it.take(60); status = null }

            val shown = preview
            SectionLabel(if (shown != null && shown.second > 0) "Preview · ${shown.second} ${if (shown.second == 1) "page" else "pages"}" else "Preview")
            when {
                shown == null -> Text("Drawing the preview…", style = Type.small, color = p.inkSoft, modifier = Modifier.testTag("reportPreparing"))
                shown.second < 0 -> Text("The preview could not be drawn. You can still save or share the PDF, or try again with a shorter time or without notes.",
                    style = Type.small, color = p.danger, modifier = Modifier.testTag("reportPreviewFailed"))
                else -> {
                    shown.first.forEachIndexed { i, b ->
                        Image(b.asImageBitmap(), "Page ${i + 1} of ${shown.second} of the report", Modifier.fillMaxWidth().aspectRatio(Documents.PAGE_W / Documents.PAGE_H.toFloat())
                            .clip(RoundedCornerShape(14.dp)).border(1.dp, p.line, RoundedCornerShape(14.dp)).testTag("reportPage$i"), contentScale = ContentScale.FillWidth)
                        Gap(12.dp)
                    }
                    if (shown.second > shown.first.size) Text("The first ${shown.first.size} of ${shown.second} pages are shown here. The PDF has every page.", style = Type.small, color = p.inkSoft)
                }
            }
            Gap(6.dp)
            PrimaryButton("Save as a PDF", Modifier.fillMaxWidth().testTag("reportSave"), icon = Icons.Outlined.SaveAlt) {
                val bytes = runCatching { Documents.pdf(context, report) }.getOrNull()
                if (bytes == null) status = "The PDF could not be made." else platform.saveFile(file, "application/pdf", bytes) { ok -> status = if (ok) "Saved." else "Not saved." }
            }
            Gap(10.dp)
            SecondaryButton("Share the PDF", Modifier.fillMaxWidth().testTag("reportShare"), icon = Icons.Outlined.IosShare) {
                runCatching { Documents.pdf(context, report) }.getOrNull()?.let { platform.shareFile(file, "application/pdf", it, null) }
            }
            Status(status)
            Gap(14.dp)
            Text("The PDF is not locked. Anyone who has the file can read it, so save or send it only where you are happy for it to be.", style = Type.small, color = p.inkFaint)
            Gap(28.dp)
        }
    }
}

// ---------------------------------------------------------------- Backup, restore and spreadsheet

@Composable
fun BackupScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    val scope = rememberCoroutineScope()
    val days by store.days.collectAsState()
    val s by store.settings.collectAsState()
    val today = rememberToday(platform)
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var picked by remember { mutableStateOf<ByteArray?>(null) }
    var openPw by remember { mutableStateOf("") }
    var restored by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var sheet by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize()) {
        TopBar("Back up and export", onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding()) {
            Text("Your diary lives only on this phone. A backup is the way to move it to a new phone, or to keep a copy somewhere safe. You choose where the file goes.",
                style = Type.body, color = p.inkSoft)

            SectionLabel("Save a backup")
            SoftCard(Modifier.fillMaxWidth().testTag("backupCard")) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBubble(Icons.Outlined.Lock, size = 44.dp); Gap(0.dp)
                    Column(Modifier.padding(start = 14.dp)) {
                        Text("Locked with your password", style = Type.heading, color = p.ink)
                        Text("${days.size} logged ${if (days.size == 1) "day" else "days"} and your settings", style = Type.small, color = p.inkSoft)
                    }
                }
                Gap(14.dp)
                Field(pw, "Choose a password (${Backup.MIN_PASSWORD} or more characters)", "backupPw", password = true) { pw = it; saved = null }
                Gap(10.dp)
                Field(pw2, "Type it again", "backupPw2", password = true) { pw2 = it; saved = null }
                Gap(10.dp)
                Text("There is no way to recover a forgotten password. Without it the backup cannot be opened by anyone, including you.", style = Type.small, color = p.inkSoft)
                Gap(14.dp)
                val ready = pw.length >= Backup.MIN_PASSWORD && pw == pw2 && !busy
                PrimaryButton(if (busy) "Locking the file" else "Save backup file", Modifier.fillMaxWidth().testTag("backupSave"), icon = Icons.Outlined.SaveAlt, enabled = ready) {
                    busy = true
                    scope.launch {
                        val bytes = withContext(Dispatchers.Default) { Backup.seal(store.exportJson(), pw.toCharArray()) }
                        busy = false
                        if (bytes.size > Backup.MAX_BYTES) {
                            saved = "Your diary is too large for one backup file that this app can read back, so nothing was saved. Turning off long notes or clearing very old days will make it smaller." to true
                            return@launch
                        }
                        platform.saveFile("diary-backup-${stamp(today)}.qcbackup", "application/octet-stream", bytes) { ok ->
                            saved = if (ok) "Saved. Keep the password somewhere safe." to false else "Not saved." to true
                            if (ok) { pw = ""; pw2 = "" }
                        }
                    }
                }
                if (pw.isNotEmpty() && pw.length < Backup.MIN_PASSWORD) Status("Use at least ${Backup.MIN_PASSWORD} characters.", bad = true, tag = "backupHint")
                else if (pw2.isNotEmpty() && pw != pw2) Status("The two passwords do not match.", bad = true, tag = "backupHint")
                Status(saved?.first, saved?.second == true, "backupStatus")
            }

            SectionLabel("Restore from a backup")
            SoftCard(Modifier.fillMaxWidth().testTag("restoreCard")) {
                Text("Restoring replaces everything logged on this phone with what is in the backup. This phone's lock, name and icon stay as they are.", style = Type.small, color = p.inkSoft)
                Gap(14.dp)
                SecondaryButton(if (picked == null) "Choose a backup file" else "Choose a different file", Modifier.fillMaxWidth().testTag("restorePick"), icon = Icons.Outlined.UploadFile) {
                    platform.openFile { bytes ->
                        restored = null; openPw = ""
                        when {
                            bytes == null -> { picked = null; platform.lastOpenError()?.let { restored = it to true } }
                            !Backup.looksLikeBackup(bytes) -> { picked = null; restored = "That is not a backup made by this app." to true }
                            else -> picked = bytes
                        }
                    }
                }
                val file = picked
                if (file != null) {
                    Gap(12.dp)
                    Field(openPw, "Password for this backup", "restorePw", password = true) { openPw = it; restored = null }
                    Gap(12.dp)
                    PrimaryButton(if (busy) "Opening" else "Replace my diary with this backup", Modifier.fillMaxWidth().testTag("restoreGo"), enabled = openPw.isNotEmpty() && !busy, color = p.danger) {
                        busy = true
                        scope.launch {
                            val result = withContext(Dispatchers.Default) { runCatching { Backup.open(file, openPw.toCharArray()) } }
                            busy = false
                            val plain = result.getOrNull()
                            if (plain == null) restored = "That password does not open this file." to true
                            else runCatching { store.importJson(plain) }
                                .onSuccess { n -> restored = "Restored $n logged ${if (n == 1) "day" else "days"}." to false; picked = null; openPw = ""; platform.syncReminders() }
                                .onFailure { restored = "The file could not be read." to true }
                        }
                    }
                }
                Status(restored?.first, restored?.second == true, "restoreStatus")
            }

            SectionLabel("Spreadsheet")
            SoftCard(Modifier.fillMaxWidth().testTag("csvCard")) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBubble(Icons.Outlined.TableChart, size = 44.dp)
                    Column(Modifier.padding(start = 14.dp)) {
                        Text("One row for each day", style = Type.heading, color = p.ink)
                        Text("A CSV file that opens in Excel, Google Sheets and Numbers", style = Type.small, color = p.inkSoft)
                    }
                }
                Gap(12.dp)
                Text("This file is not locked. Anyone who opens it can read everything in it.", style = Type.small, color = p.danger)
                Gap(14.dp)
                SecondaryButton("Save spreadsheet", Modifier.fillMaxWidth().testTag("csvSave"), icon = Icons.Outlined.SaveAlt) {
                    platform.saveFile("diary-${stamp(today)}.csv", "text/csv", Csv.build(days, s).toByteArray(Charsets.UTF_8)) { ok -> sheet = if (ok) "Saved." else "Not saved." }
                }
                Status(sheet, tag = "csvStatus")
            }
            Gap(28.dp)
        }
    }
}

// ---------------------------------------------------------------- Reminders

@Composable
private fun TimeRow(label: String, minutes: Int, tag: String, onChange: (Int) -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = Type.bodyMedium, color = p.ink, modifier = Modifier.weight(1f))
        Box(Modifier.size(44.dp).clip(CircleShape).border(1.5.dp, p.line, CircleShape).clickable { onChange((minutes - 30 + 1440) % 1440) }, contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Remove, "Earlier", tint = p.ink)
        }
        Text(Reminders.clock(minutes), style = Type.heading, color = p.ink, modifier = Modifier.width(82.dp).testTag(tag), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Box(Modifier.size(44.dp).clip(CircleShape).border(1.5.dp, p.line, CircleShape).clickable { onChange((minutes + 30) % 1440) }, contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Add, "Later", tint = p.ink)
        }
    }
}

@Composable
fun RemindersScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState()
    var blocked by remember { mutableStateOf(false) }

    fun change(f: (uk.jj.quietcycle.data.Settings) -> uk.jj.quietcycle.data.Settings) { store.updateSettings(f); platform.syncReminders() }
    /** Switching a reminder on asks for notification permission first, if the phone has not given it yet. */
    fun switchOn(apply: () -> Unit) {
        if (platform.notificationsAllowed()) { blocked = false; apply() }
        else platform.askNotifications { ok -> blocked = !ok; if (ok) apply() }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar("Reminders", onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding()) {
            Text("Both are off until you switch them on. By default a reminder gives nothing away to anyone who sees your screen.", style = Type.body, color = p.inkSoft)
            if (blocked) {
                Gap(12.dp)
                SoftCard(Modifier.fillMaxWidth().testTag("remindBlocked"), border = p.danger) {
                    Text("Notifications are switched off for this app in your phone's settings. Switch them on there, then come back.", style = Type.small, color = p.ink)
                }
            }

            SectionLabel("Before a period")
            SoftCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) {
                ListRow(Icons.Outlined.CalendarMonth, "Remind me before my period", if (s.mode == Mode.PREGNANT) "Paused while pregnancy mode is on" else "A few days before the likely date",
                    trailing = { Box(Modifier.testTag("remindPeriod")) { Toggle(s.remindPeriod) { v -> if (v) switchOn { change { it.copy(remindPeriod = true) } } else change { it.copy(remindPeriod = false) } } } })
                if (s.remindPeriod) {
                    Gap(6.dp)
                    Stepper(s.remindPeriodDays, 1..7, if (s.remindPeriodDays == 1) "day before" else "days before") { v -> change { it.copy(remindPeriodDays = v) } }
                    Gap(6.dp)
                    TimeRow("At", s.remindPeriodTime, "remindPeriodTime") { v -> change { it.copy(remindPeriodTime = v) } }
                }
            }

            SectionLabel("Logging")
            SoftCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) {
                ListRow(Icons.Outlined.EditNote, "Remind me to log each day", "Skipped on days you have already logged",
                    trailing = { Box(Modifier.testTag("remindLog")) { Toggle(s.remindLog) { v -> if (v) switchOn { change { it.copy(remindLog = true) } } else change { it.copy(remindLog = false) } } } })
                if (s.remindLog) TimeRow("At", s.remindLogTime, "remindLogTime") { v -> change { it.copy(remindLogTime = v) } }
            }

            SectionLabel("What a reminder says")
            Segmented(listOf("Discreet", "Clear", "My words"), s.remindWording.ordinal) { i -> change { it.copy(remindWording = Wording.entries[i]) } }
            if (s.remindWording == Wording.OWN) {
                Gap(12.dp)
                Field(s.remindOwnText, "Your own words", "remindOwn") { v -> change { it.copy(remindOwnText = v.take(60)) } }
            }
            Gap(14.dp)
            SoftCard(Modifier.fillMaxWidth().testTag("remindPreview")) {
                Text("HOW IT WILL LOOK", style = Type.label, color = p.inkSoft)
                listOf(ReminderKind.PERIOD, ReminderKind.LOG).forEach { kind ->
                    val n = Reminders.example(kind, s)
                    Gap(12.dp)
                    Text(n.title, style = Type.bodyMedium, color = p.ink)
                    Text(n.text, style = Type.small, color = p.inkSoft)
                }
            }
            Gap(14.dp)
            Text("Android always shows the app's real name, QuietCycle, on a notification, whatever name you have chosen for your home screen. " +
                "If your phone is set to hide sensitive notifications on the lock screen, only the discreet wording shows there.", style = Type.small, color = p.inkFaint)
            Gap(8.dp)
            Text("Reminders can arrive a few minutes late, because Android chooses the moment to save battery. There are no reminders about fertile days.", style = Type.small, color = p.inkFaint)
            Gap(28.dp)
        }
    }
}

// ---------------------------------------------------------------- Share card

@Composable
fun ShareScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val s by store.settings.collectAsState()
    val days by store.days.collectAsState()
    val today = rememberToday(platform)
    val f = remember(days, s, today) { Cycle.forecast(days, s, today) }
    var day by remember { mutableStateOf(true) }
    var next by remember { mutableStateOf(true) }
    var bleeding by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    val spec = remember(f, s, day, next, note, bleeding) { ShareCards.build(f, s, CardOptions(day, next, note, bleeding)) }
    val picture = remember(spec) { runCatching { Documents.card(context, spec) }.getOrNull() }

    Column(Modifier.fillMaxSize()) {
        TopBar("Share an update", onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding()) {
            Text("A picture you can send to someone you choose. It opens your phone's share menu. The app itself sends nothing and keeps no record of who you sent it to.",
                style = Type.body, color = p.inkSoft)
            Gap(16.dp)
            if (picture != null) Image(picture.asImageBitmap(), "The card that will be shared", Modifier.fillMaxWidth().padding(horizontal = 28.dp)
                .aspectRatio(Documents.CARD_W / Documents.CARD_H.toFloat()).clip(RoundedCornerShape(22.dp)).testTag("shareCard"), contentScale = ContentScale.FillWidth)
            Gap(16.dp)
            SoftCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) {
                ListRow(null, if (f.paused) "Show the week" else "Show the cycle day", null, trailing = { Box(Modifier.testTag("shareDay")) { Toggle(day) { day = it } } })
                ListRow(null, if (f.paused) "Show the dates" else "Show the next period estimate", null, trailing = { Box(Modifier.testTag("shareNext")) { Toggle(next) { next = it } } })
                if (!f.paused && f.inPeriod) ListRow(null, if (s.hormonal) "Say I am on a bleed today" else "Say I am on my period today", null,
                    trailing = { Box(Modifier.testTag("shareBleeding")) { Toggle(bleeding) { bleeding = it } } })
            }
            Gap(12.dp)
            Field(note, "A few words of your own (optional)", "shareNote") { note = it.take(ShareCards.NOTE_MAX) }
            Gap(16.dp)
            PrimaryButton("Share", Modifier.fillMaxWidth().testTag("shareGo"), icon = Icons.Outlined.IosShare, enabled = picture != null) {
                picture?.let { platform.shareFile("update.png", "image/png", Documents.png(it), spec.text.ifBlank { null }) }
            }
            Gap(14.dp)
            Text("Fertile days and ovulation are never put on the card.", style = Type.small, color = p.inkFaint)
            Gap(28.dp)
        }
    }
}
