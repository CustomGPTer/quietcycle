// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember

/**
 * Bumped whenever the date may have changed: at midnight, after a clock or time-zone change, and each time the app comes
 * back into view. Screens that show "today" read it through [rememberToday], so a screen left open overnight moves on.
 */
object DayTick {
    val tick = mutableIntStateOf(0)
    fun bump() { tick.intValue++ }
}

/** Today as an epoch day, kept current by [DayTick]. One shared date for every screen. */
@Composable
fun rememberToday(platform: Platform): Long {
    val t = DayTick.tick.intValue
    return remember(t) { platform.today() }
}
