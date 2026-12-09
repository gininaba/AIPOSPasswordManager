package com.aipos.aipospm.data

import androidx.compose.runtime.Immutable

enum class ReleaseHighlightIcon {
    AUTOFILL,
    PASSKEY,
    IMPORT_BACKUP,
    SECURITY,
    DRAG_ORDER,
    UPDATES
}

@Immutable
data class ReleaseHighlight(
    val title: String,
    val description: String,
    val icon: ReleaseHighlightIcon
)

@Immutable
data class ReleaseNoteEntry(
    val versionName: String,
    val minVersionCode: Int,
    val headline: String,
    val highlights: List<ReleaseHighlight>
)

/**
 * 100% offline embedded changelog catalog and zero-permission external update channel links.
 */
object ReleaseChangelogCatalog {

    const val GITHUB_RELEASES_URL = "https://github.com/gininaba/AIPOSPasswordManager/releases"
    const val FDROID_URL = "https://f-droid.org/packages/com.aipos.aipospm/"
    const val OBTAINIUM_DEEPLINK_URL = "obtainium://add/https://github.com/gininaba/AIPOSPasswordManager"
    const val OBTAINIUM_FALLBACK_URL = "https://github.com/ImranR98/Obtainium"

    val RELEASES: List<ReleaseNoteEntry> = listOf(
        ReleaseNoteEntry(
            versionName = "1.7.0-beta.8",
            minVersionCode = 19,
            headline = "Encrypted Notes at Rest, Overlay Protection, 210k PBKDF2 & Local Key File Polish",
            highlights = listOf(
                ReleaseHighlight(
                    title = "Encrypted Notes at Rest (AES-256-GCM)",
                    description = "Password and API Key notes are now encrypted individually in SQLite using Android Keystore keys with automatic v7 → v8 migration and neutral list previews.",
                    icon = ReleaseHighlightIcon.SECURITY
                ),
                ReleaseHighlight(
                    title = "Local Key File Unlock Polish & Verify Tool",
                    description = "Generated key files now save as extensionless \"aipos\" with printable 512-bit UTF-8 text (no BOM or newline) plus a non-lockout \"Verify Key File\" diagnostic in Settings.",
                    icon = ReleaseHighlightIcon.SECURITY
                ),
                ReleaseHighlight(
                    title = "Overlay Protection, Zero-Plaintext Audit & 210k KDF",
                    description = "Added tapjacking/overlay window protection (Android 12+), replaced plaintext audit caching with ephemeral HMAC digests, and upgraded auth hashing to 210,000 PBKDF2 iterations.",
                    icon = ReleaseHighlightIcon.SECURITY
                ),
                ReleaseHighlight(
                    title = "Post-Import Plaintext Cleanup & Bitwarden Passkeys",
                    description = "Prompts to delete unencrypted CSV/JSON export files right after importing credentials and Bitwarden fido2Credentials passkeys.",
                    icon = ReleaseHighlightIcon.IMPORT_BACKUP
                ),
                ReleaseHighlight(
                    title = "Posteo 6-Box 2FA, Amazon DE Step 2 & Material 3",
                    description = "Includes 6-box split TOTP autofill, 45s 2-step login continuity, Material 3 / Material You theme controls, smooth drag reorder, and 2.8 MB R8 optimization.",
                    icon = ReleaseHighlightIcon.AUTOFILL
                )
            )
        ),
        ReleaseNoteEntry(
            versionName = "1.6.1",
            minVersionCode = 11,
            headline = "1-Tap Inline Password Generation & Platform Hardening",
            highlights = listOf(
                ReleaseHighlight(
                    title = "Instant In-Form Password Generator",
                    description = "Generate and re-roll strong random passwords directly inside Add/Edit Password forms.",
                    icon = ReleaseHighlightIcon.SECURITY
                ),
                ReleaseHighlight(
                    title = "Prefix-Agnostic Recovery & CameraX Fix",
                    description = "Flexible recovery key verification, detail category badges, and CameraX QR stride compatibility.",
                    icon = ReleaseHighlightIcon.IMPORT_BACKUP
                )
            )
        ),
        ReleaseNoteEntry(
            versionName = "1.6.0",
            minVersionCode = 10,
            headline = "Fast-Path Vault Startup, Presets & Custom Icons",
            highlights = listOf(
                ReleaseHighlight(
                    title = "Instant Vault Rendering & Folder Presets",
                    description = "Sub-15ms vault unlocking with session decryption caching, curated folder presets, and custom entry icons.",
                    icon = ReleaseHighlightIcon.DRAG_ORDER
                )
            )
        )
    )

    fun latestRelease(): ReleaseNoteEntry = RELEASES.first()

    fun historicalReleases(): List<ReleaseNoteEntry> = RELEASES.drop(1)
}

