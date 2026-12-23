// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DonutLarge
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DonutLarge
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import uk.jj.quietcycle.data.Store
import uk.jj.quietcycle.logic.Section
import java.time.LocalDate

/** Things that need the phone itself; swapped out in tests. */
interface Platform {
    fun openUrl(url: String)
    fun applyLauncher(icon: String, name: String)
    fun canUseBiometric(): Boolean
    fun askBiometric(onSuccess: () -> Unit)
    fun setSecure(on: Boolean)
    fun now(): Long = System.currentTimeMillis()
    /** Time since the phone started, which changing the clock does not affect. */
    fun elapsed(): Long = android.os.SystemClock.elapsedRealtime()
    /** Today as an epoch day in the phone's own time zone. */
    fun today(): Long = LocalDate.now().toEpochDay()
    val versionName: String

    /** Asks the person where to save a file and writes it there. Nothing is saved until they choose. */
    fun saveFile(name: String, mime: String, bytes: ByteArray, done: (Boolean) -> Unit)
    /** Lets the person pick a file and hands back its contents, or null if they cancel. */
    fun openFile(done: (ByteArray?) -> Unit)
    /** Opens the phone's share menu with one file. The person picks the app and the recipient. */
    fun shareFile(name: String, mime: String, bytes: ByteArray, text: String?)
    fun notificationsAllowed(): Boolean
    fun askNotifications(done: (Boolean) -> Unit)
    /** Sets the reminder alarms again from the diary as it is now. */
    fun syncReminders()
    /** After "Clear all data": removes the app's own temporary copies (shared files) and any reminder still showing. */
    fun clearLeftovers() {}
    /** Why the last file the person picked could not be read (too large or unreadable), or null if they simply cancelled. */
    fun lastOpenError(): String? = null
}

object Links {
    const val WEBSITE = "https://torusapps.com/quietcycle/"
    const val UPDATES = WEBSITE
    const val MORE_APPS = "https://torusapps.com/"
    const val PRIVACY = "https://torusapps.com/privacy/"
    const val EMAIL = "hello@torusapps.com"
    const val DEVELOPER = "Developed by Jonathan Jackson"
}

sealed interface Route {
    data object Tabs : Route
    data class Log(val day: Long) : Route
    data object How : Route
    data object SourcesList : Route
    data object AppIcon : Route
    data object LockSetup : Route
    data object LockOff : Route
    data object Licences : Route
    data object ModeSelect : Route
    data object PmsDiary : Route
    data class LearnSection(val section: Section) : Route
    data class Article(val id: String) : Route
    data object Report : Route
    data object Backup : Route
    data object Reminders : Route
    data object Share : Route
}

class Nav {
    val stack = mutableStateListOf<Route>(Route.Tabs)
    var tab by mutableIntStateOf(0)
    /** Set to open the calendar straight into "edit period days". */
    var calendarEdit by mutableStateOf(false)
    /** What is typed in the library search, kept while a guide is open. */
    var learnQuery by mutableStateOf("")
    /** The library's opening animation plays once. */
    var learnShown by mutableStateOf(false)
    val top get() = stack.last()
    fun go(r: Route) { stack.add(r) }
    fun back(): Boolean = if (stack.size > 1) { stack.removeAt(stack.lastIndex); true } else if (tab != 0) { tab = 0; true } else false
    fun home() { while (stack.size > 1) stack.removeAt(stack.lastIndex); tab = 0 }
    fun editPeriods() { while (stack.size > 1) stack.removeAt(stack.lastIndex); calendarEdit = true; tab = 1 }

    companion object {
        const val LEARN = 3
        const val SETTINGS = 4
    }
}

class LockGate {
    var locked by mutableStateOf(false)
}

