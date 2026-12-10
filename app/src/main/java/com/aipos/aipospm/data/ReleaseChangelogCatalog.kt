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
            versionName = "1.7.0-rc.1",
            minVersionCode = 20,
            headline = "v1.7.0 Release Candidate — Encrypted Notes, Local Key File, Save Exceptions, Manual Lock & Material 3",
            highlights = listOf(
                ReleaseHighlight(
                    title = "1-Tap Vault Lock & True-Black Recent Apps",
                    description = "Lock your vault instantly from the Home top bar (#24), and get a clean true-black (#000000) privacy card in Android's Recent Apps switcher (#25) paired with Android 12+ overlay protection.",
                    icon = ReleaseHighlightIcon.SECURITY
                ),
                ReleaseHighlight(
                    title = "Encrypted Notes at Rest & 210k PBKDF2 Hardening",
                    description = "Password and API Key notes are encrypted individually with AES-256-GCM (Room v8), vault audits use a zero-plaintext ephemeral HMAC cache, and auth hashing uses 210,000 PBKDF2 iterations.",
                    icon = ReleaseHighlightIcon.SECURITY
                ),
                ReleaseHighlight(
                    title = "Local Key File Unlock & Verify Diagnostics",
                    description = "Unlock without keyboard typing via an extensionless 512-bit printable UTF-8 \"aipos\" key file or existing local file (e.g. KeePassDX .keyx), with a non-lockout Verify Key File tool in Settings.",
                    icon = ReleaseHighlightIcon.SECURITY
                ),
                ReleaseHighlight(
                    title = "Autofill Save Exceptions, 2-Step & 6-Box 2FA Polish",
                    description = "Exclude specific sites/apps from Save prompts (managed in Settings & backed up in v8 backups), never prompt inside AIPOS itself, and enjoy reliable \"Password • <Site>\" Step-2 chips and 6-box split TOTP autofill.",
                    icon = ReleaseHighlightIcon.AUTOFILL
                ),
                ReleaseHighlight(
                    title = "\"Use Master Password\" Backup Export & Smooth Transitions",
                    description = "Verify your Master Password once to encrypt backups faster, import Bitwarden JSON passkeys with post-import cleanup prompts, and enjoy flicker-free Material 3 transitions and What's New scrolling.",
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

