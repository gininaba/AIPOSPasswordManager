package com.aipos.aipospm.ui.screens

import android.content.Context
import android.content.ContextWrapper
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
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.aipos.aipospm.MainActivity
import com.aipos.aipospm.security.BiometricHelper
import com.aipos.aipospm.security.KdbxVaultExporter
import com.aipos.aipospm.ui.theme.semanticColors
import com.aipos.aipospm.ui.viewmodels.AuthViewModel

/**
 * Shared Stage-1 Vault Owner Re-Authentication form for sensitive unencrypted exports
 * (Printable PDF Emergency Sheet & Unencrypted CSV Export).
 */
@Composable
internal fun OwnerReauthStepContent(
    promptText: String,
    verifyPassword: String,
    onPasswordChange: (String) -> Unit,
    verifyError: String?,
    isVerifying: Boolean,
    canUseBiometric: Boolean,
    isBiometricEnabled: Boolean,
    isKeyFileEnabled: Boolean,
    onBiometricVerified: () -> Unit,
    onBiometricError: (String) -> Unit,
    onRequestKeyFileAuth: () -> Unit
) {
    val context = LocalContext.current
    var verifyPasswordVisible by remember { mutableStateOf(false) }

    Text(
        text = promptText,
        style = MaterialTheme.typography.bodyMedium
    )
    OutlinedTextField(
        value = verifyPassword,
        onValueChange = onPasswordChange,
        label = { Text("Master Password") },
        singleLine = true,
        enabled = !isVerifying,
        modifier = Modifier.fillMaxWidth(),
        visualTransformation = if (verifyPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            autoCorrectEnabled = false
        ),
        trailingIcon = {
            IconButton(onClick = { verifyPasswordVisible = !verifyPasswordVisible }) {
                Icon(
                    imageVector = if (verifyPasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = if (verifyPasswordVisible) "Hide password" else "Show password"
                )
            }
        },
        isError = verifyError != null,
        supportingText = verifyError?.let { err ->
            { Text(err, color = MaterialTheme.colorScheme.error) }
        },
        shape = RoundedCornerShape(12.dp)
    )

    if (canUseBiometric && isBiometricEnabled) {
        val activity = remember(context) { context.findFragmentActivity() }
        if (activity != null) {
            FilledTonalButton(
                onClick = {
                    BiometricHelper().authenticate(
                        activity = activity,
                        onSuccess = onBiometricVerified,
                        onError = onBiometricError
                    )
                },
                enabled = !isVerifying,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Verify with Biometrics")
            }
        }
    }

    if (isKeyFileEnabled) {
        OutlinedButton(
            onClick = onRequestKeyFileAuth,
            enabled = !isVerifying,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Verify with Local Key File")
        }
    }
}

/**
 * Encrypted KeePass 4.0 (`.kdbx`, Argon2id) export password dialog (#42).
 * Supports both single-entry verified Master Password mode and custom password confirmation
 * (at least 8 characters), keeping secrets strictly in volatile RAM.
 */
@Composable
internal fun KdbxExportDialog(
    authViewModel: AuthViewModel,
    isExporting: Boolean,
    onDismiss: () -> Unit,
    onConfirmedForKdbxExport: (passwordChars: CharArray, includeApiKeys: Boolean) -> Unit
) {
    var useMasterPassword by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var confirmPasswordVisible by remember { mutableStateOf(false) }
    var includeApiKeys by remember { mutableStateOf(true) }
    var isVerifyingMaster by remember { mutableStateOf(false) }
    var masterVerifyError by remember { mutableStateOf<String?>(null) }

    val minLen = KdbxVaultExporter.MIN_PASSWORD_LENGTH
    val meetsMinLength = password.length >= minLen
    val customPasswordsMatch = meetsMinLength && password == confirmPassword
    val canProceed = if (useMasterPassword) {
        password.isNotBlank() && !isVerifyingMaster && !isExporting
    } else {
        customPasswordsMatch && !isExporting
    }

    AlertDialog(
        onDismissRequest = {
            if (!isExporting && !isVerifyingMaster) {
                password = ""
                confirmPassword = ""
                onDismiss()
            }
        },
        title = { Text("Export KeePass (.kdbx)") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = if (useMasterPassword) {
                        "Enter your Master Password once to verify it and encrypt your KDBX 4.0 (Argon2id) vault."
                    } else {
                        "Choose a password (at least $minLen characters) to encrypt your KeePass (.kdbx) database for KeePassDX, KeePassXC, Bitwarden, or Proton Pass."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = !isVerifyingMaster && !isExporting) {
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
                        enabled = !isVerifyingMaster && !isExporting,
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
                    label = { Text(if (useMasterPassword) "Master Password" else "KeePass Password") },
                    singleLine = true,
                    enabled = !isVerifyingMaster && !isExporting,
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
                            Text("At least $minLen characters required", color = MaterialTheme.colorScheme.error)
                        }
                    },
                    shape = RoundedCornerShape(12.dp)
                )
                if (!useMasterPassword) {
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = { Text("Confirm KeePass Password") },
                        singleLine = true,
                        enabled = !isExporting,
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
                        .clickable(enabled = !isVerifyingMaster && !isExporting) {
                            includeApiKeys = !includeApiKeys
                        }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = includeApiKeys,
                        enabled = !isVerifyingMaster && !isExporting,
                        onCheckedChange = { includeApiKeys = it }
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Include API Keys & Tokens",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Exported into an \"API Keys\" group in the KeePass database",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Exports Passwords, 2FA TOTP codes, Notes, and Categories with zero plaintext written to disk. Passkeys are not supported by KDBX and remain backed up in AIPOS Encrypted Backup (.bin).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (useMasterPassword) {
                        if (isVerifyingMaster) return@TextButton
                        val entered = password
                        if (entered.length < minLen) {
                            masterVerifyError = "KeePass export requires at least $minLen characters. Use a custom password instead."
                            return@TextButton
                        }
                        isVerifyingMaster = true
                        masterVerifyError = null
                        authViewModel.verifyMasterPasswordForAction(entered) { ok, err ->
                            isVerifyingMaster = false
                            if (ok) {
                                val chars = entered.toCharArray()
                                password = ""
                                confirmPassword = ""
                                onConfirmedForKdbxExport(chars, includeApiKeys)
                            } else {
                                masterVerifyError = err ?: "Incorrect master password"
                            }
                        }
                    } else if (customPasswordsMatch) {
                        val chars = password.toCharArray()
                        password = ""
                        confirmPassword = ""
                        onConfirmedForKdbxExport(chars, includeApiKeys)
                    }
                },
                enabled = canProceed
            ) {
                Text(if (isVerifyingMaster) "Verifying..." else if (isExporting) "Encrypting..." else "Save .kdbx")
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    password = ""
                    confirmPassword = ""
                    onDismiss()
                },
                enabled = !isExporting && !isVerifyingMaster
            ) {
                Text("Cancel")
            }
        }
    )
}

