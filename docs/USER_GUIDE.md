# AIPOS Password Manager — User Manual & Vault Health Handbook

Welcome to **AIPOS Password Manager**, your offline, highly secure credentials vault for Android.

---

## 1. Master Password & Setup

1. **Initial Setup (or First-Launch Restore)**: When launching the app for the first time, create a **Master Password**—or tap **Restore from Encrypted Backup** right on the Setup screen to import an existing `.bin` vault and app settings immediately.
2. **Password Strength Meter**: Make sure your master password reaches a high strength score.
3. **Biometric & Local Key File Unlocking**: Enable hardware biometric unlock (`BIOMETRIC_STRONG`) and/or a **Local Key File** under **Settings > Security** for fast, zero-typing access.
4. **Emergency Recovery Key**: Generate and save your 16-character Emergency Recovery Key (`AIPOS-XXXX-XXXX-XXXX-XXXX`). If you ever forget your master password (or lose a Local Key File on this device), this key lets you regain access safely. When recovering, you can enter the key with or without the `AIPOS-` prefix, with or without hyphens, in uppercase or lowercase (e.g. `AIPOS-ABCD-EFGH-1234-5678`, `ABCD-EFGH-1234-5678`, or `abcdefgh12345678`). For moving to a new phone or recovering after a factory reset, export an **Encrypted Backup** (see Section 9).

---

## 2. Managing Passwords & API Keys

- **Adding Credentials, Secure Notes & PINs**: Tap the floating `+` button at the bottom right to add a password entry or API key. Only **Title** is required—Username and Password are optional so you can store secure notes, recovery codes, or PINs cleanly.
- **Encrypted Notes at Rest & Full-Screen Direct Editing**: Notes on both Passwords and API Keys are encrypted individually with AES-256-GCM at rest. Vault list cards display a neutral `"Encrypted note"` preview so sensitive note text never leaks while scrolling.
  - On any Password or API Key detail view, use the **Edit (pencil)**, **Expand** (`OpenInFull`), and **Copy** icons directly on the **Notes** card header (`[Edit] [Expand] [Copy]`) to read or edit long notes full-screen—saving encrypted right in place without jumping back to the top of the screen. (Empty entries also offer a quick **"Tap to add encrypted notes"** row.)
  - Inside Add/Edit forms, tap **Full Screen** above the Notes field to compose long notes or recovery codes comfortably with theme-matched edge-to-edge bars, optional **Monospace (`</>`)** formatting, live line/character counts, and incognito keyboard protection.
- **Password & Passphrase Generator (Up to 100 Chars, 26 Words & Persisted Settings)**:
  - In the Add/Edit Password screen, tap **Generate Password** (or open **Password Generator** from Home) to launch the full generator directly:
    - Switch between **Password** (`8`–`100` characters) and **Passphrase** (`3`–`26` words from the bundled 7,776-word offline EFF wordlist, with Capitalize and Include Number toggles).
    - Exclude specific characters (or tap **Exclude ambiguous (`O0oIl1|`)**) and pick a separator (`None`, `-`, `_`, `.`, `Space`, or `Custom`) with every-`2..10`-char grouping in Password mode.
    - **Tap directly inside the generated password/passphrase** to edit it manually (up to `512` characters)—the entropy score (`bits`) updates live, and Passphrase mode verifies each word against the offline wordlist with green/amber pills.
    - Your non-secret generator preferences (mode, length, word count, toggles, exclusions, separator, grouping) are saved automatically across app restarts, while generated passwords and history are never written to disk.
    - Tap **Use This Password** / **Use This Passphrase** to insert it directly into your entry form.
