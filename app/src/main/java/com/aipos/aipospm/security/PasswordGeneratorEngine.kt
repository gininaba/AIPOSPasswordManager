package com.aipos.aipospm.security

import java.security.SecureRandom
import java.util.Locale
import kotlin.math.ln
import kotlin.math.min

enum class GeneratorMode(val label: String) {
    PASSWORD("Password"),
    PASSPHRASE("Passphrase")
}

enum class SeparatorPreset(val label: String, val value: String) {
    NONE("None", ""),
    DASH("-", "-"),
    UNDERSCORE("_", "_"),
    DOT(".", "."),
    SPACE("Space", " "),
    CUSTOM("Custom", "")
}

enum class RobustnessLevel {
    NONE,
    VERY_WEAK,
    WEAK,
    FAIR,
    STRONG,
    VERY_STRONG
}

data class PasswordRobustness(
    val level: RobustnessLevel = RobustnessLevel.NONE,
    val entropyBits: Double = 0.0,
    val label: String = "",
    val progress: Float = 0f,
    val isEstimatedCustom: Boolean = false,
    val isBreached: Boolean = false
)

data class PassphraseWordCheck(
    val rawToken: String,
    val normalizedWord: String,
    val inWordlist: Boolean
)

data class PasswordGenerationResult(
    val value: String,
    val effectivePoolSize: Int,
    val rawCharCount: Int,
    val warning: String? = null
)

/**
 * Non-secret generator configuration persisted across app restarts (#36).
 * Generated passwords and session history are intentionally excluded and stay RAM-only.
 */
data class GeneratorPreferences(
    val mode: GeneratorMode = GeneratorMode.PASSWORD,
    val length: Int = PasswordGeneratorEngine.DEFAULT_PASSWORD_LENGTH,
    val useUppercase: Boolean = true,
    val useLowercase: Boolean = true,
    val useDigits: Boolean = true,
    val useSymbols: Boolean = true,
    val excludedChars: String = "",
    val passwordSeparatorPreset: SeparatorPreset = SeparatorPreset.NONE,
    val passwordCustomSeparator: String = "",
    val passwordGroupSize: Int = PasswordGeneratorEngine.DEFAULT_GROUP_SIZE,
    val wordCount: Int = PasswordGeneratorEngine.DEFAULT_WORD_COUNT,
    val capitalizeWords: Boolean = true,
    val includeNumber: Boolean = false,
    val passphraseSeparatorPreset: SeparatorPreset = SeparatorPreset.DASH,
    val passphraseCustomSeparator: String = ""
)

/**
 * Pure-JVM cryptographic password & passphrase generation, formatting, entropy calculation,
 * and offline wordlist verification engine (#27).
 */
object PasswordGeneratorEngine {

    const val MIN_PASSWORD_LENGTH = 8
    const val MAX_PASSWORD_LENGTH = 100
    const val DEFAULT_PASSWORD_LENGTH = 16

    const val MIN_GROUP_SIZE = 2
    const val MAX_GROUP_SIZE = 10
    const val DEFAULT_GROUP_SIZE = 4

    const val MIN_WORD_COUNT = 3
    const val MAX_WORD_COUNT = 26
    const val DEFAULT_WORD_COUNT = 5

    const val MAX_MANUAL_INPUT_LENGTH = 512
    const val AMBIGUOUS_CHARS = "O0oIl1|"

    private const val UPPERCASE = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private const val LOWERCASE = "abcdefghijklmnopqrstuvwxyz"
    private const val DIGITS = "0123456789"
    private const val SYMBOLS = "!@#\$%^&*()_+-=[]{}|;:',.<>?/~`"

    private val SECURE_RANDOM = SecureRandom()
    private val LN2 = ln(2.0)

    fun resolveSeparator(preset: SeparatorPreset, customSeparator: String): String {
        return when (preset) {
            SeparatorPreset.CUSTOM -> customSeparator.take(1)
            else -> preset.value
        }
    }

