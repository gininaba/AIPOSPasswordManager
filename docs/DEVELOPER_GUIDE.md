# AIPOS Password Manager — Developer & Contributor Guide

## 1. Development Prerequisites

- **IDE**: Android Studio Narwhal / Otter or newer (AGP 9.5.x)
- **JDK**: OpenJDK 21 LTS (`JAVA_HOME` set to JDK 21)
- **Android SDK**: `compileSdk = 37`, `targetSdk = 36`, `minSdk = 24` (Autofill requires API 26+; Passkeys require API 34+)
- **Kotlin**: 2.2.x (K2 compiler) + KSP
- **Build System**: Gradle with Kotlin DSL (`build.gradle.kts`)

---

## 2. Project Directory Layout

```
AIPOSPasswordManager/
├── app/
│   ├── schemas/com.aipos.aipospm.data.AppDatabase/  # Exported Room schemas (1.json → 8.json)
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/com/aipos/aipospm/
│   │   │   │   ├── autofill/         # AiposAutofillService, Parser, Matcher, SessionCache, Auth & Save Activities
│   │   │   │   ├── data/             # Room DB (v8), Entities, DAOs, Migrations 1→8, CategoryPresets, VaultPreferencesManager
│   │   │   │   ├── navigation/       # NavGraph, Routes & opaque shared-axis transitions
│   │   │   │   ├── passkey/          # AiposCredentialProviderService, PasskeyAuthActivity, WebAuthnCrypto (API 34+)
│   │   │   │   ├── security/         # CryptoManager, MasterPasswordManager, KeyFileCrypto, SessionAuditCache, WindowSecurityHelper, BackupManager, Kdbx/AliasVault/Bitwarden/CSV Importers, Kdbx/CSV/PDF Exporters, PasswordGeneratorEngine, BreachChecker, Clipboard, TOTP, QR
│   │   │   │   ├── ui/
│   │   │   │   │   ├── components/   # IconPicker, SortBottomSheet, WhatsNewBottomSheet, FullScreenNotesDialog, etc.
│   │   │   │   │   ├── screens/      # Home, PasswordList, ApiKeyList, Passkeys, CategoryManager, Trash, Settings, SettingsSecurityDialogs, SettingsExportDialogs, Auth, Setup, Generator
│   │   │   │   │   ├── theme/        # Material 3 / Material You Color, Theme & Typography tokens
│   │   │   │   │   └── viewmodels/   # PasswordViewModel, ApiKeyViewModel, PasskeyViewModel, CategoryViewModel, AuthViewModel, GeneratorViewModel
│   │   │   │   └── MainActivity.kt   # Entry Point, WindowSecurityHelper, Biometric/KeyFile Host & Cache Flusher
│   │   │   ├── assets/               # eff_large_wordlist.txt (7,776-word offline EFF Passphrase wordlist, CC-BY-3.0)
│   │   │   ├── res/                  # Material 3 Themes (day + night true-black), Icons, Strings, Autofill/Passkey XML
│   │   │   └── AndroidManifest.xml   # 100% Offline Manifest (Zero INTERNET, BLUETOOTH, or Storage permissions)
│   │   └── test/                     # 32 JVM Unit Test Suites (203 tests)
│   ├── proguard-rules.pro            # R8 rules (-dontobfuscate + explicit Gson @SerializedName/-keep rules)
│   └── build.gradle.kts              # App Build Configuration
├── docs/                             # Full Documentation Suite
├── fastlane/metadata/android/en-US/  # F-Droid Store Metadata & Screenshots
├── ReleaseNotes.md                   # User-facing Release History
└── README.md                         # Project Overview & Quickstart
```

---

## 3. Building & Testing Commands

### 3.1 Unit Tests & Lint
Run all JVM unit tests and Android Lint:
```bash
./gradlew testDebugUnitTest lintDebug --no-daemon --console=plain
```