@Composable
fun QuietRoot(
    store: Store,
    platform: Platform,
    gate: LockGate = remember { LockGate() },
    nav: Nav = remember { Nav() },
    showSplash: Boolean = true,
) {
    val settings by store.settings.collectAsState()
    val loadFailed by store.loadFailed.collectAsState()
    val saveFailed by store.saveFailed.collectAsState()
    var splash by rememberSaveable { mutableStateOf(showSplash) }
    LaunchedEffect(settings.blockScreenshots) { platform.setSecure(settings.blockScreenshots) }
    QuietTheme(settings.theme, settings.accent, settings.reduceMotion) {
        val p = LocalPalette.current
        Box(Modifier.fillMaxSize().background(p.bg)) {
            val reduce = LocalReduceMotion.current
            when {
                splash -> Splash(settings.appTitle) { splash = false }
                // A diary that is there but cannot be opened is never treated as a new install.
                loadFailed -> RecoveryScreen(store)
                !settings.onboarded -> Onboarding(store, platform)
                gate.locked && settings.lockEnabled -> LockScreen(store, platform) { gate.locked = false }
                else -> {
                    BackHandler(enabled = nav.stack.size > 1 || nav.tab != 0) { nav.back() }
                    AnimatedContent(
                        targetState = nav.top,
                        transitionSpec = {
                            if (reduce) EnterTransition.None togetherWith ExitTransition.None
                            else (fadeIn(tween(260)) + slideInVertically(tween(320, easing = FastOutSlowInEasing)) { it / 18 }) togetherWith fadeOut(tween(160))
                        },
                        label = "route",
                    ) { route -> RouteContent(route, store, platform, nav) }
                }
            }
            if (saveFailed && !loadFailed && !splash) SaveFailedBanner(store, Modifier.align(Alignment.TopCenter))
        }
    }
}

@Composable
private fun RouteContent(route: Route, store: Store, platform: Platform, nav: Nav) {
    when (route) {
        Route.Tabs -> TabsHost(store, platform, nav)
        is Route.Log -> LogScreen(store, platform, nav, route.day)
        Route.How -> HowScreen(store, platform, nav)
        Route.SourcesList -> SourcesScreen(nav)
        Route.AppIcon -> AppIconScreen(store, platform, nav)
        Route.LockSetup -> LockSetupScreen(store, platform, nav)
        Route.LockOff -> LockOffScreen(store, platform, nav)
        Route.Licences -> LicencesScreen(nav)
        Route.ModeSelect -> ModeScreen(store, platform, nav)
        Route.PmsDiary -> PmsScreen(store, platform, nav)
        is Route.LearnSection -> LearnSectionScreen(store, nav, route.section)
        is Route.Article -> ArticleScreen(store, nav, route.id)
        Route.Report -> ReportScreen(store, platform, nav)
        Route.Backup -> BackupScreen(store, platform, nav)
        Route.Reminders -> RemindersScreen(store, platform, nav)
        Route.Share -> ShareScreen(store, platform, nav)
    }
}