    fun generatePassword(
        length: Int = DEFAULT_PASSWORD_LENGTH,
        useUppercase: Boolean = true,
        useLowercase: Boolean = true,
        useDigits: Boolean = true,
        useSymbols: Boolean = true,
        excludedChars: String = "",
        separator: String = "",
        groupSize: Int = DEFAULT_GROUP_SIZE,
        random: java.util.Random = SECURE_RANDOM
    ): PasswordGenerationResult {
        if (length <= 0) {
            return PasswordGenerationResult("", 0, 0)
        }
        val excludedSet = excludedChars.toSet()
        val rawPools = buildList {
            if (useUppercase) add(UPPERCASE)
            if (useLowercase) add(LOWERCASE)
            if (useDigits) add(DIGITS)
            if (useSymbols) add(SYMBOLS)
        }
        if (rawPools.isEmpty()) {
            return PasswordGenerationResult(
                value = "",
                effectivePoolSize = 0,
                rawCharCount = 0,
                warning = "Enable at least one character type."
            )
        }

        val filteredPools = rawPools.map { pool ->
            if (excludedSet.isEmpty()) pool else pool.filterNot { it in excludedSet }
        }.filter { it.isNotEmpty() }

        if (filteredPools.isEmpty()) {
            return PasswordGenerationResult(
                value = "",
                effectivePoolSize = 0,
                rawCharCount = 0,
                warning = "All characters in the enabled sets are excluded. Adjust exclusions or enable another set."
            )
        }

        val combinedPool = filteredPools.joinToString("")
        val chars = CharArray(length)
        var index = 0
        if (length >= filteredPools.size) {
            for (pool in filteredPools) {
                chars[index++] = pool[random.nextInt(pool.length)]
            }
        }
        while (index < length) {
            chars[index++] = combinedPool[random.nextInt(combinedPool.length)]
        }
        // Fisher-Yates shuffle
        for (i in length - 1 downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = chars[i]
            chars[i] = chars[j]
            chars[j] = tmp
        }

        val rawPassword = String(chars)
        val formatted = if (separator.isNotEmpty() && groupSize in MIN_GROUP_SIZE..MAX_GROUP_SIZE) {
            rawPassword.chunked(groupSize).joinToString(separator)
        } else {
            rawPassword
        }

        val partialWarning = if (filteredPools.size < rawPools.size) {
            "Some character sets were completely excluded and skipped."
        } else null

        return PasswordGenerationResult(
            value = formatted,
            effectivePoolSize = combinedPool.length,
            rawCharCount = length,
            warning = partialWarning
        )
    }

    fun generatePassphrase(
        words: List<String>,
        wordCount: Int = DEFAULT_WORD_COUNT,
        separator: String = "-",
        capitalizeWords: Boolean = true,
        includeNumber: Boolean = false,
        random: java.util.Random = SECURE_RANDOM
    ): String {
        if (words.isEmpty() || wordCount <= 0) return ""
        val count = wordCount.coerceIn(MIN_WORD_COUNT, MAX_WORD_COUNT)
        val numberWordIndex = if (includeNumber) random.nextInt(count) else -1
        val numberDigit = if (includeNumber) random.nextInt(10) else -1

        val selected = ArrayList<String>(count)
        for (i in 0 until count) {
            val baseWord = words[random.nextInt(words.size)]
            val cased = if (capitalizeWords) {
                baseWord.replaceFirstChar { it.uppercaseChar() }
            } else {
                baseWord
            }
            val token = if (i == numberWordIndex) "$cased$numberDigit" else cased
            selected.add(token)
        }
        return selected.joinToString(separator)
    }

