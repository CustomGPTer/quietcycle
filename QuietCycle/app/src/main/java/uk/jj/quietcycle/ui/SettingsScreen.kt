// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle.ui

import androidx.compose.material.icons.outlined.Code
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Summarize
import androidx.compose.material.icons.outlined.AppShortcut
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChildCare
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.Scale
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.MotionPhotosOff
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Screenshot
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.SystemUpdateAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import uk.jj.quietcycle.LauncherSwitcher
import uk.jj.quietcycle.R
import uk.jj.quietcycle.data.Store
import uk.jj.quietcycle.data.ThemeMode
import uk.jj.quietcycle.logic.Pin
import uk.jj.quietcycle.logic.Sources

@Composable
fun SettingsScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState()
    var confirmClear by remember { mutableIntStateOf(0) }
    var lengthFor by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp)) {
        Gap(18.dp)
        Text("Settings", style = Type.display, color = p.ink)

        SectionLabel("Tracking")
        SoftCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) {
            ListRow(Icons.Outlined.Flag, "What you use it for", modeName(s.mode)) { nav.go(Route.ModeSelect) }
            Divider()
            ListRow(Icons.Outlined.Medication, "I use hormonal contraception", "The pill, patch, ring, implant, injection or hormonal coil. Ovulation is not estimated while this is on.",
                trailing = { Toggle(s.hormonal) { v -> store.updateSettings { it.copy(hormonal = v) } } })
            Divider()
            ListRow(Icons.Outlined.ChildCare, "My periods started recently", "Hides sex and fertility features, and allows for periods being irregular at first.",
                trailing = { Toggle(s.firstPeriods) { v -> store.updateSettings { it.copy(firstPeriods = v) } } })
            if (!s.hormonal && !s.firstPeriods) {
                Divider()
                ListRow(Icons.Outlined.Spa, "Estimated fertile days", "Shows the estimated fertile days and ovulation range. Not contraception.",
                    trailing = { Toggle(s.showFertile) { v -> store.updateSettings { it.copy(showFertile = v) } } })
            }
            if (!s.firstPeriods) {
                Divider()
                ListRow(Icons.Outlined.FavoriteBorder, "Sex and intimacy", "Adds sex and sex drive to what you can log.",
                    trailing = { Box(Modifier.testTag("sexSwitch")) { Toggle(s.sexLogging) { v -> store.updateSettings { it.copy(sexLogging = v) } } } })
            }
            Divider()
            ListRow(Icons.Outlined.EditNote, "PMS diary", if (s.pmsDiary) "On · daily ratings to show a GP" else "Off · daily ratings to show a GP") { nav.go(Route.PmsDiary) }
            Divider()
            ListRow(Icons.Outlined.MonitorHeart, "Wellbeing logs", "Adds water, sleep and weight to what you can log.",
                trailing = { Box(Modifier.testTag("wellbeingSwitch")) { Toggle(s.wellbeing) { v -> store.updateSettings { it.copy(wellbeing = v) } } } })
            if (s.wellbeing) {
                Divider()
                ListRow(Icons.Outlined.Scale, "Weight in stones and pounds", if (s.stones) "On" else "Off · kilograms",
                    trailing = { Toggle(s.stones) { v -> store.updateSettings { it.copy(stones = v) } } })
            }
            Divider()
            ListRow(Icons.Outlined.Straighten, "Usual cycle length", if (s.typicalCycle == 0) "Not sure. Used only until you have logged a few cycles." else "${s.typicalCycle} days. Used only until you have logged a few cycles.") { lengthFor = "cycle" }
            Divider()
            ListRow(Icons.Outlined.Straighten, "Usual period length", if (s.typicalPeriod == 0) "Not sure. Used only until you have logged a period." else "${s.typicalPeriod} days. Used only until you have logged a period.") { lengthFor = "period" }
        }

        SectionLabel("Appearance")
        SoftCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.DarkMode, null, tint = p.ink); Spacer(Modifier.width(14.dp))
                Text("Theme", style = Type.bodyMedium, color = p.ink)
            }
            Gap(12.dp)
            Segmented(listOf("System", "Light", "Dark"), s.theme.ordinal) { i -> store.updateSettings { it.copy(theme = ThemeMode.entries[i]) } }
            Gap(20.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Palette, null, tint = p.ink); Spacer(Modifier.width(14.dp))
                Text("Accent colour", style = Type.bodyMedium, color = p.ink, modifier = Modifier.weight(1f))
                Text(Accents[s.accent].name, style = Type.small, color = p.inkSoft)
            }
            Gap(12.dp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Accents.forEachIndexed { i, a ->
                    val c = if (p.dark) a.dark else a.light
                    Box(
                        Modifier.size(46.dp).clip(CircleShape).background(c).border(3.dp, if (i == s.accent) p.ink else Color.Transparent, CircleShape)
                            .clickable { store.updateSettings { it.copy(accent = i) } },
                        contentAlignment = Alignment.Center,
                    ) { if (i == s.accent) Icon(Icons.Outlined.Check, a.name, tint = Color.White, modifier = Modifier.size(20.dp)) }
                }
            }
        }
        Gap(12.dp)
        SoftCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) {
            ListRow(Icons.Outlined.MotionPhotosOff, "Reduce motion", "Keeps the ring and screens still", trailing = { Toggle(s.reduceMotion) { v -> store.updateSettings { it.copy(reduceMotion = v) } } })
            Divider()
            ListRow(Icons.Outlined.AppShortcut, "App name and icon", "${s.appTitle} · ${LauncherSwitcher.names.first { it.first == s.launcherName }.second} on your home screen") { nav.go(Route.AppIcon) }
        }

        SectionLabel("Privacy")
        SoftCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) {
            ListRow(Icons.Outlined.Lock, "App lock", if (s.lockEnabled) (if (s.lockBiometric) "On · PIN or fingerprint" else "On · PIN") else "Off", trailing = {
                // Turning the lock off needs the PIN (or fingerprint) first, so an unlocked phone left on the table is not enough.
                Toggle(s.lockEnabled) { v -> nav.go(if (v) Route.LockSetup else Route.LockOff) }
            })
            Divider()
            ListRow(Icons.Outlined.Screenshot, "Block screenshots", "Also hides the app in your recent-apps view",
                trailing = { Toggle(s.blockScreenshots) { v -> store.updateSettings { it.copy(blockScreenshots = v) } } })
            Divider()
            Row(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                Icon(Icons.Outlined.Shield, null, tint = p.ink); Spacer(Modifier.width(18.dp))
                Text("This app cannot go online. It has no internet permission, so nothing you log can be sent anywhere. It all stays on this phone, encrypted, with no account, no adverts and no tracking.",
                    style = Type.small, color = p.inkSoft)
            }
        }

        SectionLabel("Reminders and sharing")
        SoftCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) {
            ListRow(Icons.Outlined.NotificationsNone, "Reminders",
                listOfNotNull(if (s.remindPeriod) "Before a period" else null, if (s.remindLog) "Daily log" else null).joinToString(" · ").ifEmpty { "Off" }) { nav.go(Route.Reminders) }
            Divider()
            ListRow(Icons.Outlined.IosShare, "Share an update", "A picture to send to someone you choose") { nav.go(Route.Share) }
        }

        SectionLabel("Your data")
        SoftCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) {
            ListRow(Icons.Outlined.Summarize, "Report for a GP", "A PDF of what you have logged") { nav.go(Route.Report) }
            Divider()
            ListRow(Icons.Outlined.SaveAlt, "Back up and export", "A password-protected backup, or a spreadsheet") { nav.go(Route.Backup) }
            Divider()
            Row(Modifier.fillMaxWidth().clickable { confirmClear = 1 }.padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.DeleteOutline, null, tint = p.danger); Spacer(Modifier.width(18.dp))
                Column {
                    Text("Clear all data", style = Type.bodyMedium, color = p.danger)
                    Text("Deletes every day you have logged and every setting except the home-screen name and icon. This can't be undone.", style = Type.small, color = p.inkSoft)
                }
            }
        }

        SectionLabel("About")
        SoftCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) {
            Column(Modifier.padding(20.dp)) {
                Text(s.appTitle, style = Type.heading, color = p.ink)
                Gap(6.dp)
                Text(
                    "A private period diary. Its estimates come from your own dates and published NHS guidance. " +
                        "It is not a medical device, it does not diagnose anything, and it is not a method of contraception.",
                    style = Type.small, color = p.inkSoft,
                )
                Gap(8.dp)
                Text("Version ${platform.versionName} · Health information ${Sources.CONTENT_VERSION}", style = Type.small, color = p.inkFaint)
                Text(Links.DEVELOPER, style = Type.small, color = p.inkFaint)
                Text("QuietCycle by Jonathan Jackson – torusapps.com. Free software under GPL-3.0.", style = Type.small, color = p.inkFaint)
            }
            Divider()
            ListRow(Icons.AutoMirrored.Outlined.MenuBook, "Sources", "Where the health information comes from") { nav.go(Route.SourcesList) }
            Divider()
            ListRow(Icons.Outlined.Public, "Website", "torusapps.com/quietcycle/",
                trailing = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, tint = p.inkSoft) }) { platform.openUrl(Links.WEBSITE) }
            Divider()
            ListRow(Icons.Outlined.SystemUpdateAlt, "Check for updates", "Opens the QuietCycle page, which always shows the newest version",
                trailing = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, tint = p.inkSoft) }) { platform.openUrl(Links.UPDATES) }
            Divider()
            ListRow(Icons.Outlined.Apps, "More apps", "torusapps.com",
                trailing = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, tint = p.inkSoft) }) { platform.openUrl(Links.MORE_APPS) }
            Divider()
            ListRow(Icons.Outlined.PrivacyTip, "Privacy policy", "torusapps.com/privacy/",
                trailing = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, tint = p.inkSoft) }) { platform.openUrl(Links.PRIVACY) }
            Divider()
            ListRow(Icons.Outlined.Email, "Email", Links.EMAIL,
                trailing = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, tint = p.inkSoft) }) { platform.openUrl("mailto:" + Links.EMAIL) }
            Divider()
            ListRow(Icons.Outlined.Code, "Open source (GPL-3.0)", "View source and licence",
                trailing = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, tint = p.inkSoft) }) { platform.openUrl("https://github.com/CustomGPTer/quietcycle") }
            Divider()
            ListRow(Icons.Outlined.Description, "Licences", null) { nav.go(Route.Licences) }
        }
        Gap(28.dp)
    }

    if (confirmClear > 0) AlertDialog(
        onDismissRequest = { confirmClear = 0 },
        containerColor = p.surface,
        title = { Text(if (confirmClear == 1) "Clear all data?" else "Are you sure?", style = Type.heading, color = p.ink) },
        text = { Text(if (confirmClear == 1) "Every logged day, every setting, any reminders and any copies kept inside the app will be deleted from this phone. The home-screen name and icon stay as they are, so the app is still easy to find. Files you saved or shared elsewhere are not touched." else "This really can't be undone.", style = Type.body, color = p.inkSoft) },
        confirmButton = { TextAction(if (confirmClear == 1) "Continue" else "Delete everything", color = p.danger) {
            if (confirmClear == 1) confirmClear = 2 else { store.clearAll(); platform.clearLeftovers(); platform.syncReminders(); confirmClear = 0; nav.home() }
        } },
        dismissButton = { TextAction("Keep my data") { confirmClear = 0 } },
    )

    lengthFor?.let { which ->
        val cycle = which == "cycle"
        LengthDialog(
            title = if (cycle) "Usual cycle length" else "Usual period length",
            body = if (cycle) "Count from the first day of one period to the day before the next. The NHS describes 21 to 35 days as normal."
            else "How many days your period usually lasts. The NHS says a period usually lasts 2 to 7 days.",
            value = if (cycle) s.typicalCycle else s.typicalPeriod,
            range = if (cycle) 15..60 else 1..10,
            start = if (cycle) 28 else 5,
            onDone = { v -> store.updateSettings { if (cycle) it.copy(typicalCycle = v) else it.copy(typicalPeriod = v) }; lengthFor = null },
            onCancel = { lengthFor = null },
        )
    }
}

