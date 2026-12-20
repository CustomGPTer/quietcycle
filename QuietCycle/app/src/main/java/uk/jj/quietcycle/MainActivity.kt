// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import java.io.File
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import uk.jj.quietcycle.ui.LockGate
import uk.jj.quietcycle.ui.Platform
import uk.jj.quietcycle.ui.QuietRoot

class MainActivity : FragmentActivity() {

    private val gate = LockGate()
    private var stoppedAt = 0L

    private val platform = object : Platform {
        // Opens the phone's browser. QuietCycle itself has no internet permission and never goes online.
        override fun openUrl(url: String) = launch(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        override fun applyLauncher(icon: String, name: String) = LauncherSwitcher.apply(this@MainActivity, icon, name)
        override fun canUseBiometric(): Boolean =
            BiometricManager.from(this@MainActivity).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
        override fun askBiometric(onSuccess: () -> Unit) {
            val prompt = BiometricPrompt(this@MainActivity, ContextCompat.getMainExecutor(this@MainActivity), object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
            })
            runCatching {
                prompt.authenticate(
                    BiometricPrompt.PromptInfo.Builder().setTitle("Unlock").setNegativeButtonText("Use PIN")
                        .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK).build()
                )
            }
        }
        override fun setSecure(on: Boolean) {
            if (on) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        override val versionName: String = BuildConfig.VERSION_NAME

        override fun saveFile(name: String, mime: String, bytes: ByteArray, done: (Boolean) -> Unit) {
            pendingSave = bytes to done
            runCatching {
                saver.launch(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mime).putExtra(Intent.EXTRA_TITLE, name))
            }.onFailure { pendingSave = null; done(false) }
        }
        override fun openFile(done: (ByteArray?) -> Unit) {
            pendingOpen = done
            runCatching { opener.launch(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")) }
                .onFailure { pendingOpen = null; done(null) }
        }
        override fun shareFile(name: String, mime: String, bytes: ByteArray, text: String?) {
            runCatching {
                // One file at a time, in a private cache folder that is emptied each time and whenever the app starts.
                val dir = File(cacheDir, "share").apply { deleteRecursively(); mkdirs() }
                val file = File(dir, name).apply { writeBytes(bytes) }
                val uri = FileProvider.getUriForFile(this@MainActivity, "uk.jj.quietcycle.share", file)
                val send = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (text != null) send.putExtra(Intent.EXTRA_TEXT, text)
                send.clipData = ClipData.newRawUri(name, uri)
                startActivity(Intent.createChooser(send, null))
            }
        }
        override fun notificationsAllowed(): Boolean = Reminding.allowed(this@MainActivity)
        override fun askNotifications(done: (Boolean) -> Unit) {
            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                pendingAsk = done
                runCatching { asker.launch(Manifest.permission.POST_NOTIFICATIONS) }.onFailure { pendingAsk = null; done(false) }
            } else done(Reminding.allowed(this@MainActivity))
        }
        override fun syncReminders() { runCatching { Reminding.sync(this@MainActivity) } }
    }

    private var pendingSave: Pair<ByteArray, (Boolean) -> Unit>? = null
    private var pendingOpen: ((ByteArray?) -> Unit)? = null
    private var pendingAsk: ((Boolean) -> Unit)? = null

    private val saver = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val job = pendingSave; pendingSave = null
        val uri = r.data?.data
        val ok = job != null && uri != null && r.resultCode == RESULT_OK && runCatching {
            contentResolver.openOutputStream(uri, "wt")!!.use { it.write(job.first) }
        }.isSuccess
        job?.second?.invoke(ok)
    }
    private val opener = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val done = pendingOpen; pendingOpen = null
        val uri = r.data?.data
        val bytes = if (uri != null && r.resultCode == RESULT_OK) runCatching {
            // A backup is small. Anything over 20 MB is not one, and is not read.
            contentResolver.openInputStream(uri)!!.use { it.readNBytesCompat(20 * 1024 * 1024) }
        }.getOrNull() else null
        done?.invoke(bytes)
    }
    private val asker = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val done = pendingAsk; pendingAsk = null
        done?.invoke(granted && Reminding.allowed(this))
    }

    private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = read(buf); if (n < 0) break
            out.write(buf, 0, n)
            if (out.size() > limit) return null
        }
        return out.toByteArray()
    }

    private fun launch(i: Intent) {
        try { startActivity(i) } catch (_: ActivityNotFoundException) { }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val store = (application as QuietCycleApp).store
        val s = store.settings.value
        // Set before the first frame so nothing is ever drawn unprotected.
        if (s.blockScreenshots) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        gate.locked = s.lockEnabled
        setContent { QuietRoot(store, platform, gate, showSplash = savedInstanceState == null) }
    }

    override fun onStop() {
        super.onStop()
        stoppedAt = SystemClock.elapsedRealtime()
        // The diary may have changed while the app was open, so the reminders are worked out again.
        runCatching { (application as QuietCycleApp).store.flush(); Reminding.sync(this) }
    }

    override fun onStart() {
        super.onStart()
        val store = (application as QuietCycleApp).store
        if (store.settings.value.lockEnabled && stoppedAt > 0 && SystemClock.elapsedRealtime() - stoppedAt > 30_000) gate.locked = true
    }
}