    /**
     * Parses a (possibly manually edited) passphrase into word tokens and checks each word
     * against the bundled offline [wordSet]. Supports explicit separators (including hyphenated
     * EFF words such as `drop-down` and `yo-yo`), CamelCase with no separator, and unseparated
     * lowercase runs via dynamic-programming segmentation.
     */
    fun analyzePassphraseWords(
        input: String,
        separator: String,
        wordSet: Set<String>
    ): List<PassphraseWordCheck> {
        val trimmed = if (separator == " ") input.trim() else input.trim()
        if (trimmed.isEmpty()) return emptyList()

        val rawTokens: List<String> = if (separator.isNotEmpty()) {
            val parts = trimmed.split(separator).filter { it.isNotBlank() }
            val merged = if (separator == "-") {
                mergeHyphenatedWordlistTokens(parts, wordSet)
            } else {
                parts
            }
            if (separator != " ") {
                merged.flatMap { token ->
                    if (normalizeWordToken(token) in wordSet || !token.any { it.isWhitespace() }) {
                        listOf(token)
                    } else {
                        token.split(Regex("\\s+")).filter { it.isNotBlank() }
                    }
                }
            } else {
                merged
            }
        } else {
            splitUnseparatedPassphrase(trimmed, wordSet)
        }

        return rawTokens.map { raw ->
            val normalized = normalizeWordToken(raw)
            PassphraseWordCheck(
                rawToken = raw,
                normalizedWord = normalized,
                inWordlist = normalized.isNotEmpty() && normalized in wordSet
            )
        }
    }

    private fun mergeHyphenatedWordlistTokens(
        parts: List<String>,
        wordSet: Set<String>
    ): List<String> {
        val merged = ArrayList<String>(parts.size)
        var i = 0
        while (i < parts.size) {
            if (i + 1 < parts.size) {
                val combinedRaw = "${parts[i]}-${parts[i + 1]}"
                val combinedNorm = normalizeWordToken(combinedRaw)
                if (combinedNorm in wordSet) {
                    merged.add(combinedRaw)
                    i += 2
                    continue
                }
            }
            merged.add(parts[i])
            i++
        }
        return merged
    }

    private val CAMEL_BOUNDARY_REGEX = Regex("(?<=[a-z0-9])(?=[A-Z])")
    private val FALLBACK_DELIM_REGEX = Regex("""[\s_.,;:]+""")

    private fun splitUnseparatedPassphrase(
        input: String,
        wordSet: Set<String>
    ): List<String> {
        val result = mutableListOf<String>()
        val coarseChunks = input.split(FALLBACK_DELIM_REGEX).filter { it.isNotBlank() }
        for (chunk in coarseChunks) {
            val normChunk = normalizeWordToken(chunk)
            if (normChunk in wordSet) {
                result.add(chunk)
                continue
            }
            val camelParts = chunk.split(CAMEL_BOUNDARY_REGEX).filter { it.isNotBlank() }
            if (camelParts.size > 1) {
                for (part in camelParts) {
                    if (normalizeWordToken(part) in wordSet || part.length < 6) {
                        result.add(part)
                    } else {
                        result.addAll(segmentLowercaseRun(part, wordSet))
                    }
                }
            } else {
                result.addAll(segmentLowercaseRun(chunk, wordSet))
            }
        }
        return result
    }