- **Category Folder Badges**: Credential detail views for both Passwords and API Keys prominently display their assigned folder badge with a folder icon beneath the title for instant visual identification.
- **Custom Icon Selection**: Personalize passwords and API keys with curated Material icons spanning *Developer & Cloud*, *Services & Web*, *Security & Devices*, and *General* categories to easily distinguish services across vault lists, detail views, and home favorites.
- **2FA TOTP Support**: Add your 2FA secret or scan a QR code using the built-in offline camera scanner. Live 6-digit TOTP codes generate automatically with a countdown timer and auto-clear from the clipboard after **60 seconds**.
- **Direct Website URL Launch (with 45s Autofill Grace Window)**: Tap the browser launch icon (`OpenInNew`) next to any `http://` or `https://` website URL in the credential detail view to open the login page directly in your browser—AIPOS automatically seeds a **45-second** domain-scoped Autofill grace window (for verified browsers only, cleared immediately on screen-off or lock) so you can autofill that entry in 1 tap without unlocking a second time.
- **Copying Username & Passwords**: Tap the copy icon next to any entry. Credentials copied to the clipboard are flagged sensitive on Android 13+ and auto-clear after **30 seconds** for safety.
- **Favorite Pinning**: Tap the star icon on any credential card to mark it as a favorite. When "Keep Favorites on Top" is enabled, favorites stay pinned above regular entries.
- **Soft Deletes & Swipe-to-Delete Safety Toggle**: Delete entries from the detail screen (or enable **Swipe-to-Delete** under **Settings > Security**—disabled by default to prevent accidental deletions).
- **Instant Undo**: Tap **Undo** on the bottom snackbar to immediately restore an entry to its original position.
- **Trash & Recovery**: If not undone immediately, items are kept safely in the **Trash** for 30 days before permanent deletion.

---

## 3. Vault Sorting & Custom Ordering

AIPOS Password Manager provides flexible sorting preferences that persist across app launches for both Passwords and API Keys independently.

1. **Accessing Sort Options**:
   - Tap the **Sort** icon in the top app bar of either the **Passwords** or **API Keys** screen to open the **Sort & Order** bottom sheet.
2. **Sorting Criteria**:
   - **Title (A-Z)**: Alphabetical by title.
   - **Title (Z-A)**: Reverse alphabetical by title.
   - **Date Added (Newest First)**: Most recently created entries first.
   - **Date Added (Oldest First)**: Earliest created entries first.
   - **Recently Updated**: Credentials modified or viewed most recently.
   - **Custom Order**: Full manual control over your vault listing order.
3. **"Keep Favorites on Top" Toggle**:
   - Located at the top of the Sort bottom sheet.
   - When enabled, starred credentials are pinned to the top of the list in their own dedicated `FAVORITES` section.
   - Below favorites, remaining entries appear under a distinct `ALL PASSWORDS` or `ALL API KEYS` section header with real-time item count badges.
   - Both sections respect your chosen sort criterion.
4. **Manual Custom Reordering (Drag-and-Drop & Arrows)**:
   - Select **Custom Order** in the Sort bottom sheet.
   - **Long-press and drag** any card to reorder it smoothly, or tap the interactive **Up** and **Down** arrow buttons to move an item one position at a time. Reordering operations are applied atomically to the local database.
   - **Boundary Safety**: Starred favorites move exclusively within the favorites group; regular entries move exclusively within the regular group.
   - **Filter Protection**: Reordering controls are automatically hidden when searching or applying category filters to protect your custom global sequence from unintended changes.

---

## 4. Category Management & Folder Presets (Passwords & API Keys)

Organize your digital credentials cleanly with dedicated, type-isolated categories and instant folder presets.

1. **Independent Category Types**:
   - Categories are strictly separated between **Passwords** (e.g. *Email & Accounts, Social Media, Financial & Banking, Work & Productivity*) and **API Keys** (e.g. *AI & Chatbots, Coding & Developer, Cloud Infrastructure, Payment Gateways*).
   - Category filter chips on the Passwords screen only display password categories; the API Keys screen only displays API key categories.
2. **Out-of-the-Box Category Presets**:
   - Fresh vaults are automatically pre-populated with standard category folders so you never start with an empty slate:
     - **Passwords**: *Email & Accounts*, *Social Media*, *Financial & Banking*, *Work & Productivity*, *Entertainment & Media*, *Shopping & E-Commerce*, *Developer & Cloud*.
     - **API Keys**: *AI & Chatbots*, *Coding & Developer*, *Cloud Infrastructure*, *Payment Gateways*, *Communication & SMS*, *Analytics & Monitoring*.
   - In **Category Manager**, tap the **Load Presets** (`AutoAwesome`) icon in the top app bar at any time to restore default categories if you ever deleted them, without altering your custom categories.
