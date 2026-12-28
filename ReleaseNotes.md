# AIPOS Password Manager — Release Notes

## What's New in v1.9.0-beta.1 (Beta Pre-Release — Custom Fields, Multiple Websites, Separate Email, Preset App Icon Colors, Monochrome Icon Fix & Default Landing Tab)

> **Beta Pre-Release Note:** **v1.9.0-beta.1** (`versionCode = 28`) kicks off the `v1.9.0` milestone—implementing community issues **#35**, **#41**, **#43**, and **#16** with **zero new dependencies**, **zero `INTERNET`, `BLUETOOTH`, or external storage permissions** (`3.53 MiB` R8-optimized release APK), and automatic **Room `v8 → v9`** database migration. Export an encrypted backup from **Settings → Backup & Restore** before upgrading.

- **Separate Username & Email, Multiple Websites & AES-256-GCM Encrypted Custom Fields (#35):**
  - **Separate Username & Email:** Store optional **Username** and **Email** fields independently on Password entries (existing `username` entries stay untouched during `v8 → v9` migration). When both are set, Android Autofill automatically fills **Email** into email-specific inputs (`type="email"`, `autocomplete="email"`, `AUTOFILL_HINT_EMAIL_ADDRESS`) and **Username** into generic username fields, while falling back to whichever is populated—and Autofill Save preserves both fields without overwriting your username handle.
  - **Multiple Websites / URLs:** Add up to **20** Website URLs per Password entry (including `androidapp://<package>` URIs). All configured URLs participate in `AutofillMatcher` domain/subdomain/package matching, appear in vault search, and each URL on the Detail screen can be copied or opened directly in your browser with the **45-second `VAULT_URL_LAUNCH` Autofill grace window** (`#40`).
  - **Encrypted Custom Fields (Passwords & API Keys):** Add, edit, reorder (Move Up/Down), and delete up to **50** structured custom fields per entry across **4 field types** (`Text`, `Hidden`, `Date` with editable input + offline Material 3 calendar picker, and `Phone`). Both labels and values are encrypted together at rest via **AES-256-GCM** (`encryptedCustomFields` + `customFieldsIv`), held strictly in volatile RAM while editing (never written to `savedInstanceState`), wrapped in `IncognitoInputContainer`, and copied via 1-tap sensitive 30-second auto-clear Copy.
  - **Lossless Round-Trip Portability:** Email, additional websites, and custom fields round-trip across encrypted **`.bin` backups (v9)** (fully backward compatible with v1–v8 backups), **KeePass `.kdbx` import/export** (`Hidden` custom fields stored inside KDBX's inner-encrypted stream + `KP2A_URL_*` extra URLs), **Bitwarden `.json`** (all `login.uris[]` + `fields[]`), **AliasVault `.avux` / FIDO CXF `.json`**, **Bitwarden `.csv`**, and **Printable PDF Emergency Sheets** (with an opt-in **Custom Fields** checkbox).
- **Pure-Vector Adaptive `<monochrome>` Fix & 8 Preset App Icon Colors (#43, #41):**
  - Replaced the opaque white-backed raster foreground with pixel-faithful pure `<vector>` artwork and a clean transparent `<monochrome>` layer so Android 13+ Material You **Themed icons** render crisp open-ring + shield geometry without a solid block (`#43`).
  - Added an **App Icon** visual selector in **Settings → Appearance** backed by `8` `<activity-alias>` launcher presets—**Classic**, **Rose Pink**, **Ocean Blue**, **Emerald**, **Violet**, **Amber** (on clean White), plus **Obsidian** and **Dark Pink** (on `#121212` dark)—persisted and restored with encrypted `AppSettingsBackup` (`#41`).
- **Configurable Default Tab After Unlock (#16):**
  - Added **Default Tab After Unlock** (**Home**, **Passwords**, or **API Keys**) in **Settings → Appearance**, persisted locally and included in encrypted `AppSettingsBackup`.

---

## What's New in v1.8.0 (Stable Release — KeePass `.kdbx` Import & Export, CSV Export, AliasVault, Printable PDF Backup, Passphrase Generator, Full-Screen Notes & Autofill Hardening)

> **Release Summary:** **v1.8.0** is a major stable release consolidating every feature, security guardrail, and community fix from `v1.8.0-beta.1` through `v1.8.0-rc.3`—covering Issues **#21**, **#27**, **#28**, **#29**, **#30**, **#31**, **#34**, **#36**, **#37**, **#40**, and **#42**—while preserving **zero `INTERNET`, `BLUETOOTH`, or external storage permissions** (`3.14 MiB` R8-optimized release APK) and seamless Room v8 upgrade compatibility from `v1.7.0`. Export an encrypted backup from **Settings → Backup & Restore** before upgrading.

- **Portable Vault Exports — Encrypted KeePass `.kdbx` & Standard CSV (#42):**
  - **Export KeePass Database (`.kdbx`):** Exports Passwords, nested `" / "` categories, URLs, Notes, 2FA TOTP secrets (`otpauth://totp/...`), and optional API Keys (`API Keys` group) directly into a standard **KDBX 4.0 (Argon2id — `16 MiB`, `4` iterations, `2` parallelism)** database with zero plaintext written to flash storage—supporting verified single-entry **"Use Master Password"** or custom password (`>= 8` chars) and zeroing password buffers in `finally`. Compatible with KeePassDX, KeePassXC, Bitwarden, Proton Pass, Strongbox, and AIPOS.
  - **Export Unencrypted CSV (`.csv`):** Exports a universal RFC 4180 Bitwarden-compatible CSV preserving passwords verbatim (including whitespace and leading `=`, `+`, `-`, `@`), gated behind owner re-authentication (Master Password, Biometrics, or Local Key File), an explicit plaintext warning, SAF `"wt"` writing, and a post-export deletion reminder.
- **Direct Encrypted KeePass `.kdbx` & AliasVault Import (#30, #34):**
  - Import encrypted KeePass **KDBX 3.1 / 4.0 / 4.1** vaults offline (Master Password and/or `.keyx`/`.key` Key File) via pure-Kotlin **`app.keemobile:kotpass:0.13.0`** (MIT, zero JNI binaries, zero added permissions) with upfront TLV KDF DoS caps, an XXE-free key-file parser, and Recycle Bin skipping.
  - Import **AliasVault** `.avux` archives (32 MiB zip-bomb guard, folders, TOTP, custom fields, and EC P-256 WebAuthn passkeys), FIDO CXF `.json`, and `.csv` exports 100% offline.
- **Printable PDF Emergency Backup Sheet (#31):**
  - Generate paginated A4 emergency recovery PDFs offline via Android's built-in `PdfDocument` and vector ZXing 2FA QR codes (**zero new dependencies**), gated by owner re-authentication, section opt-in toggles, and plaintext cleanup reminders.
- **Advanced Password & EFF Passphrase Generator (#27, #36):**
  - Generate passwords up to **100 characters** or **3–26 word passphrases** powered by the bundled offline **EFF Large Wordlist** (`7,776` words, CC-BY-3.0), with character exclusions, custom separators & grouping (including **`None`**), live manual editing (up to `512` chars) with word-by-word dictionary verification and bit-level entropy, direct launch from Add/Edit Password, and persisted non-secret preferences.
- **Full-Screen Encrypted Notes & Direct Edit (#28):**
  - Expand or directly edit AES-256-GCM encrypted notes full-screen right from Detail views (`[Edit] [Expand] [Copy]`) or Add/Edit forms, with edge-to-edge themed bars, monospace mode, incognito keyboard, `FLAG_SECURE` inheritance, and 30s auto-clear Copy.
- **45s Vault-Link Autofill Grace Window, Native App Phishing Guard & SPA/GeckoView Fixes (#21, #40):**
  - Opening a saved `http(s)` website link from Password Details seeds a 45-second domain-scoped grace window restricted strictly to verified browsers (`TRUSTED_BROWSER_PACKAGES`) and wiped immediately on screen-off or lock.
  - Automatic 1-tap inline credential chips are restricted to Verified Matches (`webDomain`, `androidapp://`, or explicitly linked native apps), prompting **Verify Native App** (**Trust & Link App** / **Fill Once** / **Cancel**) for heuristic native app matches—manageable in **Settings → Security → Trusted Autofill Apps** and backed up in encrypted v8 backups.
  - Detects CSS/Tailwind-collapsed and GeckoView `defaultDimensions` hidden `display:none` Step-1 password inputs (`buymeacoffee.com/login` in WebLibre/Chromium) and isolates SPA Step-2 password datasets (`Password • <Site>`), plus fixes Android `InputType` class-mask collisions on Contacts/URL fields.
- **Clean Global Screen Privacy & Read-Only Lock Screen (#37 / #29):**
  - Keeps **Screen Privacy (`FLAG_SECURE`)** as one global switch in **Settings → Security** (`ON` by default everywhere) with a clean, strictly read-only Lock Screen (`AuthScreen`).

---

## What's New in v1.8.0-rc.3 (Release Candidate 3 — Portable Encrypted KeePass `.kdbx` & Standard CSV Vault Export)

> **Release Candidate Note:** **Release Candidate 3** for **v1.8.0**, adding portable **Encrypted KeePass (`.kdbx`)** and **Standard Unencrypted CSV (`.csv`)** vault exports under **Settings → Backup & Restore** (**#42**)—with **zero new dependencies** and **zero `INTERNET`, `BLUETOOTH`, or storage permissions** (**3.1 MiB** release APK). Export an encrypted backup from **Settings → Backup & Restore** before upgrading.

- **Encrypted KeePass Database Export (`.kdbx`) (#42):**
  - Export your vault directly to a standard **KDBX 4.0 (Argon2id — `16 MiB` memory, `4` iterations, `2` parallelism)** database powered by the already-bundled pure-Kotlin `app.keemobile:kotpass` library, with **zero plaintext written to flash storage**.
  - Supports both a verified single-entry **"Use Master Password"** option and a confirmed custom export password (`>= 8` characters), keeping password buffers strictly in volatile RAM and zeroing them in `finally`.
  - Reconstructs nested KeePass group trees from `" / "`-delimited categories, encrypts passwords and `otpauth://totp/...` 2FA secrets inside the inner KDBX cipher stream, and optionally nests API Keys under an **`API Keys`** group (without double-nesting on re-export). Directly importable into **KeePassDX**, **KeePassXC**, **Bitwarden**, **Proton Pass**, **Strongbox**, and **AIPOS** itself.
- **Standard Unencrypted CSV Export (`.csv`) (#42):**
  - Export a universal RFC 4180 **Bitwarden-compatible CSV** (`folder,favorite,type,name,notes,fields,reprompt,login_uri,login_username,login_password,login_totp`), directly importable into **Bitwarden**, **KeePassXC**, **KeePassDX**, **1Password**, **Proton Pass**, web browsers, and **AIPOS** itself.
  - Preserves passwords verbatim (including leading/trailing spaces and leading `=`, `+`, `-`, `@` characters), exports 2FA secrets as standard `otpauth://totp/...` URIs, and optionally exports API Keys as login rows.
  - Gated behind two-stage **owner re-authentication** (Master Password, Biometrics, or Local Key File), an explicit unencrypted plaintext warning, SAF `"wt"` safe truncation writing, and a post-export permanent deletion reminder.

---

## What's New in v1.8.0-rc.2 (Release Candidate 2 — GeckoView / WebLibre Hidden Step-1 Password Autofill Fix)

> **Release Candidate Note:** **Release Candidate 2** for **v1.8.0**, fixing the remaining **GeckoView / WebLibre** Step-1 hidden-password edge case on single-page 2-step logins such as `buymeacoffee.com/login` (**#21**)—with **zero `INTERNET`, `BLUETOOTH`, or storage permissions** (**3.1 MiB** release APK). Export an encrypted backup from **Settings → Backup & Restore** before upgrading.

- **GeckoView / WebLibre `display:none` Step-1 Password Fix (#21):**
  - Mozilla GeckoView strips intermediate `<div style="display:none">` wrappers from Android's `AssistStructure` and replaces empty `0×0` `getBoundingClientRect()` bounds on hidden inputs with full-viewport `defaultDimensions` (e.g., `1080 × 2100`), previously causing Step 1 on sites like `buymeacoffee.com/login` to pre-fill and lock the hidden password box before the site cleared and revealed it on Step 2.
  - `AutofillStructureParser` now detects GeckoView's full-surface `defaultDimensions` placeholder bounds on non-focused password inputs (`height >= 300 && height >= focusedHeight * 4`), filling **only Email** on Step 1 so tapping the newly revealed Password box on Step 2 cleanly triggers Android Partition 2 and offers **`Password • <Site>`** for an instant 1-tap fill inside the 45-second grace window.

---

## What's New in v1.8.0-rc.1 (Release Candidate 1 — 45s Vault-Link Autofill Grace Window, SPA Step-2 Hardening & Clean Global Screen Privacy)

> **Release Candidate Note:** **Release Candidate 1** for **v1.8.0**, consolidating all features from `v1.8.0-beta.1` and `v1.8.0-beta.2` while adding **#40**, hardening **#21** for React/SPA 2-step logins, and simplifying **Screen Privacy** (**#37** / **#29**) back to a single global switch—with **zero `INTERNET`, `BLUETOOTH`, or storage permissions** (**3.1 MiB** release APK). Export an encrypted backup from **Settings → Backup & Restore** before upgrading.

- **45-Second Autofill Grace Window for Links Opened from AIPOS (#40):**
  - Tapping **Open in Browser** (`OpenInNew`) on a saved credential's `http://` or `https://` Website URL inside **Password Details** seeds a 45-second domain-scoped grace window (`AutofillSessionCache`), so tapping the AIPOS inline chip in your browser fills immediately without asking you to unlock a second time.
  - **Strict Browser-Only Guard:** Vault-link grace sessions are restricted exclusively to verified browsers in `TRUSTED_BROWSER_PACKAGES` visiting the same-site domain (preventing untrusted native apps from spoofing `ViewStructure.setWebDomain()`), pin to the consuming browser without extending the 45-second TTL, skip note-only entries, and wipe immediately on screen-off, device lock, or vault lock.
- **SPA Step-2 Autofill Dataset Isolation (#21):**
  - On single-page 2-step login flows (such as `buymeacoffee.com/login`) where `#user_email` stays mounted and populated above the newly revealed `#password` input, Step 2 targets `[passwordId]` cleanly (`Password • <Site>`) without re-injecting `usernameId` when the email already matches or Step 1 already completed—preventing Chromium Partition-1 `AutofillId` collisions and React `onChange` Step-2 resets, while still updating both fields on standard 1-page logins or when choosing a different account.
- **Clean Global Screen Privacy & Read-Only Lock Screen (#37 / #29):**
  - Simplified **Screen Privacy** back to **one global switch** under **Settings → Security** (`ON` by default everywhere; removed the extra `"Always Protect Lock Screen"` sub-toggle while preserving full backward compatibility when restoring `v1.8.0-beta.1`/`.2` encrypted v8 backups).
  - Removed the Lock Screen privacy chip so `AuthScreen` stays uncluttered, non-overlapping, and strictly read-only while locked (matching KeePassDX, Bitwarden, and Aegis).

---

## What's New in v1.8.0-beta.2 (Beta Pre-Release — Direct KeePass .kdbx & AliasVault Import, Printable PDF Emergency Sheet, Native App Autofill Phishing Guard & UI Polish)

> **Beta Testing Note:** Second beta for **v1.8.0**, resolving community issues **#28** (follow-up), **#30**, **#31**, **#34**, **#36**, and **#37**, plus the **Native App Autofill Phishing Guard**—while maintaining **zero `INTERNET`, `BLUETOOTH`, or storage permissions** (**3.1 MB** release APK). Export an encrypted backup from **Settings → Backup & Restore** before upgrading.

- **Direct Encrypted KeePass `.kdbx` Import (#30):**
  - Import encrypted KeePass **KDBX 3.1 / 4.0 / 4.1** vaults directly from **Settings → Backup & Restore → Import Vault** with **Master Password** and/or optional **Key File** (`.keyx` XML v2.0, `.key` XML v1.0, 64-char hex, 32-byte raw, or arbitrary file fallback)—eliminating any plaintext `.csv` file on flash storage.
  - Powered by pure-Kotlin **`app.keemobile:kotpass:0.13.0`** (MIT license, zero native JNI binaries, zero network/storage permissions).
  - Imports entries, folders/categories, URLs, encrypted notes, and TOTP secrets (`otp` attribute), while automatically skipping Recycle Bin entries and historical entry revisions.
  - **Hardened Upfront Parsing:** `KdbxHeaderSafetyValidator` inspects outer KDBX TLV headers before allocation (capping file size ≤ 64 MiB, KDF dictionary ≤ 1 MiB, Argon2 memory ≤ 256 MiB, iterations ≤ 64, parallelism ≤ 16, AES-KDF rounds ≤ 10M), parses `.keyx`/`.key` files with an XXE-free pure-Kotlin parser (verifying XML v2.0 4-byte SHA-256 `Hash` headers), zeroes password/key-file buffers in `finally`, and suppresses the plaintext cleanup prompt for encrypted `.kdbx` sources.
- **AliasVault Credentials & Passkeys Import (#34):**
  - Added 100% offline import for **AliasVault** `.avux` archives (`manifest.json` v1.0.0 with 32 MiB zip-bomb protection, hierarchical folders, TOTP secrets, custom fields preserved in Notes, and **WebAuthn/FIDO2 EC P-256 passkeys** converted cleanly to PKCS#8 DER + COSE EC2 with strict scalar bounds validation and deduplication), **FIDO CXF `.json`** passkey exports, and **AliasVault `.csv`** files—with clear instructions if an encrypted `.avex` archive is selected.
- **Printable PDF Emergency Backup Sheet (#31):**
  - Export a clean, paginated A4 emergency recovery PDF from **Settings → Backup & Restore → Export Printable PDF** using Android's built-in **`android.graphics.pdf.PdfDocument`** and existing vector ZXing QR renderer (**zero new dependencies**).
  - Gated behind **Master Password**, **Biometrics**, or **Local Key File** verification with an explicit plaintext security warning, per-section checkboxes (Passwords, API Keys, Passkey Metadata-only inventory, Notes, 2FA Secrets, and scannable 2FA QR Codes), full multi-page note pagination, `"wt"` SAF file writing, and a post-export reminder to print offline and permanently delete the PDF.
- **Native App Autofill Phishing Guard & Trusted Apps:**
  - Distinguishes **Verified Matches** (`webDomain` in trusted browsers, exact `androidapp://<package>`, or explicitly trusted app links) from **Unverified Heuristic App Matches** in `AutofillMatcher`.
  - Only Verified Matches appear as automatic 1-tap inline credential chips or reuse `AutofillSessionCache`. When filling an unverified native app, AIPOS prompts **Verify Native App** (**Trust & Link App** / **Fill Once** / **Cancel**) across both picker and direct-fill flows.
  - Manage linked apps anytime under **Settings → Security → Trusted Autofill Apps** (backed up inside encrypted v8 `AppSettingsBackup`).
- **Generator Direct Navigation, 26-Word Passphrases & Persisted Preferences (#36):**
  - Tapping **Generate Password** in Add/Edit Password now opens the full **Password & Passphrase Generator** directly (removing the redundant Tune button).
  - Raised Passphrase word count maximum from `12` → **`26` words** and manual edit input limit from `256` → **`512` characters**.
  - Non-secret generator settings (mode, length, word count, character toggles, exclusions, separator, grouping) now persist across app restarts (passwords and history are never saved).
- **Notes Action Alignment & Edge-to-Edge Full-Screen Polish (#28):**
  - Reordered Notes card header icons in Password & API Key Detail views to **`[Edit]` `[Expand]` `[Copy]`** so **Copy** aligns cleanly at the far right with other detail fields.
  - Made `FullScreenNotesDialog` truly edge-to-edge with theme-matched transparent status/navigation bars and smooth bottom-bar IME inset handling.
- **One-Way Lock Screen Privacy Shield (#37):**
  - When general **Screen Privacy** is currently OFF, the Lock Screen (`AuthScreen`) displays a compact top-right **"Screen Privacy Off • Enable"** chip for 1-tap re-hardening—strictly one-way (`OFF → ON` only) so an unauthenticated person holding a locked phone can never downgrade `FLAG_SECURE`.

---

## What's New in v1.8.0-beta.1 (Beta Pre-Release — Passphrase Generator, Full-Screen Encrypted Notes, Lock Screen Privacy & SPA Autofill Fix)

> **Beta Testing Note:** First beta for **v1.8.0**, resolving community issues **#27**, **#28**, and **#29**, plus the **Buy Me a Coffee** SPA hidden-password Autofill fix—with **zero new dependencies** and **zero `INTERNET`, `BLUETOOTH`, or storage permissions** (**2.93 MB** release APK). Export an encrypted backup from **Settings → Backup & Restore** before upgrading.

- **Advanced Password & Passphrase Generator (#27):**
  - **Length up to 100 Characters:** Expanded password length slider (`8`–`100`) with smooth dragging and 1-character `−`/`+` steppers.
  - **Password / Passphrase Mode Toggle:** Segmented switch powered by the bundled offline **EFF Large Wordlist** (`7,776` curated English words, CC-BY-3.0, ~24.6 KB compressed in APK), with configurable word count (`3`–`12`), capitalization, and optional random number inclusion.
  - **Excluded Characters & Ambiguous Preset:** Exclude arbitrary characters (plus a 1-tap `O0oIl1|` ambiguous toggle) with safe empty-pool protection.
  - **Separator & Grouping (including `None`):** Choose `None`, `-`, `_`, `.`, `Space`, or a `Custom` character for both passphrases and every-`2..10`-character grouped passwords (e.g., `XXXX-XXXX-XXXX-XXXX`).
  - **Live Manual Editing, Wordlist Verification & Bit-Level Entropy:** Tap directly inside the generated password/passphrase to edit it manually with live cryptographic entropy recalculation (`bits` + 5-tier robustness bar) and green/amber dictionary-match badges checking every passphrase word against the offline EFF wordlist.
- **Full-Screen Encrypted Notes & Direct Edit (#28):**
  - Added a secure full-screen Notes viewer and editor (`FullScreenNotesDialog`) inheriting `FLAG_SECURE`, enforcing overlay/tapjacking protection and incognito keyboard (`IME_FLAG_NO_PERSONALIZED_LEARNING`), with selectable text, optional **Monospace (`</>`)** toggle, 1-tap Copy (30s auto-clear), live line/character counts, and unsaved-changes confirmation.
  - Added **Copy**, **Expand (`OpenInFull`)**, and direct **Edit (pencil)** buttons right on the **Notes** card header in Password & API Key Detail views (plus a quick `"Tap to add encrypted notes"` row when empty) so edits save encrypted in place without losing your scroll position—and added a **Full Screen** expand button in Add/Edit screens.
- **Granular Lock Screen Privacy Control (#29):**
  - **Screen Privacy** remains **ON** by default everywhere. When switched **OFF** in Settings, an **"Always Protect Lock Screen"** sub-toggle (default **ON**) appears so lock, setup, and Autofill/Passkey unlock screens remain protected from screenshots and Recent Apps previews unless explicitly turned off. Backed up inside encrypted v8 `AppSettingsBackup`.
- **Autofill SPA & Contacts/URL Input Fixes (#21):**
  - Hardened `AutofillStructureParser` with structured CSS declaration parsing, CSS/Tailwind collapse utility classes (`opacity-0`, `max-h-0`, `h-0`, `w-0`, `invisible`, `scale-y-0`, `pointer-events-none`, `collapse` without `show`, `inert`), and single-axis collapsed clipping-ancestor checks so Step 1 fills only Email on single-page login flows (such as `buymeacoffee.com/login`) and Step 2 cleanly offers **`Password • <Site>`** when the password box slides open.
  - Fixed an Android `InputType` class-mask collision (`TYPE_TEXT_VARIATION_URI` / `TYPE_DATETIME_VARIATION_DATE` sharing `0x10` with `TYPE_NUMBER_VARIATION_PASSWORD`, and `TYPE_DATETIME_VARIATION_TIME` sharing `0x20` with `TYPE_TEXT_VARIATION_EMAIL_ADDRESS`) so Website/URL and Date/Time fields (e.g., AOSP Contacts) never trigger bogus "Save password to AIPOS?" prompts.

---

## What's New in v1.7.0 (Stable Release — Material 3 Overhaul, Encrypted Notes at Rest, Local Key File Unlock, Offline Passkeys & Autofill Polish)

> **Release Summary:** **v1.7.0** is a major stable release consolidating every feature, security hardening pass, and community fix from `v1.7.0-beta.1` through `v1.7.0-rc.1`—including Issues **#21**, **#22**, **#23**, **#24**, **#25**, and **#26**—while preserving **zero `INTERNET`, `BLUETOOTH`, or storage permissions** and shrinking the release APK to **2.8 MB**. Export an encrypted backup from **Settings → Backup & Restore** before upgrading.

- **Security Hardening & Encrypted Notes at Rest (Room v7 → v8):**
  - **AES-256-GCM Encrypted Notes:** Password and API Key notes are encrypted individually at rest (`encryptedNotes` + `notesIv`) via hardware-backed Android Keystore keys; legacy plaintext notes migrate automatically on first launch and list cards display a neutral `"Encrypted note"` label.
  - **210,000-Iteration PBKDF2 & Persisted Lockout:** Master Password, Local Key File, and Emergency Recovery Key verifiers use OWASP-recommended 210,000 PBKDF2-HMAC-SHA256 iterations (auto-upgrading legacy 120k verifiers on unlock) with exponential lockout (`5s`–`80s`) persisted across restarts and reboots.
  - **Zero-Plaintext Audit Cache (`SessionAuditCache`):** Background vault audits use a random 256-bit ephemeral HMAC-SHA256 key (wiped and rotated on `onStop()` / lock) with byte-level breach checking—retaining zero plaintext passwords in RAM.
  - **Overlay & Tapjacking Defense:** Enforces `HIDE_OVERLAY_WINDOWS` (Android 12+) and `filterTouchesWhenObscured` across `MainActivity`, `AutofillAuthActivity`, `AutofillSaveActivity`, and `PasskeyAuthActivity`.
  - **Passkey Origin-Binding Hardening:** Strictly verifies Android 14+ `CredentialManager` `isOriginPopulated()`, trusted browser membership (including Fennec F-Droid and IronFox), `rpId` syntax, and APK signing certificates before signing WebAuthn assertions or registrations.
  - **1-Tap Vault Lock (#24):** Lock icon in the Home screen top bar locks the vault immediately and flushes session caches.
- **Local Key File Unlock (#23):**
  - Unlock the vault, Autofill sheets, and Passkey prompts without typing on a keyboard via an extensionless 512-bit printable UTF-8 `aipos` file (86 URL-safe Base64 chars, no BOM/newline, optional masked backup card) or any existing local file (e.g. KeePassDX `.keyx`), hashed as exact raw bytes with a non-lockout **Verify Key File** diagnostic tool in Settings.
- **Material 3 Overhaul, Theme-Matched Splash & Recent Apps (#25 & #26):**
  - Full Material 3 tonal surface hierarchy, **System / Light / Dark** themes + Android 12+ **Dynamic Color**, smooth flicker-free 240ms shared-axis navigation transitions, non-accidental-dismiss **What's New** sheet, and an optional **Startup Splash Screen** toggle under **Settings → Appearance**.
  - Startup splash screens and `FLAG_SECURE` Recent Apps privacy cards follow your System or in-app Light / Dark theme (persisted via Android 12+ `UiModeManager.setApplicationNightMode`): true-black (`#000000`) + transparent white logo in Dark mode, and clean white (`#FFFFFF`) + transparent black logo in Light mode.
- **Google-Style Autofill, 2-Step Logins, 6-Box 2FA & Save Exceptions (#21):**
  - Android 11+ inline keyboard chips (`Gboard`, `HeliBoard`, `SwiftKey`, `Samsung Keyboard`), 45-second domain-scoped 2-step login grace cache with **`Password • <Site>`** Step 2 chips, single & 6-box split 2FA/TOTP autofill (including per-box digit fill on isolated `maxlength="1"` forms like `posteo.de` plus 60s clipboard auto-clear with paste hint), inline **Suggest strong password**, and full FOSS browser support (`WebLibre`, `Fennec F-Droid`, `IronFox`, `Cromite`, `Vanadium`, etc.).
  - Self-package exclusion (`com.aipos.aipospm`), per-site/per-app **Save Prompt Exceptions** (in Save sheet & Settings, respected by both Autofill and CredentialManager), and changed PIN/password update prompts on new-PIN/change-password screens (with Biometric, Master Password, or Key File verification).
- **100% Offline Android 14+ Passkeys, Encrypted v8 Backups & Bitwarden JSON Import (#22):**
  - Offline ES256 (P-256) WebAuthn/FIDO2 Passkey & Credential Manager provider (with Android 14/15 settings intent fallback and 1-tap AAGUID copy), Bitwarden unencrypted `.json` import (logins + `fido2Credentials` passkeys + notes + folders + TOTP) with post-import plaintext cleanup prompts, and v8 Encrypted Backups (210k PBKDF2, app preferences, first-launch Setup restore, and single-entry verified **"Use Master Password"** export mode).
- **Zero-Permission Updates & Support Links:**
  - Offline **What's New**, **GitHub Releases**, **F-Droid**, **Obtainium** (`obtainium://add/...`), and optional **Sponsor on GitHub** / **Buy Me a Coffee** links in **Settings → About**—all opening externally with zero internet permissions.

---

## What's New in v1.7.0-rc.1 (Release Candidate 1 — Autofill Save Exceptions, Manual Lock, True-Black Recents & Smooth Transitions)

> **Release Candidate Note:** This is **Release Candidate 1** for **v1.7.0**—freezing the feature set from betas 1–8 and resolving community issues **#21**, **#23** (copy clarity), **#24**, and **#25**, plus UI transition & "What's New" sheet polish—while maintaining **zero `INTERNET` or `BLUETOOTH` permissions**. Please export an encrypted backup from **Settings → Backup & Restore** before upgrading.

- **Manual 1-Tap Vault Lock (#24):**
  - Added a **Lock** icon button right next to the Settings gear in the Home screen top bar to lock the vault immediately before the auto-lock timeout expires (wiping session caches and returning straight to the lock screen).
- **True-Black (`#000000`) Recent Apps Privacy Screen (#25):**
  - Paired **Screen Privacy (`FLAG_SECURE`)** with a true-black `#000000` `windowBackground`, night theme (`values-night/themes.xml`), transparent system bars, and `ActivityManager.TaskDescription` colors so Android's Recent Apps switcher renders a clean pure-black privacy card instead of a bright white placeholder with grey bars.
- **Autofill Polish, Self-Exclusion & Per-Site Save Exceptions (#21):**
  - **Self-Package Exclusion:** AIPOS now ignores its own screens (`com.aipos.aipospm`) in `AiposAutofillService` so it never prompts `"Do you want to save the password?"` inside AIPOS's own Backup Export or Settings dialogs.
  - **Per-Site / Per-App Save Prompt Exceptions:** Added a **"Don't ask again for `<site/app>`"** button on AIPOS's Save Password sheet and a **Save Prompt Exceptions** manager under **Settings → Security** (view, remove, or manually add domains/packages, also backed up inside encrypted v8 `AppSettingsBackup`).
  - **Amazon DE Step 2 Pill Label:** Focusing the password box or continuing within the 45-second 2-step grace window now reliably labels the inline chip **`Password • <Site>`**, even when GeckoView/WebLibre exposes a ghost prior email input.
  - **Posteo.de 6-Box Split TOTP (GeckoView/WebLibre):** Expanded split 6-box OTP detection to handle GeckoView's sparse `AssistStructure` (no page headings, stripped `maxlength`/`inputmode`, or initially `readonly`/`disabled` sibling boxes 2–6).
- **Faster Backup Export with "Use Master Password" (#21):**
  - Added a **"Use Master Password"** checkbox on the **Set Backup Password** export dialog: enter your Master Password **once** (no confirm box needed), verified against your vault's Master Password hash before encrypting so typos can't lock you out of your backup—without ever storing your plaintext Master Password. Also fixed inverted eye visibility icons on the custom backup password inputs.
- **Smooth Navigation Transitions, "What's New" Sheet & Key File Copy Polish (#23):**
  - Wrapped `NavHost` in an opaque themed `Surface`, refined navigation animations to crisp 240ms Material 3 subtle shared-axis transitions (eliminating black flashes between screens), and offloaded Settings provider-status IPC checks to `Dispatchers.IO`.
  - Disabled accidental swipe-to-dismiss gestures on the **What's New** bottom sheet and added an explicit top-right **Close (`X`)** button so reading/scrolling highlights never closes the sheet unexpectedly.
  - Clarified raw-byte hashing (no trimming/normalization), Generated vs. Imported key files, and device-key vs. Encrypted Backup recovery scope inside **Settings → Local Key File Unlock**.

---

## What's New in v1.7.0-beta.8 (Beta Pre-Release — Security Hardening, Encrypted Notes at Rest & Local Key File Polish)

> **Beta Testing Note:** This eighth beta build introduces **Room schema v8** (AES-256-GCM encryption of all `notes` at rest), **OWASP 210,000-iteration PBKDF2** transparent KDF upgrades, **overlay/tapjacking protection**, a **zero-plaintext HMAC vault audit cache**, **post-import plaintext cleanup prompts**, and community improvements to **Local Key File Unlock (#23)**—while keeping **zero `INTERNET` or `BLUETOOTH` permissions**. Please export an encrypted backup from **Settings → Export Encrypted Backup** before installing.

- **Encrypted Notes at Rest (Room v7 → v8):**
  - Password and API Key notes are now encrypted individually with **AES-256-GCM** using hardware-backed Android Keystore keys and unique per-entry random IVs (`encryptedNotes` + `notesIv`).
  - Existing vaults migrate automatically on first launch (`MIGRATION_7_8`), encrypting every legacy non-empty note and wiping the old plaintext column to `""`. List and Trash cards now display a neutral `"Encrypted note"` indicator instead of leaking note previews.
- **Local Key File Unlock Enhancements (#23):**
  - **Extensionless Default Filename (`aipos`):** Generated key files now default to `"aipos"` (no `.key` extension) via `application/x-aipos` so automated `*.key` / `*.kdbx` / `*.wallet` scanners don't flag them, and Android 10+ overwrites safely truncate existing files (`"wt"`).
  - **Printable 512-Bit UTF-8 Key Content:** Generated key files now contain **86 unpadded URL-safe Base64 ASCII characters** (512 bits of CSPRNG entropy, pure UTF-8 with no BOM, no trailing newline, and no spaces) so you can back up the exact string and regenerate the file byte-for-byte if lost—with an optional masked **Key File Text Backup** reveal/copy card (clipboard stays untouched unless you tap Copy). Existing binary `.key` / `.keyx` and arbitrary local files remain 100% supported.
  - **Non-Lockout "Verify Key File" Diagnostics:** Test any backed-up or regenerated file inside **Settings → Security → Local Key File Unlock** without locking the vault or risking lockout—clearly distinguishing **Valid Key File**, **Formatting Drift** (secret matches, but extra UTF-8 BOM, trailing newline, or spaces were detected), **Wrong Key File**, and **Damaged/Unreadable File**.
- **Overlay & Tapjacking Protection:**
  - Enabled `Window.setHideOverlayWindows(true)` (Android 12+ via normal AOSP `HIDE_OVERLAY_WINDOWS` permission) and `decorView.filterTouchesWhenObscured = true` (API 24+) across `MainActivity`, `AutofillAuthActivity`, `AutofillSaveActivity`, and `PasskeyAuthActivity`.
- **Zero-Plaintext Session Audit Cache:**
  - Replaced in-memory plaintext password caching during background vault audits with `SessionAuditCache`, storing only `(hmacHex, isBreached, isAuditable)` under a random 256-bit ephemeral HMAC key (zeroed and rotated on `onStop()` / vault lock), with byte-level breach checking and immediate `ByteArray` wiping.
- **210,000-Iteration PBKDF2 Upgrade & Post-Import Plaintext Cleanup:**
  - Upgraded Master Password, Local Key File, and Emergency Recovery Key KDF derivation from `120,000` to **OWASP-recommended `210,000` PBKDF2-HMAC-SHA256 iterations**, transparently re-salting and upgrading legacy 120k verifiers on next successful unlock.
  - Added a post-import security prompt after CSV / Bitwarden JSON imports offering 1-tap SAF deletion of the unencrypted export file on device storage (when supported by the document provider), and hardened encrypted backup overwrites with `"wt"` truncation.

---

## What's New in v1.7.0-beta.7 (Beta Pre-Release — Local Key File Unlock, Bitwarden Passkey Import & Autofill Polish)

> **Beta Testing Note:** This seventh beta build resolves community issues #21 (follow-up), #22, and #23—adding Local Key File Unlock, full Bitwarden JSON Passkey import, and fixing Amazon DE Step 2 & Posteo.de 6-box 2FA Autofill—while maintaining **zero `INTERNET` or `BLUETOOTH` permissions**.

- **Local Key File Unlock (#23):**
  - Unlock your AIPOS vault, Autofill sheets, and Passkey prompts by selecting a local key file via Android's Storage Access Framework—**zero keyboard typing** (immune to software keyloggers) and **zero extra permissions**.
  - Configure under **Settings → Security → Local Key File Unlock** (Master Password gated): generate a fresh 512-bit `.key` file (`aipos-vault.key`) or enroll any existing local file (such as a KeePassDX `.keyx` file). Only the salted PBKDF2-HMAC-SHA256 hash of the file's SHA-256 digest is stored in `EncryptedSharedPreferences`, protected by the shared brute-force lockout; your Master Password and Emergency Recovery Key always remain available as fallback.
- **Bitwarden JSON Passkey (`fido2Credentials`) Import (#22):**
  - Unencrypted Bitwarden JSON exports now import FIDO2/WebAuthn ECDSA P-256 passkeys from `items[].login.fido2Credentials[]` alongside logins, TOTP secrets, folders, and secure notes.
  - Handles Bitwarden's UUID (`guidToRawFormat`), `b64.`-prefixed, and raw Base64/Base64Url `credentialId` encodings, validates P-256 PKCS#8 private keys, extracts embedded COSE EC2 public keys, skips duplicates automatically on re-import, and keeps passkey-only Bitwarden items out of the Passwords list.
- **Amazon DE Step 2 & Posteo.de 6-Box 2FA Autofill Fixes (#21):**
  - Filtered non-text HTML elements (`<input type="checkbox">` such as Amazon's `"Passwort einblenden"`, `<input type="hidden">`, `<label>`, `<a>`, `<button>`), propagated hidden ancestor containers (`aok-hidden`, `display:none`, `0×0` bounds), and ensured Step 2 password-only chips reliably show **`Password • <Site>`** without falsely showing `"Suggest strong password"`.
  - Stopped `AiposAutofillService.onDestroy()` from clearing `AutofillSessionCache` during Android's ~5-second idle service unbind between Step 1 (`/ap/signin`) and Step 2 (`/ax/claim`), moving the `ACTION_SCREEN_OFF` clear observer to a single process-wide `applicationContext` receiver so the 45-second same-domain grace window survives cleanly while still wiping immediately on screen-off, keyguard lock, or vault lock.
  - Fixed 6-box split numeric TOTP autofill on sites like `posteo.de`: evaluated OTP keywords (including German `"Einmal-Passwort"` and `"One-time password"`) before password detection, expanded single-char & numeric HTML box detection (`type="number"`, `inputmode="numeric"`, `max="9"`, `size="1"`, `pattern="[0-9]"`), and added anchored + 2FA page-context split-box resolution so all 6 digits fill in one tap.

---

## What's New in v1.7.0-beta.6 (Beta Pre-Release — Autofill 2-Step / Save Prompt Polish & Smooth Drag Reorder)

> **Beta Testing Note:** This sixth beta build addresses follow-up community feedback on Issues #19 and #21—refining 2-step login autofill (including Amazon DE's visible password box), making Save Prompt suppression reliable for localized Android apps & homepages, and perfecting long-press drag-and-drop.

- **Amazon DE & 2-Step Password Autofill Improvements (#21):**
  - `isPasswordField` now checks HTML `placeholder` / `aria-label` attributes and localized keywords (`passwort`, `passcode`, `contraseña`, `mot de passe`, `пароль`), so sites like `amazon.de` that default `"Passwort einblenden"` (show password / `type="text"`) to ON are reliably detected as password inputs.
  - Step 2 password-only inline chips now clearly display **`Password • <Site>`** (with the username/email as subtitle) so it's unmistakable that 1 tap fills your saved password directly with zero duplicate Master Password prompt via the 45-second grace window.
  - Scoped `isNewPasswordFlow` strictly to the active visible target form so hidden sign-up/reset modals elsewhere in the DOM no longer trigger false `"Suggest strong password"` chips or unwanted Save prompts.
- **Reliable Save Prompt Suppression & Localized App Matching (#21):**
  - Fixed `androidapp://<package>` exact package matching in `AutofillMatcher` so saved Android app entries match reliably regardless of system language (e.g., German `"Einstellungen"` for `com.android.settings`).
  - `onSaveRequest` now checks already-saved passwords even when `username` is blank (such as PIN-only screens), and `SaveInfo` is suppressed for unknown browser domains (`webDomain == null`) and OS system PIN packages once saved.
- **Expanded 2FA / TOTP Field Detection (#21):** Added additional German & English 2FA keywords (`prüfcode`, `verifizierungscode`, `einmal-code`, `tan`, `6-stellig`, `6-digit`, `authenticator`, `code eingeben`, `confirmation code`) so more second-page 2FA forms offer a 1-tap `2FA Code • <Site>` chip directly in the keyboard strip.
- **Smooth Long-Press Drag-and-Drop (#19):**
  - Fixed the top-item (`index == 0`) scroll jump when dragging the first entry down by preserving `LazyColumn`'s viewport scroll anchor across index-0 swaps.
  - Pinned the dragged card's Y offset directly to live finger coordinates and synced swaps continuously during smooth ramped edge auto-scrolling so the card stays locked at finger level even when scrolling past multiple screens and back up.

---

## What's New in v1.7.0-beta.5 (Beta Pre-Release — Autofill Stability & Precision Hotfix)

> **Beta Testing Note:** This quick hotfix builds on `v1.7.0-beta.4` (Material 3 overhaul, 2.8 MB R8 build, security hardening) to fix a background Autofill crash and eliminate unwanted credential suggestions in chat and search boxes.

- **Fixed Background Autofill Crash (e.g., Facebook Messenger on Android 16):** Hardened `AutofillStructureParser` against `null` elements inside Java `autofillHints` arrays and `htmlInfo.attributes` pairs, replaced recursive `AssistStructure` traversal with a bounded iterative stack (`4096`-node cap), moved parsing off the Main Thread, and guarded `FillCallback` calls with a `CoroutineExceptionHandler`.
- **Stopped Autofill Suggestions on Chat, Reply & Search Boxes:** Tightened field detection so generic `EditText` fields, multi-line message composers, URL bars, and search inputs no longer trigger password/email suggestions unless a password field is on screen or you explicitly invoke manual Autofill (long-press → *Autofill*). Explicit 1-step, 2-step (Amazon/Google/eBay), and 2FA/OTP logins continue to trigger automatically.

---

## What's New in v1.7.0-beta.4 (Beta Pre-Release — Material 3 Overhaul, 2.8 MB R8 Optimization & Security Hardening)

> **Beta Testing Note:** This fourth beta build introduces a full **Material 3 / Material You** redesign, our first **R8-optimized release build (16 MB → 2.8 MB)** with ART Baseline Profiles, large-vault scroll optimizations, and credential security hardening—while keeping **zero `INTERNET` or `BLUETOOTH` permissions**. Please keep a recent encrypted backup from **Settings → Export Backup** before upgrading.

- **Material 3 & Material You Overhaul:** Redesigned every screen with full Material 3 tonal surface hierarchy (`surfaceContainer*`), grouped Settings sections, a streamlined **Updates & Release Notes** card, WCAG-AA semantic & category badges, adaptive centered layouts for tablets/foldables, and system reduced-motion support.
- **Appearance Controls (Theme & Dynamic Color):** Added an **Appearance** section in Settings with a **System / Light / Dark** segmented theme selector and a **Dynamic Color (Material You)** toggle on Android 12+ (both preferences are also preserved in encrypted v8 Settings Backups).
- **Buttery-Smooth Large Vault Scrolling:** Eliminated per-card system IPC (`Settings.Global`), `Modifier.composed` allocations, `IntrinsicSize.Min` double measurements, off-screen swipe layers, and eager 71-icon vector initialization for silky-smooth scrolling across 200+ password vaults.
- **2.8 MB R8 Optimization & ART Baseline Profiles:** Enabled R8 bytecode optimization, resource shrinking, and compiled ART Baseline Profiles—shrinking the release APK by ~82% (**16 MB → 2.8 MB**) while keeping human-readable FOSS stack traces (`-dontobfuscate`) and 100% encrypted `.bin` backup compatibility.
- **Credential & Lockout Security Hardening:**
  - Persisted master-password exponential brute-force lockout in `EncryptedSharedPreferences` so restarting or force-stopping the app cannot reset rate limiting.
  - Enforced strict caller package and WebAuthn `rpId` re-verification inside `PasskeyAuthActivity` before returning saved credentials or signing assertions.
  - External browser links (GitHub Releases, F-Droid, Obtainium) no longer suppress Auto-Lock, and in-flow picker suppression was tightened to 2 minutes and cleared immediately on lock.
- **Bug Fixes:** Fixed the inverted password-visibility icon in the *Enter Backup Password* restore dialog.

---

## What's New in v1.7.0-beta.3 (Beta Pre-Release — Autofill 2-Step & 6-Box 2FA, Settings Backup, Drag Reorder & Update Tools)

> **Beta Testing Note:** This third beta build resolves community feedback from `v1.7.0-beta.2` (Issues #19, #20, and #21) and introduces zero-permission update tools & an offline "What's New" sheet. Please keep a recent encrypted backup from **Settings → Export Backup** before upgrading.

- **Stopped Autofill Save Prompt Spam (#21):** Android's `"Do you want to save the password in AIPOS?"` prompt is no longer attached on routine logins when a matching entry already exists in your vault (only attached for new credentials or password-change forms), and can also be disabled completely via **Settings → Security → Prompt to Save New Passwords**.
- **Seamless 2-Step Login Autofill (#21 — e.g., `amazon.de`):** Fixed blank `webScheme` handling, added multi-step session `webDomain` recovery across `FillContext`s, and introduced a 45-second domain-scoped in-memory session grace cache (automatically wiped on screen-off / vault lock) so Step 2 promotes Step 1's selected account to #1 and fills without a duplicate Master Password / Biometric prompt.
- **Direct Single & 6-Box Split 2FA/TOTP Autofill (#21 — e.g., `ebay.de`):** Automatically detects single OTP inputs (`one-time-code`, `totp`, `bestätigungscode`, etc.) and 4–8 box split digit fields, offering **`2FA Code • <Title>`** inline chips that populate all 6 boxes simultaneously. Also extended TOTP clipboard auto-clear to 60 seconds with automatic `+5s` window rollover when `<= 5s` remain.
- **Encrypted App Settings Backup (v8) & First-Launch Restore (#20):** Encrypted `.bin` backups now optionally bundle your app preferences (auto-lock timeout, screen privacy, biometric preference, sort orders, swipe-to-delete, and autofill save prompts — 100% backward-compatible with v1–v7 backups), and first-time **Setup** now includes a 1-step **"Restore from Encrypted Backup"** flow that sets your Master Password, creates a fresh Emergency Recovery Key, and restores your vault + settings in one shot.
- **Swipe-to-Delete Safety Toggle & Drag-and-Drop Custom Reordering (#19):** Swipe-left-to-delete is now **OFF by default** to prevent accidental deletions and can be re-enabled anytime under **Settings → General → Swipe Left to Delete**. In **Custom Order** mode, you can now **long-press and drag** any entry smoothly up or down alongside the existing Up/Down arrow buttons.
- **Zero-Permission Update Tools & Offline "What's New" Sheet:** Existing users automatically see a one-time post-unlock **What's New** Material 3 bottom sheet after upgrading, and **Settings → About → Updates & Release Notes** offers offline release notes plus 1-tap links to **GitHub Releases**, **F-Droid**, and **Obtainium** (`obtainium://add/...`)—with **zero `INTERNET` or `BLUETOOTH` permissions**.

---

## What's New in v1.7.0-beta.2 (Beta Pre-Release — Keyboard Privacy, IME Insets & Enterprise Passkey AAGUID)

> **Beta Testing Note:** This second beta build resolves community feedback from `v1.7.0-beta.1` (Issues #18, #15, and #13). Please keep a recent encrypted backup from **Settings → Export Encrypted Backup** before upgrading.

- **Fixed Keyboard Covering Input Fields (#18):** Applied proper edge-to-edge IME insets (`consumeWindowInsets(padding).imePadding()`) ahead of scroll containers across Master Password login, Setup, Add/Edit Password, Add/Edit API Key, Settings, Category Manager, and Vault Search screens so the soft keyboard pushes content up and lower fields (such as **Notes** and **TOTP Secret Key**) stay visible while typing.
- **True Incognito Keyboard Mode (#15):** Wrapped all Compose inputs with `InterceptPlatformTextInput` to set `EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING` on Android 8.0+ alongside explicit `KeyboardType.Password` + `autoCorrectEnabled = false` on all Master Password, Vault Password, Backup Password, TOTP Secret, Recovery Key, and API Key fields—ensuring **HeliBoard**, **AOSP Keyboard**, **Gboard**, and **FlorisBoard** stay in incognito mode without saving or suggesting sensitive entries.
- **In-App Passkey Authenticator AAGUID (#13):** Added an **Authenticator AAGUID** card (`6169706f-732d-706d-4a10-8f3c52e79b01`) with a 1-tap Copy button inside the **Passkeys** screen for easy **Microsoft Entra ID** / enterprise FIDO2 key-restriction allowlisting.
- **WebLibre Browser Support:** Added **WebLibre** (`eu.weblibre.gecko` / `eu.weblibre.gecko.alpha`) to the trusted Gecko browser allowlist for Autofill web-domain matching.

---

## What's New in v1.7.0-beta.1 (Beta Pre-Release)

> **Beta Testing Note:** This is a pre-release build of **v1.7.0** (including a Room database schema upgrade to v7). Please export an encrypted AIPOS backup from **Settings → Export Encrypted Backup** before installing, and report any issues on GitHub!

AIPOS Password Manager **v1.7.0-beta.1** previews a major feature and security release bringing a **Google Password Manager-style Autofill overhaul**, a **100% offline Android 14+ Passkey & Credential Provider**, **Bitwarden JSON & multi-language CSV vault migration**, **flexible Note/PIN entries with smart security audits**, and deep cryptographic hardening—while maintaining **zero `INTERNET` or `BLUETOOTH` permissions**.

---

### 1. Google Password Manager-Style Autofill Overhaul
- **Keyboard Inline Strip Chips (Android 11+)**: Displays sleek pill chips directly above your keyboard (`Gboard`, `Samsung Keyboard`, `SwiftKey`, `HeliBoard`, etc.) for matched credentials, `"Suggest strong password"` on sign-up forms, and a pinned trailing **AIPOS Vault** chip, paired with adaptive Light/Dark Material 3 fallback dropdown cards.
- **1-Tap Biometric Fill & Material 3 Bottom Sheet**: Tapping a matched account chip prompts `BIOMETRIC_STRONG` for instant 1-tap filling; tapping the Vault chip opens a Google-style Material 3 Modal Bottom Sheet with domain/app badge, suggested entries, custom vault icons, `"2FA"` badges, and instant vault search.
- **Suggest Strong Password**: Automatically detects sign-up / `new-password` forms, generates a cryptographic password, fills both Password and Confirm Password fields simultaneously, and saves the new credential directly to your encrypted vault.
- **Save & Update Password Bottom Sheet (`onSaveRequest`)**: Automatically offers `"Save password to AIPOS?"` (1-tap save) for new logins and `"Update password in AIPOS?"` (protected by biometric/master-password verification) when changing passwords, while silently skipping unchanged credentials.
- **2FA TOTP Auto-Copy on Autofill**: Automatically copies the live 6-digit TOTP code to the clipboard (marked sensitive on Android 13+ with 30-second auto-clear) whenever a filled account has 2FA configured.
- **Android 14+ Unified Credential Manager Passwords**: Exposes saved AIPOS passwords natively alongside Passkeys in Android 14+'s system sign-in bottom sheet.

### 2. 100% Offline Android 14+ Passkey Provider (WebAuthn / FIDO2)
- **Native Hardware-Backed Passkeys**: Generates and stores ECDSA P-256 (ES256) Passkey keypairs encrypted with Android Keystore AES-256-GCM—100% offline with zero network or Bluetooth permissions.
- **Passkey Vault, Trash & Backup v7**: Dedicated Passkeys screen with live system-provider status badge, soft-delete Trash tab, Room v7 auto-migration, and full encrypted Passkey export/import in Backup v7.
- **`FIDO:/` QR Code Guidance**: Recognizes cross-device `FIDO:/` QR codes in the scanner, explains AIPOS's strictly offline design, and offers an optional system handoff.

### 3. Universal Vault Migration (Bitwarden JSON & Localized CSV)
- **Bitwarden JSON Import**: Imports unencrypted Bitwarden `.json` vault exports including Logins, Secure Notes, Folders, TOTP secrets, URLs, and Favorites, with clear alerts if an encrypted export is selected.
- **BOM-Hardened Multi-Language CSV**: Strips UTF-8 BOM headers automatically, preserves intentional whitespace in passwords, and maps localized headers (EN, RU, DE, FR, ES).

### 4. Flexible Notes, PINs & Smart Security Auditing
- **Optional Username & Password**: Only **Title** is mandatory, making it easy to store Secure Notes, recovery codes, or standalone PINs.
- **Smart PIN & Note Auditing**: Blank passwords are never marked Compromised, 4–5 digit numeric PINs are only flagged if found in `weak_passwords.txt`, and a per-entry **"Ignore security warnings"** toggle excludes fixed PINs from Vault Health penalties.

### 5. Security & Stability Hardening
- Upgraded backup KDF to **210,000 PBKDF2 iterations** (backward-compatible with legacy 100,000-iteration backups) with an 8-character minimum backup password.
- Added brute-force lockout backoff on failed master password attempts, strict `BIOMETRIC_STRONG` enforcement, monotonic `elapsedRealtime()` auto-lock timing, and elimination of plaintext secrets from saved instance state bundles.

---

## What's New in v1.6.1 (Maintenance & Quality-of-Life Update)

AIPOS Password Manager **v1.6.1** is a focused quality-of-life and stability update bringing seamless inline password generation, navigation refinements, enhanced recovery key flexibility, system security improvements for Android 14+, and camera reliability fixes.

---

### 1. 1-Tap Inline Password Generation & Re-Roll
- **Instant Inline Generation**:
  - When creating or editing a credential, tapping the **Generate** button now instantly produces a strong, cryptographically secure password directly inside the Password field.
  - Automatically reveals the password (`passwordVisible = true`) and triggers subtle tactile haptic feedback so you can verify the generated password immediately without leaving the form.
  - **Rapid Re-Roll**: If you want a different password, simply tap **Generate** again. Each tap generates a fresh, unique random password on the fly.
- **Tune & Customize Options**:
  - A discrete **Options** (`Tune`) icon button is placed right next to the Generate button. Tapping it opens the full Password Generator screen where you can customize character sets (uppercase, lowercase, digits, symbols), configure custom length sliders, and inspect entropy strength scores.

---

### 2. Full-Width "Use This Password" Redesign
- **High-Affordance Action Layout**:
  - In the standalone **Password Generator** screen, the action buttons have been ergonomically re-architected into a 2-row layout.
  - The top row houses balanced, equal-width **Copy** and **Regenerate** buttons.
  - The bottom row features a prominent, full-width primary **Use This Password** button with strong visual contrast and tactile feedback.
- **Seamless Navigation Return**:
  - Tapping **Use This Password** saves the generated password to navigation state and navigates back to your credential form, automatically populating the password field.

---

### 3. Prefix-Agnostic Emergency Recovery Key Verification
- **Flexible Key Input**:
  - Entering your 16-character recovery key during emergency vault reset is now completely prefix-agnostic and case-insensitive.
  - Users can enter the key with or without the `AIPOS-` prefix (e.g. `AIPOS-ABCD-EFGH-1234-5678` or `ABCD-EFGH-1234-5678` or `abcdefgh12345678`).
  - Whitespace and hyphens are automatically stripped and normalized, eliminating verification frustration during critical account recovery.

---

### 4. Credential Detail Folder Badges
- **Visual Folder Identification**:
  - Credential detail screens for both **Passwords** and **API Keys** now prominently display the assigned category folder name with an accompanying folder icon.
  - Provides instant visual confirmation of the organizational folder without needing to enter edit mode.

---

### 5. Category Quick-Creation Auto-Selection
- **Frictionless Workflow**:
  - When creating a new category folder directly from the Add/Edit Credential dialog, the newly created folder is now automatically selected and assigned immediately upon creation.

---

### 6. Android 14+ Screen-Off Receiver Security
- **Explicit Export Flags**:
  - In compliance with Android 14 (API 34+) security mandates, the screen-off lock broadcast receiver now registers using `ContextCompat.registerReceiver(..., RECEIVER_NOT_EXPORTED)`.
  - Guarantees OS-level broadcast isolation, preventing any malicious local apps from sending spoofed screen-off events.

---

### 7. CameraX 2FA QR Scanner Row Stride Fix
- **Hardware Alignment Compatibility**:
  - Resolved an issue on certain camera sensors where CameraX `ImageProxy` buffers contain row stride padding (`rowStride > width`).
  - Implemented an automatic compact luminance array extractor in `QrCodeAnalyzer`, preventing misaligned byte indexing and guaranteeing instant 2FA QR code decoding across all Android camera hardware.
  - Analysis results are safely dispatched directly to the main thread for immediate UI consumption.

---

### 8. Decryption Cache Eviction on Database & CSV Restorations
- **Stale State Prevention**:
  - Importing a backup database or restoring credentials from third-party CSV files now proactively flushes the in-memory session decryption cache.
  - Ensures newly restored entries are always freshly audited and decrypted directly from the updated database state.

---

### 9. Build Hardening & Toolchain Modernization
- **OpenJDK 21 Compatibility**:
  - Upgraded project Gradle properties and build toolchain configurations to officially support OpenJDK 21 LTS and Android Gradle Plugin 8.9+.
- **Data Extraction Rules Alignment**:
  - Synchronized Android 12+ `data_extraction_rules.xml` with legacy `backup_rules.xml` to prevent unintentional cloud extraction of sensitive Keystore preferences.

---

### 10. Roadmap Preview: Next Update
- **Bitwarden JSON Import**: Native parsing for Bitwarden's default unencrypted JSON export format, including folders, notes, multi-URIs, and custom fields.
- **UTF-8 BOM CSV Normalization**: Byte Order Mark (`\uFEFF`) stripping and localized header detection to support Bitwarden CSVs exported from Windows/Excel or international locales.
- **Enhanced Import Error Diagnostics**: User-friendly feedback toasts and error dialogs during CSV and JSON imports.

---

## What's New in v1.6.0 (Stable Release)

Welcome to the **v1.6.0 Stable** release of AIPOS Password Manager! This release delivers instant vault startup (<15ms) for large credential collections (200+ passwords), out-of-the-box category folder presets, an intelligent 1-tap category suggester, a curated custom icon suite, hardened auto-lock lifecycle management, robust backup export and restoration, and complete database migration coverage.

---

### 1. Instant Vault Startup & Performance Engine
- **Decoupled Fast-Path Password Streaming**:
  - In previous versions, vaults containing over 200 credentials experienced a 2 to 4 second startup delay while the hardware Keystore audited every entry for breach and reuse status.
  - The password listing pipeline is now decoupled from asynchronous security audits. The password list streams directly from SQLite to the screen in less than 15 milliseconds upon unlocking.
- **In-Memory Session Decryption Cache**:
  - Added a thread-safe `ConcurrentHashMap` caching decrypted plaintexts for the duration of an authenticated session.
  - Background security audits reuse cached values, eliminating redundant hardware Keystore calls and preventing UI stutters.
  - For strict security, the cache is completely flushed from memory immediately whenever the vault locks, times out, or when the app is backgrounded.

---

### 2. Out-of-the-Box Category Folder Presets
- **Ready-to-Use Folders**:
  - Fresh installations and vaults now automatically seed curated category folders so users never start with an empty category list:
    - **Passwords**: Email & Accounts, Social Media, Financial & Banking, Work & Productivity, Entertainment & Media, Shopping & E-Commerce, Developer & Cloud.
    - **API Keys**: AI & Chatbots, Coding & Developer, Cloud Infrastructure, Payment Gateways, Communication & SMS, Analytics & Monitoring.
- **One-Tap "Load Presets" Tool**:
  - Added a "Load Presets" button with confirmation dialog in Category Manager (*Settings > Security & Data > Manage Categories*).
  - Restores any deleted default presets instantly without altering or overwriting your custom categories.

---

### 3. Smart 1-Tap Category Suggestions
- **Proactive Offline Heuristics**:
  - When creating or editing a credential or API key, AIPOS analyzes the entry's title, URL, and service name 100% offline.
  - Surfaces a 1-tap suggestion chip directly beneath the Category selector:
    - Typing *"Google Account"*, *"Gmail"*, or *"Yahoo"* suggests `Folder: Email & Accounts`.
    - Typing *"ChatGPT"*, *"OpenAI"*, *"Claude"*, or *"Gemini"* suggests `Folder: AI & Chatbots`.
    - Typing *"GitHub"*, *"GitLab"*, or *"Docker"* suggests `Folder: Coding & Developer` / `Folder: Developer & Cloud`.
    - Typing *"Stripe"*, *"PayPal"*, or *"Bank"* suggests `Folder: Payment Gateways` / `Folder: Financial & Banking`.
- **Instant Category Creation**:
  - Tapping the suggestion chip automatically assigns the category, creating it on the fly if it did not exist in your vault yet.

---

### 4. Curated Custom Icon Suite
- **Personalized Visual Identification**:
  - Assign curated Material Design icons to both Passwords and API Keys when adding or editing entries.
  - Expanded icon collection with 73 curated icons organized across 4 distinct domains: Developer & Cloud, Services & Web, Security & Devices, and General.
  - Includes real-time search, icon preview, and graceful fallback to initial avatars.
- **Universal Rendering**:
  - Custom icons appear consistently across vault list cards, detail screens, and Home favorites.

---

### 5. Auto-Lock Lifecycle & External Activity Hardening
- **Static Background Timestamp Tracking**:
  - Auto-lock background timing is persisted across activity destruction, preventing auto-lock bypass when the system trims memory in the background.
  - Configuration changes (screen rotation, folding/unfolding) are guarded against false auto-lock triggers when timeout is set to Immediately.
- **External Activity Auto-Lock Suppression**:
  - Seamlessly handles transitions to Android system file pickers (Storage Access Framework) and runtime permission dialogs without locking the user out mid-task.

---

### 6. Robust Backup Export & Restore Architecture
- **Prompt-First Backup Password**:
  - Tapping Export Backup now prompts for and validates the backup password before opening the system file picker.
  - Added confirm password field with mismatch validation and visibility toggles on both export and import dialogs.
  - State preservation prevents URI or dialog loss across screen rotations.

---

### 7. Direct Website URL Launching
- **One-Tap Browser Navigation**:
  - Added an "Open in Browser" action button alongside clipboard copy for website URLs in Password Detail view, featuring safe intent handling.

---

### 8. Comprehensive Database Migration Coverage
- **Room Database v6 & AutoMigration from v1**:
  - Automated migration support from schema v1 through v6 guarantees smooth upgrades for users across any app release without data loss.

---

## What's New in v1.5.0

We are proud to introduce **v1.5.0** of AIPOS Password Manager! This release brings high-demand organization features: fully configurable vault sorting with interactive custom reordering, favorite pinning with visual section headers, segregated category management for passwords and API keys, and an automated Room v5 database migration.

---

### 1. Configurable Vault Sorting & Custom Ordering
- **6 Flexible Sort Modes**: Choose how your credentials appear via the new Sort action in the top app bar:
  - **Title (A-Z)**: Alphabetical by title.
  - **Title (Z-A)**: Reverse alphabetical by title.
  - **Date Added (Newest First)**: Most recently added entries first.
  - **Date Added (Oldest First)**: Oldest entries first.
  - **Recently Updated**: Most recently edited or updated credentials.
  - **Custom Order**: Completely user-defined manual arrangement.
- **"Keep Favorites on Top" with Visual Section Dividers**:
  - Toggle "Keep Favorites on Top" in the sort bottom sheet to keep starred credentials pinned above regular items.
  - Beautiful visual section headers (`FAVORITES` and `ALL PASSWORDS` / `ALL API KEYS`) clearly delineate pinned entries and display live item count badges.
  - Chosen sort rules apply cleanly within both sections.
- **Interactive Custom Reordering**:
  - In **Custom Order** mode, credential cards display intuitive **Up** and **Down** arrow buttons.
  - Move items up or down instantly with zero lag.
  - **Atomic Batch Swapping**: Order updates are committed inside Room transactions (`db.withTransaction`), guaranteeing data consistency with zero race conditions.
  - **Favorites Boundary Guard**: Starred favorites stay within the favorites section; regular entries stay within the regular section.
  - **Filter & Search Protection**: Arrow buttons automatically hide during active search or category filters to prevent corrupting your global sequence.
- **Persistent Preferences**:
  - Sort selections and favorite-pinning settings persist across app sessions via Jetpack DataStore (`VaultPreferencesManager`), maintained independently for Passwords and API Keys.

---

### 2. Segregated Category Management (Passwords & API Keys)
- **Type-Isolated Categories**: Categories are now strictly segregated between **Passwords** (`CategoryType.PASSWORD`) and **API Keys** (`CategoryType.API_KEY`). Password screens only show password categories, and API Key screens only show API key categories.
- **Dedicated Category Hub**: Added a full **Category Manager** screen in *Settings > Security & Data > Manage Categories* featuring:
  - Tabbed interface switching between **Passwords** and **API Keys**.
  - Category creation with custom name and a 10-color Material Design palette.
  - Case-insensitive duplicate name validation.
  - Live usage badges showing how many items belong to each category.
  - Safe category deletion that untags credentials without deleting items.
  - Automatic active filter reset to "All" if an active filter's category is deleted.
- **CSV Import Category Isolation**: Third-party CSV imports (Bitwarden, 1Password, KeePass) now strictly assign imported categories to the Password category domain.

---

### 3. Room Database v5 Migration
- **Seamless Upgrade**: Implemented Room `@AutoMigration(from = 4, to = 5)` preserving 100% of user data.
- **Schema Updates**:
  - Added `sortOrder INTEGER NOT NULL DEFAULT 0` column to `passwords` and `api_keys` tables.
  - Added `type TEXT NOT NULL DEFAULT 'PASSWORD'` column to `categories` table.

---

## What's New in v1.4.0

We are excited to announce **v1.4.0** of AIPOS Password Manager! This major release delivers advanced privacy protections, comprehensive trash & recovery capabilities, and real-time duplicate/reused password auditing.

---

### 1. Screen Privacy Toggle (`FLAG_SECURE`)
- **Block Unauthorized Capture**: Enforces Android's `FLAG_SECURE` window flag, preventing Android screenshots, screen recordings, and hiding the app's contents from the Recent Apps overview.
- **User-Configurable**: Added a **Screen Privacy** toggle inside *Settings > Security*. Users who need to take screenshots (e.g. for personal documentation) can selectively toggle it off, while keeping it enabled by default for maximum protection.
- **Dynamic Lifecycle Handling**: Dynamically attaches or detaches the secure flag at runtime without requiring an app restart.

---

### 2. Trash / Recently Deleted (Soft Deletion & Recovery)
- **Safety Net for Deleted Credentials**: Accidental deletions are no longer permanent data loss. Swiping to delete or deleting from the detail screen moves credentials into the **Trash**.
- **Dedicated Trash Management Screen**: Added a full **Trash** screen accessible via *Settings > General > Trash* with:
  - Tabbed interface switching between **Passwords** and **API Keys**.
  - Informative banner highlighting the 30-day auto-purge policy.
  - Per-item badges displaying exact days remaining before permanent deletion (e.g. `29d left`, `Today`).
  - Single-tap **Restore** to immediately recover credentials back into active vault view.
  - Per-item **Delete Forever** with confirmation dialog.
  - Top-bar **Empty Trash** action with dual confirmation dialog to purge all deleted items at once.
- **Automatic 30-Day Purge**: When the vault initializes, any items deleted more than 30 days ago are automatically and securely purged from the local SQLite database.
- **Database Schema Migration**: Implemented Room `AutoMigration(from = 3, to = 4)` with zero data loss, adding `isDeleted` and `deletedAt` columns.

---

### 3. Reused / Duplicate Passwords Audit & Vault Health Integration
- **Duplicate Password Detection**: The vault now automatically detects when identical passwords are used across multiple accounts without ever transmitting data off-device.
- **Vault Health Score Impact**: Vault Health score dynamically penalizes both breached and reused passwords:
  $$\text{Score} = \max\left(0, \frac{\text{Total} - \min(\text{Total}, \text{Breached} + \text{Reused})}{\text{Total}} \times 100\right)$$
- **Amber Warning Hierarchy**:
  - **Compromised passwords** remain highest priority (Red status, Red filter chip).
  - **Reused passwords** trigger an Amber status (*"Attention: X reused passwords detected across accounts"*).
  - Tapping the Amber warning card navigates directly to the Passwords screen with the **Reused** filter chip active.
- **Dedicated Reused Filter Chip**: Added an amber `Reused (N)` filter chip to the category bar for instant one-tap inspection.
- **Visual Repeat Badges**: Reused password cards display an amber repeat icon badge and matching accent bar to easily identify which accounts share passwords.
- **Optimized Single-Pass Vault Audit**: Decryption and analysis occur in a single unified background pass on `Dispatchers.Default` (debounced by 300ms), ensuring high UI responsiveness even with hundreds of vault entries.

---

### 4. Native Android Autofill Service
- **Seamless Credential Filling**: Directly autofill usernames and passwords into mobile applications (Spotify, Twitter, banking apps) and web browsers (Chrome, Firefox, Brave) via Android's native Autofill Framework.
- **Biometric & Master Password Protection**: Decrypted credentials are never exposed without authentication. Every autofill attempt requires unlocking via Biometrics (`BIOMETRIC_STRONG`) or Master Password.
- **Smart Domain & App Matching Engine**: Automatically correlates web hosts (e.g. `github.com`) and Android package names (e.g. `com.spotify.music`) with saved vault credentials.
- **Interactive Credential Search**: Tap "Search in AIPOS Vault..." from any autofill prompt to unlock and select any credential on-the-fly.
- **System Settings Integration**: Added an Autofill Service card in *Settings > Security* with live Active/Disabled status indicators and direct shortcuts to Android's system autofill selector.

---

## What's New in v1.3.0

### 1. Direct Vault Health Action Navigation
- **One-Tap Review**: Tapping the Vault Health status card ("Action Required: weak/compromised password detected") on the Home dashboard now directly navigates to the Passwords tab with the Compromised filter pre-selected.
- **Dedicated Security Filter Chip**: Added a red `Compromised (N)` chip to the category filter bar for instant one-tap filtering anytime.
- **Custom Empty State**: Added a clear "No compromised passwords!" empty state view with a "Show All Passwords" action button when all saved passwords are secure.

### 2. Visual Warning Badges & Solid Card Surfaces
- **High-Visibility Warnings**: Compromised password cards feature a prominent red `Compromised` warning tag, red shield avatar, red left accent bar, and danger-red card border (`DangerRed`).
- **Zero Transparency Bleed-Through**: Updated `PasswordCard` and `ApiKeyCard` backgrounds to use 100% solid, opaque `surfaceContainerLow` colors. This eliminates ghost background icons from `SwipeToDismissBox` bleeding through resting cards.
- **Top-to-Bottom Left Accent Bars**: Accent strips on credential cards now use `IntrinsicSize.Min` and `.fillMaxHeight()` to span top-to-bottom along the left edge cleanly.

### 3. Layout & Navigation Refinements
- **Automatic Scaffold FAB Lifting**: Connected `Scaffold` snackbar host states across Home, Password, and API Key screens so Material 3 automatically lifts the Floating Action Button (`+`) whenever an "Undo" toast appears, keeping the "Undo" button 100% accessible.
- **Original List Order Preservation on Undo**: Restoring a deleted credential via "Undo" preserves its original `updatedAt` timestamp, returning the entry to its exact position in the list rather than jumping to the top.

### 4. Production Documentation Suite
- Added comprehensive documentation inside the `docs/` folder:
  - **`ARCHITECTURE.md`**: Technical specs, layer diagrams, and coroutine tuning.
  - **`SECURITY.md`**: AES-256-GCM, PBKDF2 (120k iterations), Android Keystore, and threat model.
  - **`DEVELOPER_GUIDE.md`**: Project setup, Gradle build commands, and UI design rules.
  - **`USER_GUIDE.md`**: Setup handbook, 2FA TOTP QR scanning, and backup instructions.

---

## Security Specifications

| Specification | Technology |
|---|---|
| **Encryption at Rest** | AES-256-GCM with hardware-backed Android Keystore |
| **Master Authentication** | PBKDF2WithHmacSHA256 (120,000 iterations) |
| **Backup Key Derivation** | PBKDF2 (10,000 iterations) + AES-256-GCM |
| **Network Footprint** | 100% Offline (No `INTERNET` permission declared) |
| **Biometrics** | AndroidX Biometric API (`BIOMETRIC_STRONG`) |

---

## Download & Verification

- **APK Name**: `app-debug.apk` / `app-release.apk`
- **Minimum Android SDK**: Android 7.0 (API Level 24)
- **Target Android SDK**: Android 15 / 16 (API Level 35/36)

Thank you for using AIPOS Password Manager! Your security and privacy remain our top priority.