    /**
     * Segments an unseparated lowercase string into maximal dictionary words plus any
     * remaining unrecognized spans so manually added non-wordlist words are clearly highlighted.
     */
    private fun segmentLowercaseRun(
        chunk: String,
        wordSet: Set<String>
    ): List<String> {
        val lower = chunk.lowercase(Locale.ROOT)
        val n = lower.length
        if (n <= 3 || n > MAX_MANUAL_INPUT_LENGTH) return listOf(chunk)

        // DP maximizing matched dictionary character coverage, preferring fewer (longer) words
        // State at i: best (coveredChars, wordCount, prevIndex, isDictWord)
        val maxWordLen = 20
        val bestCovered = IntArray(n + 1) { -1 }
        val bestSteps = IntArray(n + 1) { Int.MAX_VALUE }
        val prevIdx = IntArray(n + 1) { -1 }
        val isWordEnd = BooleanArray(n + 1)

        bestCovered[0] = 0
        bestSteps[0] = 0

        for (i in 0 until n) {
            if (bestCovered[i] < 0) continue

            // Option 1: advance by 1 unmatched character
            val nextCovUnmatched = bestCovered[i]
            val nextStepsUnmatched = if (i > 0 && !isWordEnd[i]) bestSteps[i] else bestSteps[i] + 1
            if (nextCovUnmatched > bestCovered[i + 1] ||
                (nextCovUnmatched == bestCovered[i + 1] && nextStepsUnmatched < bestSteps[i + 1])
            ) {
                bestCovered[i + 1] = nextCovUnmatched
                bestSteps[i + 1] = nextStepsUnmatched
                prevIdx[i + 1] = i
                isWordEnd[i + 1] = false
            }

            // Option 2: match a dictionary word (plus optional trailing digits like "horse4")
            val endLimit = min(n, i + maxWordLen)
            for (j in (i + 3)..endLimit) {
                val sub = lower.substring(i, j)
                if (sub in wordSet) {
                    // Absorb immediately following digits as part of this word token
                    var endWithDigits = j
                    while (endWithDigits < n && lower[endWithDigits].isDigit()) {
                        endWithDigits++
                    }
                    val cov = bestCovered[i] + (endWithDigits - i)
                    val steps = bestSteps[i] + 1
                    if (cov > bestCovered[endWithDigits] ||
                        (cov == bestCovered[endWithDigits] && steps < bestSteps[endWithDigits])
                    ) {
                        bestCovered[endWithDigits] = cov
                        bestSteps[endWithDigits] = steps
                        prevIdx[endWithDigits] = i
                        isWordEnd[endWithDigits] = true
                    }
                }
            }
        }

        if (bestCovered[n] == 0) {
            return listOf(chunk)
        }

        // Reconstruct tokens, coalescing consecutive unmatched single characters into one token
        val reversedTokens = mutableListOf<Pair<Int, Int>>()
        var cur = n
        var unmatchedEnd = -1
        while (cur > 0) {
            val prev = prevIdx[cur]
            if (isWordEnd[cur]) {
                if (unmatchedEnd != -1) {
                    reversedTokens.add(cur to unmatchedEnd)
                    unmatchedEnd = -1
                }
                reversedTokens.add(prev to cur)
            } else {
                if (unmatchedEnd == -1) {
                    unmatchedEnd = cur
                }
            }
            cur = prev
        }
        if (unmatchedEnd != -1) {
            reversedTokens.add(0 to unmatchedEnd)
        }

        return reversedTokens.asReversed().map { (start, end) -> chunk.substring(start, end) }
    }

    internal fun normalizeWordToken(raw: String): String {
        val stripped = raw.trim().trim { it.isDigit() }
        return stripped.lowercase(Locale.ROOT)
    }

    fun evaluateGeneratedPasswordRobustness(
        rawCharCount: Int,
        effectivePoolSize: Int,
        isBreached: Boolean = false
    ): PasswordRobustness {
        if (rawCharCount <= 0 || effectivePoolSize <= 1) {
            return PasswordRobustness()
        }
        val bits = rawCharCount * log2(effectivePoolSize.toDouble())
        return toRobustness(bits = bits, isEstimatedCustom = false, isBreached = isBreached)
    }

    fun evaluateGeneratedPassphraseRobustness(
        wordCount: Int,
        wordlistSize: Int,
        includeNumber: Boolean,
        isBreached: Boolean = false
    ): PasswordRobustness {
        if (wordCount <= 0 || wordlistSize <= 1) {
            return PasswordRobustness()
        }
        val baseBits = wordCount * log2(wordlistSize.toDouble())
        val numberBits = if (includeNumber) log2(wordCount * 10.0) else 0.0
        return toRobustness(bits = baseBits + numberBits, isEstimatedCustom = false, isBreached = isBreached)
    }

