package com.aipos.aipospm.data

import androidx.compose.runtime.Immutable
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Immutable
@Entity(tableName = "passwords")
data class PasswordEntry(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val title: String,
    val username: String,
    val encryptedPassword: String,
    val iv: String,
    val url: String = "",
    val notes: String = "",
    val categoryId: Int? = null,
    val isFavorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val encryptedTotpSecret: String? = null,
    val totpIv: String? = null,
    @ColumnInfo(defaultValue = "0")
    val isDeleted: Boolean = false,
    val deletedAt: Long? = null,
    @ColumnInfo(defaultValue = "0")
    val customOrder: Int = 0,
    val icon: String? = null,
    @ColumnInfo(defaultValue = "0")
    val excludeFromAudit: Boolean = false,
    @ColumnInfo(defaultValue = "")
    val encryptedNotes: String = "",
    @ColumnInfo(defaultValue = "")
    val notesIv: String = "",
    @ColumnInfo(defaultValue = "")
    val email: String = "",
    @ColumnInfo(defaultValue = "")
    val additionalUrlsJson: String = "",
    @ColumnInfo(defaultValue = "")
    val encryptedCustomFields: String = "",
    @ColumnInfo(defaultValue = "")
    val customFieldsIv: String = ""
) {
    val hasNotes: Boolean
        get() = encryptedNotes.isNotBlank() || notes.isNotBlank()

    val hasCustomFields: Boolean
        get() = encryptedCustomFields.isNotBlank() && customFieldsIv.isNotBlank()

    val displayIdentifier: String
        get() = username.ifBlank { email }

    val additionalUrls: List<String>
        get() = EntryFieldCodec.decodeAdditionalUrls(additionalUrlsJson)

    val allUrls: List<String>
        get() = EntryFieldCodec.allUrls(url, additionalUrlsJson)
}
