# AIPOS Password Manager — Security Specifications & Threat Model

## 1. Security Architecture Principles

AIPOS Password Manager is engineered around three core security tenets:
1. **Zero-Trust Local-First**: 100% offline data retention. No external servers, no analytics, no telemetry, and zero network or storage permissions (`INTERNET`, `BLUETOOTH`, and external storage permissions are all omitted from the merged release manifest).
2. **Hardware-Backed Cryptography**: All vault secrets stored on device—passwords, API keys, 2FA TOTP secrets, Passkey private keys, and entry notes—are encrypted individually with keys backed by the hardware **Android Keystore** (TEE / StrongBox when available).
3. **Defense in Depth**: 210,000-iteration PBKDF2 authentication hashing, persisted brute-force exponential backoff, zero-plaintext ephemeral HMAC audit caching, hardware `BIOMETRIC_STRONG` verification, Local Key File unlock, `FLAG_SECURE` true-black screen privacy, overlay/tapjacking protection, incognito keyboard flags, auto-clearing sensitive clipboards, and portable encrypted backups.

---

## 2. Cryptographic Specifications

| Security Domain | Algorithm / Parameter | Implementation Details |
|---|---|---|
| **Vault Encryption at Rest** | AES-256-GCM | 256-bit key stored in `AndroidKeyStore` (`aipos_master_key`). 12-byte random IV per field/entry, 128-bit authentication tag. Protects passwords, API keys, TOTP secrets, Passkey private keys, and Password/API Key notes (Room schema v8). |
| **Master Password & Recovery Key Hashing** | PBKDF2WithHmacSHA256 | **210,000 iterations** + 32-byte cryptographically secure random salt (`SecureRandom`) with constant-time comparison (`MessageDigest.isEqual`). Legacy 120,000-iteration verifiers are transparently upgraded to 210,000 iterations upon successful unlock or recovery. |
| **Local Key File Unlock** | Streaming SHA-256 → PBKDF2WithHmacSHA256 | Exact raw bytes of the selected file (no trimming or Unicode/newline normalization) are streamed into SHA-256, then stretched with 210,000-iteration PBKDF2 + 32-byte random salt and stored in `EncryptedSharedPreferences`. Generated key files contain 512 bits of CSPRNG entropy encoded as 86 printable URL-safe Base64 UTF-8 characters (no BOM, no trailing newline) saved as extensionless `aipos`. |
| **Brute-Force Lockout** | Persisted Exponential Backoff | Failed Master Password and Key File unlock attempts persist in `EncryptedSharedPreferences` across app restarts and device reboots (`5s` → `10s` → `20s` → `40s` → `80s` cap). |
| **Audit Cache Memory Hygiene** | Ephemeral HMAC-SHA256 | `SessionAuditCache` caches only boolean breach verdicts and HMAC-SHA256 reuse fingerprints keyed under a random 256-bit ephemeral session key—never plaintext secrets. Wiped and key-rotated on `onStop()`, manual lock, auto-lock, and imports/restores. |
| **Portable Backup Encryption (v8)** | PBKDF2WithHmacSHA256 + AES-256-GCM | **210,000 iterations** for backup key derivation using the user's chosen backup password (or verified Master Password via single-entry mode), backward-compatible with legacy 100,000-iteration backups. Decoupled from hardware Keystore keys for cross-device restoration. |
| **Offline Passkeys (WebAuthn / FIDO2)** | ES256 (ECDSA P-256 / `secp256r1`) | Local keypair generation (`SHA256withECDSA`), COSE/CBOR attestation & assertion signing, AAGUID `6169706f-732d-706d-4a10-8f3c52e79b01`, private keys encrypted at rest via `CryptoManager`, strict `CredentialManager` caller & `rpId` verification. |
| **Metadata & Preferences** | `EncryptedSharedPreferences` | Keys encrypted using `AES256_SIV`, values using `AES256_GCM`. Stores auth salts, verifier hashes, lockout state, and security toggles. |
| **Biometric Authentication** | AndroidX Biometric API | Enforces `BIOMETRIC_STRONG` (hardware fingerprint or Class 3 / 3D face unlock). |
| **Offline Passphrase Wordlist** | EFF Large Wordlist (`7,776` words, CC-BY-3.0) | Bundled offline in `assets/eff_large_wordlist.txt` (~24.6 KB compressed); sampled uniformly via `SecureRandom` (`12.925 bits/word`) up to 26 words with zero network calls. Only non-secret generator settings are persisted in preferences; generated secrets/history stay strictly in RAM. |
| **Encrypted KeePass Import** | KDBX 3.1 / 4.0 / 4.1 (`kotpass:0.13.0`) | Pure-Kotlin/JVM decryption (zero JNI `.so` binaries, zero extra permissions) with upfront TLV header safety caps (`≤ 64 MiB` file, `≤ 1 MiB` KDF dict, Argon2 `≤ 256 MiB` RAM / `≤ 64` iterations / `≤ 16` parallelism, AES-KDF `≤ 10M` rounds), XXE-free pure-Kotlin `.keyx`/`.key` parser (verifying XML v2.0 SHA-256 `Hash` headers), and `finally` buffer wiping. |
| **AliasVault Import** | `.avux` (ZIP + JSON v1.0.0) / FIDO CXF / CSV | Zero new dependencies; `32 MiB` uncompressed zip-bomb cap, strict EC P-256 private scalar bounds (`0 < d < n`), PKCS#8 DER + COSE EC2 public key derivation, and passkey deduplication. |
| **Printable PDF Emergency Sheet** | Android `PdfDocument` + ZXing QR | Zero new dependencies; gated behind Master Password / Biometric / Key File verification and `authState.isAuthenticated`, written via SAF `"wt"` mode with explicit plaintext warnings, Passkey metadata-only export (private keys are never printed), and post-export deletion reminder. |

