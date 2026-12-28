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
    const val GITHUB_SPONSORS_URL = "https://github.com/sponsors/gininaba"
    const val BUY_ME_A_COFFEE_URL = "https://buymeacoffee.com/gininaba2"

    val RELEASES: List<ReleaseNoteEntry> = listOf(
        ReleaseNoteEntry(
            versionName = "1.9.0-beta.1",
            minVersionCode = 28,
            headline = "v1.9.0-beta.1 — Encrypted Custom Fields, Multiple Websites, Separate Email, Preset App Icon Colors, Monochrome Icon Fix & Default Landing Tab",
            highlights = listOf(
                ReleaseHighlight(
                    title = "Separate Username & Email, Multiple Websites & Custom Fields (#35)",
                    description = "Store separate Username and Email fields (with smart Autofill field routing), up to 20 Website URLs per entry (all matched by Autofill & launchable with the 45s grace window), and up to 50 AES-256-GCM encrypted Custom Fields (Text, Hidden, Date with calendar picker, Phone) on both Passwords and API Keys.",
                    icon = ReleaseHighlightIcon.SECURITY
                ),
                ReleaseHighlight(
                    title = "Full Round-Trip Portability for Custom Fields & Multiple URLs (#35)",
                    description = "All new fields round-trip losslessly across encrypted .bin backups, KeePass .kdbx import/export (inner-encrypted Hidden fields & KP2A_URL_*), Bitwarden JSON, AliasVault (.avux/CXF), Bitwarden CSV, and Printable PDF Emergency Sheets.",
                    icon = ReleaseHighlightIcon.IMPORT_BACKUP
                ),
                ReleaseHighlight(
                    title = "Adaptive Monochrome Icon Fix & 8 Preset App Icon Colors (#43, #41)",
                    description = "Replaced the launcher icon with pure-vector artwork and a clean transparent Material You monochrome layer (fixing solid-block themed icons), plus 8 selectable preset icon colors in Settings → Appearance including Rose Pink and Obsidian Dark Pink.",
                    icon = ReleaseHighlightIcon.DRAG_ORDER
                ),
                ReleaseHighlight(
                    title = "Configurable Default Tab After Unlock (#16)",
                    description = "Choose whether AIPOS opens straight to Home, Passwords, or API Keys after unlocking via Settings → Appearance (backed up with your encrypted app settings).",
                    icon = ReleaseHighlightIcon.UPDATES
                )
            )
        ),
        ReleaseNoteEntry(
            versionName = "1.8.0",
            minVersionCode = 27,
            headline = "v1.8.0 Stable — KeePass (.kdbx) Import & Export, CSV Export, AliasVault, Printable PDF Backup, Passphrase Generator & Autofill Hardening",
            highlights = listOf(
                ReleaseHighlight(
                    title = "Portable Encrypted KeePass (.kdbx) & CSV Vault Export (#42)",
                    description = "Export your vault directly to a standard KDBX 4.0 (Argon2id) database with zero plaintext written to disk—or to an owner-verified RFC 4180 Bitwarden-compatible CSV with explicit plaintext warnings and cleanup reminders.",
                    icon = ReleaseHighlightIcon.IMPORT_BACKUP
                ),
                ReleaseHighlight(
                    title = "Direct Encrypted KeePass (.kdbx) & AliasVault Import (#30, #34)",
                    description = "Import encrypted KeePass 3.1 / 4.x databases (Master Password and/or Key File, with upfront KDF DoS guards) and AliasVault (.avux credentials & EC P-256 passkeys, CXF JSON, CSV) 100% offline.",
                    icon = ReleaseHighlightIcon.IMPORT_BACKUP
                ),
                ReleaseHighlight(
                    title = "Printable PDF Emergency Backup Sheet (#31)",
                    description = "Generate paginated A4 emergency recovery PDFs offline (with optional scannable 2FA QR codes) using Android's built-in PdfDocument, gated by owner re-authentication.",
                    icon = ReleaseHighlightIcon.IMPORT_BACKUP
                ),
                ReleaseHighlight(
                    title = "Advanced Password & EFF Passphrase Generator (#27, #36)",
                    description = "Generate passwords up to 100 chars or 3–26 word passphrases using the bundled offline EFF wordlist, with exclusions, separators/grouping (including None), live manual editing with dictionary checks, and persisted preferences.",
                    icon = ReleaseHighlightIcon.SECURITY
                ),
                ReleaseHighlight(
                    title = "Full-Screen Encrypted Notes & Direct Edit (#28)",
                    description = "Expand or directly edit AES-256-GCM encrypted notes full-screen right from Detail views ([Edit] [Expand] [Copy]) with themed edge-to-edge bars, monospace mode, incognito keyboard, and 30s auto-clear Copy.",
                    icon = ReleaseHighlightIcon.SECURITY
                ),
                ReleaseHighlight(
                    title = "45s Vault-Link Autofill, Native App Phishing Guard & SPA Fixes (#21, #40)",
                    description = "Opening a saved website from Password Details seeds a 45-second trusted-browser Autofill grace window; unlinked native apps require explicit Verify Native App confirmation; and single-page 2-step logins (including GeckoView/WebLibre) cleanly isolate Step 1 & Step 2.",
                    icon = ReleaseHighlightIcon.AUTOFILL
                )
            )
        ),
        ReleaseNoteEntry(
            versionName = "1.8.0-rc.3",
            minVersionCode = 26,
            headline = "v1.8.0-rc.3 — Release Candidate 3: Portable Encrypted KeePass (.kdbx) & Standard CSV Vault Export (#42)",
            highlights = listOf(
                ReleaseHighlight(
                    title = "Encrypted KeePass Database Export (.kdbx) (#42)",
                    description = "Export your vault directly to a standard KDBX 4.0 (Argon2id) database with zero plaintext written to disk—preserving nested categories, notes, URLs, 2FA TOTP secrets, and optional API Keys for KeePassDX, KeePassXC, Bitwarden, and Proton Pass.",
                    icon = ReleaseHighlightIcon.IMPORT_BACKUP
                ),
                ReleaseHighlight(
                    title = "Standard Unencrypted CSV Export (.csv) (#42)",
                    description = "Export an RFC 4180 Bitwarden-compatible CSV (directly importable by Bitwarden, KeePass, 1Password, Proton Pass, browsers & AIPOS), gated by owner re-authentication, explicit plaintext warnings, and post-export cleanup reminders.",
                    icon = ReleaseHighlightIcon.IMPORT_BACKUP
                )
            )
        ),
        ReleaseNoteEntry(
            versionName = "1.8.0-rc.2",
            minVersionCode = 25,
            headline = "v1.8.0-rc.2 — Release Candidate 2: GeckoView / WebLibre Hidden Step-1 Password Autofill Fix (#21)",
            highlights = listOf(
                ReleaseHighlight(
                    title = "GeckoView / WebLibre Hidden Password Fix (#21)",
                    description = "Detects Mozilla GeckoView's full-viewport defaultDimensions fallback on display:none password inputs (such as buymeacoffee.com/login Step 1) so Step 1 fills only Email, letting Step 2 cleanly offer \"Password • <Site>\" in 1 tap when the password box appears.",
                    icon = ReleaseHighlightIcon.AUTOFILL
                )
            )
        ),
        ReleaseNoteEntry(
            versionName = "1.8.0-rc.1",
            minVersionCode = 24,
            headline = "v1.8.0-rc.1 — Release Candidate 1: 45s Vault-Link Autofill Grace Window, SPA Step-2 Hardening & Clean Global Screen Privacy",
            highlights = listOf(
                ReleaseHighlight(
                    title = "45s Autofill Grace Window for Links Opened from AIPOS (#40)",
                    description = "Opening a saved http(s) website link from Password Details seeds a 45-second domain-scoped Autofill grace window (strictly restricted to verified browsers and cleared on screen-off or lock) so you can autofill in 1 tap without unlocking twice.",
                    icon = ReleaseHighlightIcon.AUTOFILL
                ),
                ReleaseHighlight(
                    title = "SPA Step-2 Autofill Dataset Isolation (#21)",
                    description = "On single-page 2-step logins (such as buymeacoffee.com/login) where the email field stays visible above the newly revealed password input, Step 2 cleanly targets only the password field without re-triggering email input events.",
                    icon = ReleaseHighlightIcon.AUTOFILL
                ),
                ReleaseHighlight(
                    title = "Clean Global Screen Privacy & Read-Only Lock Screen (#37)",
                    description = "Simplified Screen Privacy back to a single global switch in Settings → Security (ON by default) and removed the Lock Screen chip so the Lock Screen stays uncluttered and strictly unmodifiable while locked.",
                    icon = ReleaseHighlightIcon.SECURITY
                )
            )
        ),
        ReleaseNoteEntry(
            versionName = "1.8.0-beta.2",
            minVersionCode = 23,
            headline = "v1.8.0-beta.2 — Direct KeePass .kdbx Import, AliasVault Import, Printable PDF Backup, App Trust Guard & UI Polish",
            highlights = listOf(
                ReleaseHighlight(
                    title = "Direct Encrypted KeePass (.kdbx) Import (#30)",
                    description = "Import KDBX 3.1 and 4.x vaults offline using your KeePass password and/or key file—eliminating intermediate plaintext CSV files on flash storage, with Recycle Bin skipping and strict upfront KDF memory/iteration DoS caps.",
                    icon = ReleaseHighlightIcon.IMPORT_BACKUP
                ),
                ReleaseHighlight(
                    title = "AliasVault Credentials & Passkeys Import (#34)",
                    description = "Import AliasVault .avux archives (including folders, TOTP codes, and EC P-256 passkeys), FIDO CXF JSON, and AliasVault CSV exports 100% offline with zero extra permissions.",
                    icon = ReleaseHighlightIcon.PASSKEY
                ),
                ReleaseHighlight(
                    title = "Printable PDF Emergency Backup Sheet (#31)",
                    description = "Generate a crisp, paginated A4 emergency paper backup (with optional scannable 2FA QR codes) using Android's built-in PdfDocument—gated by identity re-verification and explicit plaintext safety reminders.",
                    icon = ReleaseHighlightIcon.IMPORT_BACKUP
                ),
                ReleaseHighlight(
                    title = "Native App Autofill Phishing Guard",
                    description = "Only verified browser domains, androidapp:// URLs, and explicitly linked native apps receive automatic 1-tap inline chips; unlinked native apps require reviewing the exact package name (Trust & Link or Fill Once) and can be managed in Settings.",
                    icon = ReleaseHighlightIcon.AUTOFILL
                ),
                ReleaseHighlight(
                    title = "Generator, Notes & Lock Screen Polish (#28, #36, #37)",
                    description = "\"Generate Password\" opens the full generator directly, passphrases scale up to 26 words with persisted non-secret settings, Notes aligns Copy on the far right with themed edge-to-edge full-screen system bars, and the Lock Screen adds a one-way \"Screen Privacy Off • Enable\" shield.",
                    icon = ReleaseHighlightIcon.SECURITY
                )
            )
        ),
        ReleaseNoteEntry(
            versionName = "1.8.0-beta.1",
            minVersionCode = 22,
            headline = "v1.8.0-beta.1 — Passphrase Generator, Full-Screen Encrypted Notes, Lock Screen Privacy & SPA Autofill Fix",
            highlights = listOf(
                ReleaseHighlight(
                    title = "Advanced Password & Passphrase Generator (#27)",
                    description = "Generate passwords up to 100 characters or offline EFF-wordlist passphrases (7,776 words), exclude specific/ambiguous characters, choose custom/preset separators & grouping (including None), edit generated passwords/passphrases live with wordlist checks, and view bit-level entropy.",
                    icon = ReleaseHighlightIcon.SECURITY
                ),
                ReleaseHighlight(
                    title = "Full-Screen Encrypted Notes & Direct Edit (#28)",
                    description = "Expand notes full-screen with selectable text, monospace mode, incognito keyboard, and a direct Edit (pencil) button right on the Notes card header in Detail screens so edits save in place without losing your scroll position.",
                    icon = ReleaseHighlightIcon.DRAG_ORDER
                ),
                ReleaseHighlight(
                    title = "Granular Lock Screen Privacy Control (#29)",
                    description = "When Screen Privacy is switched off in Settings, a new \"Always Protect Lock Screen\" sub-toggle (on by default) keeps lock, setup, and unlock screens protected from screenshots and Recent Apps previews unless explicitly turned off.",
                    icon = ReleaseHighlightIcon.SECURITY
                ),
                ReleaseHighlight(
                    title = "Autofill SPA & Contacts/URL Input Fixes (#21)",
                    description = "Ignores CSS/Tailwind-collapsed password inputs during Step 1 on single-page logins (such as Buy Me a Coffee) so Step 2 cleanly offers \"Password • <Site>\", and fixes an Android InputType bitmask collision that falsely treated Website/URL and Date fields (such as in AOSP Contacts) as passwords.",
                    icon = ReleaseHighlightIcon.AUTOFILL
                )
            )
        ),
        ReleaseNoteEntry(
            versionName = "1.7.0",
            minVersionCode = 21,
            headline = "v1.7.0 Stable — Material 3 Overhaul, Encrypted Notes, Local Key File, Offline Passkeys & Autofill Polish",
            highlights = listOf(
                ReleaseHighlight(
                    title = "1-Tap Vault Lock, Theme-Matched Splash & Recent Apps",
                    description = "Lock your vault instantly from the Home top bar (#24), get a theme-matched Recent Apps privacy card and startup splash (pure black + white logo in Dark mode #25, crisp white + black logo in Light mode #26), plus a Settings toggle to disable the startup splash animation.",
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
                    title = "Autofill Update Prompts, Save Exceptions & 6-Box 2FA Polish",
                    description = "Prompts to update changed PINs/passwords on new-PIN screens (with Biometric, Master Password, or Key File confirmation), adds per-site Save Prompt Exceptions, per-box 2FA digit filling, and reliable \"Password • <Site>\" Step-2 chips.",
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