3. **Smart Category Folder Suggestions**:
   - When adding or editing any password or API key, AIPOS proactively analyzes your entry's title, URL, and service name 100% offline.
   - For example:
     - Typing *"Google Account"*, *"Gmail"*, or *"Yahoo"* displays a 1-tap suggestion chip: `Folder: Email & Accounts`.
     - Typing *"ChatGPT"*, *"OpenAI"*, *"Claude"*, or *"Gemini"* displays: `Folder: AI & Chatbots`.
     - Typing *"Stripe"*, *"PayPal"*, or *"Bank"* displays the appropriate financial or payment category.
   - Tapping the suggestion chip instantly assigns the folder, creating the category on the fly if it didn't exist yet.
4. **Accessing Category Manager**:
   - Open **Settings > Security & Data > Manage Categories**.
5. **Tabbed Category Hub**:
   - Use the top tab bar to switch between **Passwords** and **API Keys**.
   - View all existing categories along with their custom color tags and active item counts.
6. **Creating & Customizing Categories**:
   - Tap the floating `+` button in Category Manager.
   - Enter a unique name (duplicate names are checked case-insensitively).
   - Select from 10 curated Material Design color accents.
7. **Editing & Deleting Categories**:
   - Tap the edit icon to rename a category or adjust its color accent.
   - Tap the delete icon to remove a category. Deleting a category will safely untag all associated credentials without deleting the credentials themselves.
   - If you delete a category that was actively filtered on the vault screen, the filter automatically resets to "All" to avoid an empty state.

---

## 5. Trash & Recovery

Never worry about accidental deletions. AIPOS Password Manager features a built-in soft-delete and recovery system.

1. **Accessing the Trash**: Navigate to **Settings > General > Trash**. A badge shows how many items are currently in the trash.
2. **Tabbed View**: Switch between **Passwords**, **API Keys**, and **Passkeys** using the top tab bar.
3. **Retention Policy & Auto-Purge**:
   - Items remain in the trash for **30 days**.
   - Each card indicates how many days remain before permanent deletion (e.g. `29d left`, `Today`).
   - When launching the app, expired items older than 30 days are automatically purged.
4. **Restoring Credentials**: Tap the green **Restore** icon on any card to return it to your active vault immediately.
5. **Permanent Deletion**:
   - Tap the red **Delete Forever** icon on an individual item to immediately delete it with confirmation.
   - Tap **Empty Trash** in the top bar to permanently remove all deleted items across both tabs.

---

## 6. Vault Health, Compromised & Reused Passwords

AIPOS Password Manager proactively audits your credentials 100% offline to keep your digital identity secure.

1. **Vault Health Banner**:
   - The Home tab displays a real-time circular Vault Health score gauge and status card.
   - Both **breached** and **reused** passwords lower your vault health score.
2. **Compromised / Breached Passwords (Critical - Red)**:
   - Evaluated against a local offline dataset of known breached passwords.
   - Triggers a Red status banner: *"Action Required: X weak or compromised password detected"*.
   - Tap the banner to filter directly by the red **Compromised (N)** category chip.
   - Compromised entries feature red badges, red shield avatars, and red card accents.
3. **Reused / Duplicate Passwords (Attention - Amber)**:
   - Identifies identical passwords used across multiple accounts to prevent credential stuffing attacks.
   - Triggers an Amber status banner: *"Attention: X reused passwords detected across accounts"*.
   - Tap the banner to filter directly by the amber **Reused (N)** category chip.
   - Reused entries display an amber repeat icon badge and matching amber accent bar.
4. **Smart PIN Handling & Ignoring Warnings**:
   - Entries with blank passwords (secure notes) or non-weak 4–5 digit PINs are not falsely flagged as Compromised.
   - For intentional exceptions (such as device-imposed short PINs), enable **Ignore security warnings** inside the entry's Edit screen to exclude it from health penalties.