---

## 3. Data Flow & Encryption Pipeline

```mermaid
sequenceDiagram
    autonumber
    actor User
    participant UI as Jetpack Compose UI
    participant VM as PasswordViewModel
    participant CM as CryptoManager
    participant KS as Android Keystore
    participant DB as Room SQLite DB (v8)

    Note over User, DB: Encryption Flow (Saving a Credential & Note)
    User->>UI: Enter title, username, password, notes
    UI->>VM: savePassword(title, username, plaintextPassword, plaintextNotes)
    VM->>CM: encrypt(plaintextPassword) & encrypt(plaintextNotes)
    CM->>KS: Request AES-256 SecretKey ("aipos_master_key")
    KS-->>CM: Return Hardware Key Handle
    CM->>CM: Cipher.getInstance("AES/GCM/NoPadding") + 12-byte IV per field
    CM-->>VM: Return Pair(Base64 Ciphertext, Base64 IV) per field
    VM->>DB: Insert PasswordEntry(encryptedPassword, iv, encryptedNotes, notesIv)
    DB-->>UI: Reactive Flow updated (lists show neutral "Encrypted note" preview)

    Note over User, DB: Decryption Flow (Viewing Credential)
    User->>UI: Select item detail page
    UI->>VM: getPasswordById(id)
    VM->>DB: Query PasswordEntry
    DB-->>VM: Return PasswordEntry(encryptedPassword, iv, encryptedNotes, notesIv)
    VM->>CM: decrypt(encryptedPassword, iv) & decrypt(encryptedNotes, notesIv)
    CM->>KS: Retrieve SecretKey
    CM->>CM: Init Cipher DECRYPT_MODE with per-field IV
    CM-->>VM: Return Decrypted Fields
    VM-->>UI: Display in Detail Screen / copy via ClipboardHelper
```

---

## 4. Threat Model & Mitigations

### 4.1 Threat: Device Loss, Brute Force, or Unauthorized Physical Access
- **Encryption & KDF**: Passwords, API keys, TOTP secrets, Passkey private keys, and entry notes are encrypted individually with hardware-backed AES-256-GCM. Unlocking requires the Master Password (210,000 PBKDF2 iterations), `BIOMETRIC_STRONG`, or an enrolled Local Key File.
- **Persisted Lockout**: Failed unlock attempts enforce exponential backoff (`5s`–`80s`) persisted in `EncryptedSharedPreferences`, defeating force-stop / reboot lockout bypasses.
- **Auto-Lock & 1-Tap Manual Lock**: Users can lock immediately via the Home top-bar Lock button or rely on configurable monotonic inactivity timers (`Immediately`, `1m`, `5m`, `10m`, `Never`). Static background timestamp tracking resists configuration-change bypasses, while scoped external-activity suppression keeps SAF file pickers and biometric/permission dialogs uninterrupted.
- **Keystore Portability Scope**: Because the on-device AES-256 key is hardware-bound to Android Keystore (TEE/StrongBox), **Master Password and Emergency Recovery Key** recover a lost Local Key File *on the same device*, whereas **Encrypted Backups (`.bin`)** are the recovery path for a lost phone, new device, or factory reset.

### 4.2 Threat: Keyloggers & Keyboard Personalization Leaks
- **Local Key File Unlock**: Allows unlocking the vault, Autofill sheets, and Passkey prompts via Android's Storage Access Framework document picker with zero keyboard typing and zero broad storage permissions. Generated `aipos` files carry no recognizable `.key`/`.kdbx` extension, and the non-lockout **Verify Key File** diagnostic tool verifies regenerated/backed-up files without risking brute-force lockout.
- **Incognito Keyboard (`IME_FLAG_NO_PERSONALIZED_LEARNING`)**: Applied across text inputs alongside `KeyboardType.Password` and disabled autocorrect on secret fields so keyboards (such as HeliBoard and AOSP Keyboard) never learn or suggest vault secrets.
- **Zero Plaintext in Saved Instance State**: Sensitive fields are never serialized into Android `savedInstanceState` bundles.

