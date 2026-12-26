<div align="center">

  <a href="https://github.com/gininaba/AIPOSPasswordManager">
    <picture>
      <source media="(prefers-color-scheme: dark)" srcset="assets/logo-dark.png">
      <source media="(prefers-color-scheme: light)" srcset="assets/logo-light.png">
      <img src="assets/logo.png" alt="AIPOS Password Manager Logo" width="130" height="130">
    </picture>
  </a>

  <h1>AIPOS Password Manager</h1>

  <p>
    <a href="https://f-droid.org/packages/com.aipos.aipospm/"><img src="https://img.shields.io/badge/F--Droid-Verified%20%26%20Compliant-3DDC84?style=for-the-badge&logo=f-droid&logoColor=white" alt="F-Droid Verified" /></a>
    &nbsp;
    <a href="https://developer.android.com/training/articles/keystore"><img src="https://img.shields.io/badge/Security-Android%20Keystore%20(AES--256--GCM)-blue?style=for-the-badge&logo=android&logoColor=white" alt="Keystore Security" /></a>
  </p>

  <p>
    <strong>A premium, fully offline, and zero-knowledge Android password manager built with Material You, hardware-backed Android Keystore cryptography, and native system-wide Autofill.</strong>
  </p>

  <p>
    <a href="#features">Features</a> •
    <a href="#app-showcase">Showcase</a> •
    <a href="#architecture">Architecture</a> •
    <a href="#security-specifications">Security Specs</a> •
    <a href="docs/USER_GUIDE.md">User Guide</a> •
    <a href="docs/DEVELOPER_GUIDE.md">Developer Guide</a> •
    <a href="#getting-started">Installation</a> •
    <a href="#support">Support</a> •
    <a href="#license">License</a>
  </p>

  <p>
    <a href="https://kotlinlang.org"><img src="https://img.shields.io/badge/Kotlin-2.2-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin Version" /></a>
    <a href="https://developer.android.com"><img src="https://img.shields.io/badge/Android-SDK%2036%2F37-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android SDK" /></a>
    <a href="https://github.com/gininaba/AIPOSPasswordManager/releases/tag/v1.7.0"><img src="https://img.shields.io/badge/Stable-v1.7.0-blue?style=flat-square" alt="Latest Stable Release" /></a>
    <a href="https://f-droid.org/packages/com.aipos.aipospm/"><img src="https://img.shields.io/f-droid/v/com.aipos.aipospm?style=flat-square&logo=f-droid&logoColor=white" alt="F-Droid" /></a>
    <a href="https://github.com/gininaba/AIPOSPasswordManager"><img src="https://img.shields.io/badge/Network-100%25%20Offline-success?style=flat-square" alt="100% Offline" /></a>
    <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache%202.0-orange?style=flat-square" alt="License" /></a>
    <a href="https://github.com/sponsors/gininaba"><img src="https://img.shields.io/badge/Sponsor-GitHub%20Sponsors-EA4AAA?style=flat-square&logo=github-sponsors&logoColor=white" alt="GitHub Sponsors" /></a>
    <a href="https://buymeacoffee.com/gininaba2"><img src="https://img.shields.io/badge/Buy%20Me%20a%20Coffee-Donate-FFDD00?style=flat-square&logo=buy-me-a-coffee&logoColor=black" alt="Buy Me A Coffee" /></a>
  </p>

</div>

---

<div id="app-showcase" align="center">
  <img src="assets/screenshots/home.jpg" width="23%" alt="Vault Health Dashboard" />
  &nbsp;
  <img src="assets/screenshots/passwords.jpg" width="23%" alt="Passwords Vault" />
  &nbsp;
  <img src="assets/screenshots/details.jpg" width="23%" alt="Password Details & 2FA TOTP" />
  &nbsp;
  <img src="assets/screenshots/settings.jpg" width="23%" alt="Appearance, Security & Settings" />
</div>

---

## Features