/** A plus and minus stepper with a "Not sure" answer, which is stored as 0. */
@Composable
fun LengthDialog(title: String, body: String, value: Int, range: IntRange, start: Int, onDone: (Int) -> Unit, onCancel: () -> Unit) {
    val p = LocalPalette.current
    var v by remember { mutableIntStateOf(if (value == 0) start else value) }
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = p.surface,
        title = { Text(title, style = Type.heading, color = p.ink) },
        text = {
            Column {
                Text(body, style = Type.small, color = p.inkSoft)
                Gap(18.dp)
                Stepper(v, range, "days") { v = it }
            }
        },
        confirmButton = { TextAction("Save", color = p.ink) { onDone(v) } },
        dismissButton = { TextAction("Not sure") { onDone(0) } },
    )
}

@Composable
fun Stepper(value: Int, range: IntRange, unit: String, onChange: (Int) -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(52.dp).clip(CircleShape).border(1.5.dp, p.line, CircleShape).clickable(enabled = value > range.first) { onChange(value - 1) }, contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Remove, "Fewer", tint = if (value > range.first) p.ink else p.inkFaint)
        }
        Column(Modifier.width(120.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$value", style = Type.display, color = p.ink)
            Text(unit, style = Type.small, color = p.inkSoft)
        }
        Box(Modifier.size(52.dp).clip(CircleShape).border(1.5.dp, p.line, CircleShape).clickable(enabled = value < range.last) { onChange(value + 1) }, contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Add, "More", tint = if (value < range.last) p.ink else p.inkFaint)
        }
    }
}