Key unit test suites in `app/src/test/java/com/aipos/aipospm/`:
- `AutofillStructureParserTest`, `AutofillMatcherTest`, `AutofillAndDragFixesTest`, `AutofillSessionAndSettingsBackupTest`, `PendingAutofillSaveStoreTest`: Autofill form parsing (including 2-step SPA / GeckoView `defaultDimensions` logins & 6-box split TOTP), `MatchTrustLevel` phishing guard, 45s Vault-Link & Step-2 grace cache, self-package exclusion, Save Prompt Exceptions validation, and v8 settings backup.
- `KdbxVaultImporterTest`, `VaultExportTest`, `AliasVaultImporterTest`, `EmergencyPdfAndTrustGuardTest`: Direct KeePass 3.1/4.x `.kdbx` import & KDF header DoS validator, KDBX 4.0 & RFC 4180 CSV lossless round-trip exports, AliasVault `.avux`/CXF/CSV + EC P-256 passkey import, and Printable PDF emergency sheet filtering.
- `PasswordGeneratorEngineTest`: Password (up to 100 chars) & EFF Passphrase (3–26 words) generation, exclusions, separators (`None`..custom), bit-level entropy, and offline dictionary verification.
- `KeyFileCryptoTest`: Raw-byte streaming SHA-256 hashing, 86-char Base64url 512-bit generator, and non-lockout `Verify Key File` diagnostics (valid, BOM/newline drift, wrong file, empty).
- `StableSecurityHardeningTest`, `SecurityHardeningTest`, `SecurityAndBugFixesTest`: 210k PBKDF2 auto-upgrade, persisted brute-force lockout, `SessionAuditCache` zero-plaintext HMAC behavior, encrypted notes, and byte-level breach checking.
- `WebAuthnPasskeyTest`: Offline ES256 (P-256) keypair generation, CBOR/COSE encoding, attestation/assertion signing, and `rpId` checks.
- `BackupNullSafetyTest`, `VaultImportTest`, `CsvParserTest`, `CsvImportMapperTest`: Portable encrypted v8 backups, Bitwarden JSON (logins + `fido2Credentials` passkeys), and multi-language CSV imports.
- `NotesAndPinAuditTest`, `ReusedPasswordDetectorTest`, `RecoveryKeyVerificationTest`, `TotpHelperTest`, `OtpAuthParserTest`, `ClipboardHelperTest`, `TrashSoftDeleteTest`, `CategoryPresetsAndPerformanceTest`, `CustomIconSupportTest`, `VaultSortingAndCategoryTest`, `ExternalActivityAutoLockSuppressionTest`, `UiThemeTokenTest`.

### 3.2 Building Debug & Release APKs
> **Important (KSP Schema Export):** Always run `testDebugUnitTest` and `assembleRelease` **sequentially** (never in the same Gradle invocation), so `kspDebugKotlin` and `kspReleaseKotlin` never write `app/schemas/.../8.json` concurrently.

```bash
# Build debug APK
./gradlew assembleDebug

# Clean sequential release build (runs lintVitalRelease + R8 shrinking)
./gradlew clean
./gradlew testDebugUnitTest lintDebug --no-daemon --console=plain
./gradlew assembleRelease --no-daemon --console=plain
```

Output locations:
- Debug APK: `app/build/outputs/apk/debug/app-debug.apk`
- Release APK: `app/build/outputs/apk/release/app-release-unsigned.apk` (~3.14 MiB)

### 3.3 Release Verification Checklist
Before tagging any release or pre-release:
1. Verify `app/schemas/com.aipos.aipospm.data.AppDatabase/8.json` is valid JSON.
2. Inspect `app/build/intermediates/merged_manifests/release/processReleaseManifest/AndroidManifest.xml` to confirm **zero** `INTERNET`, `BLUETOOTH`, or storage permissions (`USE_BIOMETRIC`, `CAMERA`, `HIDE_OVERLAY_WINDOWS`, `USE_FINGERPRINT`, and `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` only).
3. Keep `-dontobfuscate` and explicit Gson `-keep` rules intact in `app/proguard-rules.pro` for F-Droid stack readability and backup schema safety.