* **Portable KeePass `.kdbx` & CSV Export, Direct `.kdbx` & AliasVault Import, Printable PDF Backup, 45s Vault-Link Autofill, App Phishing Guard & Passphrase Generator (`v1.8.0-rc.3` Preview)**:
  * **Portable Encrypted KeePass `.kdbx` & Standard CSV Export**: Export your vault directly to a standard **KDBX 4.0 (Argon2id)** encrypted database (zero plaintext written to flash storage, nested category groups, encrypted passwords & `otpauth://` TOTP secrets, optional `API Keys` group—directly importable by KeePassDX, KeePassXC, Bitwarden, Proton Pass & AIPOS) or an RFC 4180 **Bitwarden-compatible CSV** (gated by Master Password / Biometrics / Local Key File re-auth, explicit plaintext warnings, and post-export deletion reminders).
  * **Direct Encrypted KeePass `.kdbx` Import**: Import KeePass **KDBX 3.1 / 4.0 / 4.1** vaults directly with Master Password and/or optional Key File (`.keyx` / `.key`) via pure-Kotlin **`app.keemobile:kotpass`** (MIT, zero JNI binaries, zero network/storage permissions)—with upfront KDF DoS caps, an XXE-free key-file parser, Recycle Bin skipping, and zero plaintext `.csv` leftovers.
  * **AliasVault Credentials & Passkeys Import**: 100% offline import for AliasVault **`.avux`** archives (credentials, TOTP, hierarchical folders, custom fields, and EC P-256 WebAuthn passkeys), **FIDO CXF `.json`**, and **AliasVault `.csv`** files.
  * **Printable PDF Emergency Backup**: Generate paginated A4 emergency recovery sheets (Passwords, API Keys, Passkey metadata inventory, Notes, 2FA Secrets, and scannable vector 2FA QR codes) offline using Android's built-in `PdfDocument` (**zero new dependencies**), gated by Master Password / Biometrics / Local Key File verification and plaintext warnings.
  * **45-Second Vault-Link Autofill Grace Window & Native App Phishing Guard**: Opening a saved `http(s)` Website URL from inside the unlocked vault seeds a 45-second domain-scoped grace window (restricted strictly to verified browsers and wiped on screen-off or lock) so you can autofill in 1 tap without unlocking twice; automatic 1-tap inline credential chips are restricted to Verified Matches (`webDomain`, `androidapp://`, or explicitly linked native apps), prompting **Trust & Link App** / **Fill Once** for heuristic native app matches—manageable in **Settings → Security → Trusted Autofill Apps** and included in encrypted v8 backups.
  * **Advanced Password & Passphrase Generator**: Generate passwords up to **100 characters** or memorable **Passphrases** (`3`–`26` words) powered by the bundled 100% offline **EFF Large Wordlist** (`7,776` words, CC-BY-3.0), exclude specific or ambiguous (`O0oIl1|`) characters, configure separators & grouping (including **`None`**), edit generated passwords/passphrases live (up to `512` chars) with **word-by-word offline dictionary checks** and bit-level entropy, persist non-secret generator settings across restarts, and launch directly from Add/Edit Password.
  * **Full-Screen Encrypted Notes & Direct Edit**: Expand or directly edit AES-256-GCM encrypted notes full-screen right from the **Notes** card header (`[Edit] [Expand] [Copy]`) in Password & API Key Detail views (saving in place without losing scroll position) or from Add/Edit forms, complete with themed edge-to-edge system bars, monospace mode, incognito keyboard, `FLAG_SECURE` inheritance, and 30s auto-clear Copy.
  * **Clean Global Screen Privacy & SPA / GeckoView Step-2 Autofill Hardening**: Keeps **Screen Privacy (`FLAG_SECURE`)** as one simple global switch in **Settings → Security** (`ON` by default everywhere) with a clean, read-only Lock Screen, detects GeckoView's full-viewport `defaultDimensions` fallback on `display:none` Step-1 password inputs (e.g., `buymeacoffee.com/login` in WebLibre), and isolates SPA Step-2 password datasets so filling `#password` on 2-step logins never disturbs an already-populated `#user_email` input.