5. **Resolving Issues**:
   - Tap the affected entry, open the built-in Password Generator, generate a strong random password, and tap Save.
   - As soon as the password is updated, the Vault Health score recalculates instantly.

---

## 7. Appearance, Screen Privacy & Security Settings

1. **1-Tap Manual Lock**:
   - Tap the **Lock** icon next to Settings in the top bar of the Home screen to lock your vault immediately at any time.
2. **Screen Privacy (`FLAG_SECURE`) & Overlay Protection**:
   - Located in **Settings > Security > Screen Privacy** (enabled globally by default everywhere).
   - Blocks screenshots and screen recordings across the entire app (including Lock, Setup, and Autofill/Passkey unlock screens), renders a **theme-matched privacy card** in Android's Recent Apps overview (true-black `#000000` in Dark mode, clean white `#FFFFFF` in Light mode), hides non-system overlay windows on Android 12+, and drops obscured touches to defend against tapjacking. Turning it off in Settings allows screenshots globally; turning it back on re-enables protection everywhere.
3. **Biometric & Auto-Lock Timers**:
   - Configure automatic lock timers (**Immediately**, **1 Minute**, **5 Minutes**, **10 Minutes**, or **Never**).
   - Require `BIOMETRIC_STRONG`, Master Password, or Local Key File on app resume.
4. **Appearance, Material You & Startup Splash Screen**:
   - Under **Settings > Appearance**, choose **System / Light / Dark** theme mode (which also updates the cold-start splash screen and Recent Apps privacy card), toggle **Dynamic Color** wallpaper accents on Android 12+, and toggle **Startup Splash Screen** off if you prefer an instant blank launch without the logo animation.
5. **Incognito Keyboard**:
   - AIPOS automatically requests `IME_FLAG_NO_PERSONALIZED_LEARNING` across inputs so keyboards never learn or suggest your vault secrets.
6. **Zero-Permission Update Tools & What's New**:
   - View release highlights anytime from **Settings > About > What's New**, and open **GitHub Releases**, **F-Droid**, or **Obtainium** (`obtainium://add/...`) directly from Settings while keeping AIPOS 100% offline.

---

## 8. Android System Autofill & Offline Passkeys

Fill usernames, passwords, 2FA TOTP codes, and WebAuthn Passkeys into mobile apps and browsers with zero manual typing or clipboard copying.

1. **Enabling Autofill**:
   - Open **Settings > Security > Autofill Service**.
   - If marked "Disabled", tap the card to open Android's system **Passwords & Autofill** settings.
   - Select **AIPOS Password Manager** as your preferred autofill service provider.
   - Return to AIPOS — the card will now display a green **Active** badge.
2. **Inline Keyboard Suggestions, 2-Step Logins & 6-Box 2FA**:
   - On Android 11+, matching entries appear directly as inline chips in your keyboard (`Gboard`, `Samsung Keyboard`, `SwiftKey`, `HeliBoard`, etc.) across browsers (Chrome, Firefox, Brave, **WebLibre**) and native apps.
   - Tap a suggestion and authenticate with Biometrics, Master Password, or your Local Key File to fill instantly.
   - **Seamless 2-Step Logins & Vault-Link Launch Continuity**: A domain-scoped **45-second** grace cache carries your unlocked session smoothly from Step 1 (email/username) to Step 2 (**`Password • <Site>`**) without asking you to unlock twice—and also activates when you tap **Open in Browser** on a saved `http(s)` Website URL inside Password Details (restricted strictly to verified web browsers and wiped immediately on screen-off or lock). On single-page 2-step logins (like `buymeacoffee.com/login`), Step 2 cleanly fills only the password field when your email is already entered.
   - **Direct 2FA / TOTP Fill**: Supports both single-field and **6-box split numeric** TOTP screens (such as `ebay.de`, `paypal.de`, and `posteo.de`), including per-box digit filling on browser-isolated `maxlength="1"` boxes plus 60-second clipboard copy with paste guidance.
   - **Inline Password Generation**: Registration and password-change forms offer a 1-tap **Suggest strong password** chip.
