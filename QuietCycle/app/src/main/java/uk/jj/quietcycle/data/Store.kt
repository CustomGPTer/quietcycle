// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.KeyStore
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Seals the data file. On a phone this uses a key held in the Android Keystore. */
interface Sealer {
    fun seal(plain: ByteArray): ByteArray
    fun open(sealed: ByteArray): ByteArray
}

class KeystoreSealer : Sealer {
    private val alias = "quietcycle_data_key"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    override fun seal(plain: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val iv = c.iv
        val body = c.doFinal(plain)
        return byteArrayOf(iv.size.toByte()) + iv + body
    }

    override fun open(sealed: ByteArray): ByteArray {
        val n = sealed[0].toInt()
        val iv = sealed.copyOfRange(1, 1 + n)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        return c.doFinal(sealed, 1 + n, sealed.size - 1 - n)
    }
}

/**
 * Stores everything in one private file. First byte: 'E' sealed, 'P' plain (plain only when there is no sealer, as in tests).
 * The data never leaves this file: the app has no internet permission and Android backup is switched off.
 *
 * Saving is careful: the file is only ever replaced by a complete new copy, a failed save leaves the last good copy in place
 * and is reported through [saveFailed], and a diary that cannot be read is never mistaken for a new one ([loadFailed]).
 */