* **Material 3 Overhaul, Security Hardening, Local Key File Unlock, Google-Style Autofill & Offline Passkeys (v1.7.0 Stable)**:
  * **Encrypted Notes at Rest, 1-Tap Lock & Theme-Matched Privacy Splash/Recents**: Password and API Key notes are encrypted individually with AES-256-GCM (Room schema v8, automatic migration from legacy plaintext notes, neutral `"Encrypted note"` list previews), paired with a **1-tap manual Lock button** in the Home top bar, a **theme-matched Recent Apps privacy card & startup splash screen** (true-black `#000000` + white logo in Dark mode, crisp `#FFFFFF` + black logo in Light mode, plus a Settings toggle to disable the startup splash animation), **overlay/tapjacking protection** (`HIDE_OVERLAY_WINDOWS` on Android 12+ & `filterTouchesWhenObscured`), a **zero-plaintext ephemeral HMAC audit cache**, **210,000-iteration PBKDF2** auth hashing (transparently upgrading legacy 120k verifiers), and **post-import plaintext cleanup prompts**.
  * **Local Key File Unlock (Zero Keyboard Typing)**: Unlock your vault, Autofill sheets, and Passkey prompts by selecting a generated 512-bit printable UTF-8 extensionless `aipos` file (86 URL-safe Base64 chars, no BOM/newline, optional reveal/copy backup card) or any existing local file (e.g., KeePassDX `.keyx`) via Android's document picker—hashed as exact raw bytes with a non-lockout **Verify Key File** diagnostic tool in Settings, Master Password / Recovery Key fallback for a lost key file on-device, and Encrypted Backups for device migration.
  * **Material 3 & Material You UI Overhaul**: Full Material 3 tonal surface hierarchy across every screen, smooth flicker-free shared-axis navigation transitions, Appearance controls in Settings (**System / Light / Dark** segmented toggle + **Dynamic Color** wallpaper accents on Android 12+), grouped Settings sections, WCAG-AA semantic & category badges, adaptive tablet/foldable centered layouts, and system reduced-motion support.
  * **High-FPS Large Vault Scrolling & 2.8 MB R8 Build**: Single-pass `LazyColumn` card rendering, lazy icon registry loading, and R8 optimization + resource shrinking + ART Baseline Profiles (shrinking the release APK from ~16 MB to **2.8 MB** while keeping readable FOSS stack traces and full backup schema compatibility).
  * **Google Password Manager-Style Autofill, 2-Step Logins, 6-Box 2FA & Save Exceptions**: Android 11+ keyboard inline suggestion chips (`Gboard`, `Samsung Keyboard`, `SwiftKey`, `HeliBoard`, etc.) with 1-tap biometric/key-file fill, a 45-second domain-scoped session grace cache for seamless 2-step logins (e.g., `amazon.de` with clear **`Password • <Site>`** Step 2 chips), direct single & 6-box split numeric 2FA/TOTP autofill (e.g., `ebay.de`, `paypal.de`, `posteo.de`) plus 60-second TOTP clipboard auto-clear with window rollover, self-package exclusion, per-site/per-app **Save Prompt Exceptions** (in the Save sheet & Settings), Material 3 bottom-sheet vault picker, inline **Suggest strong password**, and **WebLibre** (`eu.weblibre.gecko`) support.
  * **Encrypted App Settings Backup (v8), "Use Master Password" Export & First-Launch Restore**: Bundle app preferences (auto-lock timeout, screen privacy, biometric preference, theme & dynamic color, sort orders, swipe-to-delete, autofill save prompts & exceptions) inside encrypted `.bin` backups—with an optional single-entry verified **"Use Master Password"** export mode—and restore your entire vault and settings directly from the first-launch Setup screen.
  * **Swipe-to-Delete Safety Toggle & Drag-and-Drop Reordering**: Swipe-left-to-delete is disabled by default to prevent accidental deletions (re-enable anytime in Settings), and **Custom Order** now supports smooth long-press drag-and-drop alongside Up/Down arrows.
  * **Zero-Permission Update Tools & Offline "What's New"**: Automatic one-time post-unlock **What's New** sheet on upgrades plus 1-tap **GitHub Releases**, **F-Droid**, and **Obtainium** (`obtainium://add/...`) update links in Settings—keeping AIPOS 100% air-gapped with zero network permissions.
  * **100% Offline Android 14+ Passkey & Password Provider**: System-wide WebAuthn / FIDO2 ES256 (P-256) Passkey provider (AAGUID: `6169706f-732d-706d-4a10-8f3c52e79b01`) and unified `CredentialManager` Password provider—requiring **zero `INTERNET` or `BLUETOOTH` permissions**, complete with Passkey vault management, 1-tap AAGUID copy for Microsoft Entra ID / enterprise allowlisting, Trash recovery, and encrypted Backup export/import.
  * **True Incognito Keyboard & Edge-to-Edge IME Insets**: Requests `EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING` across every text input (plus explicit `KeyboardType.Password` and disabled autocorrect on secret fields) so keyboards like HeliBoard and AOSP Keyboard never learn or suggest vault secrets, and smoothly scrolls all forms and login screens above the soft keyboard.
  * **Universal Bitwarden JSON (Passwords & Passkeys) & Multi-Language CSV Migration**: Direct import of Bitwarden unencrypted `.json` exports (Logins, FIDO2/WebAuthn Passkeys via `fido2Credentials`, Secure Notes, Folders, TOTP, Favorites) alongside UTF-8 BOM-hardened multi-language CSV imports (English, Russian, German, French, Spanish) with automatic passkey deduplication and clear encrypted-export guidance.
  * **Flexible Notes, PINs & Smart Security Audits**: Username and Password fields are now optional (only Title is required) for backup codes and secure notes; blank passwords and non-weak 4–5 digit PINs are no longer falsely flagged as Compromised, with a per-entry **"Ignore security warnings"** toggle.
  * **Security & Stability Hardening**: 210,000-iteration PBKDF2 backups, persisted brute-force master-password lockout backoff across app restarts, strict CredentialManager caller & WebAuthn `rpId` re-verification, `BIOMETRIC_STRONG` enforcement, tightened monotonic auto-lock timing, and zero plaintext secrets in saved instance state.
* **1-Tap Inline Password Generator & Quality-of-Life (v1.6.1)**:
  * **Instant In-Form Password Generation**: Tap "Generate" directly inside the Add/Edit Password screen to instantly generate a secure, random password in the textfield with automatic unmasking and tactile feedback.
  * **Frictionless Rapid Re-Roll**: Tap "Generate" repeatedly to re-roll new passwords immediately without leaving the form.
  * **Discrete Tuning Options**: Dedicated options button (`Tune`) opens the full password generator modal to customize length, character sets (symbols, numbers, uppercase), and entropy strength.
  * **Redesigned Password Generator Screen**: Features a prominent full-width "Use This Password" primary button with direct state return to credential forms.
  * **Prefix-Agnostic Emergency Recovery Key**: Master password recovery supports input with or without the `AIPOS-` prefix, case-insensitively, with automated hyphen and whitespace normalization.
  * **Credential Detail Category Badges**: Live category folder badges displayed directly on both Password and API Key detail views.
  * **Android 14+ Security Hardening**: Broadcast receivers registered with explicit `RECEIVER_NOT_EXPORTED` flags for strict inter-app isolation.
  * **CameraX Row Stride Fix**: Robust byte extraction in 2FA QR code scanner handles non-standard camera sensor row paddings.
* **Instant Vault Startup & Zero-Plaintext Audit Cache**:
  * **Decoupled Fast-Path Pipeline**: Separates the initial password list flow from asynchronous cryptographic audits. Large vaults (200+ passwords) render in less than 15 milliseconds upon unlocking.
  * **Ephemeral HMAC Audit Cache (`SessionAuditCache`)**: Thread-safe in-memory audit cache keyed under a random 256-bit per-session HMAC-SHA256 key eliminates repeated Keystore round-trips without retaining plaintext passwords in RAM, and is immediately wiped and rotated on `onStop()` or lock.
* **Category Folder Presets & Smart 1-Tap Suggestions**:
  * **Out-of-the-Box Presets**: Automatically provisions curated folder presets for Passwords (Email & Accounts, Social Media, Financial & Banking, Work & Productivity, Entertainment & Media, Shopping & E-Commerce, Developer & Cloud) and API Keys (AI & Chatbots, Coding & Developer, Cloud Infrastructure, Payment Gateways, Communication & SMS, Analytics & Monitoring) so vaults never start with an empty category list.
  * **Preset Restoration Tool**: Dedicated "Load Presets" action in Category Manager restores missing defaults on demand without altering existing custom categories.
  * **Smart 1-Tap Category Suggestions**: Heuristic engine analyzes titles, service names, and URLs offline (e.g. "Google" suggests "Email & Accounts", "ChatGPT/OpenAI" suggests "AI & Chatbots", "Stripe" suggests "Payment Gateways") and displays a 1-tap chip beneath category selectors to auto-assign or create the category instantly.
