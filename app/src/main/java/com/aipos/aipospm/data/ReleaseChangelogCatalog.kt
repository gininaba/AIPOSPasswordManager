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
            versionName = "1.7.0-beta.6",
            minVersionCode = 17,
            headline = "Autofill Polish (Amazon DE, Save Prompt & 2FA) & Smooth Drag Reorder",
            highlights = listOf(
                ReleaseHighlight(
                    title = "Smarter 2-Step Autofill & Save Prompt Suppression",
                    description = "Detects visible type=\"text\" passwords (e.g. Amazon DE \"Passwort einblenden\"), labels Step 2 chips \"Password • <Site>\", fixes androidapp:// exact matching for localized apps, and stops redundant Save prompts on already-saved PINs & logins.",
                    icon = ReleaseHighlightIcon.AUTOFILL
                ),
                ReleaseHighlight(
                    title = "Buttery-Smooth Long-Press Drag Reorder",
                    description = "Eliminated the top-item scroll jump when dragging the first entry down and pinned dragged cards directly to finger level during edge auto-scrolling.",
                    icon = ReleaseHighlightIcon.DRAG_ORDER
                ),
                ReleaseHighlight(
                    title = "Material 3 Overhaul & 2.8 MB R8 Build",
                    description = "Full Material 3 / Material You redesign with System / Light / Dark + Dynamic Color settings, high-FPS large-vault scrolling, and R8 + ART Baseline Profiles (16 MB → 2.8 MB).",
                    icon = ReleaseHighlightIcon.UPDATES
                ),
                ReleaseHighlight(
                    title = "Credential & Lockout Security Hardening",
                    description = "Persisted exponential brute-force lockout across app restarts, strict caller & WebAuthn rpId verification in CredentialManager, and tightened external-activity Auto-Lock.",
                    icon = ReleaseHighlightIcon.SECURITY
                ),
                ReleaseHighlight(
                    title = "Settings Backup & First-Launch Restore",
                    description = "Bundle app preferences (including Theme & Dynamic Color) inside encrypted .bin backups (v8) and restore your full vault right from the first-launch Setup screen.",
                    icon = ReleaseHighlightIcon.IMPORT_BACKUP
                ),
                ReleaseHighlight(
                    title = "100% Offline Android 14+ Passkeys",
                    description = "Native ES256 WebAuthn Passkey & Password Credential Provider with in-app AAGUID copy for Microsoft Entra ID—zero network or Bluetooth permissions.",
                    icon = ReleaseHighlightIcon.PASSKEY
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