class Store(private val file: File, private val sealer: Sealer?) {

    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "quietcycle-store").apply { isDaemon = true } }

    private val _days = MutableStateFlow<Map<Long, DayLog>>(emptyMap())
    private val _settings = MutableStateFlow(Settings())
    val days: StateFlow<Map<Long, DayLog>> = _days.asStateFlow()
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    private val _loadFailed = MutableStateFlow(false)
    /** True when a diary exists on the phone but could not be opened. Nothing is written while this is true. */
    val loadFailed: StateFlow<Boolean> = _loadFailed.asStateFlow()

    private val _saveFailed = MutableStateFlow(false)
    /** True when the most recent change could not be saved. The last saved copy is still on the phone. */
    val saveFailed: StateFlow<Boolean> = _saveFailed.asStateFlow()

    /** Set while a save is waiting, so a burst of changes (typing a note) becomes one write of the newest state. */
    private val queued = AtomicBoolean(false)
    @Volatile private var keptCopy = false

    init { load() }

    private fun tmpFile() = File(file.parentFile, file.name + ".tmp")

    @Synchronized
    private fun load(): Boolean {
        runCatching { tmpFile().delete() }
        if (!file.exists()) { _loadFailed.value = false; return true }
        return runCatching {
            val raw = file.readBytes()
            val body = when (raw.firstOrNull()) {
                'E'.code.toByte() -> (sealer ?: error("No key to open the diary")).open(raw.copyOfRange(1, raw.size))
                'P'.code.toByte() -> raw.copyOfRange(1, raw.size)
                else -> error("Not a diary file")
            }
            val o = JSONObject(String(body, Charsets.UTF_8))
            val days = o.optJSONArray("days")?.let { a -> (0 until a.length()).map { DayLog.fromJson(a.getJSONObject(it)) } }
                .orEmpty().filterNot { it.isEmpty }.associateBy { it.day }
            val settings = o.optJSONObject("settings")?.let { Settings.fromJson(it) } ?: Settings()
            _days.value = days
            _settings.value = settings
            _loadFailed.value = false
            // An older file saved without encryption is sealed again now that the key works.
            if (raw[0] == 'P'.code.toByte() && sealer != null) persist()
            true
        }.getOrElse {
            // Keep a copy of anything that could not be read rather than overwrite it, and do not start a new diary.
            if (!keptCopy) runCatching { file.copyTo(File(file.parentFile, file.name + ".unreadable-" + System.currentTimeMillis())); keptCopy = true }
            _loadFailed.value = true
            false
        }
    }

    /** Tries to open the diary again after [loadFailed]. Returns true once it has opened. */
    fun retryLoad(): Boolean = load()

    /**
     * After [loadFailed], the person has confirmed they want to start a new diary. The file that could not be read is
     * kept as a separate recovery copy; the new diary is saved in its place.
     */
    @Synchronized
    fun startNewDiary() {
        _days.value = emptyMap()
        _settings.value = Settings()
        _loadFailed.value = false
        persist()
    }

    private fun snapshot(): ByteArray = snapshotOf(_days.value, _settings.value)

    private fun snapshotOf(days: Map<Long, DayLog>, settings: Settings): ByteArray {
        val o = JSONObject()
        o.put("version", 1)
        o.put("days", JSONArray().apply { days.values.sortedBy { it.day }.forEach { put(it.toJson()) } })
        o.put("settings", settings.toJson())
        return o.toString().toByteArray(Charsets.UTF_8)
    }

    private fun persist() {
        if (_loadFailed.value) return
        if (queued.compareAndSet(false, true)) io.execute {
            queued.set(false)
            if (!_loadFailed.value) writeNow(snapshot())
        }
    }

    /**
     * Writes a complete new copy beside the old one and then swaps it in. If sealing, writing or the swap fails, the old
     * copy is left exactly as it was and [saveFailed] is set. The diary is never written unencrypted when a sealer is set.
     */
    @Synchronized
    private fun writeNow(plain: ByteArray): Boolean {
        val tmp = tmpFile()
        return try {
            val out = if (sealer != null) byteArrayOf('E'.code.toByte()) + sealer.seal(plain) else byteArrayOf('P'.code.toByte()) + plain
            FileOutputStream(tmp).use { s -> s.write(out); s.fd.sync() }
            try {
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            _saveFailed.value = false
            true
        } catch (t: Throwable) {
            runCatching { tmp.delete() }
            _saveFailed.value = true
            false
        }
    }

    /** Waits for pending writes (used by tests and before the launcher icon is switched). */
    fun flush() { io.submit {}.get() }

    /** Waits for pending writes and says whether everything up to now is safely saved. */
    fun flushSaved(): Boolean { flush(); return !_saveFailed.value && !_loadFailed.value }

    /** Tries the last save again, after [saveFailed]. Returns true if it worked. */
    fun retrySave(): Boolean { persist(); return flushSaved() }

    fun day(day: Long): DayLog = _days.value[day] ?: DayLog(day)

    /** Saves one day. A day with nothing on it is removed rather than kept as an empty record. */
    fun saveDay(log: DayLog) {
        _days.update { m -> if (log.isEmpty) m - log.day else m + (log.day to log) }
        persist()
    }

    /**
     * Switches one day's period on or off, the same way from every screen: starting a period clears spotting on that day,
     * and ending one clears its flow and the signs of a heavy period, which only belong to period days.
     */
    fun setPeriod(day: Long, on: Boolean) = setPeriodDays(if (on) setOf(day) else emptySet(), if (on) emptySet() else setOf(day))

    /** Marks or clears a set of period days in one go (the calendar's "edit period days"). */
    fun setPeriodDays(on: Set<Long>, off: Set<Long>) {
        if (on.isEmpty() && off.isEmpty()) return
        _days.update { m ->
            val out = m.toMutableMap()
            for (d in on) out[d] = periodOn(out[d] ?: DayLog(d))
            for (d in off) {
                val cur = out[d] ?: continue
                val next = periodOff(cur)
                if (next.isEmpty) out.remove(d) else out[d] = next
            }
            out
        }
        persist()
    }

    fun updateSettings(f: (Settings) -> Settings) {
        _settings.update(f)
        persist()
    }

    /**
     * Everything worth carrying to another phone, as plain JSON. The PIN is left out: a backup has its own password,
     * and the lock belongs to the phone it was set on.
     */
    fun exportJson(): ByteArray {
        val o = JSONObject()
        o.put("format", "quietcycle-backup"); o.put("version", 1)
        o.put("days", JSONArray().apply { _days.value.values.sortedBy { it.day }.forEach { put(it.toJson()) } })
        o.put("settings", _settings.value.copy(lockEnabled = false, lockBiometric = false, pinHash = "", pinSalt = "", pinFails = 0, pinWaitUntil = 0).toJson())
        return o.toString().toByteArray(Charsets.UTF_8)
    }

    /**
     * Replaces the diary with the contents of a backup. This phone's lock and its home-screen name and icon are kept.
     * Returns the number of days restored once the new diary is safely saved. Throws if the file is not a QuietCycle
     * backup, or if it could not be saved, in which case the diary is left as it was.
     */
    fun importJson(bytes: ByteArray): Int {
        val o = JSONObject(String(bytes, Charsets.UTF_8))
        require(o.optString("format") == "quietcycle-backup") { "Not a backup" }
        val days = o.getJSONArray("days").let { a -> (0 until a.length()).map { DayLog.fromJson(a.getJSONObject(it)) } }.filterNot { it.isEmpty }.associateBy { it.day }
        val incoming = Settings.fromJson(o.getJSONObject("settings"))
        check(!_loadFailed.value) { "The diary on this phone has not been opened" }
        val now = _settings.value
        val merged = incoming.copy(
            onboarded = true, lockEnabled = now.lockEnabled, lockBiometric = now.lockBiometric, pinHash = now.pinHash, pinSalt = now.pinSalt,
            pinLength = now.pinLength, launcherIcon = now.launcherIcon, launcherName = now.launcherName, appTitle = now.appTitle,
            pinFails = now.pinFails, pinWaitUntil = now.pinWaitUntil,
        )
        // Saved first; the diary on screen only changes once the restored copy is safely on the phone.
        // Done on the save thread, so no other save can slip in between writing the file and showing it.
        val ok = io.submit<Boolean> {
            writeNow(snapshotOf(days, merged)).also { if (it) { _days.value = days; _settings.value = merged } }
        }.get()
        if (!ok) throw IOException("The restored diary could not be saved")
        return days.size
    }

    /**
     * Deletes the diary and every setting except the home-screen name and icon (changing those back would make the app
     * hard to find). Any recovery copy left by a failed read is deleted too. Waits until the empty diary is saved.
     */
    fun clearAll() {
        _days.value = emptyMap()
        _settings.update { Settings(onboarded = true, launcherIcon = it.launcherIcon, launcherName = it.launcherName) }
        _loadFailed.value = false
        persist()
        flush()
        runCatching { file.parentFile?.listFiles()?.filter { it.name.startsWith(file.name + ".unreadable-") }?.forEach { it.delete() } }
        runCatching { tmpFile().delete() }
    }

    companion object {
        fun open(context: Context, sealer: Sealer? = KeystoreSealer()): Store =
            Store(File(context.filesDir, "quietcycle.dat"), sealer)

        fun periodOn(d: DayLog): DayLog = d.copy(period = true, spotting = false)
        fun periodOff(d: DayLog): DayLog = d.copy(period = false, flow = 0, tags = d.tags.filterNot { it.startsWith("heavy.") }.toSet())
    }
}
