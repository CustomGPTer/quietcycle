// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import uk.jj.quietcycle.data.Store
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uk.jj.quietcycle.data.Settings
import uk.jj.quietcycle.logic.Pin

@Composable
fun PinDots(filled: Int, total: Int) {
    val p = LocalPalette.current
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(total) { i ->
            Box(Modifier.size(16.dp).clip(CircleShape).background(if (i < filled) p.ink else p.bg).border(2.dp, p.ink.copy(alpha = if (i < filled) 1f else 0.35f), CircleShape))
        }
    }
}

@Composable
fun PinPad(onDigit: (String) -> Unit, onBack: () -> Unit, extra: (@Composable () -> Unit)? = null, key: Dp = 72.dp) {
    val p = LocalPalette.current
    val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "x", "0", "<")
    val gap = if (key < 64.dp) 8.dp else 12.dp
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        keys.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                row.forEach { k ->
                    Box(
                        Modifier.size(key).clip(CircleShape)
                            .then(if (k.length == 1 && k[0].isDigit()) Modifier.background(p.surface).border(1.dp, p.line, CircleShape) else Modifier)
                            .clickable(enabled = k != "x" || extra != null) { when (k) { "<" -> onBack(); "x" -> {}; else -> onDigit(k) } },
                        contentAlignment = Alignment.Center,
                    ) {
                        when (k) {
                            "<" -> Icon(Icons.AutoMirrored.Outlined.Backspace, "Delete", tint = p.ink)
                            "x" -> extra?.invoke()
                            else -> Text(k, style = Type.title, color = p.ink)
                        }
                    }
                }
            }
        }
    }
}

/** Key size that lets the whole pad, the dots and the heading fit the height available, between 48 and 72 dp. */
fun pinKeySize(available: Dp, reserved: Dp): Dp = ((available - reserved - 36.dp) / 4).coerceIn(48.dp, 72.dp)

/** Pauses PIN entry after every fifth wrong try. Kept outside the screen so turning or restarting the app does not reset it. */
object PinGuard {
    const val TRIES = 5
    const val WAIT_MS = 30_000L
    /** Measured on the phone's uptime clock while the app is running, so changing the clock does not shorten it. */
    @Volatile var untilElapsed = 0L

    /** Milliseconds of waiting left. After a restart the saved wall-clock time is used, but never more than one full wait. */
    fun remaining(s: Settings, platform: Platform): Long {
        val byUptime = if (untilElapsed > 0) untilElapsed - platform.elapsed() else 0L
        val byClock = (s.pinWaitUntil - platform.now()).coerceAtMost(WAIT_MS)
        return maxOf(byUptime, byClock, 0L)
    }

    fun wrong(store: Store, platform: Platform) {
        val fails = store.settings.value.pinFails + 1
        val pause = fails % TRIES == 0
        if (pause) untilElapsed = platform.elapsed() + WAIT_MS
        store.updateSettings { it.copy(pinFails = fails, pinWaitUntil = if (pause) platform.now() + WAIT_MS else it.pinWaitUntil) }
    }

    fun right(store: Store) {
        untilElapsed = 0L
        if (store.settings.value.pinFails != 0 || store.settings.value.pinWaitUntil != 0L) store.updateSettings { it.copy(pinFails = 0, pinWaitUntil = 0) }
    }
}

/**
 * Asks for the PIN (or fingerprint). Used to open the app and, with [title] and [onCancel], to confirm before the lock is
 * switched off or changed.
 */
@Composable
fun LockScreen(store: Store, platform: Platform, title: String? = null, onCancel: (() -> Unit)? = null, onUnlock: () -> Unit) {
    val p = LocalPalette.current
    val settings by store.settings.collectAsState()
    var entry by remember { mutableStateOf("") }
    var now by remember { mutableLongStateOf(platform.now()) }
    val left = remember(now, settings.pinFails, settings.pinWaitUntil) { PinGuard.remaining(settings, platform) }
    val shake = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val bio = settings.lockBiometric && platform.canUseBiometric()
    val unlock = { PinGuard.right(store); onUnlock() }
    LaunchedEffect(Unit) { if (bio) platform.askBiometric(unlock) }
    LaunchedEffect(settings.pinWaitUntil, settings.pinFails) { while (PinGuard.remaining(store.settings.value, platform) > 0) { now = platform.now(); delay(500) }; now = platform.now() }
    val waiting = left > 0
    BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        val key = pinKeySize(maxHeight, if (title != null) 230.dp else 260.dp)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            if (title == null) {
                LauncherIconPreview(settings.launcherIcon, if (key < 64.dp) 48.dp else 64.dp)
                Gap(14.dp)
                Text(settings.appTitle, style = Type.title, color = p.ink)
            } else Text(title, style = Type.title, color = p.ink, textAlign = TextAlign.Center)
            Gap(6.dp)
            Text(
                if (waiting) "Too many tries. Try again in ${(left / 1000) + 1}s." else "Enter your PIN",
                style = Type.body, color = if (waiting) p.danger else p.inkSoft, textAlign = TextAlign.Center,
            )
            Gap(if (key < 64.dp) 14.dp else 24.dp)
            Box(Modifier.offset(x = shake.value.dp)) { PinDots(entry.length, settings.pinLength) }
            Gap(if (key < 64.dp) 16.dp else 32.dp)
            PinPad(
                onDigit = { d ->
                    if (PinGuard.remaining(store.settings.value, platform) > 0) return@PinPad
                    if (entry.length >= settings.pinLength) return@PinPad
                    entry += d
                    if (entry.length < settings.pinLength) return@PinPad
                    if (Pin.check(entry, settings.pinSalt, settings.pinHash)) { entry = ""; unlock(); return@PinPad }
                    entry = ""
                    PinGuard.wrong(store, platform)
                    now = platform.now()
                    scope.launch { for (x in listOf(14f, -12f, 9f, -6f, 3f, 0f)) shake.animateTo(x, spring(stiffness = 4000f)) }
                },
                onBack = { entry = entry.dropLast(1) },
                extra = if (bio) ({
                    Box(Modifier.size(key).clip(CircleShape).clickable { platform.askBiometric(unlock) }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Fingerprint, "Use fingerprint", tint = p.ink)
                    }
                }) else null,
                key = key,
            )
            if (onCancel != null) { Gap(12.dp); TextAction("Cancel", modifier = Modifier.testTag("lockCancel"), color = p.ink, onClick = onCancel) }
        }
    }
}