private val iconRes = mapOf(
    "ring" to Triple(R.drawable.ic_fg_ring, Color(0xFFF3D9E0), "Ring"),
    "moon" to Triple(R.drawable.ic_fg_moon, Color(0xFFDED7EF), "Moon"),
    "leaf" to Triple(R.drawable.ic_fg_leaf, Color(0xFFD8E8D5), "Leaf"),
    "wave" to Triple(R.drawable.ic_fg_wave, Color(0xFFCFE8E6), "Wave"),
    "stone" to Triple(R.drawable.ic_fg_stone, Color(0xFFEAE2D7), "Stones"),
    "feather" to Triple(R.drawable.ic_fg_feather, Color(0xFFF1DCCB), "Feather"),
    "sun" to Triple(R.drawable.ic_fg_sun, Color(0xFFF7E8B8), "Sun"),
    "cloud" to Triple(R.drawable.ic_fg_cloud, Color(0xFFD6E4F1), "Cloud"),
)

@Composable
fun LauncherIconPreview(icon: String, size: Dp) {
    val (res, bg, name) = iconRes[icon] ?: iconRes.getValue("ring")
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(bg), contentAlignment = Alignment.Center) {
        Image(painterResource(res), name, Modifier.size(size * 1.5f))
    }
}

@Composable
fun AppIconScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState()
    var icon by remember { mutableStateOf(s.launcherIcon) }
    var name by remember { mutableStateOf(s.launcherName) }
    var title by remember { mutableStateOf(s.appTitle) }
    var confirm by remember { mutableStateOf(false) }
    val changed = icon != s.launcherIcon || name != s.launcherName
    Column(Modifier.fillMaxSize()) {
        TopBar("Name and icon", onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Gap(8.dp)
                LauncherIconPreview(icon, 96.dp)
                Gap(8.dp)
                Text(LauncherSwitcher.names.first { it.first == name }.second, style = Type.bodyMedium, color = p.ink)
                Text("How it will look on your home screen", style = Type.small, color = p.inkFaint)
            }
            SectionLabel("Icon")
            for (row in LauncherSwitcher.icons.chunked(4)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    row.forEach { i ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clip(RoundedCornerShape(18.dp)).clickable { icon = i }.padding(6.dp)) {
                            Box(Modifier.border(3.dp, if (i == icon) p.ink else Color.Transparent, RoundedCornerShape(22.dp)).padding(4.dp)) { LauncherIconPreview(i, 60.dp) }
                            Text(iconRes.getValue(i).third, style = Type.small, color = if (i == icon) p.ink else p.inkSoft)
                        }
                    }
                }
                Gap(6.dp)
            }
            SectionLabel("Home-screen name")
            Text("A neutral name such as Journal or Notes keeps things private if someone glances at your phone.", style = Type.small, color = p.inkSoft)
            Gap(12.dp)
            ChipFlow { LauncherSwitcher.names.forEach { (k, v) -> SelectChip(v, k == name) { name = k } } }
            SectionLabel("Name inside the app")
            OutlinedTextField(
                title, { title = it.take(20) }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
                textStyle = Type.body.copy(color = p.ink), placeholder = { Text("QuietCycle") },
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.ink, unfocusedBorderColor = p.line, cursorColor = p.ink),
            )
            Text("Shown at the top of Today and on the opening screen. Any name you like.", style = Type.small, color = p.inkFaint, modifier = Modifier.padding(top = 6.dp))
            Gap(24.dp)
        }
        Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(20.dp)) {
            PrimaryButton("Save", Modifier.fillMaxWidth()) {
                store.updateSettings { it.copy(appTitle = title.trim().ifBlank { "QuietCycle" }) }
                if (changed) confirm = true else nav.back()
            }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        containerColor = p.surface,
        title = { Text("Change your home-screen icon?", style = Type.heading, color = p.ink) },
        text = { Text("Your phone will swap the icon now. It may disappear from your home screen for a moment; you'll find it in your app list, and you may need to drag it back.", style = Type.body, color = p.inkSoft) },
        confirmButton = { TextAction("Change it", color = p.ink) {
            store.updateSettings { it.copy(launcherIcon = icon, launcherName = name) }
            store.flush()
            platform.applyLauncher(icon, name)
            confirm = false
            nav.back()
        } },
        dismissButton = { TextAction("Cancel") { confirm = false } },
    )
}

