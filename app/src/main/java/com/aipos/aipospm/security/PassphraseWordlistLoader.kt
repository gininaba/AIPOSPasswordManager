package com.aipos.aipospm.security

import android.content.Context
import android.util.Log
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Locale

data class WordlistData(
    val words: List<String>,
    val wordSet: Set<String>
)

/**
 * Loads and caches the bundled offline EFF Large Wordlist (7,776 words, CC-BY-3.0)
 * from `assets/eff_large_wordlist.txt` with zero network access.
 */
object PassphraseWordlistLoader {

    private const val ASSET_NAME = "eff_large_wordlist.txt"

    @Volatile
    private var cached: WordlistData? = null

    /**
     * Compact built-in fallback used only if Android assets are unavailable in an isolated harness.
     */
    internal val FALLBACK_WORDS: List<String> = listOf(
        "abacus", "acorn", "anchor", "apple", "apron", "arrow", "aspen", "atlas",
        "badge", "bamboo", "beacon", "berry", "bison", "blanket", "blossom", "boulder",
        "canyon", "cedar", "cherry", "citrus", "clover", "cobalt", "comet", "compass",
        "coral", "crane", "crystal", "cypress", "dagger", "dolphin", "dragon", "drizzle",
        "ember", "emerald", "falcon", "feather", "fennel", "fjord", "flannel", "forest",
        "galaxy", "garden", "garnet", "geyser", "ginger", "glacier", "granite", "harbor",
        "hazel", "horizon", "island", "ivory", "jasper", "juniper", "kayak", "kettle",
        "lantern", "laurel", "lemon", "linden", "lotus", "magnet", "mango", "maple"
    )

    internal val FALLBACK_DATA: WordlistData by lazy {
        WordlistData(words = FALLBACK_WORDS, wordSet = FALLBACK_WORDS.toHashSet())
    }

    fun getCachedOrFallback(): WordlistData = cached ?: FALLBACK_DATA

    @Synchronized
    fun load(context: Context): WordlistData {
        cached?.let { return it }
        val loaded = try {
            context.assets.open(ASSET_NAME).use { stream ->
                parseWordlist(BufferedReader(InputStreamReader(stream, Charsets.UTF_8)))
            }
        } catch (e: Exception) {
            Log.w("PassphraseWordlistLoader", "Failed to load $ASSET_NAME, using fallback list", e)
            FALLBACK_DATA
        }
        val effective = if (loaded.words.size >= 64) loaded else FALLBACK_DATA
        cached = effective
        return effective
    }

    internal fun parseWordlist(reader: BufferedReader): WordlistData {
        val list = ArrayList<String>(7776)
        val set = HashSet<String>(10368)
        reader.useLines { lines ->
            for (rawLine in lines) {
                val trimmed = rawLine.trim()
                if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
                val word = trimmed.lowercase(Locale.ROOT)
                if (set.add(word)) {
                    list.add(word)
                }
            }
        }
        return WordlistData(words = list, wordSet = set)
    }
}

