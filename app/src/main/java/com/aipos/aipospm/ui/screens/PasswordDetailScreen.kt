package com.aipos.aipospm.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.activity.compose.BackHandler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import com.aipos.aipospm.ui.viewmodels.CategoryViewModel
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import com.aipos.aipospm.ui.components.VaultIconRegistry
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.aipos.aipospm.autofill.AutofillMatcher
import com.aipos.aipospm.autofill.AutofillSessionCache
import com.aipos.aipospm.security.ClipboardHelper
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Lock
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.aipos.aipospm.security.PasswordStrengthEvaluator
import com.aipos.aipospm.security.TotpHelper
import com.aipos.aipospm.ui.components.AdaptiveCenteredBox
import com.aipos.aipospm.ui.components.CustomFieldsDetailCard
import com.aipos.aipospm.ui.components.FullScreenNotesDialog
import com.aipos.aipospm.ui.components.NotesDialogMode
import com.aipos.aipospm.ui.theme.semanticColors
import com.aipos.aipospm.ui.viewmodels.PasswordStrength
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aipos.aipospm.ui.viewmodels.PasswordViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PasswordDetailScreen(
    passwordViewModel: PasswordViewModel,
    passwordId: Int,
    categoryViewModel: CategoryViewModel? = null,
    onNavigateBack: () -> Unit,
    onNavigateToEdit: (Int) -> Unit
) {
    val uiState by passwordViewModel.uiState.collectAsStateWithLifecycle()
    val categories by (categoryViewModel?.categories?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(emptyList()) })
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var passwordVisible by remember { mutableStateOf(false) }
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
    var isPasswordCopied by remember { mutableStateOf(false) }
    var isTotpCopied by remember { mutableStateOf(false) }
    var isNotesCopied by remember { mutableStateOf(false) }
    var notesDialogMode by remember { mutableStateOf<NotesDialogMode?>(null) }

    // TOTP live state
    val decryptedTotpSecret = uiState.decryptedTotpSecret
    var totpCode by remember { mutableStateOf("") }
    var totpSecondsRemaining by remember { mutableIntStateOf(30) }

    BackHandler {
        passwordViewModel.clearSelection()
        onNavigateBack()
    }

    // Tick aligned to exact wall-clock second boundaries when we have a TOTP secret
    LaunchedEffect(decryptedTotpSecret) {
        if (decryptedTotpSecret.isNotBlank()) {
            while (true) {
                val now = System.currentTimeMillis()
                totpCode = TotpHelper.generateCode(decryptedTotpSecret, now) ?: "------"
                totpSecondsRemaining = TotpHelper.secondsRemaining(now)
                val delayUntilNextSecond = (1000L - (now % 1000L)).coerceIn(50L, 1000L)
                kotlinx.coroutines.delay(delayUntilNextSecond)
            }
        } else {
            totpCode = ""
            totpSecondsRemaining = 30
        }
    }

    LaunchedEffect(isPasswordCopied) {
        if (isPasswordCopied) {
            kotlinx.coroutines.delay(1500)
            isPasswordCopied = false
        }
    }

    LaunchedEffect(isTotpCopied) {
        if (isTotpCopied) {
            kotlinx.coroutines.delay(1500)
            isTotpCopied = false
        }
    }

    LaunchedEffect(isNotesCopied) {
        if (isNotesCopied) {
            kotlinx.coroutines.delay(1500)
            isNotesCopied = false
        }
    }

    LaunchedEffect(passwordId, uiState.selectedPassword?.id) {
        if (uiState.selectedPassword == null || uiState.selectedPassword?.id != passwordId) {
            passwordViewModel.loadPassword(passwordId)
        }
    }

    val entry = uiState.selectedPassword
    val decryptedPassword = uiState.decryptedPassword

    val activeNotesDialogMode = notesDialogMode
    if (activeNotesDialogMode != null && entry != null) {
        FullScreenNotesDialog(
            title = entry.title,
            initialNotes = uiState.decryptedNotes,
            initialMode = activeNotesDialogMode,
            confirmLabel = "Save",
            showEncryptedBadge = true,
            onSave = { updatedNotes ->
                passwordViewModel.updatePasswordNotes(entry, updatedNotes) { saved ->
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            if (saved) "Notes saved" else "Failed to save notes"
                        )
                    }
                }
            },
            onDismiss = { notesDialogMode = null }
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Move to Trash?") },
            text = { Text("Are you sure you want to move \"${entry?.title}\" to the Trash? You can restore it within 30 days.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        entry?.let {
                            passwordViewModel.deletePassword(it)
                            passwordViewModel.clearSelection()
                            onNavigateBack()
                        }
                        showDeleteDialog = false
                    }
                ) {
                    Text("Move to Trash", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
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
                title = { Text("Password Details", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = {
                        passwordViewModel.clearSelection()
                        onNavigateBack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { entry?.id?.let { onNavigateToEdit(it) } }) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit")
                    }
                    IconButton(onClick = { showDeleteDialog = true }) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Delete",
                            tint = MaterialTheme.colorScheme.error
                        )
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
        if (entry == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (uiState.isLoading) {
                    CircularProgressIndicator()
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("Loading password...", style = MaterialTheme.typography.bodyLarge)
                } else {
                    Text("Password not found", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(onClick = {
                        passwordViewModel.clearSelection()
                        onNavigateBack()
                    }) {
                        Text("Go Back")
                    }
                }
            }
        } else {
            AdaptiveCenteredBox(
                modifier = Modifier.padding(padding),
                maxWidth = 640.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                Spacer(modifier = Modifier.height(8.dp))

                // Title card with gradient background
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.primaryContainer,
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                    )
                                )
                            )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val customIcon = VaultIconRegistry.getIcon(entry.icon)
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.25f)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (customIcon != null) {
                                    Icon(
                                        imageVector = customIcon,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(28.dp)
                                    )
                                } else {
                                    Text(
                                        text = entry.title.take(1).uppercase(),
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(16.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.title,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                val headerUrl = entry.allUrls.firstOrNull().orEmpty()
                                if (headerUrl.isNotEmpty()) {
                                    Text(
                                        text = headerUrl,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                                    )
                                }
                                val categoryName = remember(categories, entry.categoryId) {
                                    categories.firstOrNull { it.id == entry.categoryId }?.name
                                }
                                if (!categoryName.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.35f),
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Folder,
                                                contentDescription = null,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = categoryName,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }
                            if (entry.isFavorite) {
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = "Favorite",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                }

                // Username (only shown when non-blank)
                if (entry.username.isNotBlank()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    DetailField(
                        label = if (entry.email.isNotBlank()) "Username" else "Username / Email",
                        value = entry.username,
                        icon = Icons.Default.Person,
                        onCopy = {
                            ClipboardHelper.copyAndScheduleClear(context, "Username", entry.username)
                            scope.launch {
                                snackbarHostState.showSnackbar("Username copied (clears in 30s)")
                            }
                        }
                    )
                }

                // Separate Email (only shown when non-blank, #35)
                if (entry.email.isNotBlank()) {
                    Spacer(modifier = Modifier.height(if (entry.username.isNotBlank()) 12.dp else 16.dp))
                    DetailField(
                        label = "Email",
                        value = entry.email,
                        icon = Icons.Default.Email,
                        onCopy = {
                            ClipboardHelper.copyAndScheduleClear(context, "Email", entry.email)
                            scope.launch {
                                snackbarHostState.showSnackbar("Email copied (clears in 30s)")
                            }
                        }
                    )
                }

                // Password & Security Audit (only shown when a password is stored)
                if (decryptedPassword.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Password",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (passwordVisible) decryptedPassword
                                    else "•".repeat(minOf(decryptedPassword.length, 20)),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { passwordVisible = !passwordVisible }
                                ) {
                                    Icon(
                                        imageVector = if (passwordVisible) Icons.Default.VisibilityOff
                                        else Icons.Default.Visibility,
                                        contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        ClipboardHelper.copyAndScheduleClear(context, "Password", decryptedPassword)
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Password copied (clears in 30s)")
                                        }
                                        isPasswordCopied = true
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (isPasswordCopied) Icons.Default.Check else Icons.Default.ContentCopy,
                                        contentDescription = if (isPasswordCopied) "Copied" else "Copy password",
                                        modifier = Modifier.size(20.dp),
                                        tint = if (isPasswordCopied) semantic.success else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    val strength = remember(decryptedPassword) {
                        evaluateLocalStrength(decryptedPassword)
                    }
                    val isBreached = remember(decryptedPassword, entry.excludeFromAudit) {
                        !entry.excludeFromAudit && passwordViewModel.isPasswordBreached(decryptedPassword)
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Password Security Audit",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = if (entry.excludeFromAudit) {
                                        "Audit Ignored"
                                    } else when (strength) {
                                        PasswordStrength.NONE -> "Unknown"
                                        PasswordStrength.WEAK -> "Weak"
                                        PasswordStrength.MEDIUM -> "Medium"
                                        PasswordStrength.STRONG -> "Strong"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (entry.excludeFromAudit) {
                                        MaterialTheme.colorScheme.outline
                                    } else when (strength) {
                                        PasswordStrength.NONE -> MaterialTheme.colorScheme.outline
                                        PasswordStrength.WEAK -> MaterialTheme.colorScheme.error
                                        PasswordStrength.MEDIUM -> MaterialTheme.colorScheme.tertiary
                                        PasswordStrength.STRONG -> MaterialTheme.colorScheme.primary
                                    }
                                )
                            }

                            if (!entry.excludeFromAudit) {
                                Spacer(modifier = Modifier.height(8.dp))

                                LinearProgressIndicator(
                                    progress = {
                                        when (strength) {
                                            PasswordStrength.NONE -> 0f
                                            PasswordStrength.WEAK -> 0.33f
                                            PasswordStrength.MEDIUM -> 0.66f
                                            PasswordStrength.STRONG -> 1f
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = when (strength) {
                                        PasswordStrength.NONE -> MaterialTheme.colorScheme.outline
                                        PasswordStrength.WEAK -> MaterialTheme.colorScheme.error
                                        PasswordStrength.MEDIUM -> MaterialTheme.colorScheme.tertiary
                                        PasswordStrength.STRONG -> MaterialTheme.colorScheme.primary
                                    },
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                    strokeCap = StrokeCap.Round
                                )

                                if (isBreached) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.Shield,
                                            contentDescription = "Breached",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Compromised: Weak or publicly breached",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Ignore security warnings (e.g. fixed PIN)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = entry.excludeFromAudit,
                                    onCheckedChange = { passwordViewModel.setExcludeFromAudit(entry, it) }
                                )
                            }
                        }
                    }
                }

                // TOTP Code Card
                if (totpCode.isNotBlank() && totpCode != "------") {
                    Spacer(modifier = Modifier.height(12.dp))

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer
                        )
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Two-Factor Code (TOTP)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                // Formatted code with spacing: "123 456"
                                val formattedCode = if (totpCode.length == 6) {
                                    "${totpCode.substring(0, 3)} ${totpCode.substring(3)}"
                                } else totpCode

                                Text(
                                    text = formattedCode,
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    letterSpacing = androidx.compose.ui.unit.TextUnit(2f, androidx.compose.ui.unit.TextUnitType.Sp),
                                    modifier = Modifier.weight(1f)
                                )

                                // Countdown indicator
                                val progress = totpSecondsRemaining.toFloat() / TotpHelper.periodSeconds().toFloat()
                                val countdownColor = if (totpSecondsRemaining <= 5)
                                    MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onTertiaryContainer

                                androidx.compose.foundation.layout.Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    CircularProgressIndicator(
                                        progress = { progress },
                                        modifier = Modifier.size(36.dp),
                                        color = countdownColor,
                                        trackColor = countdownColor.copy(alpha = 0.15f),
                                        strokeWidth = 3.dp,
                                        strokeCap = StrokeCap.Round
                                    )
                                    Text(
                                        text = "$totpSecondsRemaining",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = countdownColor
                                    )
                                }

                                Spacer(modifier = Modifier.width(4.dp))

                                // Copy button (48dp touch target)
                                IconButton(
                                    onClick = {
                                        ClipboardHelper.copyAndScheduleClear(context, "TOTP", totpCode)
                                        scope.launch {
                                            snackbarHostState.showSnackbar("2FA code copied (clears in 30s)")
                                        }
                                        isTotpCopied = true
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (isTotpCopied) Icons.Default.Check else Icons.Default.ContentCopy,
                                        contentDescription = if (isTotpCopied) "Copied" else "Copy TOTP",
                                        modifier = Modifier.size(20.dp),
                                        tint = if (isTotpCopied) semantic.success
                                        else MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                            }
                        }
                    }
                }

                val allEntryUrls = entry.allUrls
                allEntryUrls.forEachIndexed { urlIdx, rawEntryUrl ->
                    Spacer(modifier = Modifier.height(12.dp))
                    val urlLabel = when {
                        allEntryUrls.size == 1 -> "Website URL"
                        urlIdx == 0 -> "Primary Website"
                        else -> "Website ${urlIdx + 1}"
                    }
                    DetailField(
                        label = urlLabel,
                        value = rawEntryUrl,
                        icon = Icons.Default.Language,
                        onCopy = {
                            ClipboardHelper.copyAndScheduleClear(context, urlLabel, rawEntryUrl)
                            scope.launch {
                                snackbarHostState.showSnackbar("URL copied (clears in 30s)")
                            }
                        },
                        onAction = {
                            try {
                                val trimmedUrl = rawEntryUrl.trim()
                                val formattedUrl = if (!trimmedUrl.contains("://")) {
                                    "https://$trimmedUrl"
                                } else {
                                    trimmedUrl
                                }
                                val parsedUri = android.net.Uri.parse(formattedUrl)
                                val scheme = parsedUri.scheme?.lowercase(Locale.ROOT)
                                if (scheme != "http" && scheme != "https") {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Only http:// and https:// URLs can be opened")
                                    }
                                    return@DetailField
                                }
                                val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, parsedUri)
                                val shouldSeedGrace = AutofillMatcher.isFillableCredential(entry) ||
                                    !entry.encryptedTotpSecret.isNullOrBlank()
                                if (shouldSeedGrace) {
                                    AutofillSessionCache.ensureScreenOffObserver(context)
                                    // Seed before startActivity to avoid a race with a warm browser (#40)
                                    AutofillSessionCache.recordVaultUrlLaunch(
                                        entryId = entry.id,
                                        url = formattedUrl
                                    )
                                }
                                try {
                                    context.startActivity(intent)
                                } catch (e: Exception) {
                                    if (shouldSeedGrace) {
                                        AutofillSessionCache.clear()
                                    }
                                    throw e
                                }
                            } catch (_: Exception) {
                                scope.launch {
                                    snackbarHostState.showSnackbar("Could not open browser for this URL")
                                }
                            }
                        },
                        actionIcon = Icons.AutoMirrored.Filled.OpenInNew,
                        actionDescription = "Open in Browser"
                    )
                }

                if (uiState.decryptedCustomFields.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    CustomFieldsDetailCard(
                        fields = uiState.decryptedCustomFields,
                        onCopyField = { label, value ->
                            ClipboardHelper.copyAndScheduleClear(context, label, value)
                            scope.launch {
                                snackbarHostState.showSnackbar("$label copied (clears in 30s)")
                            }
                        }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                if (uiState.decryptedNotes.isNotEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Column(modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Notes",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { notesDialogMode = NotesDialogMode.EDIT },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = "Edit notes directly",
                                            modifier = Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(
                                        onClick = { notesDialogMode = NotesDialogMode.VIEW },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.OpenInFull,
                                            contentDescription = "Expand notes full screen",
                                            modifier = Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            ClipboardHelper.copyAndScheduleClear(context, "Notes", uiState.decryptedNotes)
                                            isNotesCopied = true
                                            scope.launch {
                                                snackbarHostState.showSnackbar("Notes copied (clears in 30s)")
                                            }
                                        },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isNotesCopied) Icons.Default.Check else Icons.Default.ContentCopy,
                                            contentDescription = if (isNotesCopied) "Copied" else "Copy notes",
                                            modifier = Modifier.size(18.dp),
                                            tint = if (isNotesCopied) semantic.success else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = uiState.decryptedNotes,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                        }
                    }
                } else {
                    Card(
                        onClick = { notesDialogMode = NotesDialogMode.EDIT },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Notes",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Tap to add encrypted notes or recovery codes",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Add notes",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Timestamps
                val dateFormat = remember {
                    SimpleDateFormat("MMM dd, yyyy 'at' hh:mm a", Locale.getDefault())
                }
                Text(
                    text = "Created: ${dateFormat.format(Date(entry.createdAt))}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
                Text(
                    text = "Updated: ${dateFormat.format(Date(entry.updatedAt))}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )

                Spacer(modifier = Modifier.height(24.dp))

                // Action buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FilledTonalButton(
                        onClick = { onNavigateToEdit(entry.id) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Edit")
                    }
                    OutlinedButton(
                        onClick = { showDeleteDialog = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))
                }
            }
        }
    }
}

fun evaluateLocalStrength(password: String): PasswordStrength {
    return PasswordStrengthEvaluator.evaluate(password)
}

@Composable
private fun DetailField(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onCopy: () -> Unit,
    onAction: (() -> Unit)? = null,
    actionIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    actionDescription: String? = null
) {
    var isCopied by remember { mutableStateOf(false) }

    LaunchedEffect(isCopied) {
        if (isCopied) {
            kotlinx.coroutines.delay(1500)
            isCopied = false
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                if (onAction != null && actionIcon != null) {
                    IconButton(onClick = onAction) {
                        Icon(
                            imageVector = actionIcon,
                            contentDescription = actionDescription,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                IconButton(
                    onClick = {
                        onCopy()
                        isCopied = true
                    }
                ) {
                    Icon(
                        imageVector = if (isCopied) Icons.Default.Check else Icons.Default.ContentCopy,
                        contentDescription = if (isCopied) "Copied" else "Copy",
                        modifier = Modifier.size(20.dp),
                        tint = if (isCopied) MaterialTheme.semanticColors.success else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
