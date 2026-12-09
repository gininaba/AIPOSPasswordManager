package com.aipos.aipospm.security

import android.content.Context
import android.util.Log
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest

/**
 * Checks passwords against a local offline asset database of 2000 common passwords.
 */
object PasswordBreachChecker {
    @Volatile
    private var weakPasswords: HashSet<String>? = null

    @Volatile
    private var weakPasswordDigests: HashSet<String>? = null

    /**
     * Initializes the weak password list (and its SHA-256 digest lookup set for zero-String
     * byte-level auditing) from assets if not already loaded.
     */
    @Synchronized
    fun init(context: Context) {
        if (weakPasswords != null && weakPasswordDigests != null) return
        val set = HashSet<String>()
        val digests = HashSet<String>()
        val sha256 = MessageDigest.getInstance("SHA-256")
        try {
            context.assets.open("weak_passwords.txt").use { inputStream ->
                BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8)).use { reader ->
                    var line = reader.readLine()
                    while (line != null) {
                        val trimmed = line.trim().lowercase()
                        if (trimmed.isNotEmpty()) {
                            set.add(trimmed)
                            sha256.reset()
                            digests.add(toLowerHex(sha256.digest(trimmed.toByteArray(Charsets.UTF_8))))
                        }
                        line = reader.readLine()
                    }
                }
            }
        } catch (e: Exception) {
            Log.w("PasswordBreachChecker", "Failed to load weak passwords list", e)
        }
        weakPasswords = set
        weakPasswordDigests = digests
    }

    /**
     * Checks if a password is considered weak or breached.
     * - Blank/empty passwords (e.g. Secure Notes or username-only entries) are never flagged.
     * - 4-5 digit numeric PINs are only flagged if they appear in the common breached list
     *   (e.g. "1234", "0000"), avoiding false positives on fixed-length card/SIM PINs.
     * - Non-PIN passwords shorter than 6 characters or present in the common passwords list are flagged.
     */
    fun isPasswordBreached(context: Context, password: String): Boolean {
        if (password.isBlank()) return false
        init(context.applicationContext)
        return isPasswordBreachedWithSet(password, weakPasswords)
    }

    /**
     * Byte-level breach check for background vault auditing that avoids allocating an immutable
     * [String] copy of vault passwords on the heap. Decodes into a wipeable [CharArray], checks
     * membership against SHA-256 digests of common passwords, and zeroes all temporary buffers.
     */
    fun isPasswordBytesBreached(context: Context, utf8Bytes: ByteArray): Boolean {
        if (utf8Bytes.isEmpty()) return false
        init(context.applicationContext)
        return isPasswordBytesBreachedWithDigests(utf8Bytes, weakPasswordDigests)
    }

    internal fun isPasswordBytesBreachedWithDigests(
        utf8Bytes: ByteArray,
        breachedDigests: Set<String>?
    ): Boolean {
        if (utf8Bytes.isEmpty()) return false
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPLACE)
            .onUnmappableCharacter(CodingErrorAction.REPLACE)
        val charBuf = decoder.decode(ByteBuffer.wrap(utf8Bytes))
        val chars = CharArray(charBuf.remaining())
        charBuf.get(chars)
        if (charBuf.hasArray()) {
            charBuf.array().fill('\u0000')
        }
        var lowerUtf8: ByteArray? = null
        try {
            var start = 0
            var end = chars.size
            while (start < end && chars[start].isWhitespace()) start++
            while (end > start && chars[end - 1].isWhitespace()) end--
            val len = end - start
            if (len == 0) return false

            var allDigits = true
            for (i in start until end) {
                val lower = chars[i].lowercaseChar()
                chars[i] = lower
                if (!lower.isDigit()) allDigits = false
            }

            if (!breachedDigests.isNullOrEmpty()) {
                val encodedBuf = Charsets.UTF_8.encode(CharBuffer.wrap(chars, start, len))
                val bytes = ByteArray(encodedBuf.remaining())
                encodedBuf.get(bytes)
                if (encodedBuf.hasArray()) {
                    encodedBuf.array().fill(0)
                }
                lowerUtf8 = bytes
                val digestHex = toLowerHex(MessageDigest.getInstance("SHA-256").digest(bytes))
                if (digestHex in breachedDigests) return true
            }

            if (len in 4..5 && allDigits) return false
            return len < 6
        } finally {
            chars.fill('\u0000')
            lowerUtf8?.fill(0)
        }
    }

    internal fun digestSetFromWords(words: Collection<String>): Set<String> {
        val sha256 = MessageDigest.getInstance("SHA-256")
        val out = HashSet<String>(words.size)
        for (w in words) {
            val cleaned = w.trim().lowercase()
            if (cleaned.isNotEmpty()) {
                sha256.reset()
                out.add(toLowerHex(sha256.digest(cleaned.toByteArray(Charsets.UTF_8))))
            }
        }
        return out
    }

    internal fun isPasswordBreachedWithSet(password: String, breachedSet: Set<String>?): Boolean {
        if (password.isBlank()) return false
        val cleaned = password.trim().lowercase()
        if (cleaned.isEmpty()) return false
        if (breachedSet?.contains(cleaned) == true) return true
        val isFixedNumericPin = cleaned.length in 4..5 && cleaned.all { it.isDigit() }
        if (isFixedNumericPin) return false
        return cleaned.length < 6
    }

    private fun toLowerHex(bytes: ByteArray): String {
        val hexChars = "0123456789abcdef"
        val out = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            out[i * 2] = hexChars[v ushr 4]
            out[i * 2 + 1] = hexChars[v and 0x0F]
        }
        return String(out)
    }
}
