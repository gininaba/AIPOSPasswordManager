package com.aipos.aipospm

import com.aipos.aipospm.security.PassphraseWordlistLoader
import com.aipos.aipospm.security.PasswordGeneratorEngine
import com.aipos.aipospm.security.RobustnessLevel
import com.aipos.aipospm.security.SeparatorPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.File
import java.io.FileReader
import java.util.Random

class PasswordGeneratorEngineTest {

    private fun loadBundledEffWordlist(): Pair<List<String>, Set<String>> {
        val candidates = listOf(
            File("src/main/assets/eff_large_wordlist.txt"),
            File("app/src/main/assets/eff_large_wordlist.txt")
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("Could not locate eff_large_wordlist.txt from ${File(".").absolutePath}")
        val data = BufferedReader(FileReader(file, Charsets.UTF_8)).use {
            PassphraseWordlistLoader.parseWordlist(it)
        }
        return data.words to data.wordSet
    }

    @Test
    fun bundledEffLargeWordlist_hasExact7776UniqueLowercaseWords() {
        val (words, wordSet) = loadBundledEffWordlist()
        assertEquals(7776, words.size)
        assertEquals(7776, wordSet.size)
        assertTrue(words.all { it.isNotBlank() && it == it.lowercase() && !it.startsWith("#") })
        assertTrue("abacus" in wordSet)
        assertTrue("zoom" in wordSet)
        assertTrue("drop-down" in wordSet)
        assertTrue("yo-yo" in wordSet)
    }

    @Test
    fun generatePassword_supportsLengthUpTo100AndExcludedCharsAndEmptyPoolGuard() {
        val longResult = PasswordGeneratorEngine.generatePassword(
            length = 100,
            useUppercase = true,
            useLowercase = true,
            useDigits = true,
            useSymbols = true,
            excludedChars = PasswordGeneratorEngine.AMBIGUOUS_CHARS,
            random = Random(42L)
        )
        assertEquals(100, longResult.value.length)
        assertEquals(100, longResult.rawCharCount)
        assertNull(longResult.warning)
        for (ch in PasswordGeneratorEngine.AMBIGUOUS_CHARS) {
            assertFalse("Excluded char '$ch' appeared in generated password", ch in longResult.value)
        }

        // Excluding every digit when only digits are enabled -> safe empty result + warning
        val emptyPool = PasswordGeneratorEngine.generatePassword(
            length = 16,
            useUppercase = false,
            useLowercase = false,
            useDigits = true,
            useSymbols = false,
            excludedChars = "0123456789"
        )
        assertEquals("", emptyPool.value)
        assertEquals(0, emptyPool.effectivePoolSize)
        assertNotNull(emptyPool.warning)

        // Excluding all digits while lowercase remains enabled -> succeeds with partial warning
        val partialPool = PasswordGeneratorEngine.generatePassword(
            length = 16,
            useUppercase = false,
            useLowercase = true,
            useDigits = true,
            useSymbols = false,
            excludedChars = "0123456789",
            random = Random(7L)
        )
        assertEquals(16, partialPool.value.length)
        assertTrue(partialPool.value.all { it in 'a'..'z' })
        assertEquals(26, partialPool.effectivePoolSize)
        assertNotNull(partialPool.warning)
    }

    @Test
    fun generatePassword_supportsSeparatorGroupingAndNoneSeparator() {
        // Grouped every 4 chars with '-' -> 16 random chars -> 4 groups of 4 = 19 total chars
        val grouped = PasswordGeneratorEngine.generatePassword(
            length = 16,
            useUppercase = true,
            useLowercase = true,
            useDigits = true,
            useSymbols = false,
            separator = "-",
            groupSize = 4,
            random = Random(123L)
        )
        val parts = grouped.value.split("-")
        assertEquals(4, parts.size)
        assertTrue(parts.all { it.length == 4 })
        assertEquals(19, grouped.value.length)
        assertEquals(16, grouped.rawCharCount)

        // None separator -> no grouping inserted
        val noSep = PasswordGeneratorEngine.generatePassword(
            length = 16,
            useUppercase = true,
            useLowercase = true,
            useDigits = true,
            useSymbols = false,
            separator = PasswordGeneratorEngine.resolveSeparator(SeparatorPreset.NONE, ""),
            groupSize = 4,
            random = Random(123L)
        )
        assertEquals(16, noSep.value.length)
        assertFalse("-" in noSep.value)

        // Custom 1-char separator
        val customSep = PasswordGeneratorEngine.resolveSeparator(SeparatorPreset.CUSTOM, "/extra")
        assertEquals("/", customSep)
        val customGrouped = PasswordGeneratorEngine.generatePassword(
            length = 12,
            useUppercase = false,
            useLowercase = true,
            useDigits = false,
            useSymbols = false,
            separator = customSep,
            groupSize = 3,
            random = Random(99L)
        )
        assertEquals(4, customGrouped.value.split("/").size)
    }

    @Test
    fun generatePassphrase_andWordlistVerification_coverSeparatorsNoneAndManualEdits() {
        val (words, wordSet) = loadBundledEffWordlist()

        // Generated 5-word passphrase with dash separator, capitalized + number
        val phrase = PasswordGeneratorEngine.generatePassphrase(
            words = words,
            wordCount = 5,
            separator = "-",
            capitalizeWords = true,
            includeNumber = true,
            random = Random(55L)
        )
        val checks = PasswordGeneratorEngine.analyzePassphraseWords(phrase, "-", wordSet)
        assertEquals(5, checks.size)
        assertTrue("All generated EFF words must verify in wordlist: $checks", checks.all { it.inWordlist })
        assertTrue("Expected at least one word with appended digit", checks.any { it.rawToken.any(Char::isDigit) })

        // Generated 4-word passphrase with NO separator ("None") and Capitalize ON
        val noSepPhrase = PasswordGeneratorEngine.generatePassphrase(
            words = words,
            wordCount = 4,
            separator = "",
            capitalizeWords = true,
            includeNumber = false,
            random = Random(77L)
        )
        assertFalse("-" in noSepPhrase)
        assertFalse(" " in noSepPhrase)
        val noSepChecks = PasswordGeneratorEngine.analyzePassphraseWords(noSepPhrase, "", wordSet)
        assertEquals(4, noSepChecks.size)
        assertTrue("All CamelCase no-separator words must match wordlist: $noSepChecks", noSepChecks.all { it.inWordlist })

        // Manual edit with separator: mix of valid EFF words (including hyphenated 'drop-down' & 'abacus7') and unknown word
        val editedDash = "Drop-Down-Abacus7-NotARealEffWord-Zoom"
        val editedDashChecks = PasswordGeneratorEngine.analyzePassphraseWords(editedDash, "-", wordSet)
        assertEquals(4, editedDashChecks.size)
        assertEquals("drop-down", editedDashChecks[0].normalizedWord)
        assertTrue(editedDashChecks[0].inWordlist)
        assertEquals("abacus", editedDashChecks[1].normalizedWord)
        assertTrue(editedDashChecks[1].inWordlist)
        assertEquals("notarealeffword", editedDashChecks[2].normalizedWord)
        assertFalse(editedDashChecks[2].inWordlist)
        assertEquals("zoom", editedDashChecks[3].normalizedWord)
        assertTrue(editedDashChecks[3].inWordlist)

        // Manual edit with NO separator (all lowercase): valid words + unknown word
        val editedLowerNoSep = "abacusxyzzyzoom"
        val editedLowerChecks = PasswordGeneratorEngine.analyzePassphraseWords(editedLowerNoSep, "", wordSet)
        assertEquals(3, editedLowerChecks.size)
        assertTrue(editedLowerChecks[0].inWordlist)
        assertEquals("abacus", editedLowerChecks[0].normalizedWord)
        assertFalse(editedLowerChecks[1].inWordlist)
        assertEquals("xyzzy", editedLowerChecks[1].normalizedWord)
        assertTrue(editedLowerChecks[2].inWordlist)
        assertEquals("zoom", editedLowerChecks[2].normalizedWord)

        // Manual edit with NO separator (CamelCase + appended lowercase word): segments tail cleanly
        val editedCamelTail = "AbacusZoomxyzzy"
        val camelTailChecks = PasswordGeneratorEngine.analyzePassphraseWords(editedCamelTail, "", wordSet)
        assertEquals(3, camelTailChecks.size)
        assertTrue(camelTailChecks[0].inWordlist)
        assertTrue(camelTailChecks[1].inWordlist)
        assertFalse(camelTailChecks[2].inWordlist)
        assertEquals("xyzzy", camelTailChecks[2].normalizedWord)

        // Manual edit with dash separator + accidentally typed space between words
        val editedSpaceMixed = "Abacus-Zoom mycustomword"
        val spaceMixedChecks = PasswordGeneratorEngine.analyzePassphraseWords(editedSpaceMixed, "-", wordSet)
        assertEquals(3, spaceMixedChecks.size)
        assertTrue(spaceMixedChecks[0].inWordlist)
        assertTrue(spaceMixedChecks[1].inWordlist)
        assertFalse(spaceMixedChecks[2].inWordlist)
        assertEquals("mycustomword", spaceMixedChecks[2].normalizedWord)
    }

    @Test
    fun robustnessEntropyMath_isAccurateAndPenalizesBreachedOrRepeatedManualEdits() {
        // 16 random chars from 62-char pool -> 16 * log2(62) ~= 95.27 bits -> STRONG
        val pwRobust = PasswordGeneratorEngine.evaluateGeneratedPasswordRobustness(
            rawCharCount = 16,
            effectivePoolSize = 62
        )
        assertEquals(RobustnessLevel.STRONG, pwRobust.level)
        assertEquals(95.27, pwRobust.entropyBits, 0.2)
        assertFalse(pwRobust.isEstimatedCustom)

        // 5 words from 7,776-word EFF list -> 5 * log2(7776) ~= 64.62 bits -> FAIR
        val pp5 = PasswordGeneratorEngine.evaluateGeneratedPassphraseRobustness(
            wordCount = 5,
            wordlistSize = 7776,
            includeNumber = false
        )
        assertEquals(RobustnessLevel.FAIR, pp5.level)
        assertEquals(64.62, pp5.entropyBits, 0.2)

        // 7 words with random digit -> 7 * 12.925 + log2(70) ~= 96.6 bits -> STRONG
        val pp7 = PasswordGeneratorEngine.evaluateGeneratedPassphraseRobustness(
            wordCount = 7,
            wordlistSize = 7776,
            includeNumber = true
        )
        assertEquals(RobustnessLevel.STRONG, pp7.level)
        assertTrue(pp7.entropyBits > 95.0)

        // Breached manual edit -> always capped at VERY_WEAK / Compromised
        val breached = PasswordGeneratorEngine.evaluateManualPasswordRobustness("password123", isBreached = true)
        assertEquals(RobustnessLevel.VERY_WEAK, breached.level)
        assertTrue(breached.isBreached)
        assertEquals("Compromised", breached.label)

        // Heavily repeated manual edit ("aaaaaaaaaaaaaaaaaaaa") -> damped below STRONG
        val repeated = PasswordGeneratorEngine.evaluateManualPasswordRobustness("aaaaaaaaaaaaaaaaaaaa", isBreached = false)
        assertTrue("Repeated single char must not score STRONG, got ${repeated.entropyBits}", repeated.entropyBits < 36.0)
        assertEquals(RobustnessLevel.VERY_WEAK, repeated.level)
    }
}

