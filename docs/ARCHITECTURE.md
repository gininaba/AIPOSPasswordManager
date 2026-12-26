# AIPOS Password Manager — Architecture & Technical Specifications

## 1. Executive Summary

**AIPOS Password Manager** (`com.aipos.aipospm`) is a 100% offline, local-first Android application designed with zero network or storage permissions (`INTERNET`, `BLUETOOTH`, and external storage permissions are omitted from `AndroidManifest.xml`). It combines hardware-backed encryption via the **Android Keystore**, Jetpack Compose UI with **Material 3 / Material You**, native **Android Autofill (API 26+)**, offline **Android 14+ WebAuthn/FIDO2 Passkeys (API 34+)**, and a clean **MVVM (Model-View-ViewModel)** architecture backed by **Room Database v8**.

---

## 2. Layered Architecture

```mermaid
graph TB
    subgraph UI_Layer["UI Layer (Jetpack Compose + Material 3)"]
        MA["MainActivity — WindowSecurityHelper & Cache Flusher"]
        NAV["NavHost / NavGraph — Opaque Shared-Axis Transitions"]
        HS["HomeScreen — Vault Health & 1-Tap Manual Lock"]
        PLS["PasswordListScreen — Filters, Sort & Drag Reorder"]
        KLS["ApiKeyListScreen — Filters & Sort"]
        PKS["PasskeysScreen — Offline FIDO2 & AAGUID Copy"]
        CMS["CategoryManagerScreen — Tabbed Hub & Presets"]
        TS["TrashScreen — Passwords, API Keys & Passkeys Recovery"]
        PDS["PasswordDetailScreen — Live 2FA TOTP & Encrypted Notes"]
        PGS["PasswordGeneratorScreen"]
        SS["SettingsScreen & SettingsSecurityDialogs"]
        WN["WhatsNewBottomSheet & ReleaseChangelogCatalog"]
        AS["AuthScreen & SetupScreen — Biometric, Key File & First-Launch Restore"]
    end

    subgraph ViewModel_Layer["ViewModel Layer"]
        PVM["PasswordViewModel — Fast Filter, Audit, Backup & Imports"]
        KVM["ApiKeyViewModel — Sort, Encrypted Notes & Soft Deletes"]
        PKVM["PasskeyViewModel — Offline Passkeys & Trash"]
        CVM["CategoryViewModel — Type-Segregated & Preset Engine"]
        AVM["AuthViewModel — Privacy, Key File, Lockout & Session"]
        GVM["PasswordGeneratorViewModel"]
    end

    subgraph Security_Layer["Security Layer"]
        CM["CryptoManager — AES-256-GCM"]
        MPM["MasterPasswordManager — 210k PBKDF2 & Persisted Lockout"]
        KFC["KeyFileCrypto — Raw-Byte SHA-256 & 512-Bit Generator"]
        BM["BackupManager — 210k PBKDF2 Portable v8 Backups"]
        WAC["WebAuthnCrypto — ES256 P-256 & CBOR"]
        PBC["PasswordBreachChecker — Byte-Level Offline Dataset"]
        TH["TotpHelper — RFC 6238 Generator"]
        CH["ClipboardHelper — Sensitive Auto-Clear (30s / 60s)"]
        WSH["WindowSecurityHelper — FLAG_SECURE, True Black & Overlay Guard"]
        SAC[("SessionAuditCache — Zero-Plaintext Ephemeral HMAC")]
    end

    subgraph Autofill_And_Passkey_Subsystems["Autofill & Credential Manager (API 26+ / 34+)"]
        AAS["AiposAutofillService — Inline Chips, 2-Step, 6-Box 2FA & Self-Exclusion"]
        AAA["AutofillAuthActivity & AutofillSaveActivity"]
        ASC["AutofillSessionCache — 45s Domain-Scoped Grace"]
        AM["AutofillMatcher & AutofillStructureParser"]
        ACPS["AiposCredentialProviderService — API 34+"]
        PAA["PasskeyAuthActivity — Strict Caller & rpId Verification"]
    end

    subgraph Data_Layer["Data Layer (Room Database v8)"]
        DB[("AppDatabase — SQLite v8 with Migrations 1→8")]
        PDAO["PasswordDao — Active, Encrypted Notes, Trash & Order"]
        KDAO["ApiKeyDao — Active, Encrypted Notes, Trash & Order"]
        PKDAO["PasskeyDao — Passkeys, Sign Count & Trash"]
        CDAO["CategoryDao — Type-Segregated & Preset Queries"]
        CP["CategoryPresets — Standard Folders & Heuristic Suggester"]
        VPM["VaultPreferencesManager — Theme, Sort, UX & Save Exceptions"]
    end

    MA --> NAV & WSH
    NAV --> HS & PLS & KLS & PKS & CMS & TS & PDS & PGS & SS & AS
    SS --> WN
    HS & PLS & TS & PDS --> PVM
    KLS & TS --> KVM
    PKS & TS --> PKVM
    CMS --> CVM
    PGS --> GVM
    AS & SS --> AVM

    AAS --> AM & ASC & AAA & PDAO & VPM
    AAA --> CM & MPM & KFC & PDAO & VPM
    ACPS --> PAA & PKDAO & PDAO
    PAA --> WAC & CM & MPM & KFC & PKDAO & PDAO

    PVM & KVM & PKVM --> CM
    PVM --> SAC & BM & PBC & TH & CH
    PVM & KVM & CVM & PKVM --> PDAO & KDAO & CDAO & PKDAO
    CVM --> CP
    PVM & KVM --> VPM
    AVM --> MPM & KFC

    PDAO & KDAO & CDAO & PKDAO --> DB
    CM -.-> KS["Android Keystore System"]
```