    fun evaluateManualPasswordRobustness(
        password: String,
        isBreached: Boolean = false
    ): PasswordRobustness {
        if (password.isEmpty()) return PasswordRobustness()
        var poolSize = 0
        if (password.any { it in 'a'..'z' }) poolSize += 26
        if (password.any { it in 'A'..'Z' }) poolSize += 26
        if (password.any { it in '0'..'9' }) poolSize += 10
        if (password.any { it.code in 32..126 && !it.isLetterOrDigit() }) poolSize += 32
        if (password.any { it.code > 126 }) poolSize += 64
        if (poolSize <= 1) poolSize = 2

        // Dampen heavily repeated characters (e.g., "aaaaaaaaaaaa")
        val uniqueCount = password.toSet().size
        val effectiveLen = if (password.length >= 6 && uniqueCount < password.length / 2) {
            min(password.length.toDouble(), uniqueCount * 2.5)
        } else {
            password.length.toDouble()
        }

        val bits = effectiveLen * log2(poolSize.toDouble())
        return toRobustness(bits = bits, isEstimatedCustom = true, isBreached = isBreached)
    }

    fun evaluateManualPassphraseRobustness(
        input: String,
        wordChecks: List<PassphraseWordCheck>,
        wordlistSize: Int,
        isBreached: Boolean = false
    ): PasswordRobustness {
        if (input.isBlank()) return PasswordRobustness()
        if (wordChecks.isEmpty()) {
            return evaluateManualPasswordRobustness(input, isBreached)
        }
        val bitsPerDictWord = if (wordlistSize > 1) log2(wordlistSize.toDouble()) else 10.0
        var totalBits = 0.0
        for (check in wordChecks) {
            totalBits += if (check.inWordlist) {
                val digitBonus = if (check.rawToken.any { it.isDigit() }) log2(10.0) else 0.0
                bitsPerDictWord + digitBonus
            } else {
                // Conservative estimate for manually typed non-wordlist words
                min(10.0, check.rawToken.length * 1.5)
            }
        }
        return toRobustness(bits = totalBits, isEstimatedCustom = true, isBreached = isBreached)
    }

    private fun toRobustness(
        bits: Double,
        isEstimatedCustom: Boolean,
        isBreached: Boolean
    ): PasswordRobustness {
        if (bits <= 0.0) return PasswordRobustness()
        if (isBreached) {
            return PasswordRobustness(
                level = RobustnessLevel.VERY_WEAK,
                entropyBits = min(bits, 20.0),
                label = "Compromised",
                progress = 0.15f,
                isEstimatedCustom = isEstimatedCustom,
                isBreached = true
            )
        }
        return when {
            bits < 36.0 -> PasswordRobustness(
                level = RobustnessLevel.VERY_WEAK,
                entropyBits = bits,
                label = "Very Weak",
                progress = 0.20f,
                isEstimatedCustom = isEstimatedCustom
            )
            bits < 60.0 -> PasswordRobustness(
                level = RobustnessLevel.WEAK,
                entropyBits = bits,
                label = "Weak",
                progress = 0.40f,
                isEstimatedCustom = isEstimatedCustom
            )
            bits < 80.0 -> PasswordRobustness(
                level = RobustnessLevel.FAIR,
                entropyBits = bits,
                label = "Fair",
                progress = 0.62f,
                isEstimatedCustom = isEstimatedCustom
            )
            bits < 120.0 -> PasswordRobustness(
                level = RobustnessLevel.STRONG,
                entropyBits = bits,
                label = "Strong",
                progress = 0.84f,
                isEstimatedCustom = isEstimatedCustom
            )
            else -> PasswordRobustness(
                level = RobustnessLevel.VERY_STRONG,
                entropyBits = bits,
                label = "Very Strong",
                progress = 1.0f,
                isEstimatedCustom = isEstimatedCustom
            )
        }
    }

    private fun log2(x: Double): Double = ln(x) / LN2
}