* **Curated Custom Icon Picker**:
  * **4 Curated Domains**: Developer & Cloud, Services & Web, Security & Devices, and General Material Design icons.
  * **Visual Personalization**: Pick custom icons when creating or editing credentials and API keys with fast search and real-time preview, enhancing visual identification across vault lists, detail views, and home favorites.
* **Configurable Vault Sorting & Custom Ordering**:
  * **6 Sort Options**: Name (A–Z), Name (Z–A), Recently Updated, Date Created (Newest), Date Created (Oldest), and Custom Order.
  * **Favorites Pinning**: Optional "Keep Favorites on Top" toggle pins starred entries to the top while preserving primary sorting within sections.
  * **Visual Section Headers**: Distinct headers (`FAVORITES` and `ALL PASSWORDS`) with item count badges visually demarcate pinned favorites from regular vault entries.
  * **Manual Custom Reordering**: Reorder items smoothly using Up/Down arrow buttons with Compose list animations (`animateItem()`) in Custom Order mode.
  * **State & Filter Safety**: Reordering updates are executed atomically via SQLite transactions (`withTransaction`), and reorder controls auto-hide during active searches/filters to prevent order corruption.
* **Segregated Category Management (Passwords & API Keys)**:
  * **Independent Category Spaces**: Separate category pools for Passwords and API Keys prevent cross-contamination.
  * **Tabbed Category Manager**: Manage categories via a dedicated tabbed screen (`[ Passwords ]  [ API Keys ]`) with category count badges, in-place renaming, and cascading reference clearing.
  * **Duplicate Name Prevention**: Enforces case-insensitive uniqueness within each category type.
  * **Type-Filtered Chips & Dropdowns**: Vault list filter chips and credential creation dropdowns only display categories relevant to the active vault section.
* **Dual Vault Support**: Seamlessly manage credentials (passwords, usernames, URLs, notes) and API keys with a tailored developer experience.
* **Native Android Autofill Service**: Autofill usernames and passwords directly into Android applications and web browsers (Chrome, Firefox, Brave) via Android's native Autofill Framework.
  * **Biometric & Master Password Gate**: Credentials are never decrypted or exposed to calling apps without explicit biometric or master password authentication.
  * **Smart Domain & App Matching**: Intelligent heuristic matching against web host domains and Android application package names.
  * **Interactive Vault Search**: Dedicated "Search in AIPOS Vault..." integration to search, unlock, and fill any vault credential on demand.
* **Trash & 30-Day Recovery (Soft Deletion)**:
  * **Accidental Deletion Protection**: Deleted credentials are moved into the Trash rather than permanently erased.
  * **Dedicated Trash Screen**: Tabbed view switching between Passwords and API Keys, accessible via Settings > General > Trash.
  * **Retention Countdown**: Visual badges display remaining retention time (e.g. `29d left`, `Today`).
  * **Restoration & Purging**: Single-tap restore to active vault, per-item permanent deletion, bulk empty trash, and automated 30-day SQLite auto-purge upon app launch.
* **Reused & Duplicate Password Audit**:
  * **Local Duplicate Detection**: Identifies identical passwords across multiple accounts completely offline without external transmission.
  * **Vault Health Score Impact**: Dynamic health score penalty combining both breached and reused entries.
  * **Amber Status Warnings**: Dedicated amber status banners and an amber `Reused (N)` filter chip for rapid identification and remediation.
* **Screen Privacy Protection (`FLAG_SECURE`)**:
  * **Anti-Snooping Guard**: Enforces Android's `FLAG_SECURE` window attribute to block screenshots, prevent screen recordings, and hide credential previews in the OS Recent Apps overview.
  * **Configurable Toggle**: Easily enabled or disabled under Settings > Security > Screen Privacy, dynamically applied at runtime.
* **Offline Breach Check & Action Navigation**: Real-time evaluation of master passwords and entry credentials against a bundled database of common weak/breached passwords without network access. Tapping the Vault Health action banner instantly opens the Passwords tab with pre-selected compromised password filtering and prominent red warning badges.
* **Animated Vault Health Dashboard**: Central dashboard featuring a real-time circular health gauge, entrance animations, quick summary metrics, favorites carousel, and direct action banners for compromised and reused credentials.
* **Built-in 2FA Authenticator (TOTP)**: Generate time-based one-time passwords (RFC 6238) offline. Includes an integrated camera scanner powered by CameraX and ZXing to scan 2FA QR codes locally without external tools.
* **Premium Design System**:
  * **Trust-Centric Palette**: Deep teal-blue (primary), soft indigo (secondary), and warm amber gold (tertiary) providing a reliable visual identity.
  * **Material You Dynamic Colors**: Adapts seamlessly to system-derived palettes on Android 12+.
  * **Solid Card Containers**: 100% opaque card surfaces (`surfaceContainerLow`) prevent swipe background icons from bleeding through resting cards.
  * **Tactile Spring Animations**: Custom bounce scale modifiers on interactive cards, buttons, and floating action buttons.
