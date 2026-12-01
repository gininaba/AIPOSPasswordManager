package com.aipos.aipospm.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.aipos.aipospm.security.ClipboardHelper
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aipos.aipospm.MainActivity
import com.aipos.aipospm.data.VaultPreferencesManager
import com.aipos.aipospm.security.MasterPasswordManager
import com.aipos.aipospm.ui.components.AdaptiveCenteredBox
import com.aipos.aipospm.ui.theme.semanticColors
import com.aipos.aipospm.ui.viewmodels.ApiKeyViewModel
import com.aipos.aipospm.ui.viewmodels.AuthViewModel
import com.aipos.aipospm.ui.viewmodels.PasswordStrength
import com.aipos.aipospm.ui.viewmodels.PasswordViewModel

@Composable
fun SetupScreen(
    authViewModel: AuthViewModel,
    passwordViewModel: PasswordViewModel? = null,
    apiKeyViewModel: ApiKeyViewModel? = null,
    canUseBiometric: Boolean,
    onSetupComplete: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var confirmVisible by remember { mutableStateOf(false) }
    var enableBiometric by rememberSaveable { mutableStateOf(false) }
    var generatedRecoveryKey by remember { mutableStateOf("") }
    var restoredFromBackup by remember { mutableStateOf(false) }

    // First-launch encrypted backup restore dialog state
    var restoreUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var showRestoreDialog by remember { mutableStateOf(false) }
    var restoreBackupPassword by remember { mutableStateOf("") }
    var restoreBackupPasswordVisible by remember { mutableStateOf(false) }
    var useBackupAsMaster by remember { mutableStateOf(true) }
    var restoreNewMasterPw by remember { mutableStateOf("") }
    var restoreConfirmMasterPw by remember { mutableStateOf("") }
    var isRestoringBackup by remember { mutableStateOf(false) }
    var restoreError by remember { mutableStateOf<String?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current

    val restoreFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {}
            restoreUriString = uri.toString()
            restoreBackupPassword = ""
            restoreBackupPasswordVisible = false
            useBackupAsMaster = true
            restoreNewMasterPw = ""
            restoreConfirmMasterPw = ""
            restoreError = null
            showRestoreDialog = true
        }
    }

    val uiState by authViewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(password) {
        if (password.isEmpty()) {
            authViewModel.evaluatePasswordStrength("")
        } else {
            kotlinx.coroutines.delay(250)
            authViewModel.evaluatePasswordStrength(password)
        }
    }

    val strength = uiState.passwordStrength

    val strengthProgress by animateFloatAsState(
        targetValue = when (strength) {
            PasswordStrength.NONE -> 0f
            PasswordStrength.WEAK -> 0.33f
            PasswordStrength.MEDIUM -> 0.66f
            PasswordStrength.STRONG -> 1f
        },
        animationSpec = tween(400),
        label = "strength"
    )

    val semantic = MaterialTheme.semanticColors
    val strengthColor by animateColorAsState(
        targetValue = when (strength) {
            PasswordStrength.NONE -> MaterialTheme.colorScheme.outline
            PasswordStrength.WEAK -> semantic.danger
            PasswordStrength.MEDIUM -> semantic.warning
            PasswordStrength.STRONG -> semantic.success
        },
        animationSpec = tween(400),
        label = "strengthColor"
    )

    LaunchedEffect(uiState.error) {
        uiState.error?.let {
            snackbarHostState.showSnackbar(it)
            authViewModel.clearError()
        }
    }

    // Password requirement checks
    val hasMinLength = password.length >= 8
    val hasUppercase = password.any { it.isUpperCase() }
    val hasDigit = password.any { it.isDigit() }
    val hasSymbol = password.any { !it.isLetterOrDigit() }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        AdaptiveCenteredBox(
            modifier = Modifier
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding(),
            maxWidth = 480.dp,
            contentAlignment = Alignment.Center
        ) {
            if (generatedRecoveryKey.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                Spacer(modifier = Modifier.height(32.dp))

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(100.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(90.dp)
                            .clip(CircleShape)
                            .background(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = "Security",
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = "Emergency Recovery Key",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Write down or save this key in a secure offline location. This is the only way to recover your data if you forget your master password.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(24.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = generatedRecoveryKey,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(bottom = 16.dp)
                        )

                        Button(
                            onClick = {
                                ClipboardHelper.copyAndScheduleClear(context, "Recovery Key", generatedRecoveryKey)
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        ) {
                            Text("Copy Key")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = "Warning",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "AIPOS is fully offline. If you lose this key and forget your master password, your vault cannot be recovered.",
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))

                Button(
                    onClick = {
                        val (versionCode, _) = VaultPreferencesManager.resolveAppVersionInfo(context)
                        VaultPreferencesManager.getInstance(context).setLastSeenVersionCode(versionCode)
                        onSetupComplete()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Text(
                        text = if (restoredFromBackup) "I Have Saved The Key • Open Restored Vault" else "I Have Saved The Key",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(32.dp))
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Spacer(modifier = Modifier.height(48.dp))

                // Shield icon with gradient backdrop
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(100.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(90.dp)
                            .clip(CircleShape)
                            .background(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = "Security",
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = "Welcome to AIPOS",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Create a master password to secure\nyour passwords and API keys",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(32.dp))

                // Step indicator
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StepDot(label = "Password", isActive = true, isComplete = password.isNotEmpty() && confirmPassword.isNotEmpty())
                    StepConnector()
                    StepDot(label = "Biometric", isActive = canUseBiometric, isComplete = enableBiometric)
                    StepConnector()
                    StepDot(label = "Done", isActive = false, isComplete = false)
                }

                Spacer(modifier = Modifier.height(32.dp))

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Master Password") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    visualTransformation = if (passwordVisible) VisualTransformation.None
                    else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false
                    ),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Default.VisibilityOff
                                else Icons.Default.Visibility,
                                contentDescription = if (passwordVisible) "Hide" else "Show"
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp)
                )

                if (password.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { strengthProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = strengthColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = StrokeCap.Round
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = when (strength) {
                            PasswordStrength.NONE -> ""
                            PasswordStrength.WEAK -> "Weak"
                            PasswordStrength.MEDIUM -> "Medium"
                            PasswordStrength.STRONG -> "Strong"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = strengthColor,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Password requirement hints
                    Spacer(modifier = Modifier.height(8.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            RequirementRow("At least 8 characters", hasMinLength)
                            RequirementRow("One uppercase letter (A-Z)", hasUppercase)
                            RequirementRow("One number (0-9)", hasDigit)
                            RequirementRow("One symbol (!@#\$...)", hasSymbol)
                        }
                    }

                    if (uiState.isPasswordBreached) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Shield,
                                    contentDescription = "Warning",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "This password is in the common/breached passwords list. Please use a stronger master password.",
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it },
                    label = { Text("Confirm Password") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    visualTransformation = if (confirmVisible) VisualTransformation.None
                    else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false
                    ),
                    trailingIcon = {
                        IconButton(onClick = { confirmVisible = !confirmVisible }) {
                            Icon(
                                imageVector = if (confirmVisible) Icons.Default.VisibilityOff
                                else Icons.Default.Visibility,
                                contentDescription = if (confirmVisible) "Hide" else "Show"
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp)
                )

                if (canUseBiometric) {
                    Spacer(modifier = Modifier.height(24.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Enable Biometric Unlock",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Use fingerprint or face to unlock",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = enableBiometric,
                            onCheckedChange = { enableBiometric = it }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        authViewModel.setupMasterPassword(
                            password = password,
                            confirmPassword = confirmPassword,
                            enableBiometric = enableBiometric
                        ) { recoveryKey ->
                            password = ""
                            confirmPassword = ""
                            generatedRecoveryKey = recoveryKey
                        }
                    },
                    enabled = !uiState.isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Text(
                        text = if (uiState.isLoading) "Securing Vault..." else "Create Password",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (passwordViewModel != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = {
                            MainActivity.setExpectingExternalActivity(true)
                            restoreFileLauncher.launch(arrayOf("application/octet-stream", "*/*"))
                        },
                        enabled = !uiState.isLoading && !isRestoringBackup,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Backup,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Restore from Encrypted Backup",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Trust info card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "How your data stays safe",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "All data is encrypted with AES-256-GCM and stored locally on your device. Nothing is sent to any server. Your master password never leaves this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Spacer(modifier = Modifier.height(48.dp))
            }
        }
        }
    }

    if (showRestoreDialog && passwordViewModel != null) {
        val needsCustomMaster = !useBackupAsMaster
        AlertDialog(
            onDismissRequest = {
                if (!isRestoringBackup) {
                    showRestoreDialog = false
                    restoreBackupPassword = ""
                    restoreNewMasterPw = ""
                    restoreConfirmMasterPw = ""
                    restoreError = null
                }
            },
            title = { Text("Restore Vault & Settings") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Enter your encrypted backup password to restore all entries, passkeys, categories, and backed-up app settings.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = restoreBackupPassword,
                        onValueChange = {
                            restoreBackupPassword = it
                            restoreError = null
                        },
                        label = { Text("Backup Password") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        visualTransformation = if (restoreBackupPasswordVisible) VisualTransformation.None
                        else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            autoCorrectEnabled = false
                        ),
                        trailingIcon = {
                            IconButton(onClick = { restoreBackupPasswordVisible = !restoreBackupPasswordVisible }) {
                                Icon(
                                    imageVector = if (restoreBackupPasswordVisible) Icons.Default.VisibilityOff
                                    else Icons.Default.Visibility,
                                    contentDescription = if (restoreBackupPasswordVisible) "Hide" else "Show"
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp)
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Checkbox(
                            checked = useBackupAsMaster,
                            onCheckedChange = { useBackupAsMaster = it },
                            enabled = !isRestoringBackup
                        )
                        Text(
                            text = "Use Backup Password as Master Password",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    if (needsCustomMaster) {
                        OutlinedTextField(
                            value = restoreNewMasterPw,
                            onValueChange = {
                                restoreNewMasterPw = it
                                restoreError = null
                            },
                            label = { Text("New Master Password (min 8 chars)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                autoCorrectEnabled = false
                            ),
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedTextField(
                            value = restoreConfirmMasterPw,
                            onValueChange = {
                                restoreConfirmMasterPw = it
                                restoreError = null
                            },
                            label = { Text("Confirm Master Password") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                autoCorrectEnabled = false
                            ),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }

                    if (restoreError != null) {
                        Text(
                            text = restoreError!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val uri = restoreUriString?.let { Uri.parse(it) } ?: return@TextButton
                        val chosenMaster = if (needsCustomMaster) restoreNewMasterPw else restoreBackupPassword
                        val chosenConfirm = if (needsCustomMaster) restoreConfirmMasterPw else restoreBackupPassword

                        if (chosenMaster.length < AuthViewModel.MIN_MASTER_PASSWORD_LENGTH) {
                            restoreError = if (useBackupAsMaster) {
                                "Master password needs at least ${AuthViewModel.MIN_MASTER_PASSWORD_LENGTH} characters. Uncheck above to choose a separate Master Password."
                            } else {
                                "Master password must be at least ${AuthViewModel.MIN_MASTER_PASSWORD_LENGTH} characters"
                            }
                            return@TextButton
                        }
                        if (chosenMaster != chosenConfirm) {
                            restoreError = "Master passwords do not match"
                            return@TextButton
                        }

                        isRestoringBackup = true
                        restoreError = null
                        val backupPwd = restoreBackupPassword
                        passwordViewModel.importBackup(
                            uri = uri,
                            password = backupPwd,
                            onSuccess = {
                                val restoredBiometric = MasterPasswordManager.getInstance(context).isBiometricEnabled()
                                val finalBiometric = (restoredBiometric || enableBiometric) && canUseBiometric
                                authViewModel.setupMasterPassword(
                                    password = chosenMaster,
                                    confirmPassword = chosenConfirm,
                                    enableBiometric = finalBiometric,
                                    onError = { setupErr ->
                                        passwordViewModel.wipeVaultOnAbortedRestore()
                                        isRestoringBackup = false
                                        restoreError = setupErr
                                    },
                                    onSuccess = { recoveryKey ->
                                        authViewModel.refreshSettingsFromStorage()
                                        apiKeyViewModel?.refreshPreferencesFromStorage()
                                        isRestoringBackup = false
                                        showRestoreDialog = false
                                        restoreBackupPassword = ""
                                        restoreNewMasterPw = ""
                                        restoreConfirmMasterPw = ""
                                        restoredFromBackup = true
                                        generatedRecoveryKey = recoveryKey
                                    }
                                )
                            },
                            onError = { err ->
                                isRestoringBackup = false
                                restoreError = err
                            }
                        )
                    },
                    enabled = !isRestoringBackup && restoreBackupPassword.isNotBlank()
                ) {
                    Text(if (isRestoringBackup) "Restoring..." else "Restore Vault")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showRestoreDialog = false
                        restoreBackupPassword = ""
                        restoreNewMasterPw = ""
                        restoreConfirmMasterPw = ""
                        restoreError = null
                    },
                    enabled = !isRestoringBackup
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun RequirementRow(text: String, isMet: Boolean) {
    val semantic = MaterialTheme.semanticColors
    val color by animateColorAsState(
        targetValue = if (isMet) semantic.success else MaterialTheme.colorScheme.outline,
        animationSpec = tween(300),
        label = "reqColor"
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 2.dp)
    ) {
        Icon(
            imageVector = if (isMet) Icons.Default.Check else Icons.Default.Close,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = color
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = color
        )
    }
}

@Composable
private fun StepDot(label: String, isActive: Boolean, isComplete: Boolean) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(
                    when {
                        isComplete -> MaterialTheme.colorScheme.primary
                        isActive -> MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isComplete) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (isActive || isComplete) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.outline
        )
    }
}

@Composable
private fun StepConnector() {
    Box(
        modifier = Modifier
            .width(32.dp)
            .height(2.dp)
            .background(MaterialTheme.colorScheme.outlineVariant)
    )
}
