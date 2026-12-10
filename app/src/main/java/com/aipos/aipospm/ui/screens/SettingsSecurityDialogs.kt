package com.aipos.aipospm.ui.screens

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aipos.aipospm.MainActivity
import com.aipos.aipospm.autofill.AutofillMatcher
import com.aipos.aipospm.security.ClipboardHelper
import com.aipos.aipospm.security.KeyFileCrypto
import com.aipos.aipospm.security.MasterPasswordManager
import com.aipos.aipospm.ui.theme.semanticColors
import com.aipos.aipospm.ui.viewmodels.AuthViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Self-contained Master-Password-gated dialog for configuring, generating, and verifying
 * Local Key File Unlock (#23). Owning its transient state inside this composable guarantees
 * that all sensitive state (master password input, newly generated key text, diagnostics)
 * is discarded automatically when the dialog is dismissed or the vault locks.
 */
@Composable
internal fun LocalKeyFileDialog(
    authViewModel: AuthViewModel,
    isKeyFileEnabled: Boolean,
    keyFileLabel: String?,
    onDismiss: () -> Unit,
    onCompletedWithMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val semantic = MaterialTheme.semanticColors

    var isVerified by remember { mutableStateOf(false) }
    var verifyPassword by remember { mutableStateOf("") }
    var verifyPasswordVisible by remember { mutableStateOf(false) }
    var verifyError by remember { mutableStateOf<String?>(null) }
    var isBusy by remember { mutableStateOf(false) }
    var newlyGeneratedKeyText by remember { mutableStateOf<String?>(null) }
    var newlyGeneratedKeyVisible by remember { mutableStateOf(false) }
    var copiedKeyTextFeedback by remember { mutableStateOf(false) }
    var inlineSuccessNotice by remember { mutableStateOf<String?>(null) }
    var inlineErrorNotice by remember { mutableStateOf<String?>(null) }
    var diagnosticResult by remember {
        mutableStateOf<MasterPasswordManager.KeyFileDiagnosticResult?>(null)
    }

    LaunchedEffect(copiedKeyTextFeedback) {
        if (copiedKeyTextFeedback) {
            delay(2500L)
            copiedKeyTextFeedback = false
        }
    }

    val generateKeyFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(KeyFileCrypto.CREATE_DOCUMENT_MIME_TYPE)
    ) { uri ->
        if (uri != null) {
            isBusy = true
            diagnosticResult = null
            newlyGeneratedKeyText = null
            newlyGeneratedKeyVisible = false
            copiedKeyTextFeedback = false
            inlineSuccessNotice = null
            inlineErrorNotice = null
            authViewModel.generateAndEnrollKeyFile(uri) { success, generatedKeyText, err ->
                isBusy = false
                if (success) {
                    newlyGeneratedKeyText = generatedKeyText
                    newlyGeneratedKeyVisible = false
                    inlineSuccessNotice = "Key file created and enabled for unlock."
                } else {
                    inlineErrorNotice = err ?: "Failed to create key file."
                }
            }
        }
    }

    val selectExistingKeyFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isBusy = true
            diagnosticResult = null
            newlyGeneratedKeyText = null
            newlyGeneratedKeyVisible = false
            copiedKeyTextFeedback = false
            inlineSuccessNotice = null
            inlineErrorNotice = null
            authViewModel.enrollExistingKeyFile(uri) { success, err ->
                isBusy = false
                if (success) {
                    onCompletedWithMessage("Local key file enabled for unlock")
                } else {
                    inlineErrorNotice = err ?: "Failed to enroll key file."
                }
            }
        }
    }

    val verifyKeyFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isBusy = true
            diagnosticResult = null
            inlineErrorNotice = null
            authViewModel.diagnoseKeyFile(uri) { diagnostic ->
                isBusy = false
                diagnosticResult = diagnostic
            }
        }
    }

    AlertDialog(
        onDismissRequest = {
            if (!isBusy) onDismiss()
        },
        title = { Text("Local Key File Unlock") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!isVerified) {
                    Text(
                        text = "Enter your master password to configure or manage Local Key File Unlock.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = verifyPassword,
                        onValueChange = {
                            verifyPassword = it
                            verifyError = null
                        },
                        label = { Text("Master Password") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            autoCorrectEnabled = false
                        ),
                        visualTransformation = if (verifyPasswordVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(onClick = { verifyPasswordVisible = !verifyPasswordVisible }) {
                                Icon(
                                    imageVector = if (verifyPasswordVisible) {
                                        Icons.Default.VisibilityOff
                                    } else {
                                        Icons.Default.Visibility
                                    },
                                    contentDescription = null
                                )
                            }
                        },
                        isError = verifyError != null,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    if (verifyError != null) {
                        Text(
                            text = verifyError!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                } else {
                    Text(
                        text = "Unlock AIPOS by selecting a local key file without typing on any keyboard. " +
                            "AIPOS hashes the file's exact raw bytes (no trimming or normalization).\n\n" +
                            "• Generated file: an opaque 86-character 512-bit UTF-8 secret saved as \"aipos\" (no extension) — back up the file or its text to recreate it later.\n" +
                            "• Imported file: any existing local file (e.g. a KeePassDX .keyx file), hashed as raw binary bytes.\n\n" +
                            "Your Master Password and Recovery Key recover a lost key file on this device; export an Encrypted Backup to recover on a new phone or after a factory reset.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (isKeyFileEnabled) {
                        Text(
                            text = "Current key file: ${keyFileLabel ?: "Configured"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    inlineSuccessNotice?.let { notice ->
                        DiagnosticBannerCard(
                            style = DiagnosticBannerStyle(
                                containerColor = semantic.successContainer,
                                contentColor = semantic.onSuccessContainer,
                                title = "Key File Ready",
                                body = notice
                            )
                        )
                    }
                    inlineErrorNotice?.let { err ->
                        DiagnosticBannerCard(
                            style = DiagnosticBannerStyle(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                title = "Action Failed",
                                body = err
                            )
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
                                            copiedKeyTextFeedback = true
                                        }
                                    ) {
                                        Text(
                                            if (copiedKeyTextFeedback) {
                                                "Copied (clears in 30s)"
                                            } else {
                                                "Copy Key Text"
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                    diagnosticResult?.let { diag ->
                        DiagnosticBannerCard(style = diagnosticBannerStyleFor(diag, semantic))
                    }
                    if (isKeyFileEnabled) {
                        FilledTonalButton(
                            onClick = {
                                MainActivity.setExpectingExternalActivity(true)
                                verifyKeyFileLauncher.launch(arrayOf("*/*"))
                            },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(if (isBusy) "Checking..." else "Verify Key File")
                        }
                    }
                    Button(
                        onClick = {
                            MainActivity.setExpectingExternalActivity(true)
                            generateKeyFileLauncher.launch(KeyFileCrypto.DEFAULT_KEY_FILE_NAME)
                        },
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            if (isBusy) "Working..."
                            else if (isKeyFileEnabled) "Generate New Key File"
                            else "Generate & Save Key File"
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            MainActivity.setExpectingExternalActivity(true)
                            selectExistingKeyFileLauncher.launch(arrayOf("*/*"))
                        },
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Choose Existing Local File")
                    }
                    if (isKeyFileEnabled) {
                        OutlinedButton(
                            onClick = {
                                authViewModel.disableKeyFile()
                                onCompletedWithMessage("Local Key File Unlock disabled")
                            },
                            enabled = !isBusy,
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
            if (!isVerified) {
                TextButton(
                    onClick = {
                        if (isBusy) return@TextButton
                        isBusy = true
                        verifyError = null
                        authViewModel.verifyMasterPasswordForAction(verifyPassword) { ok, err ->
                            isBusy = false
                            if (ok) {
                                verifyPassword = ""
                                isVerified = true
                            } else {
                                verifyError = err ?: "Incorrect master password"
                            }
                        }
                    },
                    enabled = !isBusy && verifyPassword.isNotBlank()
                ) {
                    Text(if (isBusy) "Verifying..." else "Continue")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isBusy
            ) {
                Text(if (isVerified) "Close" else "Cancel")
            }
        }
    )
}

/**
 * Post-import security reminder dialog offering 1-tap SAF deletion of unencrypted
 * CSV / Bitwarden JSON export files on device storage (#5).
 */
@Composable
internal fun PostImportCleanupDialog(
    cleanupUri: Uri,
    displayName: String?,
    supportsDelete: Boolean,
    onDismiss: () -> Unit,
    onDeletionResult: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val resolvedName = displayName ?: "the imported export file"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete Unencrypted Export File?") },
        text = {
            Text(
                text = if (supportsDelete) {
                    "Your credentials are now safely encrypted inside AIPOS. Because \"$resolvedName\" contains unencrypted secrets on device storage, we recommend deleting it now."
                } else {
                    "Your credentials are now safely encrypted inside AIPOS. Remember to delete \"$resolvedName\" from your device's Downloads or file manager so unencrypted secrets are not left behind."
                },
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            if (supportsDelete) {
                TextButton(
                    onClick = {
                        onDismiss()
                        scope.launch {
                            val deleted = withContext(Dispatchers.IO) {
                                try {
                                    DocumentsContract.deleteDocument(context.contentResolver, cleanupUri)
                                } catch (_: Exception) {
                                    false
                                }
                            }
                            onDeletionResult(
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
                TextButton(onClick = onDismiss) {
                    Text("Got It")
                }
            }
        },
        dismissButton = if (supportsDelete) {
            {
                TextButton(onClick = onDismiss) {
                    Text("Keep File")
                }
            }
        } else null
    )
}

internal fun inspectImportedDocumentForDeletion(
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
private fun DiagnosticBannerCard(style: DiagnosticBannerStyle) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = style.containerColor)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = style.title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = style.contentColor
            )
            Text(
                text = style.body,
                style = MaterialTheme.typography.bodySmall,
                color = style.contentColor
            )
        }
    }
}

@Composable
private fun diagnosticBannerStyleFor(
    diag: MasterPasswordManager.KeyFileDiagnosticResult,
    semantic: com.aipos.aipospm.ui.theme.AiposSemanticColors
): DiagnosticBannerStyle = when (diag) {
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

private data class DiagnosticBannerStyle(
    val containerColor: Color,
    val contentColor: Color,
    val title: String,
    val body: String
)

/**
 * Dialog to view, remove, or manually add excluded sites/apps that will never trigger
 * Android's "Save password to AIPOS?" prompt (#21 Point 5).
 */
@Composable
internal fun SavePromptExceptionsDialog(
    exceptions: Set<String>,
    onAddException: (String) -> Boolean,
    onRemoveException: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var manualInput by remember { mutableStateOf("") }
    var inputError by remember { mutableStateOf<String?>(null) }
    val sortedExceptions = remember(exceptions) { exceptions.sorted() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save Prompt Exceptions") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "AIPOS will not prompt to save new passwords on these sites or apps. You can also exclude a site or app directly from the Save sheet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = manualInput,
                        onValueChange = {
                            manualInput = it
                            inputError = null
                        },
                        label = { Text("Domain or app package") },
                        placeholder = { Text("e.g. example.com") },
                        singleLine = true,
                        isError = inputError != null,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    FilledTonalButton(
                        onClick = {
                            val added = onAddException(manualInput)
                            if (added) {
                                manualInput = ""
                                inputError = null
                            } else {
                                inputError = "Enter a valid domain or package name"
                            }
                        },
                        enabled = manualInput.isNotBlank(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Add exception",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (inputError != null) {
                    Text(
                        text = inputError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (sortedExceptions.isEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Text(
                            text = "No excluded sites or apps yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                } else {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            sortedExceptions.forEachIndexed { index, origin ->
                                val isApp = origin.startsWith("androidapp://")
                                val pkgName = if (isApp) origin.removePrefix("androidapp://") else null
                                val displayLabel = remember(origin) {
                                    if (pkgName != null) {
                                        AutofillMatcher.resolveAppLabel(context, pkgName) ?: pkgName
                                    } else {
                                        origin
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = displayLabel,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (pkgName != null && displayLabel != pkgName) {
                                            Text(
                                                text = pkgName,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    IconButton(onClick = { onRemoveException(origin) }) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = "Remove $displayLabel",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                                if (index < sortedExceptions.lastIndex) {
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done")
            }
        }
    )
}

/**
 * Self-contained dialog for setting the encrypted backup password during Export (#21 Point 6).
 * Supports both a dedicated custom backup password (typed twice) and a single-entry verified
 * "Use Master Password" mode so typos can never produce an unopenable backup.
 */
@Composable
internal fun SetBackupPasswordDialog(
    authViewModel: AuthViewModel,
    isBackupInProgress: Boolean,
    onDismiss: () -> Unit,
    onConfirmedForExport: (password: String, includeAppSettings: Boolean) -> Unit
) {
    var useMasterPassword by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var confirmPasswordVisible by remember { mutableStateOf(false) }
    var includeAppSettings by remember { mutableStateOf(true) }
    var isVerifyingMaster by remember { mutableStateOf(false) }
    var masterVerifyError by remember { mutableStateOf<String?>(null) }

    val meetsMinLength = password.length >= 8
    val customPasswordsMatch = meetsMinLength && password == confirmPassword
    val canProceed = if (useMasterPassword) {
        password.isNotBlank() && !isVerifyingMaster && !isBackupInProgress
    } else {
        customPasswordsMatch && !isBackupInProgress
    }

    AlertDialog(
        onDismissRequest = {
            if (!isBackupInProgress && !isVerifyingMaster) onDismiss()
        },
        title = { Text("Set Backup Password") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = if (useMasterPassword) {
                        "Enter your Master Password once to verify it and encrypt this backup file."
                    } else {
                        "Enter a password (at least 8 characters) to encrypt your backup file. You will need this password to restore your vault data on any device."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = !isVerifyingMaster && !isBackupInProgress) {
                            useMasterPassword = !useMasterPassword
                            password = ""
                            confirmPassword = ""
                            masterVerifyError = null
                        }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = useMasterPassword,
                        enabled = !isVerifyingMaster && !isBackupInProgress,
                        onCheckedChange = { checked ->
                            useMasterPassword = checked
                            password = ""
                            confirmPassword = ""
                            masterVerifyError = null
                        }
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Use Master Password",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Type once & verify against your vault Master Password",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        masterVerifyError = null
                    },
                    label = { Text(if (useMasterPassword) "Master Password" else "Backup Password") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false
                    ),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (passwordVisible) "Hide password" else "Show password"
                            )
                        }
                    },
                    isError = if (useMasterPassword) {
                        masterVerifyError != null
                    } else {
                        password.isNotEmpty() && !meetsMinLength
                    },
                    supportingText = {
                        if (useMasterPassword && masterVerifyError != null) {
                            Text(masterVerifyError!!, color = MaterialTheme.colorScheme.error)
                        } else if (!useMasterPassword && password.isNotEmpty() && !meetsMinLength) {
                            Text("At least 8 characters required", color = MaterialTheme.colorScheme.error)
                        }
                    },
                    shape = RoundedCornerShape(12.dp)
                )
                if (!useMasterPassword) {
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = { Text("Confirm Backup Password") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        visualTransformation = if (confirmPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            autoCorrectEnabled = false
                        ),
                        trailingIcon = {
                            IconButton(onClick = { confirmPasswordVisible = !confirmPasswordVisible }) {
                                Icon(
                                    imageVector = if (confirmPasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (confirmPasswordVisible) "Hide password" else "Show password"
                                )
                            }
                        },
                        isError = confirmPassword.isNotEmpty() && !customPasswordsMatch,
                        supportingText = {
                            if (confirmPassword.isNotEmpty() && !customPasswordsMatch) {
                                Text("Passwords do not match", color = MaterialTheme.colorScheme.error)
                            }
                        },
                        shape = RoundedCornerShape(12.dp)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = !isVerifyingMaster && !isBackupInProgress) {
                            includeAppSettings = !includeAppSettings
                        }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = includeAppSettings,
                        enabled = !isVerifyingMaster && !isBackupInProgress,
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
                    if (useMasterPassword) {
                        if (isVerifyingMaster) return@TextButton
                        val entered = password
                        isVerifyingMaster = true
                        masterVerifyError = null
                        authViewModel.verifyMasterPasswordForAction(entered) { ok, err ->
                            isVerifyingMaster = false
                            if (ok) {
                                onConfirmedForExport(entered, includeAppSettings)
                            } else {
                                masterVerifyError = err ?: "Incorrect master password"
                            }
                        }
                    } else if (customPasswordsMatch) {
                        onConfirmedForExport(password, includeAppSettings)
                    }
                },
                enabled = canProceed
            ) {
                Text(if (isVerifyingMaster) "Verifying..." else "Save to File")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isBackupInProgress && !isVerifyingMaster
            ) {
                Text("Cancel")
            }
        }
    )
}

