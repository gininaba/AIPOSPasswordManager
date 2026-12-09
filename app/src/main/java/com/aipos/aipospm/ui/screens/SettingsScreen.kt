package com.aipos.aipospm.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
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
import androidx.compose.ui.text.font.FontFamily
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
import com.aipos.aipospm.data.AppThemeMode
import com.aipos.aipospm.data.ReleaseChangelogCatalog
import com.aipos.aipospm.data.VaultPreferencesManager
import com.aipos.aipospm.security.ClipboardHelper
import com.aipos.aipospm.security.KeyFileCrypto
import com.aipos.aipospm.security.MasterPasswordManager
import com.aipos.aipospm.ui.components.AdaptiveCenteredBox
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
    val themeMode by vaultPrefs.themeMode.collectAsStateWithLifecycle()
    val dynamicColorEnabled by vaultPrefs.dynamicColorEnabled.collectAsStateWithLifecycle()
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

    var isAutofillEnabled by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val am = context.getSystemService(android.view.autofill.AutofillManager::class.java)
                am != null && am.isAutofillSupported && am.hasEnabledAutofillServices()
            } else false
        )
    }

    var isPasskeyProviderEnabled by remember {
        mutableStateOf(checkPasskeyProviderEnabled())
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val am = context.getSystemService(android.view.autofill.AutofillManager::class.java)
                    isAutofillEnabled = am != null && am.isAutofillSupported && am.hasEnabledAutofillServices()
                }
                isPasskeyProviderEnabled = checkPasskeyProviderEnabled()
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
    var backupPasswordToSet by remember { mutableStateOf("") }
    var confirmBackupPasswordToSet by remember { mutableStateOf("") }
    var backupPasswordVisible by remember { mutableStateOf(false) }
    var confirmBackupPasswordVisible by remember { mutableStateOf(false) }
    var showSetBackupPasswordDialog by remember { mutableStateOf(false) }
    var pendingExportPassword by remember { mutableStateOf("") }
    var includeAppSettings by remember { mutableStateOf(true) }
    var pendingIncludeSettings by remember { mutableStateOf(true) }
    var isBackupInProgress by remember { mutableStateOf(false) }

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
    var keyFileDialogVerified by remember { mutableStateOf(false) }
    var keyFileVerifyPassword by remember { mutableStateOf("") }
    var keyFileVerifyVisible by remember { mutableStateOf(false) }
    var keyFileVerifyError by remember { mutableStateOf<String?>(null) }
    var isKeyFileBusy by remember { mutableStateOf(false) }
    var newlyGeneratedKeyText by remember { mutableStateOf<String?>(null) }
    var newlyGeneratedKeyVisible by remember { mutableStateOf(false) }
    var keyFileDiagnosticResult by remember {
        mutableStateOf<MasterPasswordManager.KeyFileDiagnosticResult?>(null)
    }

    val generateKeyFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(KeyFileCrypto.CREATE_DOCUMENT_MIME_TYPE)
    ) { uri ->
        if (uri != null) {
            isKeyFileBusy = true
            keyFileDiagnosticResult = null
            newlyGeneratedKeyText = null
            newlyGeneratedKeyVisible = false
            authViewModel.generateAndEnrollKeyFile(uri) { success, generatedKeyText, err ->
                isKeyFileBusy = false
                if (success) {
                    newlyGeneratedKeyText = generatedKeyText
                    newlyGeneratedKeyVisible = false
                    scope.launch {
                        snackbarHostState.showSnackbar("Key file created and enabled for unlock")
                    }
                } else {
                    scope.launch {
                        snackbarHostState.showSnackbar(err ?: "Failed to create key file")
                    }
                }
            }
        }
    }

    val selectExistingKeyFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isKeyFileBusy = true
            keyFileDiagnosticResult = null
            newlyGeneratedKeyText = null
            newlyGeneratedKeyVisible = false
            authViewModel.enrollExistingKeyFile(uri) { success, err ->
                isKeyFileBusy = false
                if (success) {
                    showKeyFileDialog = false
                    keyFileDialogVerified = false
                    scope.launch {
                        snackbarHostState.showSnackbar("Local key file enabled for unlock")
                    }
                } else {
                    scope.launch {
                        snackbarHostState.showSnackbar(err ?: "Failed to enroll key file")
                    }
                }
            }
        }
    }

    val verifyKeyFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isKeyFileBusy = true
            keyFileDiagnosticResult = null
            authViewModel.diagnoseKeyFile(uri) { diagnostic ->
                isKeyFileBusy = false
                keyFileDiagnosticResult = diagnostic
            }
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
                    is VaultImportResult.Success -> {
                        val credLabel = if (result.count == 1) "credential" else "credentials"
                        val pkLabel = if (result.passkeyCount == 1) "passkey" else "passkeys"
                        val summary = when {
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
                        scope.launch {
                            snackbarHostState.showSnackbar(summary)
                        }
                        // Post-import plaintext cleanup prompt (#5) — query document flags off main thread
                        scope.launch {
                            val (fileName, canDelete) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                inspectImportedDocumentForDeletion(context, uri)
                            }
                            pendingCleanupImportUri = uri
                            pendingCleanupImportName = fileName
                            pendingCleanupSupportsDelete = canDelete
                        }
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
        backupPasswordToSet = ""
        confirmBackupPasswordToSet = ""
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
        val meetsMinLength = backupPasswordToSet.length >= 8
        val passwordsMatch = meetsMinLength && backupPasswordToSet == confirmBackupPasswordToSet
        AlertDialog(
            onDismissRequest = {
                if (!isBackupInProgress) {
                    showSetBackupPasswordDialog = false
                    backupPasswordToSet = ""
                    confirmBackupPasswordToSet = ""
                }
            },
            title = { Text("Set Backup Password") },
            text = {
                Column {
                    Text(
                        text = "Enter a password (at least 8 characters) to encrypt your backup file. You will need this password to restore your vault data on any device.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(
                        value = backupPasswordToSet,
                        onValueChange = { backupPasswordToSet = it },
                        label = { Text("Backup Password") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        visualTransformation = if (backupPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            autoCorrectEnabled = false
                        ),
                        trailingIcon = {
                            IconButton(onClick = { backupPasswordVisible = !backupPasswordVisible }) {
                                Icon(
                                    imageVector = if (backupPasswordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = if (backupPasswordVisible) "Hide password" else "Show password"
                                )
                            }
                        },
                        isError = backupPasswordToSet.isNotEmpty() && !meetsMinLength,
                        supportingText = {
                            if (backupPasswordToSet.isNotEmpty() && !meetsMinLength) {
                                Text("At least 8 characters required", color = MaterialTheme.colorScheme.error)
                            }
                        },
                        shape = RoundedCornerShape(12.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = confirmBackupPasswordToSet,
                        onValueChange = { confirmBackupPasswordToSet = it },
                        label = { Text("Confirm Backup Password") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        visualTransformation = if (confirmBackupPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            autoCorrectEnabled = false
                        ),
                        trailingIcon = {
                            IconButton(onClick = { confirmBackupPasswordVisible = !confirmBackupPasswordVisible }) {
                                Icon(
                                    imageVector = if (confirmBackupPasswordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = if (confirmBackupPasswordVisible) "Hide password" else "Show password"
                                )
                            }
                        },
                        isError = confirmBackupPasswordToSet.isNotEmpty() && !passwordsMatch,
                        supportingText = {
                            if (confirmBackupPasswordToSet.isNotEmpty() && !passwordsMatch) {
                                Text("Passwords do not match", color = MaterialTheme.colorScheme.error)
                            }
                        },
                        shape = RoundedCornerShape(12.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { includeAppSettings = !includeAppSettings }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = includeAppSettings,
                            onCheckedChange = { includeAppSettings = it }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Include app settings",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Auto-lock, screen privacy, sort order, swipe & autofill",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (passwordsMatch) {
                            pendingExportPassword = backupPasswordToSet
                            pendingIncludeSettings = includeAppSettings
                            showSetBackupPasswordDialog = false
                            MainActivity.setExpectingExternalActivity(true)
                            exportLauncher.launch("aipospm_backup.bin")
                        }
                    },
                    enabled = passwordsMatch && !isBackupInProgress
                ) {
                    Text("Save to File")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showSetBackupPasswordDialog = false
                        backupPasswordToSet = ""
                        confirmBackupPasswordToSet = ""
                    },
                    enabled = !isBackupInProgress
                ) {
                    Text("Cancel")
                }
            }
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
                                    onClick = { vaultPrefs.setThemeMode(mode) },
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
                    }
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
                            keyFileDialogVerified = false
                            keyFileVerifyPassword = ""
                            keyFileVerifyVisible = false
                            keyFileVerifyError = null
                            newlyGeneratedKeyText = null
                            newlyGeneratedKeyVisible = false
                            keyFileDiagnosticResult = null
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
                                try {
                                    val intent = Intent(android.provider.Settings.ACTION_CREDENTIAL_PROVIDER).apply {
                                        data = android.net.Uri.parse("package:${context.packageName}")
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
                                    backupPasswordToSet = ""
                                    confirmBackupPasswordToSet = ""
                                    backupPasswordVisible = false
                                    confirmBackupPasswordVisible = false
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
                            text = "Import credentials and passkeys from Bitwarden (unencrypted JSON or CSV), KeePass, or 1Password CSV exports—processed 100% offline.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        val vaultImportBtnInteractionSource = remember { MutableInteractionSource() }
                        OutlinedButton(
                            onClick = {
                                MainActivity.setExpectingExternalActivity(true)
                                vaultImportLauncher.launch(
                                    arrayOf(
                                        "text/csv",
                                        "text/comma-separated-values",
                                        "application/csv",
                                        "application/json",
                                        "text/plain",
                                        "*/*"
                                    )
                                )
                            },
                            interactionSource = vaultImportBtnInteractionSource,
                            modifier = Modifier.fillMaxWidth().pressScale(vaultImportBtnInteractionSource),
                            shape = RoundedCornerShape(12.dp),
                            enabled = !isVaultImportInProgress && !isBackupInProgress
                        ) {
                            Text(if (isVaultImportInProgress) "Importing..." else "Import CSV or JSON Vault")
                        }
                    }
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
                        InfoRow("Security", "AES-256-GCM Encryption")
                        InfoRow("Storage", "Fully Offline (Local Only)")
                    }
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
        val dismissKeyFileDialog = {
            showKeyFileDialog = false
            keyFileDialogVerified = false
            keyFileVerifyPassword = ""
            keyFileVerifyVisible = false
            keyFileVerifyError = null
            newlyGeneratedKeyText = null
            newlyGeneratedKeyVisible = false
            keyFileDiagnosticResult = null
        }
        AlertDialog(
            onDismissRequest = {
                if (!isKeyFileBusy) {
                    dismissKeyFileDialog()
                }
            },
            title = { Text("Local Key File Unlock") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!keyFileDialogVerified) {
                        Text(
                            text = "Enter your master password to configure or manage Local Key File Unlock.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        OutlinedTextField(
                            value = keyFileVerifyPassword,
                            onValueChange = {
                                keyFileVerifyPassword = it
                                keyFileVerifyError = null
                            },
                            label = { Text("Master Password") },
                            singleLine = true,
                            visualTransformation = if (keyFileVerifyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { keyFileVerifyVisible = !keyFileVerifyVisible }) {
                                    Icon(
                                        imageVector = if (keyFileVerifyVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = null
                                    )
                                }
                            },
                            isError = keyFileVerifyError != null,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                        if (keyFileVerifyError != null) {
                            Text(
                                text = keyFileVerifyError!!,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    } else {
                        Text(
                            text = "Unlock AIPOS by selecting a local key file without typing on any keyboard. " +
                                "Generated files contain 512-bit printable UTF-8 text saved as \"aipos\" (no extension), " +
                                "or you can enroll any existing local file (such as a KeePassDX .keyx file). " +
                                "Your Master Password and Emergency Recovery Key always remain available as fallback.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (authState.isKeyFileEnabled) {
                            Text(
                                text = "Current key file: ${authState.keyFileLabel ?: "Configured"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        newlyGeneratedKeyText?.let { generatedSecret ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Key File Text Backup (Optional)",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (newlyGeneratedKeyVisible) {
                                            generatedSecret
                                        } else {
                                            "••••••••••••••••••••••••••••••••"
                                        },
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = FontFamily.Monospace
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "To recreate the file manually later, save this exact UTF-8 text with no BOM, no trailing newline, and no spaces. Clipboard is untouched unless you tap Copy.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        TextButton(
                                            onClick = { newlyGeneratedKeyVisible = !newlyGeneratedKeyVisible }
                                        ) {
                                            Text(if (newlyGeneratedKeyVisible) "Hide" else "Show")
                                        }
                                        TextButton(
                                            onClick = {
                                                ClipboardHelper.copyAndScheduleClear(
                                                    context,
                                                    "Key File Text",
                                                    generatedSecret
                                                )
                                                scope.launch {
                                                    snackbarHostState.showSnackbar("Key text copied (auto-clears in 30s)")
                                                }
                                            }
                                        ) {
                                            Text("Copy Key Text")
                                        }
                                    }
                                }
                            }
                        }
                        keyFileDiagnosticResult?.let { diag ->
                            val (containerColor, contentColor, diagTitle, diagBody) = when (diag) {
                                is MasterPasswordManager.KeyFileDiagnosticResult.Valid -> {
                                    val name = diag.label ?: "Selected file"
                                    DiagnosticBannerStyle(
                                        containerColor = semantic.successContainer,
                                        contentColor = semantic.onSuccessContainer,
                                        title = "Valid Key File",
                                        body = "\"$name\" (${diag.byteCount} bytes) opens your vault."
                                    )
                                }
                                is MasterPasswordManager.KeyFileDiagnosticResult.FormattingDrift -> {
                                    val name = diag.label ?: "selected file"
                                    val artifacts = listOfNotNull(
                                        if (diag.hasUtf8Bom) "UTF-8 BOM" else null,
                                        if (diag.hasTrailingNewline) "trailing newline" else null,
                                        if (diag.hasEdgeWhitespace) "leading/trailing spaces" else null
                                    ).joinToString(", ")
                                    DiagnosticBannerStyle(
                                        containerColor = semantic.warningContainer,
                                        contentColor = semantic.onWarningContainer,
                                        title = "Formatting Drift — Does Not Open Vault",
                                        body = "The secret inside \"$name\" (${diag.byteCount} bytes) matches, " +
                                            "but extra formatting was detected ($artifacts). " +
                                            "Re-save as exact UTF-8 without BOM, trailing newline, or extra spaces."
                                    )
                                }
                                is MasterPasswordManager.KeyFileDiagnosticResult.WrongFile -> {
                                    val name = diag.label ?: "Selected file"
                                    val artifactHint = if (diag.hasFormattingArtifacts) {
                                        " Extra formatting (BOM, newline, or edge spaces) was also detected."
                                    } else {
                                        ""
                                    }
                                    DiagnosticBannerStyle(
                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                        title = "Wrong Key File",
                                        body = "\"$name\" (${diag.byteCount} bytes) is readable, but does not open your vault.$artifactHint"
                                    )
                                }
                                is MasterPasswordManager.KeyFileDiagnosticResult.DamagedOrInvalid -> {
                                    val prefix = diag.label?.let { "\"$it\": " } ?: ""
                                    DiagnosticBannerStyle(
                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                        title = "Damaged or Unreadable File",
                                        body = "$prefix${diag.reason}"
                                    )
                                }
                            }
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = containerColor)
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = diagTitle,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = contentColor
                                    )
                                    Text(
                                        text = diagBody,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = contentColor
                                    )
                                }
                            }
                        }
                        if (authState.isKeyFileEnabled) {
                            FilledTonalButton(
                                onClick = {
                                    MainActivity.setExpectingExternalActivity(true)
                                    verifyKeyFileLauncher.launch(arrayOf("*/*"))
                                },
                                enabled = !isKeyFileBusy,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(if (isKeyFileBusy) "Checking..." else "Verify Key File")
                            }
                        }
                        Button(
                            onClick = {
                                MainActivity.setExpectingExternalActivity(true)
                                generateKeyFileLauncher.launch(KeyFileCrypto.DEFAULT_KEY_FILE_NAME)
                            },
                            enabled = !isKeyFileBusy,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                if (isKeyFileBusy) "Working..."
                                else if (authState.isKeyFileEnabled) "Generate New Key File"
                                else "Generate & Save Key File"
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                MainActivity.setExpectingExternalActivity(true)
                                selectExistingKeyFileLauncher.launch(arrayOf("*/*"))
                            },
                            enabled = !isKeyFileBusy,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Choose Existing Local File")
                        }
                        if (authState.isKeyFileEnabled) {
                            OutlinedButton(
                                onClick = {
                                    authViewModel.disableKeyFile()
                                    dismissKeyFileDialog()
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Local Key File Unlock disabled")
                                    }
                                },
                                enabled = !isKeyFileBusy,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                )
                            ) {
                                Text("Disable Key File Unlock")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (!keyFileDialogVerified) {
                    TextButton(
                        onClick = {
                            if (isKeyFileBusy) return@TextButton
                            isKeyFileBusy = true
                            keyFileVerifyError = null
                            authViewModel.verifyMasterPasswordForAction(keyFileVerifyPassword) { ok, err ->
                                isKeyFileBusy = false
                                if (ok) {
                                    keyFileVerifyPassword = ""
                                    keyFileDialogVerified = true
                                } else {
                                    keyFileVerifyError = err ?: "Incorrect master password"
                                }
                            }
                        },
                        enabled = !isKeyFileBusy && keyFileVerifyPassword.isNotBlank()
                    ) {
                        Text(if (isKeyFileBusy) "Verifying..." else "Continue")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = dismissKeyFileDialog,
                    enabled = !isKeyFileBusy
                ) {
                    Text(if (keyFileDialogVerified) "Close" else "Cancel")
                }
            }
        )
    }

    if (pendingCleanupImportUri != null) {
        val cleanupUri = pendingCleanupImportUri!!
        val displayName = pendingCleanupImportName ?: "the imported export file"
        AlertDialog(
            onDismissRequest = {
                pendingCleanupImportUri = null
                pendingCleanupImportName = null
                pendingCleanupSupportsDelete = false
            },
            title = { Text("Delete Unencrypted Export File?") },
            text = {
                Text(
                    text = if (pendingCleanupSupportsDelete) {
                        "Your credentials are now safely encrypted inside AIPOS. Because \"$displayName\" contains unencrypted secrets on device storage, we recommend deleting it now."
                    } else {
                        "Your credentials are now safely encrypted inside AIPOS. Remember to delete \"$displayName\" from your device's Downloads or file manager so unencrypted secrets are not left behind."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                if (pendingCleanupSupportsDelete) {
                    TextButton(
                        onClick = {
                            pendingCleanupImportUri = null
                            pendingCleanupImportName = null
                            pendingCleanupSupportsDelete = false
                            scope.launch {
                                val deleted = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    try {
                                        DocumentsContract.deleteDocument(context.contentResolver, cleanupUri)
                                    } catch (_: Exception) {
                                        false
                                    }
                                }
                                snackbarHostState.showSnackbar(
                                    if (deleted) {
                                        "Deleted unencrypted import file"
                                    } else {
                                        "Could not delete automatically — please remove it in your file manager"
                                    }
                                )
                            }
                        }
                    ) {
                        Text("Delete Import File", color = MaterialTheme.colorScheme.error)
                    }
                } else {
                    TextButton(
                        onClick = {
                            pendingCleanupImportUri = null
                            pendingCleanupImportName = null
                            pendingCleanupSupportsDelete = false
                        }
                    ) {
                        Text("Got It")
                    }
                }
            },
            dismissButton = if (pendingCleanupSupportsDelete) {
                {
                    TextButton(
                        onClick = {
                            pendingCleanupImportUri = null
                            pendingCleanupImportName = null
                            pendingCleanupSupportsDelete = false
                        }
                    ) {
                        Text("Keep File")
                    }
                }
            } else null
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

private fun inspectImportedDocumentForDeletion(
    context: Context,
    uri: Uri
): Pair<String?, Boolean> {
    var displayName: String? = null
    var supportsDelete = false
    try {
        val isDoc = DocumentsContract.isDocumentUri(context, uri)
        val projection = if (isDoc) {
            arrayOf(OpenableColumns.DISPLAY_NAME, DocumentsContract.Document.COLUMN_FLAGS)
        } else {
            arrayOf(OpenableColumns.DISPLAY_NAME)
        }
        context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIdx >= 0) {
                    displayName = cursor.getString(nameIdx)
                }
                if (isDoc) {
                    val flagsIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_FLAGS)
                    if (flagsIdx >= 0) {
                        val flags = cursor.getInt(flagsIdx)
                        supportsDelete = (flags and DocumentsContract.Document.FLAG_SUPPORTS_DELETE) != 0
                    }
                }
            }
        }
    } catch (_: Exception) {
        supportsDelete = false
    }
    return displayName to supportsDelete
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

private data class DiagnosticBannerStyle(
    val containerColor: androidx.compose.ui.graphics.Color,
    val contentColor: androidx.compose.ui.graphics.Color,
    val title: String,
    val body: String
)
