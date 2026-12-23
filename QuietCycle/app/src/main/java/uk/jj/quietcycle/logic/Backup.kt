// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle.logic

import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * A backup file locked with a password the person chooses.
 *
 * Layout: "QCB1", the PBKDF2 round count (4 bytes), a 16-byte salt, a 12-byte nonce, then the diary encrypted with
 * AES-256-GCM. The key is made from the password with PBKDF2-HMAC-SHA256. The header is authenticated, so a file that
 * has been altered, or a wrong password, fails to open rather than giving back rubbish.
 *
 * There is no way to recover a forgotten password. That is the point.
 */
object Backup {
    private val MAGIC = "QCB1".toByteArray(Charsets.US_ASCII)
    const val ROUNDS = 210_000
    const val MIN_PASSWORD = 8
    /** The largest backup file the app will read back. A backup larger than this is not saved, so every saved file can be restored. */
    const val MAX_BYTES = 20 * 1024 * 1024
    private const val SALT = 16
    private const val NONCE = 12
    private const val HEADER = 4 + 4 + SALT + NONCE

    class WrongPassword : Exception("Wrong password, or the file has been changed")
    class NotABackup : Exception("Not a QuietCycle backup file")

    private fun key(password: CharArray, salt: ByteArray, rounds: Int): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, rounds, 256)
        try { return SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES") } finally { spec.clearPassword() }
    }

    fun seal(plain: ByteArray, password: CharArray, random: SecureRandom = SecureRandom(), rounds: Int = ROUNDS): ByteArray {
        val salt = ByteArray(SALT).also(random::nextBytes)
        val nonce = ByteArray(NONCE).also(random::nextBytes)
        val header = ByteBuffer.allocate(HEADER).put(MAGIC).putInt(rounds).put(salt).put(nonce).array()
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key(password, salt, rounds), GCMParameterSpec(128, nonce))
        c.updateAAD(header)
        return header + c.doFinal(plain)
    }

    fun looksLikeBackup(file: ByteArray): Boolean = file.size > HEADER + 16 && file.copyOfRange(0, 4).contentEquals(MAGIC)

    fun open(file: ByteArray, password: CharArray): ByteArray {
        if (!looksLikeBackup(file)) throw NotABackup()
        val buf = ByteBuffer.wrap(file, 4, HEADER - 4)
        val rounds = buf.int
        if (rounds !in 10_000..5_000_000) throw NotABackup()
        val salt = ByteArray(SALT).also { buf.get(it) }
        val nonce = ByteArray(NONCE).also { buf.get(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(password, salt, rounds), GCMParameterSpec(128, nonce))
        c.updateAAD(file, 0, HEADER)
        try { return c.doFinal(file, HEADER, file.size - HEADER) } catch (_: AEADBadTagException) { throw WrongPassword() }
    }
}