---

## 3. Component Breakdown

### 3.1 UI Layer (`com.aipos.aipospm.ui`)
- **`MainActivity.kt`**: Single-activity entry point (`android:configChanges="uiMode"` for flicker-free OS night-mode sync). Applies `WindowSecurityHelper` (`FLAG_SECURE`, theme-matched `#000000`/`#FFFFFF` `TaskDescription`, `UiModeManager.setApplicationNightMode`, `SplashScreen.setSplashScreenTheme`, `HIDE_OVERLAY_WINDOWS`, `filterTouchesWhenObscured`), manages biometric & Local Key File unlock flows, flushes `SessionAuditCache` and `AutofillSessionCache` on `onStop()` / lock, configures transparent edge-to-edge system bars, and registers internal screen-off broadcast receivers with `ContextCompat.RECEIVER_NOT_EXPORTED`.
- **`navigation/NavGraph.kt`**: Wraps `NavHost` in an opaque `Surface(color = MaterialTheme.colorScheme.background)` with crisp 240ms shared-axis transitions (respecting system reduced-motion preferences) to eliminate flicker between screens.
- **`HomeScreen.kt`**: Vault Health dashboard featuring an animated circular score gauge, summary metrics, favorites carousel, Compromised/Reused action banners, and a **1-tap manual Lock button** next to Settings in the top bar.
- **`PasswordListScreen.kt` & `ApiKeyListScreen.kt`**: High-FPS single-pass `LazyColumn` views with search, type-segregated category chips, `Compromised (N)` / `Reused (N)` filters, Sort bottom sheet, section headers, optional swipe-to-delete (OFF by default), and long-press drag-and-drop + arrow reordering in Custom Order mode. Notes previews show a neutral `"Encrypted note"` label in lists without decrypting notes during scrolling.
- **`PasskeysScreen.kt`**: Dedicated offline FIDO2/WebAuthn Passkey vault view with search, details, 1-tap AAGUID copy (for enterprise/Entra ID allowlisting), and soft-delete to Trash.
- **`AddEditPasswordScreen.kt`, `AddEditApiKeyScreen.kt` & `FullScreenNotesDialog.kt`**: Forms with optional Username/Password (for secure notes & PINs), per-entry **Ignore security warnings** toggle, direct **Generate Password** launch into `PasswordGeneratorScreen`, custom icon selector, smart 1-tap category suggestions, incognito keyboard (`IME_FLAG_NO_PERSONALIZED_LEARNING`), and a hardened edge-to-edge full-screen encrypted Notes viewer/editor (`FullScreenNotesDialog`, also launchable directly from Password & API Key Detail Notes cards via `[Edit] [Expand] [Copy]` with in-place AES-256-GCM saving).
- **`PasswordGeneratorScreen.kt` & `PasswordGeneratorViewModel.kt`**: Dual **Password** (`8`–`100` chars, exclusions, grouping/separators including `None`) and **Passphrase** (`3`–`26` words from the bundled 7,776-word EFF wordlist) generator with live manual editing (up to `512` chars), offline dictionary-word verification, bit-level entropy display, and persisted non-secret preferences via `VaultPreferencesManager`.
- **`AuthScreen.kt` & `SetupScreen.kt`**: Clean, strictly read-only Lock Screen supporting hardware biometric, Master Password, Local Key File, Emergency Recovery, and first-launch Encrypted Backup restore.
- **`SettingsScreen.kt`, `SettingsSecurityDialogs.kt` & `SettingsExportDialogs.kt`**: Grouped Material 3 Settings covering Appearance (**System / Light / Dark**, **Dynamic Color**, **Startup Splash Screen**), Security (**Local Key File Unlock** with non-lockout **Verify Key File**, **Save Prompt Exceptions**, **Trusted Autofill Apps**, global **Screen Privacy**, Auto-Lock, Swipe-to-Delete toggle, Autofill/Passkey status checked off-main on `Dispatchers.IO`), Backup & Restore (`SetBackupPasswordDialog` with single-entry verified **Use Master Password** mode, **Export KeePass Database (`.kdbx`)**, **Export Unencrypted CSV (`.csv`)**, **Printable PDF Emergency Sheet** sharing `OwnerReauthStepContent`, direct KeePass **`.kdbx`**, **AliasVault** `.avux`/CXF/CSV, **Bitwarden** JSON, and CSV imports with post-import cleanup prompt for plaintext sources), and zero-permission Update Tools (GitHub, F-Droid, Obtainium, and `WhatsNewBottomSheet`).
- **`TrashScreen.kt`**: Tabbed soft-delete recovery center for **Passwords**, **API Keys**, and **Passkeys** with 30-day retention countdown badges, restore, delete forever, and empty trash.
- **`WhatsNewBottomSheet.kt` & `ReleaseChangelogCatalog.kt`**: One-time post-unlock release notes drawer (`sheetGesturesEnabled = false`, explicit Close `X` + Done CTA so reading/scrolling never accidentally dismisses the sheet).