### 3.4 Installing on Device / Emulator
```bash
./gradlew installDebug
```

---

## 4. UI Design System Guidelines

- **Material 3 / Material You**: Supports **System / Light / Dark** theme modes plus Android 12+ **Dynamic Color** wallpaper accents, with WCAG-AA semantic/category badge contrast and adaptive tablet/foldable centered layouts.
- **Solid Card Surfaces**: Cards inside swipeable containers (`SwipeToDismissBox`) must use 100% opaque containers (`surfaceContainerLow`) so swipe background icons never bleed through resting cards. Swipe-to-delete is disabled by default and gated by `VaultPreferencesManager`.
- **Flicker-Free Navigation**: `NavHost` must stay wrapped in an opaque `Surface(color = MaterialTheme.colorScheme.background)` with shared-axis transitions honoring system reduced-motion settings.
- **Scrollable Modal Sheets**: Long-form sheets such as `WhatsNewBottomSheet` set `sheetGesturesEnabled = false` and `dragHandle = null` with an explicit top-right Close `X` and bottom CTA so reading/scrolling never accidentally dismisses the sheet.
- **Incognito Keyboard & Edge-to-Edge IME**: Apply `IME_FLAG_NO_PERSONALIZED_LEARNING` across inputs (with `KeyboardType.Password` and disabled autocorrect on secret fields) and `imePadding()` / scrollable containers so forms stay clear of the soft keyboard.
- **Scaffold Snackbar Handling**: Connect `Scaffold`'s `snackbarHost = { SnackbarHost(hostState) }` so FABs automatically lift above Undo snackbars.

---

## 5. Architecture & Security Contracts

- **Zero-Plaintext Audit Cache**: Never cache decrypted plaintext passwords across audit sweeps. Use `SessionAuditCache` (ephemeral 256-bit HMAC-SHA256) and flush/rotate it on `onStop()`, lock, and backup/import restores.
- **Encrypted Notes at Rest**: Always encrypt Password and API Key notes individually via `CryptoManager` (`encryptedNotes` + `notesIv`) and show only neutral `"Encrypted note"` previews in vault lists.
- **Window & Overlay Hardening**: Route all security-sensitive activities (`MainActivity`, `AutofillAuthActivity`, `AutofillSaveActivity`, `PasskeyAuthActivity`) through `WindowSecurityHelper` (`FLAG_SECURE`, theme-matched `#000000`/`#FFFFFF` `TaskDescription` primary + background colors, `HIDE_OVERLAY_WINDOWS`, and `filterTouchesWhenObscured = true`), and keep `android:configChanges="uiMode"` on `MainActivity` for flicker-free Android 12+ `UiModeManager` night-mode sync.
- **Passkey Origin & Caller Binding**: Always validate WebAuthn callers via `CredentialRequestValidator.validateAndResolveWebAuthnOrigin` — never trust `clientDataHash` unless `callingAppInfo.isOriginPopulated()` and the caller is in `AutofillMatcher.TRUSTED_BROWSER_PACKAGES`, and never fall back to `"https://$rpId"` when a native APK signing certificate is missing.
- **Safe File Truncation**: Open SAF output streams for key files and encrypted backups with `"wt"` mode so overwriting existing files leaves no trailing bytes.
- **Off-Main IPC & Atomic Reordering**: Run system Binder IPC checks (e.g. `AutofillManager`, `CredentialManager` status) on `Dispatchers.IO`, and wrap batch custom-order updates in `db.withTransaction`.
- **Android 14+ Broadcast & Receiver Isolation**: Register internal broadcast receivers (e.g. `Intent.ACTION_SCREEN_OFF`) with `ContextCompat.RECEIVER_NOT_EXPORTED`.
- **CameraX 2FA Row Stride Safety**: Strip Y-plane row-stride padding in `QrCodeAnalyzer` before constructing ZXing `PlanarYUVLuminanceSource`, and dispatch scan results on the main looper.