/**
 * Two-stage Unencrypted CSV Export dialog (#42):
 * 1) Vault owner re-authentication (Master Password, Biometric Unlock, or Local Key File).
 * 2) Explicit unencrypted plaintext warning + API Keys toggle.
 */
@Composable
internal fun CsvExportDialog(
    authViewModel: AuthViewModel,
    canUseBiometric: Boolean,
    isBiometricEnabled: Boolean,
    isKeyFileEnabled: Boolean,
    isExporting: Boolean,
    onDismiss: () -> Unit,
    onConfirmedForCsvExport: (includeApiKeys: Boolean) -> Unit
) {
    val semantic = MaterialTheme.semanticColors

    var isVerified by remember { mutableStateOf(false) }
    var verifyPassword by remember { mutableStateOf("") }
    var verifyError by remember { mutableStateOf<String?>(null) }
    var isVerifying by remember { mutableStateOf(false) }
    var includeApiKeys by remember { mutableStateOf(true) }

    val keyFileAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isVerifying = true
            verifyError = null
            authViewModel.verifyKeyFileForAction(uri) { ok, err ->
                isVerifying = false
                if (ok) {
                    isVerified = true
                    verifyPassword = ""
                    verifyError = null
                } else {
                    verifyError = err ?: "Key file did not match."
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = {
            if (!isVerifying && !isExporting) {
                verifyPassword = ""
                onDismiss()
            }
        },
        title = {
            Text(if (!isVerified) "Verify Identity" else "Export Unencrypted CSV")
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!isVerified) {
                    OwnerReauthStepContent(
                        promptText = "Because a CSV export is unencrypted plain text, please confirm you are the vault owner before exporting.",
                        verifyPassword = verifyPassword,
                        onPasswordChange = {
                            verifyPassword = it
                            verifyError = null
                        },
                        verifyError = verifyError,
                        isVerifying = isVerifying,
                        canUseBiometric = canUseBiometric,
                        isBiometricEnabled = isBiometricEnabled,
                        isKeyFileEnabled = isKeyFileEnabled,
                        onBiometricVerified = {
                            isVerified = true
                            verifyPassword = ""
                            verifyError = null
                        },
                        onBiometricError = { err -> verifyError = err },
                        onRequestKeyFileAuth = {
                            MainActivity.setExpectingExternalActivity(true)
                            keyFileAuthLauncher.launch(arrayOf("*/*"))
                        }
                    )
                } else {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = semantic.dangerContainer)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = semantic.onDangerContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Unencrypted File Warning: Anyone who can read this CSV file will see all exported passwords and 2FA secrets in plain text. Consider Encrypted KeePass (.kdbx) if your target app supports it, or permanently delete this CSV immediately after importing.",
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.onDangerContainer
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !isExporting) { includeApiKeys = !includeApiKeys }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = includeApiKeys,
                            enabled = !isExporting,
                            onCheckedChange = { includeApiKeys = it }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Include API Keys & Tokens",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Exported as login rows inside an \"API Keys\" folder",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text(
                        text = "Uses standard Bitwarden CSV format (importable by Bitwarden, KeePassXC, KeePassDX, 1Password, Proton Pass, browsers & AIPOS). Passkeys cannot be exported to CSV — use AIPOS Encrypted Backup (.bin) for Passkeys.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            if (!isVerified) {
                TextButton(
                    onClick = {
                        if (isVerifying) return@TextButton
                        val entered = verifyPassword
                        isVerifying = true
                        verifyError = null
                        authViewModel.verifyMasterPasswordForAction(entered) { ok, err ->
                            isVerifying = false
                            if (ok) {
                                isVerified = true
                                verifyPassword = ""
                                verifyError = null
                            } else {
                                verifyError = err ?: "Incorrect master password"
                            }
                        }
                    },
                    enabled = !isVerifying && verifyPassword.isNotBlank()
                ) {
                    Text(if (isVerifying) "Verifying..." else "Continue")
                }
            } else {
                TextButton(
                    onClick = { onConfirmedForCsvExport(includeApiKeys) },
                    enabled = !isExporting
                ) {
                    Text(if (isExporting) "Exporting..." else "Save CSV")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    verifyPassword = ""
                    onDismiss()
                },
                enabled = !isVerifying && !isExporting
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
internal fun CsvPostExportDialog(
    exportedCount: Int,
    onDismiss: () -> Unit
) {
    val label = if (exportedCount == 1) "entry" else "entries"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Unencrypted CSV Saved") },
        text = {
            Text(
                text = "Exported $exportedCount $label to an unencrypted CSV file.\n\n" +
                    "For your security:\n" +
                    "1. Import the .csv file into your target password manager right away.\n" +
                    "2. Permanently delete the .csv file from your device, computer, and file manager Trash afterward.\n" +
                    "3. Never upload or send an unencrypted CSV over cloud storage or email.",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Got It")
            }
        }
    )
}

private tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}