* **Hardened Security**:
  * **AES-256-GCM** encryption with 128-bit authentication tags and hardware-backed keys in the **Android Keystore**.
  * **PBKDF2 with HmacSHA256** (210,000 iterations) for master password, key file, and recovery key hashing (transparently upgrades legacy 120k verifiers on unlock).
  * **EncryptedSharedPreferences** for secure storage of cryptographic salts and app preferences.
  * Native **Biometric Prompt** support (`BIOMETRIC_STRONG` for fingerprint and 3D face unlock).
  * **Emergency Recovery Key**: 16-character alphanumeric key (`AIPOS-XXXX-XXXX-XXXX-XXXX`) for emergency vault reset if the master password is lost.
* **Portable Encrypted Backups, Printable PDF & Third-Party Vault Importers**: Export and import encrypted JSON backups decoupled from device hardware keys using PBKDF2 (210,000 iterations) + AES-256-GCM, export identity-verified printable A4 PDF emergency sheets (with vector 2FA QR codes), and directly import encrypted KeePass **`.kdbx`** vaults (with Password / Key File), **AliasVault** (`.avux` + passkeys, CXF `.json`, `.csv`), **Bitwarden** (`.json` + passkeys, `.csv`), and **1Password** CSV exports 100% offline.
* **Auto-Lock Timeout**: Configurable inactivity timers (Immediately, 1m, 5m, 10m, Never) to keep credentials protected when backgrounded.
* **100% Offline & Private**: Zero `INTERNET` or `BLUETOOTH` permissions declared in `AndroidManifest.xml`. Your data never leaves your device.

---

## Documentation Suite

Comprehensive technical, security, and usage documentation is available in the `docs/` directory:

* [Architecture & Technical Specifications](docs/ARCHITECTURE.md): System architecture, layer diagrams, Autofill subsystem, and concurrency optimizations.
* [Security Specifications & Threat Model](docs/SECURITY.md): Cryptographic algorithms, key management, threat analysis, and security mitigations.
* [Developer & Contributor Guide](docs/DEVELOPER_GUIDE.md): Development prerequisites, directory structure, build/test commands, and UI guidelines.
* [User Manual & Vault Health Handbook](docs/USER_GUIDE.md): Setup instructions, 2FA TOTP configuration, autofill guide, and backup workflows.

---

## Architecture

The application is built on modern Android development practices using **Jetpack Compose (Material 3 / Material You)**, **Room Database (v8)**, and a **Model-View-ViewModel (MVVM)** architecture pattern.

```mermaid
graph TB
    subgraph UI_Layer["UI Layer — Jetpack Compose + Material 3"]
        MA["MainActivity — WindowSecurityHelper & Cache Flusher"]
        NAV["NavHost / NavGraph — Opaque Shared-Axis Transitions"]
        HS["HomeScreen — Vault Health & 1-Tap Lock"]
        PLS["PasswordListScreen — Filters, Sort & Drag Reorder"]
        KLS["ApiKeyListScreen — Filters & Sort"]
        PKS["PasskeysScreen — Offline FIDO2 & AAGUID"]
        CMS["CategoryManagerScreen — Tabbed Hub & Presets"]
        TS["TrashScreen — Soft Delete & Recovery"]
        PDS["PasswordDetailScreen — Live 2FA TOTP & Encrypted Notes"]
        AS["AuthScreen & SetupScreen — Biometric, Key File & First-Launch Restore"]
    end

    subgraph ViewModel_Layer["ViewModel Layer"]
        PVM["PasswordViewModel — Fast Filter, Audit, Backup & Cache"]
        KVM["ApiKeyViewModel — Sort, Encrypted Notes & Soft Deletes"]
        PKVM["PasskeyViewModel — Offline Passkeys & Trash"]
        CVM["CategoryViewModel — Type-Segregated & Presets"]
        GVM["PasswordGeneratorViewModel — Cryptographic Generator"]
        AVM["AuthViewModel — Privacy, Key File, Lockout & Session"]
    end

    subgraph Security_Layer["Security Layer"]
        CM["CryptoManager — AES-256-GCM"]
        MPM["MasterPasswordManager — 210k PBKDF2, Key File & Persisted Lockout"]
        KFC["KeyFileCrypto — Raw-Byte SHA-256 & 512-Bit Generator"]
        BM["BackupManager — 210k PBKDF2 Portable v8 Encryption"]
        WAC["WebAuthnCrypto — ES256 P-256 & CBOR"]
        PBC["PasswordBreachChecker — Byte-Level Offline Dataset"]
        TH["TotpHelper — RFC 6238"]
        CH["ClipboardHelper — Sensitive Auto-Clear (30s / 60s)"]
        WSH["WindowSecurityHelper — FLAG_SECURE, True Black & Overlay Guard"]
        SAC[("SessionAuditCache — Zero-Plaintext Ephemeral HMAC")]
    end

    subgraph Autofill_And_Passkey_Subsystems["Autofill & Credential Manager — Android 8.0+ / 14+"]
        AAS["AiposAutofillService — Inline Chips, 2-Step, 6-Box 2FA & Self-Exclusion"]
        AAA["AutofillAuthActivity & AutofillSaveActivity"]
        ASC["AutofillSessionCache — 45s Domain-Scoped Grace"]
        ACPS["AiposCredentialProviderService — API 34+"]
        PAA["PasskeyAuthActivity — Strict Caller & rpId Verification"]
    end

    subgraph Data_Layer["Data Layer — Room Database v8"]
        DB[("AppDatabase — SQLite v8 with Migrations 1→8")]
        PD["PasswordDao — Active, Encrypted Notes, Trash & Order"]
        AD["ApiKeyDao — Active, Encrypted Notes, Trash & Order"]
        PKD["PasskeyDao — Passkeys & Sign Count"]
        CD["CategoryDao — Type-Segregated & Presets"]
        VPM["VaultPreferencesManager — Theme, Sort & Save Exceptions"]
    end

    MA --> NAV & WSH
    NAV --> HS & PLS & KLS & PKS & CMS & TS & PDS & AS
    HS & PLS & TS & PDS --> PVM
    KLS & TS --> KVM
    PKS & TS --> PKVM
    CMS --> CVM
    AS --> AVM

    AAS --> ASC & AAA & PD & VPM
    AAA --> CM & MPM & PD & VPM
    ACPS --> PAA & PKD & PD
    PAA --> WAC & CM & MPM & PKD & PD

    PVM & KVM & PKVM --> CM
    PVM --> SAC & BM & PBC & TH & CH
    PVM & KVM & CVM & PKVM --> PD & AD & CD & PKD
    PVM & KVM --> VPM
    AVM --> MPM & KFC

    PD & AD & CD & PKD --> DB
    CM -.-> KS["Android Keystore"]
```