### 3.2 Security Layer (`com.aipos.aipospm.security`)
- **`CryptoManager.kt`**: AES-256-GCM encryption/decryption with 128-bit auth tags, 12-byte random IVs, and hardware-backed `AndroidKeyStore` keys.
- **`MasterPasswordManager.kt`**: 210,000-iteration PBKDF2WithHmacSHA256 + 32-byte salt authentication for Master Password, Local Key File, and prefix-agnostic Emergency Recovery Key (with transparent 120k → 210k upgrade), persisted brute-force exponential backoff (`5s`–`80s`), and `EncryptedSharedPreferences`.
- **`KeyFileCrypto.kt`**: Streaming raw-byte SHA-256 hashing (no trimming/normalization), 512-bit printable UTF-8 extensionless `aipos` key file generator (86 URL-safe Base64 chars), and non-lockout verification diagnostics (valid, formatting drift, wrong file, unreadable/empty).
- **`SessionAuditCache.kt`**: Zero-plaintext ephemeral HMAC-SHA256 cache for vault health audits (stores only boolean breach verdicts and HMAC reuse fingerprints under a random 256-bit session key; wiped and rotated on `onStop()` / lock / restore).
- **`WindowSecurityHelper.kt`**: Unified window hardening for `FLAG_SECURE`, theme-matched `#000000`/`#FFFFFF` `windowBackground` and `TaskDescription` (primary + background colors), `HIDE_OVERLAY_WINDOWS` (API 31+), `filterTouchesWhenObscured`, Android 12+ `UiModeManager` night-mode and `SplashScreen` theme sync, and API-guarded Passkey provider settings navigation.
- **`BackupManager.kt`, `KdbxVaultExporter.kt`, `CsvVaultExporter.kt` & `EmergencyPdfExporter.kt`**: Portable encrypted JSON backups (schema v8, including Passkeys, encrypted notes, and `AppSettingsBackup` with Save Prompt Exceptions & Trusted Autofill Apps) using 210,000-iteration PBKDF2 + AES-256-GCM (backward-compatible with 100k backups) and `"wt"` safe truncation; KDBX 4.0 (Argon2id) encrypted vault exporter (`KdbxVaultExporter`) with nested group reconstruction and buffer zeroing; RFC 4180 Bitwarden-schema CSV exporter (`CsvVaultExporter`); plus zero-dependency A4 vector printable PDF emergency sheets using Android `PdfDocument` + ZXing vector 2FA QR codes with full multi-page pagination and owner re-authentication.
- **`KdbxHeaderSafetyValidator.kt`, `KdbxVaultImporter.kt`, `AliasVaultImporter.kt` & `VaultImportParser.kt`**: Unified offline vault migration pipeline covering encrypted KeePass **`.kdbx`** (3.1 / 4.x via pure-Kotlin `app.keemobile:kotpass:0.13.0` + `desugar_jdk_libs:2.1.5`, upfront TLV KDF DoS validation, XXE-free `.keyx`/`.key` parser, Recycle Bin skipping, buffer zeroing), **AliasVault** (`.avux` ZIP with 32 MiB bomb guard & EC P-256 JWK → PKCS#8/COSE passkeys, FIDO CXF `.json`, `.csv`), **Bitwarden** (`.json` + `fido2Credentials`, `.csv`), and **1Password** CSV.
- **`PasswordBreachChecker.kt`**, **`PasswordGeneratorEngine.kt`**, **`PassphraseWordlistLoader.kt`**, **`TotpHelper.kt`**, **`QrCodeAnalyzer.kt`**, **`ClipboardHelper.kt`**: Byte-level offline breach detection, pure-JVM password/passphrase generation & entropy/wordlist verification (`assets/eff_large_wordlist.txt`, CC-BY-3.0), RFC 6238 TOTP generation, row-stride-safe CameraX QR analysis, and `EXTRA_IS_SENSITIVE` clipboard auto-clear (30s secrets / 60s TOTP).

### 3.3 Data Layer (`com.aipos.aipospm.data`)
- **`AppDatabase.kt`**: Room database singleton (**schema v8**, exported schemas `app/schemas/.../1.json` through `8.json`) containing `PasswordEntry`, `ApiKeyEntry`, `PasskeyEntry`, and `Category`, with complete migrations `1 → 8` (including `MIGRATION_7_8` adding `encryptedNotes` and `notesIv` plus automatic first-unlock encryption of legacy plaintext notes).
- **`PasswordEntry.kt`, `ApiKeyEntry.kt`, `PasskeyEntry.kt`, `Category.kt`**: Entities supporting AES-256-GCM encrypted secrets & notes, soft deletes (`isDeleted`, `deletedAt`), custom ordering (`customOrder`), custom Material icons (`iconName`), `ignoreSecurityWarnings`, and type-segregated categories (`PASSWORD` vs `API_KEY`).
- **`VaultPreferencesManager.kt`**: Manages theme mode, dynamic color, startup splash toggle, sort orders, favorites-on-top, swipe-to-delete toggle, Autofill Save prompts, normalized/validated **Save Prompt Exceptions**, **Trusted Autofill Apps** (`entryId|packageName` links), non-secret **GeneratorPreferences**, and last-seen version tracking.

### 3.4 Autofill & Passkey Subsystems (`com.aipos.aipospm.autofill` & `com.aipos.aipospm.passkey`)
- **`AiposAutofillService.kt`**: Android Autofill Service (API 26+) supporting Android 11+ keyboard inline suggestion chips (restricted to `VERIFIED` matches for native app phishing protection), Material 3 bottom-sheet vault picker, inline **Suggest strong password**, 2-step logins (e.g., `amazon.de` with **`Password • <Site>`** Step 2 labels and SPA Step-2 dataset isolation via `resolveLoginDatasetTargetIds` / `resolveEntryUsernameTargetId`), direct single & 6-box split numeric TOTP autofill (including GeckoView/WebLibre quirks), strict self-package exclusion (`com.aipos.aipospm`), and Save Prompt Exceptions.
- **`AutofillStructureParser.kt` & `AutofillMatcher.kt`**: `AssistStructure` heuristics covering Chromium, Firefox/GeckoView (`eu.weblibre.gecko`), native apps (`MatchTrustLevel.VERIFIED` vs. `UNVERIFIED_APP_HEURISTIC`), CSS/Tailwind-collapsed and GeckoView `defaultDimensions` hidden Step-1 password containers (`isOversizedDefaultBoundsPlaceholder`), and split 6-box OTP inputs with locked/readonly sibling boxes.
- **`AutofillSessionCache.kt` & `PendingAutofillSaveStore.kt`**: 45-second domain-scoped grace cache supporting both multi-step authenticated fills (`SessionOrigin.AUTHENTICATED_FILL`) and trusted-browser-only in-app URL launches (`SessionOrigin.VAULT_URL_LAUNCH`, non-extendable TTL, cleared immediately on screen-off/lock/expiry), plus pending save state coordination.
- **`AutofillAuthActivity.kt` & `AutofillSaveActivity.kt`**: Hardened overlay activities for biometric/Master Password/Key File unlock, **Verify Native App** phishing confirmation (**Trust & Link App** / **Fill Once** / **Cancel** across picker and direct-fill flows), and credential saving with **"Don't ask again for `<site/app>`"**.
- **`AiposCredentialProviderService.kt`, `PasskeyAuthActivity.kt`, `WebAuthnCrypto.kt`**: Android 14+ (API 34+) offline `CredentialProviderService` supporting ES256 (P-256) WebAuthn Passkeys and `CredentialManager` passwords with strict `isOriginPopulated()` + `TRUSTED_BROWSER_PACKAGES` `clientDataHash` checks, APK signing-certificate origin binding, `rpId` validation, self-package exclusion, and Save Prompt Exceptions parity.

---

## 4. Performance & Build Optimizations

1. **Instant Vault Startup (<15 ms) & Single-Pass `LazyColumn` Rendering**:
   - `passwordFilterState` is decoupled from the asynchronous `vaultAudit` pipeline via `.distinctUntilChanged()`, rendering 200+ credential lists immediately from SQLite while audits run on `Dispatchers.Default`.
2. **Zero-Plaintext Ephemeral Audit Cache (`SessionAuditCache`)**:
   - Avoids redundant Keystore round-trips across audit passes without holding plaintext passwords in volatile RAM, using a bounded retry guard on transient errors and flushing/rotating immediately on `onStop()` or lock.
3. **Off-Main Binder IPC & Debounced Emissions**:
   - Settings checks for system Autofill and Credential Manager provider status run on `Dispatchers.IO`, and Room audit triggers are debounced (`.debounce(300L)`) to batch rapid writes or bulk imports.
4. **Atomic Batch Reordering & Lazy Icon Lookup**:
   - Drag-and-drop and arrow custom reordering runs inside `db.withTransaction` for single SQLite commits; `VaultIconRegistry` resolves icons lazily with `remember` guards.
5. **R8 Shrinking + ART Baseline Profiles (3.1 MB Release APK)**:
   - Release builds enable R8 bytecode optimization and resource shrinking (`-dontobfuscate` preserved for readable FOSS stack traces, explicit Gson and generator enum `-keep` rules preserved for backup and preferences compatibility) plus ART Baseline Profiles, keeping the release APK compact at **~3.1 MB** (even with pure-Kotlin `kotpass` KDBX support).