@Composable
private fun TabsHost(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            val reduce = LocalReduceMotion.current
            AnimatedContent(nav.tab, transitionSpec = { if (reduce) EnterTransition.None togetherWith ExitTransition.None else fadeIn(tween(220)) togetherWith fadeOut(tween(120)) }, label = "tab") { t ->
                when (t) {
                    0 -> TodayScreen(store, platform, nav)
                    1 -> CalendarScreen(store, platform, nav)
                    2 -> CyclesScreen(store, platform, nav)
                    Nav.LEARN -> LearnScreen(store, nav)
                    else -> SettingsScreen(store, platform, nav)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().background(p.bg).navigationBarsPadding().height(72.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NavItem("Today", Icons.Outlined.Today, Icons.Filled.Today, nav.tab == 0) { nav.tab = 0 }
            NavItem("Calendar", Icons.Outlined.CalendarMonth, Icons.Filled.CalendarMonth, nav.tab == 1) { nav.tab = 1 }
            NavItem("Cycles", Icons.Outlined.DonutLarge, Icons.Filled.DonutLarge, nav.tab == 2) { nav.tab = 2 }
            NavItem("Learn", Icons.AutoMirrored.Outlined.MenuBook, Icons.AutoMirrored.Filled.MenuBook, nav.tab == Nav.LEARN) { nav.tab = Nav.LEARN }
            NavItem("Settings", Icons.Outlined.Settings, Icons.Filled.Settings, nav.tab == Nav.SETTINGS) { nav.tab = Nav.SETTINGS }
        }
    }
}

@Composable
private fun RowScope.NavItem(label: String, icon: ImageVector, selectedIcon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Column(
        Modifier.weight(1f).clip(CircleShape)
            .selectable(selected = selected, interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.clip(CircleShape).background(if (selected) p.inset else p.bg).padding(horizontal = 18.dp, vertical = 4.dp)) {
            Icon(if (selected) selectedIcon else icon, null, tint = if (selected) p.ink else p.inkSoft, modifier = Modifier.size(24.dp))
        }
        Text(label, style = Type.small.copy(fontSize = Type.small.fontSize * 0.9f), color = if (selected) p.ink else p.inkSoft)
    }
}

/** Shown when the diary on this phone could not be opened. Nothing is written until the person decides what to do. */
@Composable
fun RecoveryScreen(store: Store) {
    val p = LocalPalette.current
    var failedAgain by remember { mutableStateOf(false) }
    var confirm by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Gap(24.dp)
        Text("Your diary could not be opened", style = Type.title, color = p.ink)
        Gap(10.dp)
        Text("It is still on this phone and nothing has been changed or deleted. This can happen for a moment after the phone restarts or updates. Please try again.",
            style = Type.body, color = p.inkSoft)
        if (failedAgain) { Gap(10.dp); Text("It still could not be opened.", style = Type.body, color = p.danger) }
        Gap(22.dp)
        PrimaryButton("Try again", Modifier.fillMaxWidth().testTag("recoverRetry")) { failedAgain = !store.retryLoad() }
        Gap(28.dp)
        Text("If it never opens", style = Type.heading, color = p.ink)
        Gap(6.dp)
        Text("You can start a new, empty diary. The one that could not be opened is kept on this phone as a separate copy. If you have a backup file, you can restore it afterwards from Settings, Back up and export.",
            style = Type.small, color = p.inkSoft)
        Gap(12.dp)
        SecondaryButton("Start a new diary", Modifier.fillMaxWidth().testTag("recoverNew")) { confirm = 1 }
    }
    if (confirm > 0) androidx.compose.material3.AlertDialog(
        onDismissRequest = { confirm = 0 },
        containerColor = p.surface,
        title = { Text(if (confirm == 1) "Start a new diary?" else "Are you sure?", style = Type.heading, color = p.ink) },
        text = { Text(if (confirm == 1) "The app will start again as if new. Your old diary stays on the phone as a separate copy, but this app will not show it." else "Only do this if trying again has not worked.", style = Type.body, color = p.inkSoft) },
        confirmButton = { TextAction(if (confirm == 1) "Continue" else "Start a new diary", color = p.danger) { if (confirm == 1) confirm = 2 else { confirm = 0; store.startNewDiary() } } },
        dismissButton = { TextAction("Go back") { confirm = 0 } },
    )
}

/** Shown over every screen when the last change could not be saved. The last saved copy is still safe. */
@Composable
fun SaveFailedBanner(store: Store, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Row(
        modifier.statusBarsPadding().padding(12.dp).fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp)).background(p.surface)
            .border(1.5.dp, p.danger, androidx.compose.foundation.shape.RoundedCornerShape(18.dp)).padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp).testTag("saveFailed"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Your last change could not be saved. Your earlier entries are safe.", style = Type.small, color = p.ink, modifier = Modifier.weight(1f))
        TextAction("Try again", color = p.danger) { store.retrySave() }
    }
}

/** The opening moment: the ring draws itself, then the name settles in beneath it. */
@Composable
fun Splash(title: String, onDone: () -> Unit) {
    val p = LocalPalette.current
    val reduce = LocalReduceMotion.current
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (reduce) { a.snapTo(1f); delay(500) } else { a.animateTo(1f, tween(1400, easing = FastOutSlowInEasing)); delay(300) }
        onDone()
    }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        CycleRing(
            RingModel(length = 28, day = null, periodDays = 5, periodAhead = 0, fertile = 6..20, ovulation = 13..19, dueFrom = 26),
            Modifier.size(168.dp), reveal = a.value, stroke = 13.dp, breathe = false,
        ) {}
        Gap(28.dp)
        Text(title, style = Type.display.copy(fontSize = Type.display.fontSize * 1.2f), color = p.ink, textAlign = TextAlign.Center,
            modifier = Modifier.alpha(((a.value - 0.25f) / 0.75f).coerceIn(0f, 1f)))
        Gap(6.dp)
        Text("Private. On this phone only.", style = Type.body, color = p.inkSoft, modifier = Modifier.alpha(((a.value - 0.55f) / 0.45f).coerceIn(0f, 1f)))
    }
}