---

## Tech Stack and Dependencies

* **Language**: Kotlin 2.2 (K2 compiler)
* **UI**: Jetpack Compose with Material 3 / Material You and Navigation Compose
* **Local Database**: Room 2.7.x with Kotlin Symbol Processing (KSP) and Schema v8
* **System Integration**: Android Autofill Framework (`AutofillService`, API 26+) and Android 14+ Credential Manager (`CredentialProviderService`, API 34+)
* **Hardware Cryptography**: Android Keystore (`AES/GCM/NoPadding`, 256-bit keys) and ECDSA P-256 (`SHA256withECDSA`) for offline WebAuthn Passkeys
* **Security & Preferences**: Jetpack Security Crypto (`EncryptedSharedPreferences`)
* **Biometrics**: AndroidX Biometric API (`BIOMETRIC_STRONG`)
* **Camera & QR Processing**: CameraX and ZXing (100% offline image analysis)
* **KeePass Importer**: `app.keemobile:kotpass` 0.13.0 (MIT, pure Kotlin/JVM — zero native JNI binaries or extra permissions) + Android core library desugaring (`desugar_jdk_libs` 2.1.5)
* **Build Optimization**: R8 shrinking & bytecode optimization (`-dontobfuscate` for FOSS stack readability), resource shrinking, and ART Baseline Profiles (**3.1 MiB** release APK in `v1.8.0-rc.2`, **2.8 MB** in `v1.7.0`)
* **Serialization**: Gson 2.11.x

---

## Getting Started

### Installation (F-Droid)

AIPOS Password Manager is fully compliant with the F-Droid inclusion policy. You can download and install it via the official F-Droid app store:

<a href="https://f-droid.org/packages/com.aipos.aipospm/">
  <img src="https://fdroid.gitlab.io/artwork/badge/get-it-on.png" alt="Get it on F-Droid" height="80"/>
</a>

### Prerequisites

* Android Studio Narwhal / Otter or newer (AGP 9.5.x)
* Android SDK 36/37 (`minSdk 24`; Autofill requires API 26+; Passkeys require API 34+)
* OpenJDK 21 LTS

### Building the Project

Clone the repository and build the debug APK using Gradle:

```bash
# Compile and run unit tests
./gradlew test

# Build debug APK
./gradlew assembleDebug
```

The output APK will be generated at: `app/build/outputs/apk/debug/app-debug.apk`.

### Installing on Device

With an active emulator or connected USB device:

```bash
./gradlew installDebug
```

---

## Recent Improvements & Fixes

* **Production-Ready Performance, Category Presets & Custom Icon Suite (v1.6.0 Stable)**:
  * **Instant Vault Startup (<15ms)**: Decoupled initial password list rendering from heavy Keystore cryptographic audits, eliminating startup lag completely for vaults containing 200+ credentials.
  * **In-Memory Session Decryption Cache**: Thread-safe in-memory cache reuses decrypted values during audit passes to avoid repeated Keystore hardware overhead, automatically flushed from memory on app lock or session timeout.
  * **Category Folder Presets**: Out-of-the-box standard category folders for both Passwords (7 presets) and API Keys (6 presets) with a dedicated one-tap "Load Presets" restoration tool in Category Manager.
  * **Smart 1-Tap Category Suggestions**: Heuristic categorization engine proactively suggests relevant folders (e.g. Email & Accounts, AI & Chatbots, Payment Gateways) based on entry title, URL, or service name with instant 1-tap assignment.
  * **Curated Custom Icon Suite**: Integrated Material Design icon library featuring 73 curated icons across Developer & Cloud, Services & Web, Security & Devices, and General categories for custom visual credential identification.
  * **Auto-Lock Lifecycle Hardening**: Static background timestamp tracking guarded against configuration changes prevents auto-lock bypass across activity recreation. External activity suppression guarantees uninterrupted Storage Access Framework file picking and permission flows when auto-lock timeout is set to Immediately.
  * **Hardened Backup Export & Restore**: Prompt-first password configuration with confirmation validation, visibility toggles, and state preservation across device rotations.
  * **Room Database v6 & Full Migration Coverage**: Comprehensive automated migration pipeline covering schemas v1 through v6.
  * **Direct Website URL Browser Launch**: One-tap browser launch action with safe intent resolution in Password Detail view.
