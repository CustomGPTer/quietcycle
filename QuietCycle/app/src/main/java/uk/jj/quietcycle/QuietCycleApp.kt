// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import uk.jj.quietcycle.data.Store

class QuietCycleApp : Application() {
    val store: Store by lazy { Store.open(this) }

    override fun onCreate() {
        super.onCreate()
        // Anything left over from the last share is removed before the app does anything else.
        runCatching { java.io.File(cacheDir, "share").deleteRecursively() }
    }
}

/** Switches the home-screen name and icon by turning one launcher alias on and the rest off. */
object LauncherSwitcher {
    val icons = listOf("ring", "moon", "leaf", "wave", "stone", "feather", "sun", "cloud")
    val names = listOf("quietcycle" to "QuietCycle", "journal" to "Journal", "notes" to "Notes", "daily" to "Daily", "diary" to "Diary", "planner" to "Planner")

    fun apply(context: Context, icon: String, name: String) {
        val pm = context.packageManager
        val pkg = context.packageName
        val chosen = ComponentName(pkg, "$pkg.L_${icon}_$name")
        pm.setComponentEnabledSetting(chosen, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        for (i in icons) for ((n, _) in names) {
            if (i == icon && n == name) continue
            val c = ComponentName(pkg, "$pkg.L_${i}_$n")
            pm.setComponentEnabledSetting(c, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        }
    }
}