### 4.3 Threat: Memory Inspection & Clipboard Snooping
- **Zero-Plaintext Audit Cache (`SessionAuditCache`)**: Vault health audits evaluate breached passwords at the byte level (`PasswordBreachChecker`) and store only boolean breach flags plus ephemeral HMAC-SHA256 reuse fingerprints under a random 256-bit per-session key—never retaining decrypted plaintext passwords in RAM. The cache is wiped and its HMAC key rotated on `onStop()`, lock, and restore/import.
- **Sensitive Auto-Clearing Clipboard**: `ClipboardHelper` marks copied secrets with `ClipDescription.EXTRA_IS_SENSITIVE` (Android 13+) to hide OS clipboard previews, auto-clears standard credentials after **30 seconds**, and auto-clears copied 2FA TOTP codes after **60 seconds** (accounting for TOTP window rollover). Sequential copies cancel and reschedule prior clear timers cleanly.

### 4.4 Threat: Screen Scraping, Recent Apps Exposure & Tapjacking Overlays
- **Screen Privacy (`FLAG_SECURE`) & Theme-Matched Recent Apps**: Enabled globally by default via `WindowSecurityHelper` (single global toggle in **Settings → Security**, keeping `AuthScreen` strictly read-only while locked so no unauthenticated party can mutate security settings). Applies `FLAG_SECURE`, sets a theme-matched window background and `ActivityManager.TaskDescription` (primary + background colors: true-black `#000000` in Dark mode and clean white `#FFFFFF` in Light mode), and uses transparent system bars so Recent Apps hides all vault contents without jarring color flashes.
- **Overlay & Tapjacking Protection**: Declares `android.permission.HIDE_OVERLAY_WINDOWS` (hiding non-system overlay windows on Android 12+ / API 31+) and enforces `filterTouchesWhenObscured = true` across `MainActivity`, `AutofillAuthActivity`, `AutofillSaveActivity`, `PasskeyAuthActivity`, and modal full-screen windows such as `FullScreenNotesDialog` (which also inherits `FLAG_SECURE`, renders edge-to-edge themed bars, wraps inputs in `IncognitoInputContainer`, and keeps draft notes strictly in volatile RAM).

### 4.5 Threat: Malicious App Phishing & Unauthorized Autofill / Passkey Interception
- **Authenticated Autofill Datasets & Trusted-Browser Vault-Link Grace Cache**: `AiposAutofillService` never returns plaintext decrypted credentials in unauthenticated `FillResponse` datasets. Every suggestion requires biometric, Master Password, or Local Key File authentication via `AutofillAuthActivity` (or an active domain-scoped **45-second** monotonic grace record in `AutofillSessionCache` that expires automatically and clears immediately on `ACTION_SCREEN_OFF`, keyguard lock, or vault lock). When seeded from an unlocked in-app Website URL launch (`SessionOrigin.VAULT_URL_LAUNCH`), `AutofillSessionCache` strictly requires `reqPkg in TRUSTED_BROWSER_PACKAGES` plus same-site `webDomain` matching—preventing untrusted native apps from spoofing `ViewStructure.setWebDomain()`—and pins to the first consuming browser without ever extending the original 45-second expiration timestamp.
- **Native App Autofill Phishing Guard (`MatchTrustLevel`)**: Because AIPOS is 100% offline and cannot fetch `/.well-known/assetlinks.json`, `AutofillMatcher` classifies matches as `VERIFIED` (browser `webDomain`, exact `androidapp://<package>`, or explicitly trusted app links) vs. `UNVERIFIED_APP_HEURISTIC`. Only `VERIFIED` matches receive automatic 1-tap inline credential chips or `AutofillSessionCache` carry-over. Filling an unverified native Android app requires explicit user confirmation (**Verify Native App** displaying the calling `packageName` with **Trust & Link App**, **Fill Once**, or **Cancel**) across both picker and direct-fill flows, with revocation controls in **Settings → Security → Trusted Autofill Apps**.
- **Self-Package Exclusion & Save Prompt Controls**: Both `AiposAutofillService` and `AiposCredentialProviderService` unconditionally exclude `com.aipos.aipospm` and honor per-site/per-app **Save Prompt Exceptions**.
- **Strict Passkey Origin & Caller Verification**: `PasskeyAuthActivity` and `CredentialRequestValidator` enforce `callingAppInfo.isOriginPopulated()` + `TRUSTED_BROWSER_PACKAGES` membership whenever a caller supplies `clientDataHash` (preventing unprivileged native apps from spoofing web origins), validate `rpId` host syntax, and require a verified APK signing certificate (`android:apk-key-hash:...`) for native app passkeys without ever falling back to `"https://$rpId"`.