@Composable
fun LockSetupScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    var first by remember { mutableStateOf<String?>(null) }
    var entry by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var bio by remember { mutableStateOf(false) }
    val canBio = remember { platform.canUseBiometric() }
    Column(Modifier.fillMaxSize()) {
        TopBar("App lock", onBack = { nav.back() })
        Column(Modifier.weight(1f).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Gap(10.dp)
            Text(if (first == null) "Choose a 4 to 6 digit PIN" else "Enter it again to confirm", style = Type.heading, color = p.ink, textAlign = TextAlign.Center)
            Gap(6.dp)
            Text(error ?: "You'll need it to open the app. If you forget it, the only way back in is to clear the app's data.", style = Type.small, color = if (error != null) p.danger else p.inkSoft, textAlign = TextAlign.Center)
            Gap(22.dp)
            PinDots(entry.length, maxOf(4, entry.length))
            Gap(22.dp)
            PinPad(onDigit = { if (entry.length < 6) { entry += it; error = null } }, onBack = { entry = entry.dropLast(1) })
            if (canBio && first != null) {
                Gap(8.dp)
                Row(Modifier.clip(CircleShape).clickable { bio = !bio }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Fingerprint, null, tint = p.ink); Spacer(Modifier.width(10.dp))
                    Text("Also unlock with fingerprint or face", style = Type.smallMedium, color = p.ink, modifier = Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(10.dp))
                    Toggle(bio) { bio = it }
                }
            }
        }
        Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(20.dp)) {
            PrimaryButton(if (first == null) "Next" else "Turn on lock", Modifier.fillMaxWidth().testTag("lockNext"), enabled = entry.length >= 4) {
                if (first == null) { first = entry; entry = "" }
                else if (first == entry) {
                    val salt = Pin.newSalt()
                    store.updateSettings { it.copy(lockEnabled = true, lockBiometric = bio, pinSalt = salt, pinHash = Pin.hash(entry, salt), pinLength = entry.length) }
                    nav.back()
                } else { error = "Those didn't match. Let's start again."; first = null; entry = "" }
            }
        }
    }
}

/** Confirms the PIN before the lock is switched off. Cancelling leaves the lock exactly as it was. */
@Composable
fun LockOffScreen(store: Store, platform: Platform, nav: Nav) {
    LockScreen(store, platform, title = "Enter your PIN to turn the lock off", onCancel = { nav.back() }) {
        store.updateSettings { it.copy(lockEnabled = false, lockBiometric = false, pinHash = "", pinSalt = "", pinFails = 0, pinWaitUntil = 0) }
        nav.back()
    }
}

@Composable
fun LicencesScreen(nav: Nav) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val text = remember {
        listOf("newsreader-OFL.txt" to "Newsreader typeface", "dmsans-OFL.txt" to "DM Sans typeface").joinToString("\n\n") { (f, t) ->
            "$t\n\n" + runCatching { ctx.assets.open("licences/$f").bufferedReader().readText() }.getOrDefault("")
        }
    }
    Column(Modifier.fillMaxSize()) {
        TopBar("Licences", onBack = { nav.back() })
        Text(
            "QuietCycle uses Android Jetpack libraries under the Apache License 2.0, and these typefaces under the SIL Open Font Licence.\n\n$text",
            style = Type.small, color = p.inkSoft,
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp).navigationBarsPadding(),
        )
    }
}
