package com.aipos.aipospm.ui.screens

import android.content.Intent
import android.net.Uri
import com.aipos.aipospm.MainActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.aipos.aipospm.ui.components.bounceClick
import com.aipos.aipospm.ui.components.pressScale
import android.os.Build
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aipos.aipospm.data.AppIconManager
import com.aipos.aipospm.data.AppThemeMode
import com.aipos.aipospm.data.ReleaseChangelogCatalog
import com.aipos.aipospm.data.VaultPreferencesManager
import com.aipos.aipospm.security.ClipboardHelper
import com.aipos.aipospm.ui.components.AdaptiveCenteredBox
import com.aipos.aipospm.ui.components.AppIconPickerSection
import com.aipos.aipospm.ui.components.DefaultLandingTabSection
import com.aipos.aipospm.ui.components.SettingsGroupDivider
import com.aipos.aipospm.ui.components.SettingsNavigationRow
import com.aipos.aipospm.ui.components.SettingsSectionGroup
import com.aipos.aipospm.ui.components.SettingsSectionHeader
import com.aipos.aipospm.ui.components.SettingsSwitchRow
import com.aipos.aipospm.ui.components.WhatsNewBottomSheet
import com.aipos.aipospm.ui.theme.semanticColors
import com.aipos.aipospm.ui.theme.DangerRed
import com.aipos.aipospm.ui.theme.SecurityGreen
import com.aipos.aipospm.ui.theme.WarningAmber
import com.aipos.aipospm.ui.viewmodels.ApiKeyViewModel
import com.aipos.aipospm.ui.viewmodels.AuthViewModel
import com.aipos.aipospm.ui.viewmodels.CategoryViewModel
import com.aipos.aipospm.ui.viewmodels.PasskeyViewModel
import com.aipos.aipospm.ui.viewmodels.PasswordViewModel
import com.aipos.aipospm.ui.viewmodels.VaultImportResult
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    authViewModel: AuthViewModel,
    passwordViewModel: PasswordViewModel,
    apiKeyViewModel: ApiKeyViewModel? = null,
    categoryViewModel: CategoryViewModel,
    passkeyViewModel: PasskeyViewModel? = null,
    canUseBiometric: Boolean,
    onNavigateBack: () -> Unit,
    onNavigateToManageCategories: () -> Unit,
    onNavigateToTrash: () -> Unit = {}
) {
    val authState by authViewModel.uiState.collectAsStateWithLifecycle()
    val deletedPasswordCount by passwordViewModel.deletedPasswordCount.collectAsStateWithLifecycle()
    val deletedApiKeyCount by (apiKeyViewModel?.deletedApiKeyCount ?: remember { kotlinx.coroutines.flow.MutableStateFlow(0) }).collectAsStateWithLifecycle()
    val deletedPasskeyCount by (passkeyViewModel?.deletedPasskeyCount ?: remember { kotlinx.coroutines.flow.MutableStateFlow(0) }).collectAsStateWithLifecycle()
    val totalDeletedCount = deletedPasswordCount + deletedApiKeyCount + deletedPasskeyCount
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val vaultPrefs = remember(context) { VaultPreferencesManager.getInstance(context) }
    val swipeToDeleteEnabled by vaultPrefs.swipeToDeleteEnabled.collectAsStateWithLifecycle()
    val autofillSavePromptEnabled by vaultPrefs.autofillSavePromptEnabled.collectAsStateWithLifecycle()
    val autofillSaveExceptions by vaultPrefs.autofillSaveExceptions.collectAsStateWithLifecycle()
    val trustedAutofillAppLinks by vaultPrefs.trustedAutofillAppLinks.collectAsStateWithLifecycle()
    val allPasswordsForTrustLabels by passwordViewModel.passwords.collectAsStateWithLifecycle()
    val themeMode by vaultPrefs.themeMode.collectAsStateWithLifecycle()
    val dynamicColorEnabled by vaultPrefs.dynamicColorEnabled.collectAsStateWithLifecycle()
    val startupSplashEnabled by vaultPrefs.startupSplashEnabled.collectAsStateWithLifecycle()
    val defaultLandingTab by vaultPrefs.defaultLandingTab.collectAsStateWithLifecycle()
    val appIconPreset by vaultPrefs.appIconPreset.collectAsStateWithLifecycle()
    var showWhatsNewSheet by remember { mutableStateOf(false) }

    fun checkPasskeyProviderEnabled(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            try {
                val cm = context.getSystemService(android.credentials.CredentialManager::class.java)
                val component = android.content.ComponentName(
                    context,
                    com.aipos.aipospm.passkey.AiposCredentialProviderService::class.java
                )
                cm != null && cm.isEnabledCredentialProviderService(component)
            } catch (_: Exception) {
                false
            }
        } else false
    }

    var isAutofillEnabled by remember { mutableStateOf(false) }
    var isPasskeyProviderEnabled by remember { mutableStateOf(false) }

    fun refreshSystemProviderStatus() {
        scope.launch {
            val (autofillActive, passkeyActive) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val autofill = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    try {
                        val am = context.getSystemService(android.view.autofill.AutofillManager::class.java)
                        am != null && am.isAutofillSupported && am.hasEnabledAutofillServices()
                    } catch (_: Exception) {
                        false
                    }
                } else false
                autofill to checkPasskeyProviderEnabled()
            }
            isAutofillEnabled = autofillActive
            isPasskeyProviderEnabled = passkeyActive
        }
    }

    LaunchedEffect(Unit) {
        refreshSystemProviderStatus()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshSystemProviderStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(authState.error) {
        authState.error?.let {
            snackbarHostState.showSnackbar(it)
            authViewModel.clearError()
        }
    }

    var showChangePassword by rememberSaveable { mutableStateOf(false) }
    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmNewPassword by remember { mutableStateOf("") }
    var currentPasswordVisible by remember { mutableStateOf(false) }
    var newPasswordVisible by remember { mutableStateOf(false) }

    val isBiometricEnabled = authState.isBiometricEnabled

    // Backup states (kept in memory only — never serialized to instance state Bundle)
    var showSetBackupPasswordDialog by remember { mutableStateOf(false) }
    var pendingExportPassword by remember { mutableStateOf("") }
    var pendingIncludeSettings by remember { mutableStateOf(true) }
    var isBackupInProgress by remember { mutableStateOf(false) }
    var showSaveExceptionsDialog by remember { mutableStateOf(false) }
    var showTrustedAppsDialog by remember { mutableStateOf(false) }

    // Printable PDF Emergency Backup states (#31)
    var showPdfExportDialog by remember { mutableStateOf(false) }
    var pendingPdfOptions by remember { mutableStateOf<com.aipos.aipospm.security.PdfExportOptions?>(null) }
    var isPdfExportInProgress by remember { mutableStateOf(false) }
    var showPdfPostExportDialog by remember { mutableStateOf(false) }

    // Portable KeePass (.kdbx) & CSV (.csv) Export states (#42 — volatile RAM only)
    var showKdbxExportDialog by remember { mutableStateOf(false) }
    var pendingKdbxExportPasswordChars by remember { mutableStateOf<CharArray?>(null) }
    var pendingKdbxIncludeApiKeys by remember { mutableStateOf(true) }
    var isKdbxExportInProgress by remember { mutableStateOf(false) }

    var showCsvExportDialog by remember { mutableStateOf(false) }
    var pendingCsvIncludeApiKeys by remember { mutableStateOf(true) }
    var isCsvExportInProgress by remember { mutableStateOf(false) }
    var csvPostExportCount by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(authState.isAuthenticated) {
        if (!authState.isAuthenticated) {
            pendingKdbxExportPasswordChars?.fill('\u0000')
            pendingKdbxExportPasswordChars = null
            pendingExportPassword = ""
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            pendingKdbxExportPasswordChars?.fill('\u0000')
            pendingKdbxExportPasswordChars = null
            pendingExportPassword = ""
        }
    }

    // Direct KeePass .kdbx import states (#30)
    var pendingKdbxUri by remember { mutableStateOf<Uri?>(null) }
    var pendingKdbxFileName by remember { mutableStateOf<String?>(null) }
    var isKdbxImporting by remember { mutableStateOf(false) }
    var kdbxImportError by remember { mutableStateOf<String?>(null) }

    var backupPasswordToEnter by remember { mutableStateOf("") }
    var backupPasswordToEnterVisible by remember { mutableStateOf(false) }
    var showEnterBackupPasswordDialog by remember { mutableStateOf(false) }
    var importUriString by rememberSaveable { mutableStateOf<String?>(null) }
    val importUri = remember(importUriString) { importUriString?.let { android.net.Uri.parse(it) } }

    // Recovery Key states (kept in memory only)
    var showViewKeyPasswordDialog by remember { mutableStateOf(false) }
    var showRecoveryKeyDialog by remember { mutableStateOf(false) }
    var decryptedRecoveryKey by remember { mutableStateOf("") }

    // Third-party vault import feedback dialog state
    var isVaultImportInProgress by remember { mutableStateOf(false) }
    var vaultImportAlertTitle by remember { mutableStateOf<String?>(null) }
    var vaultImportAlertMessage by remember { mutableStateOf<String?>(null) }
    var pendingCleanupImportUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCleanupImportName by remember { mutableStateOf<String?>(null) }
    var pendingCleanupSupportsDelete by remember { mutableStateOf(false) }

    var showKeyFileDialog by remember { mutableStateOf(false) }

    fun handleVaultImportSuccess(uri: Uri, result: VaultImportResult.Success) {
        val credLabel = if (result.count == 1) "credential" else "credentials"
        val pkLabel = if (result.passkeyCount == 1) "passkey" else "passkeys"
        val baseSummary = when {
            result.count > 0 && result.passkeyCount > 0 ->
                "Successfully imported ${result.count} $credLabel and ${result.passkeyCount} $pkLabel"
            result.passkeyCount > 0 ->
                "Successfully imported ${result.passkeyCount} $pkLabel"
            result.count == 0 && result.skippedPasskeyCount > 0 -> {
                val skipLabel = if (result.skippedPasskeyCount == 1) "passkey is" else "passkeys are"
                "All ${result.skippedPasskeyCount} $skipLabel already in your vault"
            }
            else ->
                "Successfully imported ${result.count} $credLabel"
        }
        val summary = if (result.unsupportedPasskeyCount > 0) {
            "$baseSummary (${result.unsupportedPasskeyCount} non-ES256 passkey skipped)"
        } else {
            baseSummary
        }
        scope.launch {
            snackbarHostState.showSnackbar(summary)
        }
        // Only prompt to delete unencrypted plaintext files (never nag for encrypted .kdbx vaults)
        if (!result.isEncryptedSource) {
            scope.launch {
                val (fileName, canDelete) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    inspectImportedDocumentForDeletion(context, uri)
                }
                pendingCleanupImportUri = uri
                pendingCleanupImportName = fileName
                pendingCleanupSupportsDelete = canDelete
            }
        }
    }

    val pdfExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val options = pendingPdfOptions
        pendingPdfOptions = null
        if (uri != null && options != null && authState.isAuthenticated) {
            isPdfExportInProgress = true
            passwordViewModel.exportEmergencyPdf(
                uri = uri,
                options = options,
                onSuccess = {
                    isPdfExportInProgress = false
                    showPdfPostExportDialog = true
                },
                onError = { err ->
                    isPdfExportInProgress = false
                    scope.launch {
                        snackbarHostState.showSnackbar("PDF export failed: $err")
                    }
                }
            )
        }
    }

    val kdbxExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val pwdChars = pendingKdbxExportPasswordChars
        pendingKdbxExportPasswordChars = null
        if (uri != null && pwdChars != null && authState.isAuthenticated) {
            isKdbxExportInProgress = true
            passwordViewModel.exportVaultAsKdbx(
                uri = uri,
                passwordChars = pwdChars,
                includeApiKeys = pendingKdbxIncludeApiKeys,
                onSuccess = { exportedCount ->
                    isKdbxExportInProgress = false
                    val label = if (exportedCount == 1) "entry" else "entries"
                    scope.launch {
                        snackbarHostState.showSnackbar("Exported $exportedCount $label to encrypted KeePass (.kdbx)")
                    }
                },
                onError = { err ->
                    isKdbxExportInProgress = false
                    scope.launch {
                        snackbarHostState.showSnackbar("KeePass export failed: $err")
                    }
                }
            )
        } else {
            pwdChars?.fill('\u0000')
            if (uri != null && pwdChars == null && authState.isAuthenticated) {
                scope.launch {
                    snackbarHostState.showSnackbar("KeePass export was interrupted — please try again.")
                }
            }
        }
    }

    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null && authState.isAuthenticated) {
            isCsvExportInProgress = true
            passwordViewModel.exportVaultAsCsv(
                uri = uri,
                includeApiKeys = pendingCsvIncludeApiKeys,
                onSuccess = { exportedCount ->
                    isCsvExportInProgress = false
                    csvPostExportCount = exportedCount
                },
                onError = { err ->
                    isCsvExportInProgress = false
                    scope.launch {
                        snackbarHostState.showSnackbar("CSV export failed: $err")
                    }
                }
            )
        }
    }

    val vaultImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {}

            isVaultImportInProgress = true
            passwordViewModel.importVaultFile(uri = uri) { result ->
                isVaultImportInProgress = false
                when (result) {
                    is VaultImportResult.Success -> handleVaultImportSuccess(uri, result)
                    is VaultImportResult.NeedsKdbxCredentials -> {
                        pendingKdbxUri = result.uri
                        pendingKdbxFileName = result.fileName
                        kdbxImportError = null
                    }
                    is VaultImportResult.EncryptedExport -> {
                        vaultImportAlertTitle = "Encrypted Export Detected"
                        vaultImportAlertMessage = result.message
                    }
                    is VaultImportResult.Empty -> {
                        vaultImportAlertTitle = "No Credentials Imported"
                        vaultImportAlertMessage = result.message
                    }
                    is VaultImportResult.Error -> {
                        vaultImportAlertTitle = "Import Failed"
                        vaultImportAlertMessage = result.message
                    }
                }
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val pwd = pendingExportPassword
        pendingExportPassword = ""
        if (uri != null && pwd.isNotEmpty()) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) { /* Some providers don't support persistable permissions — that's OK */ }

            isBackupInProgress = true
            passwordViewModel.exportBackup(
                uri = uri,
                password = pwd,
                includeAppSettings = pendingIncludeSettings,
                onSuccess = {
                    isBackupInProgress = false
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            if (pendingIncludeSettings) "Backup & app settings exported" else "Backup exported successfully"
                        )
                    }
                },
                onError = { error ->
                    isBackupInProgress = false
                    scope.launch {
                        snackbarHostState.showSnackbar("Export failed: $error")
                    }
                }
            )
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) { /* Some providers don't support persistable permissions — that's OK */ }
            importUriString = uri.toString()
            backupPasswordToEnter = ""
            backupPasswordToEnterVisible = false
            showEnterBackupPasswordDialog = true
        }
    }

    // Set Backup Password Dialog (for export)
    if (showSetBackupPasswordDialog) {
        SetBackupPasswordDialog(
            authViewModel = authViewModel,
            isBackupInProgress = isBackupInProgress,
            onDismiss = { showSetBackupPasswordDialog = false },
            onConfirmedForExport = { exportPassword, includeSettings ->
                pendingExportPassword = exportPassword
                pendingIncludeSettings = includeSettings
                showSetBackupPasswordDialog = false
                MainActivity.setExpectingExternalActivity(true)
                exportLauncher.launch("aipospm_backup.bin")
            }
        )
    }

    if (showSaveExceptionsDialog) {
        SavePromptExceptionsDialog(
            exceptions = autofillSaveExceptions,
            onAddException = { raw -> vaultPrefs.addAutofillSaveException(raw) },
            onRemoveException = { origin -> vaultPrefs.removeAutofillSaveException(origin) },
            onDismiss = { showSaveExceptionsDialog = false }
        )
    }

    if (showTrustedAppsDialog) {
        val entryTitlesById = remember(allPasswordsForTrustLabels) {
            allPasswordsForTrustLabels.associate { it.id to it.title }
        }
        TrustedAutofillAppsDialog(
            trustedLinks = trustedAutofillAppLinks,
            entryTitlesById = entryTitlesById,
            onRemoveLink = { linkKey -> vaultPrefs.removeTrustedAutofillAppLink(linkKey) },
            onDismiss = { showTrustedAppsDialog = false }
        )
    }

    val activeKdbxUri = pendingKdbxUri
    if (activeKdbxUri != null) {
        KdbxImportDialog(
            fileName = pendingKdbxFileName,
            isImporting = isKdbxImporting,
            errorMessage = kdbxImportError,
            onClearError = { kdbxImportError = null },
            onDismiss = {
                pendingKdbxUri = null
                pendingKdbxFileName = null
                kdbxImportError = null
            },
            onUnlockAndImport = { passwordChars, keyFileUri ->
                isKdbxImporting = true
                kdbxImportError = null
                passwordViewModel.importKdbxFile(
                    uri = activeKdbxUri,
                    passwordChars = passwordChars,
                    keyFileUri = keyFileUri
                ) { result ->
                    isKdbxImporting = false
                    when (result) {
                        is VaultImportResult.Success -> {
                            pendingKdbxUri = null
                            pendingKdbxFileName = null
                            kdbxImportError = null
                            handleVaultImportSuccess(activeKdbxUri, result)
                        }
                        is VaultImportResult.Empty -> {
                            pendingKdbxUri = null
                            pendingKdbxFileName = null
                            vaultImportAlertTitle = "No Credentials Imported"
                            vaultImportAlertMessage = result.message
                        }
                        is VaultImportResult.Error -> {
                            kdbxImportError = result.message
                        }
                        is VaultImportResult.EncryptedExport -> {
                            kdbxImportError = result.message
                        }
                        is VaultImportResult.NeedsKdbxCredentials -> {
                            kdbxImportError = "Please enter the KeePass master password or attach a key file."
                        }
                    }
                }
            }
        )
    }

    if (showPdfExportDialog) {
        EmergencyPdfExportDialog(
            authViewModel = authViewModel,
            canUseBiometric = canUseBiometric,
            isBiometricEnabled = isBiometricEnabled,
            isKeyFileEnabled = authState.isKeyFileEnabled,
            isExporting = isPdfExportInProgress,
            onDismiss = { showPdfExportDialog = false },
            onConfirmedForPdfExport = { options ->
                pendingPdfOptions = options
                showPdfExportDialog = false
                val dateSuffix = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US)
                    .format(java.util.Date())
                MainActivity.setExpectingExternalActivity(true)
                pdfExportLauncher.launch("aipos_emergency_backup_$dateSuffix.pdf")
            }
        )
    }

    if (showPdfPostExportDialog) {
        EmergencyPdfPostExportDialog(
            onDismiss = { showPdfPostExportDialog = false }
        )
    }

    if (showKdbxExportDialog) {
        KdbxExportDialog(
            authViewModel = authViewModel,
            isExporting = isKdbxExportInProgress,
            onDismiss = { showKdbxExportDialog = false },
            onConfirmedForKdbxExport = { passwordChars, includeApiKeys ->
                pendingKdbxExportPasswordChars?.fill('\u0000')
                pendingKdbxExportPasswordChars = passwordChars
                pendingKdbxIncludeApiKeys = includeApiKeys
                showKdbxExportDialog = false
                val dateSuffix = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US)
                    .format(java.util.Date())
                MainActivity.setExpectingExternalActivity(true)
                kdbxExportLauncher.launch("aipos_export_$dateSuffix.kdbx")
            }
        )
    }

    if (showCsvExportDialog) {
        CsvExportDialog(
            authViewModel = authViewModel,
            canUseBiometric = canUseBiometric,
            isBiometricEnabled = isBiometricEnabled,
            isKeyFileEnabled = authState.isKeyFileEnabled,
            isExporting = isCsvExportInProgress,
            onDismiss = { showCsvExportDialog = false },
            onConfirmedForCsvExport = { includeApiKeys ->
                pendingCsvIncludeApiKeys = includeApiKeys
                showCsvExportDialog = false
                val dateSuffix = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US)
                    .format(java.util.Date())
                MainActivity.setExpectingExternalActivity(true)
                csvExportLauncher.launch("aipos_export_$dateSuffix.csv")
            }
        )
    }

    csvPostExportCount?.let { count ->
        CsvPostExportDialog(
            exportedCount = count,
            onDismiss = { csvPostExportCount = null }
        )
    }

    // Enter Backup Password Dialog (for import)
    if (showEnterBackupPasswordDialog) {
        AlertDialog(
            onDismissRequest = { if (!isBackupInProgress) showEnterBackupPasswordDialog = false },
            title = { Text("Enter Backup Password") },
            text = {
                Column {
                    Text(
                        text = "Enter the password that was used to encrypt this backup file to restore your database.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = backupPasswordToEnter,
                        onValueChange = { backupPasswordToEnter = it },
                        label = { Text("Backup Password") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        visualTransformation = if (backupPasswordToEnterVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            autoCorrectEnabled = false
                        ),
                        trailingIcon = {
                            IconButton(onClick = { backupPasswordToEnterVisible = !backupPasswordToEnterVisible }) {
                                Icon(
                                    imageVector = if (backupPasswordToEnterVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (backupPasswordToEnterVisible) "Hide password" else "Show password"
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val uri = importUri
                        if (uri != null && backupPasswordToEnter.isNotEmpty()) {
                            isBackupInProgress = true
                            showEnterBackupPasswordDialog = false
                            val pwd = backupPasswordToEnter
                            backupPasswordToEnter = ""
                            passwordViewModel.importBackup(
                                uri = uri,
                                password = pwd,
                                onSuccess = {
                                    isBackupInProgress = false
                                    importUriString = null
                                    authViewModel.refreshSettingsFromStorage()
                                    apiKeyViewModel?.refreshPreferencesFromStorage()
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Database & settings restored successfully")
                                    }
                                },
                                onError = { error ->
                                    isBackupInProgress = false
                                    importUriString = null
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Restore failed: $error")
                                    }
                                }
                            )
                        }
                    },
                    enabled = backupPasswordToEnter.isNotEmpty() && !isBackupInProgress
                ) {
                    Text("Restore")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showEnterBackupPasswordDialog = false
                        importUriString = null
                        backupPasswordToEnter = ""
                    },
                    enabled = !isBackupInProgress
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    val semantic = MaterialTheme.semanticColors
    val topBarScrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(topBarScrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text("Settings", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                scrollBehavior = topBarScrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        AdaptiveCenteredBox(
            modifier = Modifier
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding(),
            maxWidth = 640.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
            ) {
                // Appearance Section (Material 3 Theme & Material You Dynamic Color)
                SettingsSectionHeader(title = "Appearance", icon = Icons.Default.Palette)
                SettingsSectionGroup {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Text(
                            text = "Theme",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Follow device appearance or lock Light / Dark mode",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        val modes = AppThemeMode.entries
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            modes.forEachIndexed { index, mode ->
                                SegmentedButton(
                                    selected = themeMode == mode,
                                    onClick = {
                                        vaultPrefs.setThemeMode(mode)
                                        com.aipos.aipospm.security.WindowSecurityHelper.applySystemNightMode(context, mode)
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = index,
                                        count = modes.size
                                    )
                                ) {
                                    Text(mode.displayName)
                                }
                            }
                        }
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        SettingsGroupDivider()
                        SettingsSwitchRow(
                            title = "Dynamic Color (Material You)",
                            subtitle = "Adapt app accents from your device wallpaper, or turn off for AIPOS Teal & Obsidian",
                            checked = dynamicColorEnabled,
                            onCheckedChange = { vaultPrefs.setDynamicColorEnabled(it) }
                        )
                        SettingsGroupDivider()
                        SettingsSwitchRow(
                            title = "Startup Splash Screen",
                            subtitle = "Show the themed AIPOS logo on launch, or turn off for an instant blank launch without splash animation",
                            checked = startupSplashEnabled,
                            onCheckedChange = { enabled ->
                                vaultPrefs.setStartupSplashEnabled(enabled)
                                com.aipos.aipospm.security.WindowSecurityHelper.findActivity(context)?.let { act ->
                                    com.aipos.aipospm.security.WindowSecurityHelper.applyStartupSplashPreference(act, enabled)
                                }
                            }
                        )
                    }

                    SettingsGroupDivider()

                    AppIconPickerSection(
                        selectedPreset = appIconPreset,
                        onSelectPreset = { preset ->
                            if (appIconPreset != preset) {
                                vaultPrefs.setAppIconPreset(preset)
                                AppIconManager.applyPreset(context, preset)
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        "App icon set to ${preset.displayName}. Launcher may take a moment to refresh."
                                    )
                                }
                            }
                        }
                    )

                    SettingsGroupDivider()

                    DefaultLandingTabSection(
                        selectedTab = defaultLandingTab,
                        onSelectTab = { vaultPrefs.setDefaultLandingTab(it) }
                    )
                }

                // Security Section
                SettingsSectionHeader(title = "Security", icon = Icons.Default.Security)

                var timeoutMenuExpanded by remember { mutableStateOf(false) }
                val timeoutOptions = listOf(
                    Pair("Immediately", 0),
                    Pair("1 Minute", 1),
                    Pair("5 Minutes", 5),
                    Pair("10 Minutes", 10),
                    Pair("Never", -1)
                )
                val currentTimeoutLabel = timeoutOptions.firstOrNull { it.second == authState.autoLockTimeout }?.first ?: "Never"
                val supportsPasskeys = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

                SettingsSectionGroup {
                    if (canUseBiometric) {
                        SettingsSwitchRow(
                            title = "Biometric Unlock",
                            subtitle = "Use fingerprint or face to unlock the vault",
                            checked = isBiometricEnabled,
                            onCheckedChange = { authViewModel.setBiometricEnabled(it) }
                        )
                        SettingsGroupDivider()
                    }

                    SettingsNavigationRow(
                        title = "Local Key File Unlock",
                        subtitle = if (authState.isKeyFileEnabled) {
                            val label = authState.keyFileLabel ?: "Configured"
                            "Active ($label) — unlock without typing on keyboard"
                        } else {
                            "Unlock vault with a local key file (immune to keyloggers)"
                        },
                        badgeText = if (authState.isKeyFileEnabled) "Active" else "Off",
                        badgeContainerColor = if (authState.isKeyFileEnabled) semantic.successContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                        badgeContentColor = if (authState.isKeyFileEnabled) semantic.onSuccessContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = {
                            showKeyFileDialog = true
                        },
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                    SettingsGroupDivider()

                    // Auto-Lock Timeout row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { timeoutMenuExpanded = true }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto-Lock Timeout",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Lock app after backgrounding",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Box {
                            TextButton(onClick = { timeoutMenuExpanded = true }) {
                                Text(currentTimeoutLabel)
                            }
                            DropdownMenu(
                                expanded = timeoutMenuExpanded,
                                onDismissRequest = { timeoutMenuExpanded = false }
                            ) {
                                timeoutOptions.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option.first) },
                                        trailingIcon = if (option.second == authState.autoLockTimeout) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = "Selected",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        } else null,
                                        onClick = {
                                            authViewModel.setAutoLockTimeout(option.second)
                                            timeoutMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    SettingsGroupDivider()

                    SettingsSwitchRow(
                        title = "Screen Privacy",
                        subtitle = "Block screenshots and hide content in recent apps switcher",
                        checked = authState.isScreenSecurityEnabled,
                        onCheckedChange = { authViewModel.setScreenSecurity(it) }
                    )

                    SettingsGroupDivider()

                    SettingsNavigationRow(
                        title = "Autofill Service",
                        subtitle = if (isAutofillEnabled)
                            "Inline keyboard chips, 2-step continuity & 2FA autofill active"
                        else
                            "Tap to enable AIPOS as your device's Autofill Provider",
                        badgeText = if (isAutofillEnabled) "Active" else "Disabled",
                        badgeContainerColor = if (isAutofillEnabled) semantic.successContainer else semantic.warningContainer,
                        badgeContentColor = if (isAutofillEnabled) semantic.onSuccessContainer else semantic.onWarningContainer,
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                MainActivity.setExpectingExternalActivity(true)
                                try {
                                    val intent = Intent(android.provider.Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE).apply {
                                        data = android.net.Uri.parse("package:com.aipos.aipospm")
                                    }
                                    context.startActivity(intent)
                                } catch (_: Exception) {
                                    try {
                                        context.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS))
                                    } catch (_: Exception) {
                                        MainActivity.setExpectingExternalActivity(false)
                                    }
                                }
                            } else {
                                scope.launch {
                                    snackbarHostState.showSnackbar("Autofill requires Android 8.0 or higher")
                                }
                            }
                        },
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )

                    SettingsGroupDivider()

                    SettingsSwitchRow(
                        title = "Prompt to Save New Passwords",
                        subtitle = "Ask to save credentials after sign-in when not already stored in your vault",
                        checked = autofillSavePromptEnabled,
                        onCheckedChange = { vaultPrefs.setAutofillSavePromptEnabled(it) }
                    )

                    SettingsGroupDivider()

                    SettingsNavigationRow(
                        title = "Save Prompt Exceptions",
                        subtitle = if (autofillSaveExceptions.isEmpty()) {
                            "Manage sites and apps that never ask to save passwords"
                        } else {
                            val count = autofillSaveExceptions.size
                            "$count excluded ${if (count == 1) "site or app" else "sites or apps"} — tap to manage"
                        },
                        badgeText = if (autofillSaveExceptions.isNotEmpty()) "${autofillSaveExceptions.size}" else null,
                        badgeContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        badgeContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = { showSaveExceptionsDialog = true },
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )

                    SettingsGroupDivider()

                    SettingsNavigationRow(
                        title = "Trusted Autofill Apps",
                        subtitle = if (trustedAutofillAppLinks.isEmpty()) {
                            "Review and revoke linked native Android apps (Phishing Guard)"
                        } else {
                            val count = trustedAutofillAppLinks.size
                            "$count linked native ${if (count == 1) "app" else "apps"} — tap to manage"
                        },
                        badgeText = if (trustedAutofillAppLinks.isNotEmpty()) "${trustedAutofillAppLinks.size}" else null,
                        badgeContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        badgeContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = { showTrustedAppsDialog = true },
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )

                    SettingsGroupDivider()

                    SettingsNavigationRow(
                        title = "Passkey Provider",
                        subtitle = when {
                            !supportsPasskeys -> "Upgrade to Android 14+ to enable system-wide offline Passwords & Passkeys"
                            isPasskeyProviderEnabled -> "AIPOS is active as an offline Passwords & Passkeys provider"
                            else -> "Tap to enable AIPOS under Passwords, passkeys & accounts"
                        },
                        badgeText = when {
                            !supportsPasskeys -> "Requires Android 14"
                            isPasskeyProviderEnabled -> "Active"
                            else -> "Disabled"
                        },
                        badgeContainerColor = if (supportsPasskeys && isPasskeyProviderEnabled) semantic.successContainer else semantic.warningContainer,
                        badgeContentColor = if (supportsPasskeys && isPasskeyProviderEnabled) semantic.onSuccessContainer else semantic.onWarningContainer,
                        onClick = {
                            if (supportsPasskeys) {
                                MainActivity.setExpectingExternalActivity(true)
                                if (!com.aipos.aipospm.security.WindowSecurityHelper.openPasskeyProviderSettings(context)) {
                                    MainActivity.setExpectingExternalActivity(false)
                                }
                            } else {
                                scope.launch {
                                    snackbarHostState.showSnackbar("System Passkey Provider requires Android 14 (API 34) or higher")
                                }
                            }
                        },
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )

                    SettingsGroupDivider()

                    // Expandable Change Master Password row
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SettingsNavigationRow(
                            title = "Change Master Password",
                            subtitle = "Update your vault master password",
                            onClick = { showChangePassword = !showChangePassword },
                            trailing = {
                                Icon(
                                    imageVector = if (showChangePassword) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = if (showChangePassword) "Collapse" else "Expand",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        )

                        if (showChangePassword) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                            ) {
                                OutlinedTextField(
                                    value = currentPassword,
                                    onValueChange = { currentPassword = it },
                                    label = { Text("Current Password") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    visualTransformation = if (currentPasswordVisible) VisualTransformation.None
                                    else PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Password,
                                        autoCorrectEnabled = false
                                    ),
                                    trailingIcon = {
                                        IconButton(onClick = {
                                            currentPasswordVisible = !currentPasswordVisible
                                        }) {
                                            Icon(
                                                imageVector = if (currentPasswordVisible) Icons.Default.VisibilityOff
                                                else Icons.Default.Visibility,
                                                contentDescription = if (currentPasswordVisible) "Hide password" else "Show password"
                                            )
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp)
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                OutlinedTextField(
                                    value = newPassword,
                                    onValueChange = { newPassword = it },
                                    label = { Text("New Password") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    visualTransformation = if (newPasswordVisible) VisualTransformation.None
                                    else PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Password,
                                        autoCorrectEnabled = false
                                    ),
                                    trailingIcon = {
                                        IconButton(onClick = {
                                            newPasswordVisible = !newPasswordVisible
                                        }) {
                                            Icon(
                                                imageVector = if (newPasswordVisible) Icons.Default.VisibilityOff
                                                else Icons.Default.Visibility,
                                                contentDescription = if (newPasswordVisible) "Hide password" else "Show password"
                                            )
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp)
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                OutlinedTextField(
                                    value = confirmNewPassword,
                                    onValueChange = { confirmNewPassword = it },
                                    label = { Text("Confirm New Password") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    visualTransformation = PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Password,
                                        autoCorrectEnabled = false
                                    ),
                                    shape = RoundedCornerShape(12.dp)
                                )

                                Spacer(modifier = Modifier.height(14.dp))

                                val changePasswordBtnInteractionSource = remember { MutableInteractionSource() }
                                Button(
                                    onClick = {
                                        authViewModel.changeMasterPassword(
                                            currentPassword, newPassword, confirmNewPassword
                                        ) { success ->
                                            if (success) {
                                                scope.launch {
                                                    snackbarHostState.showSnackbar("Password changed successfully")
                                                }
                                                currentPassword = ""
                                                newPassword = ""
                                                confirmNewPassword = ""
                                                showChangePassword = false
                                            }
                                        }
                                    },
                                    interactionSource = changePasswordBtnInteractionSource,
                                    modifier = Modifier.fillMaxWidth().pressScale(changePasswordBtnInteractionSource),
                                    shape = RoundedCornerShape(12.dp),
                                    enabled = !authState.isLoading && currentPassword.isNotBlank() && newPassword.isNotBlank() && confirmNewPassword.isNotBlank()
                                ) {
                                    Text(if (authState.isLoading) "Updating..." else "Change Password")
                                }
                            }
                        }
                    }

                    SettingsGroupDivider()

                    SettingsNavigationRow(
                        title = "Emergency Recovery Key",
                        subtitle = "View or copy your emergency recovery key",
                        onClick = { showViewKeyPasswordDialog = true },
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                }

                // General Section
                SettingsSectionHeader(title = "General", icon = Icons.Default.Settings)
                SettingsSectionGroup {
                    SettingsNavigationRow(
                        title = "Manage Categories",
                        subtitle = "Create and organize custom folders",
                        onClick = onNavigateToManageCategories,
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )

                    SettingsGroupDivider()

                    SettingsNavigationRow(
                        title = "Trash",
                        subtitle = "Restore or permanently delete items (30-day auto purge)",
                        badgeText = if (totalDeletedCount > 0) "$totalDeletedCount" else null,
                        badgeContainerColor = semantic.dangerContainer,
                        badgeContentColor = semantic.onDangerContainer,
                        onClick = onNavigateToTrash,
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )

                    SettingsGroupDivider()

                    SettingsSwitchRow(
                        title = "Swipe Left to Delete",
                        subtitle = "Allow swiping left on entries to move them to Trash (off by default)",
                        checked = swipeToDeleteEnabled,
                        onCheckedChange = { vaultPrefs.setSwipeToDeleteEnabled(it) }
                    )
                }

                // Backup & Restore Section (one dominant primary action + tonal/outlined secondary actions)
                SettingsSectionHeader(title = "Backup & Restore", icon = Icons.Default.Backup)
                SettingsSectionGroup {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Encrypted Local Backups",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Export your vault and app settings to a password-encrypted .bin file, or restore from a previous backup.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        val exportBtnInteractionSource = remember { MutableInteractionSource() }
                        val importBtnInteractionSource = remember { MutableInteractionSource() }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    showSetBackupPasswordDialog = true
                                },
                                interactionSource = exportBtnInteractionSource,
                                modifier = Modifier.weight(1f).pressScale(exportBtnInteractionSource),
                                shape = RoundedCornerShape(12.dp),
                                enabled = !isBackupInProgress
                            ) {
                                Text(if (isBackupInProgress) "Working..." else "Export Backup")
                            }
                            FilledTonalButton(
                                onClick = {
                                    MainActivity.setExpectingExternalActivity(true)
                                    importLauncher.launch(arrayOf("application/octet-stream", "*/*"))
                                },
                                interactionSource = importBtnInteractionSource,
                                modifier = Modifier.weight(1f).pressScale(importBtnInteractionSource),
                                shape = RoundedCornerShape(12.dp),
                                enabled = !isBackupInProgress
                            ) {
                                Text(if (isBackupInProgress) "Working..." else "Import Backup")
                            }
                        }
                    }

                    SettingsGroupDivider()

                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Import Third-Party Vaults",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Import encrypted KeePass (.kdbx) databases directly, AliasVault (.avux / JSON / CSV) credentials & passkeys, Bitwarden (JSON / CSV), or 1Password CSV—processed 100% offline.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        val vaultImportBtnInteractionSource = remember { MutableInteractionSource() }
                        OutlinedButton(
                            onClick = {
                                MainActivity.setExpectingExternalActivity(true)
                                vaultImportLauncher.launch(arrayOf("*/*"))
                            },
                            interactionSource = vaultImportBtnInteractionSource,
                            modifier = Modifier.fillMaxWidth().pressScale(vaultImportBtnInteractionSource),
                            shape = RoundedCornerShape(12.dp),
                            enabled = !isVaultImportInProgress && !isBackupInProgress && !isKdbxImporting
                        ) {
                            Text(if (isVaultImportInProgress || isKdbxImporting) "Importing..." else "Import Vault (.kdbx, .avux, JSON, CSV)")
                        }
                    }

                    SettingsGroupDivider()

                    val isAnyExportInProgress = isBackupInProgress ||
                        isPdfExportInProgress ||
                        isKdbxExportInProgress ||
                        isCsvExportInProgress

                    SettingsNavigationRow(
                        title = "Export KeePass Database (.kdbx)",
                        subtitle = if (isKdbxExportInProgress) {
                            "Encrypting KDBX 4.0 database offline..."
                        } else {
                            "Encrypted export for KeePassDX, KeePassXC, Bitwarden & more"
                        },
                        onClick = {
                            if (!isAnyExportInProgress) {
                                showKdbxExportDialog = true
                            }
                        },
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )

                    SettingsGroupDivider()

                    SettingsNavigationRow(
                        title = "Export Unencrypted CSV (.csv)",
                        subtitle = if (isCsvExportInProgress) {
                            "Exporting unencrypted CSV file..."
                        } else {
                            "Plaintext CSV compatible with Bitwarden, KeePass, 1Password & browsers"
                        },
                        onClick = {
                            if (!isAnyExportInProgress) {
                                showCsvExportDialog = true
                            }
                        },
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )

                    SettingsGroupDivider()

                    SettingsNavigationRow(
                        title = "Printable PDF Emergency Sheet",
                        subtitle = if (isPdfExportInProgress) {
                            "Generating offline A4 PDF backup..."
                        } else {
                            "Export a print-ready paper backup with optional 2FA QR codes (unencrypted)"
                        },
                        onClick = {
                            if (!isAnyExportInProgress) {
                                showPdfExportDialog = true
                            }
                        },
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                }

                val versionInfo = remember(context) {
                    VaultPreferencesManager.resolveAppVersionInfo(context)
                }
                val appVersion = "v${versionInfo.second}"

                fun openExternalUrl(url: String, fallbackUrl: String? = null) {
                    try {
                        val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))
                        context.startActivity(intent)
                    } catch (_: Exception) {
                        if (fallbackUrl != null) {
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(fallbackUrl)))
                            } catch (_: Exception) {
                                scope.launch {
                                    snackbarHostState.showSnackbar("No browser found to open link")
                                }
                            }
                        } else {
                            scope.launch {
                                snackbarHostState.showSnackbar("No browser found to open link")
                            }
                        }
                    }
                }

                // Updates & Release Notes Section (clean Material 3 grouped list rows — no stacked button borders)
                SettingsSectionHeader(title = "Updates & Release Notes", icon = Icons.Default.SystemUpdateAlt)
                SettingsSectionGroup {
                    SettingsNavigationRow(
                        title = "What's New",
                        subtitle = "View offline release highlights & changelog",
                        badgeText = appVersion,
                        badgeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        badgeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        onClick = { showWhatsNewSheet = true },
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )

                    SettingsGroupDivider()

                    SettingsNavigationRow(
                        title = "GitHub Releases",
                        subtitle = "Check for the latest APKs and pre-releases",
                        onClick = { openExternalUrl(ReleaseChangelogCatalog.GITHUB_RELEASES_URL) },
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = "Open GitHub Releases",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    )

                    SettingsGroupDivider()

                    SettingsNavigationRow(
                        title = "Open on F-Droid",
                        subtitle = "Browse verified FOSS builds on F-Droid",
                        onClick = { openExternalUrl(ReleaseChangelogCatalog.FDROID_URL) },
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = "Open on F-Droid",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    )

                    SettingsGroupDivider()

                    SettingsNavigationRow(
                        title = "Auto-Notify with Obtainium",
                        subtitle = "Track GitHub releases automatically while AIPOS stays offline",
                        onClick = {
                            openExternalUrl(
                                url = ReleaseChangelogCatalog.OBTAINIUM_DEEPLINK_URL,
                                fallbackUrl = ReleaseChangelogCatalog.OBTAINIUM_FALLBACK_URL
                            )
                        },
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = "Open in Obtainium",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    )
                }

                Text(
                    text = "AIPOS uses zero internet permissions — update links open externally in your browser or Obtainium.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
                )

                // About Section
                SettingsSectionHeader(title = "About", icon = Icons.Default.Info)
                SettingsSectionGroup {
                    Column(modifier = Modifier.padding(16.dp)) {
                        InfoRow("App Name", "AIPOS Password Manager")
                        InfoRow("Version", appVersion)
                        InfoRow("Developed by", "gininaba")
                        InfoRow("License", "Apache License 2.0 (FOSS)")
                        InfoRow("Security", "AES-256-GCM Encryption")
                        InfoRow("Storage", "Fully Offline (Local Only)")
                    }

                    SettingsGroupDivider()

                    SettingsNavigationRow(
                        title = "Sponsor on GitHub",
                        subtitle = "Support independent open-source development (opens in browser)",
                        onClick = { openExternalUrl(ReleaseChangelogCatalog.GITHUB_SPONSORS_URL) },
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = "Open GitHub Sponsors",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    )

                    SettingsGroupDivider()

                    SettingsNavigationRow(
                        title = "Buy Me a Coffee",
                        subtitle = "Optional one-time tip to support AIPOS (opens in browser)",
                        onClick = { openExternalUrl(ReleaseChangelogCatalog.BUY_ME_A_COFFEE_URL) },
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = "Open Buy Me a Coffee",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    )
                }

                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }

    if (showWhatsNewSheet) {
        val currentVersionName = remember(context) {
            VaultPreferencesManager.resolveAppVersionInfo(context).second
        }
        WhatsNewBottomSheet(
            currentVersionName = currentVersionName,
            onDismiss = { showWhatsNewSheet = false },
            onOpenGitHubReleases = {
                showWhatsNewSheet = false
                try {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, android.net.Uri.parse(ReleaseChangelogCatalog.GITHUB_RELEASES_URL))
                    )
                } catch (_: Exception) {
                    scope.launch {
                        snackbarHostState.showSnackbar("No browser found to open link")
                    }
                }
            }
        )
    }

    if (showViewKeyPasswordDialog) {
        var verifyPasswordInput by remember { mutableStateOf("") }
        var verifyPasswordVisible by remember { mutableStateOf(false) }
        var verifyError by remember { mutableStateOf<String?>(null) }
        var isVerifyingKey by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { 
                if (!isVerifyingKey) {
                    showViewKeyPasswordDialog = false 
                    verifyPasswordInput = ""
                    verifyError = null
                }
            },
            title = { Text("Confirm Master Password") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "To view your emergency recovery key, please verify your master password.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = verifyPasswordInput,
                        onValueChange = { verifyPasswordInput = it },
                        label = { Text("Master Password") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        visualTransformation = if (verifyPasswordVisible) VisualTransformation.None
                        else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            autoCorrectEnabled = false
                        ),
                        trailingIcon = {
                            IconButton(onClick = { verifyPasswordVisible = !verifyPasswordVisible }) {
                                Icon(
                                    imageVector = if (verifyPasswordVisible) Icons.Default.VisibilityOff
                                    else Icons.Default.Visibility,
                                    contentDescription = null
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp)
                    )
                    if (verifyError != null) {
                        Text(
                            text = verifyError!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (isVerifyingKey) return@TextButton
                        isVerifyingKey = true
                        verifyError = null
                        authViewModel.verifyMasterPasswordForAction(verifyPasswordInput) { isCorrect, errMsg ->
                            if (isCorrect) {
                                authViewModel.getDecryptedRecoveryKeyAsync { key ->
                                    isVerifyingKey = false
                                    if (key != null) {
                                        decryptedRecoveryKey = key
                                        showRecoveryKeyDialog = true
                                        showViewKeyPasswordDialog = false
                                        verifyPasswordInput = ""
                                        verifyError = null
                                    } else {
                                        verifyError = "Recovery key not found. Please set a new password to generate one."
                                    }
                                }
                            } else {
                                isVerifyingKey = false
                                verifyError = errMsg ?: "Incorrect master password"
                            }
                        }
                    },
                    enabled = !isVerifyingKey && verifyPasswordInput.isNotBlank()
                ) {
                    Text(if (isVerifyingKey) "Verifying..." else "Confirm")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showViewKeyPasswordDialog = false
                        verifyPasswordInput = ""
                        verifyError = null
                    },
                    enabled = !isVerifyingKey
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showRecoveryKeyDialog) {
        AlertDialog(
            onDismissRequest = {
                showRecoveryKeyDialog = false
                decryptedRecoveryKey = ""
            },
            title = { Text("Emergency Recovery Key") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(
                        text = "Write down this key or save it in a secure offline location.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                    ) {
                        Text(
                            text = decryptedRecoveryKey,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        ClipboardHelper.copyAndScheduleClear(context, "Recovery Key", decryptedRecoveryKey)
                    }
                ) {
                    Text("Copy")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showRecoveryKeyDialog = false
                    decryptedRecoveryKey = ""
                }) {
                    Text("Close")
                }
            }
        )
    }

    if (showKeyFileDialog) {
        LocalKeyFileDialog(
            authViewModel = authViewModel,
            isKeyFileEnabled = authState.isKeyFileEnabled,
            keyFileLabel = authState.keyFileLabel,
            onDismiss = { showKeyFileDialog = false },
            onCompletedWithMessage = { msg ->
                showKeyFileDialog = false
                scope.launch { snackbarHostState.showSnackbar(msg) }
            }
        )
    }

    pendingCleanupImportUri?.let { cleanupUri ->
        PostImportCleanupDialog(
            cleanupUri = cleanupUri,
            displayName = pendingCleanupImportName,
            supportsDelete = pendingCleanupSupportsDelete,
            onDismiss = {
                pendingCleanupImportUri = null
                pendingCleanupImportName = null
                pendingCleanupSupportsDelete = false
            },
            onDeletionResult = { msg ->
                scope.launch { snackbarHostState.showSnackbar(msg) }
            }
        )
    }

    if (vaultImportAlertTitle != null && vaultImportAlertMessage != null) {
        AlertDialog(
            onDismissRequest = {
                vaultImportAlertTitle = null
                vaultImportAlertMessage = null
            },
            title = { Text(vaultImportAlertTitle!!) },
            text = {
                Text(
                    text = vaultImportAlertMessage!!,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vaultImportAlertTitle = null
                        vaultImportAlertMessage = null
                    }
                ) {
                    Text("OK")
                }
            }
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
    }
}