* **Configurable Vault Sorting & Segregated Categories (v1.5.0)**:
  * **Configurable Vault Sorting**: 6 sort options (Title A–Z, Title Z–A, Date Added Newest/Oldest, Recently Updated, Custom Order) with persistent preferences.
  * **Keep Favorites on Top & Section Headers**: Starred credentials pin to a dedicated `FAVORITES` group, followed by `ALL PASSWORDS` or `ALL API KEYS` with real-time count badges.
  * **Manual Custom Reordering**: Reorder credentials smoothly via interactive Up/Down buttons with list animations (`animateItem()`), bounded within favorite and regular groups.
  * **Segregated Category Spaces**: Independent category pools for Passwords and API Keys with type-isolated filter chips and dropdowns.
  * **Tabbed Category Hub**: Dedicated manager screen with in-place renaming, color customization, item count badges, and cascading reference clearing.
  * **Room Database v5**: Upgraded database with automated migration supporting per-item custom ordering and type-segregated categories.
* **Advanced Privacy, Trash & Autofill Ecosystem (v1.4.0)**:
  * **Native Android Autofill Service**: Built-in `AutofillService` supporting system-wide credential autofill in native apps and mobile browsers. Encrypted credentials remain gated behind biometric or master password authentication via `AutofillAuthActivity`.
  * **Trash / Soft-Delete & Recovery**: Credentials are moved into a 30-day soft-delete repository before permanent removal. Dedicated Trash screen with dual tabs, remaining-day countdown indicators, single-tap restore, per-item permanent deletion, and empty trash commands. Database upgraded to version 4 with Room AutoMigration.
  * **Reused / Duplicate Password Auditing**: Automatic single-pass vault analysis flagging passwords reused across multiple accounts. Reused entries trigger amber status banners, dynamic health score reductions, amber badge indicators, and dedicated `Reused (N)` category filtering.
  * **Screen Privacy Toggle (`FLAG_SECURE`)**: Added dynamic window flag protection under Settings > Security, allowing users to toggle protection against screenshots, screen recorders, and task switcher previews.
* **Vault Health Compromised Password Filtering & Visual Highlighting (v1.3.0)**:
  * **Direct Action Navigation**: Tapping the Vault Health status card on the Home screen directly opens the Passwords tab with a pre-selected Compromised filter chip active.
  * **Visual Warning Badges & Solid Card Surfaces**: Compromised password cards are highlighted with a prominent red Compromised warning badge, red shield avatar, red left accent bar, and red card border. Solid opaque card containers (`surfaceContainerLow`) eliminate ghost icon bleed-through during swipe interactions.
  * **Dedicated Filter Chip**: Added a red `Compromised (N)` chip to the filter bar for one-tap security filtering, alongside an empty state with a "Show All Passwords" action button.
  * **Production Documentation Suite**: Added comprehensive architecture, security, developer, and user guides in the `docs/` folder.
* **Layout & Navigation Polish (v1.2.5)**:
  * **Scaffold FAB Snackbar Lifting**: Connected `Scaffold` snackbar host states across Home, Password, and API Key screens so Material 3 automatically lifts the Floating Action Button (`+`) whenever an "Undo" toast appears.
  * **Original List Order Preservation on Undo**: Fixed item re-ordering on deletion undo by maintaining original `updatedAt` timestamps during restoration.
* **Usability & Swipe-to-Delete Refinements (v1.2.2)**:
  * **Reliable Undo Restoration**: Restored items get re-inserted with the current timestamp to appear immediately at the top of sorted lists.
  * **Accidental Delete Prevention**: Configured swipe-to-dismiss threshold to 50% card width, preventing diagonal scroll motions from accidentally triggering deletion.
  * **Descriptive Delete Confirmations**: Contextualized undo alerts to show the name of the specific item deleted.
* **Large Vault Scroll Performance (v1.2.1)**:
  * **Optimized Vault Health Computations**: Offloaded cryptographically heavy Keystore decryption tasks to background execution using `Dispatchers.Default`.
  * **Debounced Database Emissions**: Implemented a 300ms debounce on list flow changes to group rapid database updates into a single sweep.
* **Advanced Features & Tactile Animation Polish (v1.2.0)**:
  * **Offline TOTP QR Code Scanner**: Scan 2FA QR codes directly inside the app using CameraX and ZXing 100% offline.
  * **Master Password Emergency Recovery Key**: Generates a 16-character alphanumeric key during setup or settings for emergency vault reset.
  * **Third-Party CSV Vault Importers**: Main-safe encrypted import from Bitwarden, KeePass, and 1Password CSV exports.
  * **Decluttered Dashboard Layout**: Consolidated redundant summary cards and quick action grids into unified summary cards with embedded floating `+` buttons.
  * **Spring-like Tactile Interaction**: Added custom scale-on-press modifiers (`bounceClick` and `pressScale`) across cards, buttons, and FABs.
  * **Smooth Screen Transitions**: Implemented slide navigation transitions globally.
  * **List Animations**: Applied `Modifier.animateItem()` to Favorites, Passwords, and API Keys lists.
  * **Complete Emoji-to-Icon Migration**: Replaced all raw emojis across screens with standard Material Design 3 icons inside Row layouts.
* **Comprehensive UI/UX Production Polish (v1.1.0)**:
  * **Brand-New Trust-Centric Design**: Migrated to a premium teal-blue and soft indigo palette with refined corner radiuses and hierarchy.
  * **Animated Vault Health Meter**: Overhauled dashboard with a dynamic circular gauge color-coded by strength, glowing at 100% score.
  * **Visual Security Indicators**: Strict green/amber/red semantic colors across strength meters, generators, lists, and detail views.
  * **Trust & Authentication Details**: Refined login screen with gradient shield icon, frosted input layout, and security badges.
  * **Interactive Haptics**: Integrated haptic feedback when generating passwords, copying items, or submitting credentials.

