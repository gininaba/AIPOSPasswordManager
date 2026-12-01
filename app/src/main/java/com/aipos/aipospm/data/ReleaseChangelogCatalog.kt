package com.aipos.aipospm.data

enum class ReleaseHighlightIcon {
    AUTOFILL,
    PASSKEY,
    IMPORT_BACKUP,
    SECURITY,
    DRAG_ORDER,
    UPDATES
}

data class ReleaseHighlight(
    val title: String,
    val description: String,
    val icon: ReleaseHighlightIcon
)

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
            versionName = "1.7.0-beta.3",
            minVersionCode = 12,
            headline = "Google-Style Autofill, 2FA OTP Autofill, Offline Passkeys & Settings Backup",
            highlights = listOf(
                ReleaseHighlight(
                    title = "Multi-Step & 6-Box 2FA Autofill",
                    description = "Inline keyboard chips (HeliBoard/Gboard), 45s grace window for 2-step logins (like Amazon), direct single & 6-box split TOTP autofill (like eBay), and smart save-prompt suppression.",
                    icon = ReleaseHighlightIcon.AUTOFILL
                ),
                ReleaseHighlight(
                    title = "Settings Backup & First-Launch Restore",
                    description = "Bundle app preferences inside encrypted .bin backups (v8) and restore your full vault & settings right from the first-launch Setup screen.",
                    icon = ReleaseHighlightIcon.IMPORT_BACKUP
                ),
                ReleaseHighlight(
                    title = "Swipe-to-Delete Toggle & Drag Reorder",
                    description = "Swipe-to-delete is now disabled by default to prevent accidental deletions (toggleable in Settings), and Custom Order supports long-press drag-and-drop.",
                    icon = ReleaseHighlightIcon.DRAG_ORDER
                ),
                ReleaseHighlight(
                    title = "100% Offline Android 14+ Passkeys",
                    description = "Native ES256 WebAuthn Passkey & Password Credential Provider with in-app AAGUID copy for Microsoft Entra ID—zero network or Bluetooth permissions.",
                    icon = ReleaseHighlightIcon.PASSKEY
                ),
                ReleaseHighlight(
                    title = "True Incognito Keyboard & Edge-to-Edge Fix",
                    description = "Requests IME_FLAG_NO_PERSONALIZED_LEARNING across all inputs so keyboards never learn secrets, with smooth keyboard scrolling on Android 15/16.",
                    icon = ReleaseHighlightIcon.SECURITY
                ),
                ReleaseHighlight(
                    title = "Zero-Permission Update Tools",
                    description = "Offline What's New sheet on upgrades plus 1-tap GitHub Releases, F-Droid, and Obtainium links in Settings.",
                    icon = ReleaseHighlightIcon.UPDATES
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