### 4.6 Threat: Malicious Imports, Plaintext Leftovers & Physical Emergency Sheets
- **Hardened Third-Party Importers**:
  - **KeePass `.kdbx` (`KdbxHeaderSafetyValidator` & `KdbxVaultImporter`)**: Validates outer TLV header bounds before KDF execution (refusing files `> 64 MiB`, KDF dictionaries `> 1 MiB`, Argon2 memory `> 256 MiB`, iterations `> 64`, parallelism `> 16`, or AES-KDF rounds `> 10M` to block OOM/CPU DoS), parses `.keyx`/`.key` files with an XXE-free pure-Kotlin parser (never invoking unhardened `DocumentBuilderFactory`), skips Recycle Bin and entry history, and zeroes password/key-file byte buffers in `finally`.
  - **AliasVault `.avux` (`AliasVaultImporter`)**: Enforces a `32 MiB` uncompressed ZIP limit to prevent zip bombs and validates EC P-256 private scalar ranges (`0 < d < n`) before importing passkeys.
- **Post-Import Cleanup Prompt**: Immediately after importing an unencrypted Bitwarden JSON, AliasVault `.avux`/CXF, or CSV export, AIPOS prompts the user with 1-tap SAF deletion of the source file (when supported by the provider) or reminds them to delete the plaintext export manually. Encrypted `.kdbx` imports suppress this nag because the source vault stays encrypted on disk.
- **Portable Export Guardrails (`KdbxVaultExporter` & `CsvVaultExporter`)**:
  - **Encrypted KeePass Export (`.kdbx`)**: Uses KDBX 4.0 (Argon2id — `16 MiB` memory, `4` iterations, `2` parallelism) with inner-stream encryption for passwords and `otp` TOTP URIs, enforces `>= 8`-character passwords, writes zero plaintext to flash storage, and zeroes password `CharArray` and UTF-8 byte buffers in `finally` (plus on auth loss or screen disposal).
  - **Unencrypted CSV Export (`.csv`)**: Gated behind two-stage owner re-authentication (Master Password, Biometrics, or Local Key File) plus an active authenticated session, displays an explicit plaintext warning, writes via SAF `"wt"` mode, never mutates leading `=`, `+`, `-`, or `@` characters in passwords, and prompts for immediate permanent deletion after import.
- **Printable PDF Emergency Sheet Guardrails (`EmergencyPdfExporter`)**: Requires explicit owner verification (Master Password, Biometrics, or Local Key File) plus an active authenticated session before writing via SAF `"wt"` mode, presents a plaintext warning with section opt-in toggles, never exports Passkey private keys (metadata inventory only), and displays a post-export reminder to print offline and permanently delete the PDF file.
- **Safe File Truncation on Export**: Key file, encrypted backup, `.kdbx`, `.csv`, and printable PDF writes open SAF streams in `"wt"` (write + truncate) mode so overwriting an existing file never leaves trailing bytes behind.

### 4.7 Threat: Weak Master Passwords, Breached & Reused Credentials
- **Offline Breach & Reuse Auditing**: `PasswordBreachChecker` evaluates passwords 100% offline against a bundled dataset of weak/breached passwords, while single-pass HMAC fingerprinting identifies reused passwords across entries. Blank passwords and non-weak 4–5 digit PINs are excluded from false-positive compromise flags, and users can mark intentional exceptions with per-entry **Ignore security warnings**.

---

## 5. APK Signature Verification

Official **GitHub Releases**, **Obtainium**, and **F-Droid** APKs (verified via F-Droid Reproducible Builds with `AllowedAPKSigningKeys`) all share the exact same developer signing certificate (`CN=Gin Inaba`, APK Signature Scheme v2+). Users can verify APK authenticity via [AppVerifier](https://github.com/soupslurpr/AppVerifier) / [AppVerifierBG](https://github.com/RoundSalmon4/AppVerifierBG):

```text
com.aipos.aipospm
1B:36:20:A7:EC:39:D9:B0:2B:D1:29:60:D2:43:A1:35:5E:DE:F2:13:C6:4D:50:56:FC:FC:E8:CD:50:04:B0:46
```

Or via `apksigner verify --print-certs <apk-file>`:
- **SHA-256 digest:** `1b3620a7ec39d9b02bd12960d243a1355edef213c64d5056fcfce8cd5004b046`

*Because F-Droid independently compiles AIPOS from source and verifies byte-for-byte reproducibility against the signed release APK, installs from F-Droid, GitHub Releases, and Obtainium are cryptographically identical and cross-upgradeable.*