---

## Security Specifications

| Specification | Technology / Standard | Details |
|---|---|---|
| **Encryption at Rest** | AES-256-GCM | 256-bit key in Android Keystore, 12-byte random IV per entry, 128-bit auth tag (passwords, API keys, TOTP secrets, passkey private keys, and notes) |
| **Key Management** | Android Keystore | Hardware-backed cryptographic keys (TEE / StrongBox when available) |
| **Master Authentication** | PBKDF2WithHmacSHA256 | 210,000 iterations + 32-byte cryptographically secure random salt, constant-time comparison (auto-upgrades legacy 120k verifiers) |
| **Brute-Force Protection** | Persisted Exponential Backoff | Persisted in `EncryptedSharedPreferences` across app restarts & reboots (5s–80s cap) |
| **Audit Memory Hygiene** | Ephemeral HMAC-SHA256 Cache | Zero-plaintext audit cache under a random 256-bit session key (wiped & rotated on `onStop()` / lock); byte-level breach checking |
| **Backup Encryption** | PBKDF2 + AES-256-GCM | 210,000 iterations for backup key derivation using user password (backward-compatible with 100,000-iteration backups) |
| **Passkey Cryptography** | WebAuthn / FIDO2 (ES256) | ECDSA P-256 (`secp256r1`) keypairs encrypted at rest; AAGUID `6169706f-732d-706d-4a10-8f3c52e79b01`; strict caller & `rpId` checks |
| **Secure Preferences** | EncryptedSharedPreferences | Keys encrypted using AES256_SIV, values using AES256_GCM |
| **Biometric Security** | AndroidX Biometric API | Enforces `BIOMETRIC_STRONG` (hardware fingerprint or 3D face unlock) |
| **Screen & Overlay Privacy** | `FLAG_SECURE` + Theme-Matched Recents + `HIDE_OVERLAY_WINDOWS` | Single global **Screen Privacy** toggle (`ON` by default everywhere) that blocks OS screenshots/recordings, renders a theme-matched Recent Apps card (`#000000` in Dark mode / `#FFFFFF` in Light mode), hides non-system overlays on Android 12+, and drops obscured touches (`filterTouchesWhenObscured`), keeping the Lock Screen uncluttered and read-only while locked |
| **Keyboard Privacy** | `IME_FLAG_NO_PERSONALIZED_LEARNING` | Requests incognito mode across all inputs so keyboards never learn or suggest vault secrets |
| **Autofill Protection** | Authenticated Fill Intents | Decrypted credentials require biometric/master password authentication with 45s domain-scoped 2-step grace cache |
| **Clipboard Security** | Sensitive Auto-Clearing Clipboard | `EXTRA_IS_SENSITIVE` on Android 13+; 30s auto-clear for secrets & 60s auto-clear for 2FA TOTP codes |
| **Network Footprint** | None | 100% Offline with zero `INTERNET` or `BLUETOOTH` permissions declared |

### APK Signature Verification

Official **GitHub Releases**, **Obtainium**, and **F-Droid** APKs (via F-Droid [Reproducible Builds](https://f-droid.org/docs/Reproducible_Builds/)) all share the exact same developer signing certificate (`CN=Gin Inaba`, APK Signature Scheme v2+). You can verify your installed app with [AppVerifier](https://github.com/soupslurpr/AppVerifier) / [AppVerifierBG](https://github.com/RoundSalmon4/AppVerifierBG) by copying these two lines:

```text
com.aipos.aipospm
1B:36:20:A7:EC:39:D9:B0:2B:D1:29:60:D2:43:A1:35:5E:DE:F2:13:C6:4D:50:56:FC:FC:E8:CD:50:04:B0:46
```

Or verify a downloaded APK locally using Android's `apksigner`:

```bash
apksigner verify --print-certs <apk-file>
# Expected SHA-256: 1b3620a7ec39d9b02bd12960d243a1355edef213c64d5056fcfce8cd5004b046
```

> **Reproducible Builds on F-Droid:** F-Droid independently compiles AIPOS Password Manager from source and verifies that it reproduces byte-for-byte against the signed GitHub Release APK (`AllowedAPKSigningKeys`), allowing seamless cross-channel upgrades between F-Droid and GitHub Releases / Obtainium.

---

## Support

If you enjoy using AIPOS Password Manager and would like to support its ongoing development, maintenance, and new features, consider sponsoring on GitHub or buying me a coffee!

<div align="center">
  <a href="https://github.com/sponsors/gininaba" target="_blank">
    <img src="https://img.shields.io/badge/Sponsor-GitHub%20Sponsors-EA4AAA?style=for-the-badge&logo=github-sponsors&logoColor=white" alt="GitHub Sponsors" height="40">
  </a>
  &nbsp;&nbsp;
  <a href="https://buymeacoffee.com/gininaba2" target="_blank">
    <img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me A Coffee" height="40">
  </a>
</div>

---

## License

This project is licensed under the Apache License, Version 2.0. See the [LICENSE](LICENSE) file for the full license text.

### Third-Party Data Attributions
- **EFF Large Wordlist (`eff_large_wordlist.txt`, 7,776 words)**: Used for 100% offline passphrase generation and word verification, licensed by the Electronic Frontier Foundation under [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/) ([eff.org/dice](https://www.eff.org/dice)).

<div align="center">
  <sub>ジンsan Design | gininaba</sub>
</div>
