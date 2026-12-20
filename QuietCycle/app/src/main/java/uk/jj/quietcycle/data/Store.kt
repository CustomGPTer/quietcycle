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
import java.security.KeyStore
import java.util.concurrent.Executors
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
 * Stores everything in one private file. First byte: 'E' sealed, 'P' plain.
 * The data never leaves this file: the app has no internet permission and Android backup is switched off.
 */
class Store(private val file: File, private val sealer: Sealer?) {

    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "quietcycle-store").apply { isDaemon = true } }

    private val _days = MutableStateFlow<Map<Long, DayLog>>(emptyMap())
    private val _settings = MutableStateFlow(Settings())
    val days: StateFlow<Map<Long, DayLog>> = _days.asStateFlow()
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    init { load() }

    private fun load() {
        if (!file.exists()) return
        runCatching {
            val raw = file.readBytes()
            val body = when (raw.firstOrNull()) {
                'E'.code.toByte() -> sealer!!.open(raw.copyOfRange(1, raw.size))
                else -> raw.copyOfRange(1, raw.size)
            }
            val o = JSONObject(String(body, Charsets.UTF_8))
            _days.value = o.optJSONArray("days")?.let { a -> (0 until a.length()).map { DayLog.fromJson(a.getJSONObject(it)) } }
                .orEmpty().filterNot { it.isEmpty }.associateBy { it.day }
            o.optJSONObject("settings")?.let { _settings.value = Settings.fromJson(it) }
        }.onFailure {
            // Keep a copy of anything that could not be read rather than overwrite it.
            runCatching { file.copyTo(File(file.parentFile, file.name + ".unreadable-" + System.currentTimeMillis())) }
        }
    }

    private fun snapshot(): ByteArray {
        val o = JSONObject()
        o.put("version", 1)
        o.put("days", JSONArray().apply { _days.value.values.sortedBy { it.day }.forEach { put(it.toJson()) } })
        o.put("settings", _settings.value.toJson())
        return o.toString().toByteArray(Charsets.UTF_8)
    }

    private fun persist() {
        val bytes = snapshot()
        io.execute { writeNow(bytes) }
    }

    @Synchronized
    private fun writeNow(plain: ByteArray) {
        val out = runCatching { sealer?.let { byteArrayOf('E'.code.toByte()) + it.seal(plain) } }.getOrNull()
            ?: (byteArrayOf('P'.code.toByte()) + plain)
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeBytes(out)
        if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
    }

    /** Waits for pending writes (used by tests and before the launcher icon is switched). */
    fun flush() { io.submit {}.get() }

    fun day(day: Long): DayLog = _days.value[day] ?: DayLog(day)

    /** Saves one day. A day with nothing on it is removed rather than kept as an empty record. */
    fun saveDay(log: DayLog) {
        _days.update { m -> if (log.isEmpty) m - log.day else m + (log.day to log) }
        persist()
    }

    /** Marks or clears a set of period days in one go (the calendar's "edit period days"). */
    fun setPeriodDays(on: Set<Long>, off: Set<Long>) {
        _days.update { m ->
            val out = m.toMutableMap()
            for (d in on) out[d] = (out[d] ?: DayLog(d)).copy(period = true)
            for (d in off) {
                val cur = out[d] ?: continue
                val next = cur.copy(period = false, flow = 0)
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
        o.put("settings", _settings.value.copy(lockEnabled = false, lockBiometric = false, pinHash = "", pinSalt = "").toJson())
        return o.toString().toByteArray(Charsets.UTF_8)
    }

    /**
     * Replaces the diary with the contents of a backup. This phone's lock and its home-screen name and icon are kept.
     * Returns the number of days restored, or throws if the file is not a QuietCycle backup.
     */
    fun importJson(bytes: ByteArray): Int {
        val o = JSONObject(String(bytes, Charsets.UTF_8))
        require(o.optString("format") == "quietcycle-backup") { "Not a backup" }
        val days = o.getJSONArray("days").let { a -> (0 until a.length()).map { DayLog.fromJson(a.getJSONObject(it)) } }.filterNot { it.isEmpty }.associateBy { it.day }
        val incoming = Settings.fromJson(o.getJSONObject("settings"))
        val now = _settings.value
        _days.value = days
        _settings.value = incoming.copy(
            onboarded = true, lockEnabled = now.lockEnabled, lockBiometric = now.lockBiometric, pinHash = now.pinHash, pinSalt = now.pinSalt,
            pinLength = now.pinLength, launcherIcon = now.launcherIcon, launcherName = now.launcherName, appTitle = now.appTitle,
        )
        persist()
        return days.size
    }

    fun clearAll() {
        _days.value = emptyMap()
        _settings.update { Settings(onboarded = true, launcherIcon = it.launcherIcon, launcherName = it.launcherName) }
        persist()
    }

    companion object {
        fun open(context: Context, sealer: Sealer? = KeystoreSealer()): Store =
            Store(File(context.filesDir, "quietcycle.dat"), sealer)
    }
}
