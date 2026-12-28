package com.aipos.aipospm.data

import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import java.util.Locale

@Keep
enum class CustomFieldType(val displayName: String) {
    TEXT("Text"),
    HIDDEN("Hidden"),
    DATE("Date"),
    PHONE("Phone");

    companion object {
        fun fromNameOrDefault(raw: String?): CustomFieldType {
            if (raw.isNullOrBlank()) return TEXT
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: TEXT
        }
    }
}

/**
 * User-defined custom field stored inside an entry's AES-256-GCM encrypted custom-fields payload (#35).
 * Both labels and values are encrypted together at rest so no sensitive field names leak in SQLite.
 */
@Keep
@Immutable
data class VaultCustomField(
    val label: String,
    val value: String,
    val type: CustomFieldType = CustomFieldType.TEXT
)

/**
 * Pure-JVM serialization and normalization codec for entry custom fields and multi-website lists (#35).
 */
object EntryFieldCodec {

    const val MAX_CUSTOM_FIELDS = 50
    const val MAX_ADDITIONAL_URLS = 20

    private val GSON = Gson()
    private val STRING_LIST_TYPE = object : TypeToken<List<String>>() {}.type

    @Keep
    private data class WireCustomField(
        val label: String? = null,
        val value: String? = null,
        val type: String? = null
    )

    /**
     * Normalizes custom fields: trims labels, preserves value whitespace verbatim, drops rows
     * where both label and value are blank, and caps at [MAX_CUSTOM_FIELDS].
     */
    fun normalizeCustomFields(fields: List<VaultCustomField>): List<VaultCustomField> {
        if (fields.isEmpty()) return emptyList()
        val out = ArrayList<VaultCustomField>(minOf(fields.size, MAX_CUSTOM_FIELDS))
        for (field in fields) {
            if (out.size >= MAX_CUSTOM_FIELDS) break
            val cleanLabel = field.label.trim()
            val rawValue = field.value
            if (cleanLabel.isEmpty() && rawValue.isBlank()) continue
            out.add(
                VaultCustomField(
                    label = cleanLabel.ifEmpty { "Field ${out.size + 1}" },
                    value = rawValue,
                    type = field.type
                )
            )
        }
        return out
    }

    /**
     * Serializes normalized custom fields to compact JSON, or `""` if empty so callers
     * can pass directly to `CryptoManager.encryptOptional`.
     */
    fun encodeCustomFields(fields: List<VaultCustomField>): String {
        val normalized = normalizeCustomFields(fields)
        if (normalized.isEmpty()) return ""
        val wire = normalized.map { WireCustomField(it.label, it.value, it.type.name) }
        return GSON.toJson(wire)
    }

    /**
     * Parses decrypted custom-fields JSON back into [VaultCustomField] records.
     * Malformed payloads safely yield an empty list rather than crashing UI screens.
     */
    fun decodeCustomFields(json: String?): List<VaultCustomField> {
        val raw = json?.trim().orEmpty()
        if (raw.isEmpty()) return emptyList()
        return try {
            val root = JsonParser.parseString(raw)
            if (!root.isJsonArray) return emptyList()
            val out = ArrayList<VaultCustomField>()
            for (el in root.asJsonArray) {
                if (out.size >= MAX_CUSTOM_FIELDS) break
                if (!el.isJsonObject) continue
                val obj = el.asJsonObject
                val label = obj.get("label")?.takeIf { !it.isJsonNull }?.asString?.trim().orEmpty()
                val value = obj.get("value")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                if (label.isEmpty() && value.isBlank()) continue
                val typeStr = obj.get("type")?.takeIf { !it.isJsonNull }?.asString
                out.add(
                    VaultCustomField(
                        label = label.ifEmpty { "Field ${out.size + 1}" },
                        value = value,
                        type = CustomFieldType.fromNameOrDefault(typeStr)
                    )
                )
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Normalizes additional URLs relative to [primaryUrl]: trims, drops blanks, deduplicates
     * case-insensitively against [primaryUrl] and earlier extras, and caps at [MAX_ADDITIONAL_URLS]
     * total URLs per entry (primary + extras).
     */
    fun normalizeAdditionalUrls(primaryUrl: String, additionalUrls: List<String>): List<String> {
        val seen = LinkedHashSet<String>()
        val cleanPrimary = primaryUrl.trim()
        val maxExtras = if (cleanPrimary.isNotEmpty()) {
            seen.add(cleanPrimary.lowercase(Locale.ROOT))
            MAX_ADDITIONAL_URLS - 1
        } else {
            MAX_ADDITIONAL_URLS
        }
        if (maxExtras <= 0 || additionalUrls.isEmpty()) return emptyList()

        val out = ArrayList<String>(minOf(additionalUrls.size, maxExtras))
        for (raw in additionalUrls) {
            if (out.size >= maxExtras) break
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) continue
            val key = trimmed.lowercase(Locale.ROOT)
            if (seen.add(key)) {
                out.add(trimmed)
            }
        }
        return out
    }

    /**
     * Encodes additional URLs into a compact JSON string array (or `""` when empty).
     */
    fun encodeAdditionalUrls(primaryUrl: String, additionalUrls: List<String>): String {
        val normalized = normalizeAdditionalUrls(primaryUrl, additionalUrls)
        if (normalized.isEmpty()) return ""
        return GSON.toJson(normalized)
    }

    /**
     * Decodes a persisted `additionalUrlsJson` column back into clean non-blank URL strings.
     */
    fun decodeAdditionalUrls(json: String?): List<String> {
        val raw = json?.trim().orEmpty()
        if (raw.isEmpty()) return emptyList()
        return try {
            val parsed: List<String>? = GSON.fromJson(raw, STRING_LIST_TYPE)
            parsed
                ?.mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }
                ?.distinctBy { it.lowercase(Locale.ROOT) }
                ?.take(MAX_ADDITIONAL_URLS)
                ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Returns all distinct non-blank URLs for an entry (`primaryUrl` first, followed by extras).
     */
    fun allUrls(primaryUrl: String, additionalUrlsJson: String?): List<String> {
        val extras = decodeAdditionalUrls(additionalUrlsJson)
        val cleanPrimary = primaryUrl.trim()
        if (cleanPrimary.isEmpty()) return extras.take(MAX_ADDITIONAL_URLS)
        val seen = linkedSetOf(cleanPrimary.lowercase(Locale.ROOT))
        val out = ArrayList<String>(1 + extras.size)
        out.add(cleanPrimary)
        for (u in extras) {
            if (out.size >= MAX_ADDITIONAL_URLS) break
            if (seen.add(u.lowercase(Locale.ROOT))) {
                out.add(u)
            }
        }
        return out
    }
}

