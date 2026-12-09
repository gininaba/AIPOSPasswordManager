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
            versionName = "1.7.0-beta.7",
            minVersionCode = 18,
            headline = "Local Key File Unlock, Bitwarden Passkey Import & Split-OTP / 2-Step Autofill Fixes",
            highlights = listOf(
                ReleaseHighlight(
                    title = "Local Key File Unlock (Zero Keyboard Typing)",
                    description = "Unlock your vault, Autofill, and Passkey sheets using a generated 512-bit .key file or any existing local file (e.g. KeePassDX .keyx) via Android's document picker—immune to keyloggers with zero extra permissions.",
                    icon = ReleaseHighlightIcon.SECURITY
                ),
                ReleaseHighlight(
                    title = "Bitwarden JSON Passkey (fido2Credentials) Import",
                    description = "Unencrypted Bitwarden JSON exports now automatically import FIDO2/WebAuthn ECDSA P-256 passkeys alongside passwords, TOTP secrets, folders, and secure notes—with automatic duplicate skipping.",
                    icon = ReleaseHighlightIcon.PASSKEY
                ),
                ReleaseHighlight(
                    title = "Posteo 6-Box 2FA & Amazon DE Step-2 Autofill Fixes",
                    description = "Fixed 6-box numeric split TOTP filling (e.g. Posteo \"Einmal-Passwort\"), kept the 45s 2-step grace cache intact across Android service unbinds, and filtered hidden inputs & \"Passwort einblenden\" checkboxes so Step 2 cleanly shows \"Password • <Site>\".",
                    icon = ReleaseHighlightIcon.AUTOFILL
                ),
                ReleaseHighlight(
                    title = "Material 3 Overhaul & 2.8 MB R8 Build",
                    description = "Full Material 3 / Material You redesign with System / Light / Dark + Dynamic Color settings, high-FPS large-vault scrolling, smooth drag reorder, and R8 + ART Baseline Profiles.",
                    icon = ReleaseHighlightIcon.UPDATES
                ),
                ReleaseHighlight(
                    title = "Settings Backup & First-Launch Restore",
                    description = "Bundle app preferences (including Theme & Dynamic Color) inside encrypted .bin backups (v8) and restore your full vault right from the first-launch Setup screen.",
                    icon = ReleaseHighlightIcon.IMPORT_BACKUP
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