3. **Native App Autofill Phishing Guard & Trusted Autofill Apps**:
   - Automatic 1-tap inline credential chips are shown only for **Verified Matches** (websites in trusted browsers, exact `androidapp://<package>` entries, or native apps you have explicitly linked).
   - When filling an unverified native Android app matched only by heuristic name/package similarity, AIPOS asks you to **Verify Native App** showing its exact package name, with choices to **Trust & Link App** (remembered for future logins and backed up in encrypted v8 backups), **Fill Once**, or **Cancel**.
   - Review or revoke linked native apps anytime under **Settings > Security > Trusted Autofill Apps**.
4. **Save / Update Prompts & Save Prompt Exceptions**:
   - When logging into a new account or changing a password/PIN (including Android Settings' **Set a PIN** screen), AIPOS offers to save or update the credential (comparing against existing entries first and requiring Biometric, Master Password, or Local Key File confirmation before overwriting). AIPOS automatically excludes its own package so internal dialogs never trigger save prompts.
   - Tap **Don't ask again for `<site/app>`** on the Save dialog—or manage your exception list anytime under **Settings > Security > Save Prompt Exceptions**.
5. **Searching Vault on the Fly**:
   - If an app is not automatically recognized, tap **"Search AIPOS Vault..."** to open the Material 3 bottom-sheet vault picker and fill any credential.
6. **100% Offline Passkeys (Android 14+ / API 34+)**:
   - Enable AIPOS as a Passkey & Password provider under **Settings > Security > Passkey & Password Provider**.
   - Create and sign in with WebAuthn / FIDO2 ES256 (P-256) Passkeys completely offline (zero `INTERNET` or `BLUETOOTH` permissions), manage them in the **Passkeys** tab, and copy AIPOS's **AAGUID** (`6169706f-732d-706d-4a10-8f3c52e79b01`) with one tap for enterprise allowlisting.

---

## 9. Local Key File Unlock, Encrypted Backups & Third-Party Imports

- **Local Key File Unlock (Zero Keyboard Typing)**:
  - Go to **Settings > Security > Local Key File Unlock** and confirm your Master Password.
  - AIPOS hashes the file's **exact raw bytes** (binary read with no trimming or newline/Unicode normalization):
    - **Generated Key File**: Creates an opaque 86-character 512-bit printable UTF-8 secret saved as extensionless `aipos` (no BOM, no trailing newline, no spaces), with an optional masked reveal/copy backup card so you can store the text and recreate the file byte-for-byte if lost.
    - **Imported Local File**: Choose **Choose Existing Local File** to enroll any existing file (such as a KeePassDX `.keyx` file), hashed directly as raw binary bytes.
  - Use **Verify Key File** inside that dialog anytime to test a backed-up or regenerated file without locking the vault or risking lockout—AIPOS clearly distinguishes a valid key file, formatting drift (stray UTF-8 BOM, trailing newline, or edge spaces), a wrong file, and an empty/unreadable file.
  - Once enabled, tap **Unlock with Key File** on the lock screen (or **Key File** on Autofill / Passkey unlock sheets) to unlock without typing on a keyboard. Your **Master Password and Emergency Recovery Key** recover a lost key file on this device; export an **Encrypted Backup** to recover your vault on a new phone or after a factory reset.
- **Manual Lock & Save Prompt Exceptions**:
  - Tap the **Lock** icon next to Settings on the Home top bar anytime to immediately lock your vault before the auto-lock timer expires.
  - On any new-login Save sheet, tap **Don't ask again for `<site/app>`** to silence future Save prompts for that domain or app—and manage, add, or remove exceptions anytime under **Settings > Security > Save Prompt Exceptions**.
- **Encrypted Backup Export & Restore**:
  - Export your vault data and app preferences (including Save Prompt Exceptions and Trusted Autofill Apps) to an encrypted backup file (`aipospm_backup.bin`) using either a dedicated backup password (typed twice) or the **Use Master Password** checkbox (enter your Master Password once—verified against your vault before encrypting so a typo can't lock you out of your backup).
  - Transfer the encrypted backup file to a new device and import it safely from **Settings > Backup & Restore** or directly from the first-launch **Setup** screen.
- **Portable Vault Exports (Encrypted KeePass `.kdbx` & Standard CSV)**:
  - **Export KeePass Database (`.kdbx`)**: Go to **Settings > Backup & Restore > Export KeePass Database (`.kdbx`)** to export your passwords, nested categories, notes, URLs, 2FA TOTP secrets, and optional API Keys into a standard **KDBX 4.0 (Argon2id)** encrypted database with zero plaintext written to disk—compatible with KeePassDX, KeePassXC, Bitwarden, Proton Pass, and AIPOS itself. Supports either a verified single-entry **Use Master Password** option or a confirmed custom password (`>= 8` characters). *(Passkeys are not supported by KDBX and remain backed up in AIPOS Encrypted Backup `.bin`.)*
  - **Export Unencrypted CSV (`.csv`)**: Go to **Settings > Backup & Restore > Export Unencrypted CSV (`.csv`)** to export an RFC 4180 Bitwarden-compatible CSV (directly importable by Bitwarden, KeePassXC, KeePassDX, 1Password, Proton Pass, browsers, and AIPOS). Requires owner re-authentication (Master Password, Biometrics, or Local Key File), displays an explicit plaintext warning with an optional API Keys toggle, and reminds you to permanently delete the `.csv` file (including Trash) immediately after importing.
- **Printable PDF Emergency Backup Sheet**:
  - Go to **Settings > Backup & Restore > Export Printable PDF** and verify your identity (Master Password, Biometrics, or Local Key File).
  - Review the plaintext security warning and choose which sections to include: **Passwords**, **API Keys**, **Passkey Inventory (Metadata Only)**, **Notes**, **2FA Secrets**, and **Scannable 2FA QR Codes**.
  - AIPOS renders a clean paginated A4 PDF completely offline via Android's built-in `PdfDocument`—print it offline, store it securely (e.g., in a physical safe), and permanently delete the PDF file from your device afterward.
- **Direct KeePass `.kdbx`, AliasVault, Bitwarden & CSV Vault Imports**:
  - Open **Settings > Backup & Restore > Import Vault** (supports `.kdbx`, `.avux`, `.json`, and `.csv` 100% offline):
  - **KeePass Encrypted Vaults (`.kdbx` 3.1 / 4.0 / 4.1)**: Enter your KeePass Master Password and/or attach your optional Key File (`.keyx`, `.key`, or raw key file) to decrypt directly into AIPOS—importing entries, groups, URLs, notes, and TOTP secrets while skipping the Recycle Bin and entry history, with zero plaintext `.csv` written to storage.
  - **AliasVault (`.avux`, CXF `.json`, `.csv`)**: Imports logins, TOTP secrets, hierarchical folders, custom fields (preserved in Notes), and WebAuthn/FIDO2 EC P-256 passkeys directly from unencrypted AliasVault `.avux` archives, FIDO CXF `.json` files, or `.csv` exports (if an encrypted `.avex` file is selected, AIPOS guides you to export `.avux` or CXF `.json` first).
  - **Bitwarden JSON (Unencrypted `.json`)**: Imports logins, FIDO2/WebAuthn passkeys (`fido2Credentials`), TOTP secrets, folders, favorites, and encrypted secure notes—with automatic duplicate skipping for passkeys.
  - **CSV Exports**: Imports UTF-8 BOM-safe localized CSV exports from Bitwarden, KeePass, AliasVault, and 1Password (100% offline).
  - **Post-Import Cleanup Prompt**: Immediately after importing an unencrypted `.csv`, `.json`, or `.avux` export, AIPOS offers 1-tap deletion of the source file (when supported by the storage provider) or reminds you to remove it manually. Encrypted `.kdbx` vaults skip this prompt since they remain encrypted on disk.

