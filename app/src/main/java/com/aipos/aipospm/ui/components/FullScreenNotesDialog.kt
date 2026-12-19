package com.aipos.aipospm.ui.components

import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.core.view.WindowCompat
import com.aipos.aipospm.security.ClipboardHelper
import com.aipos.aipospm.security.WindowSecurityHelper
import com.aipos.aipospm.ui.theme.LocalIsDarkTheme
import com.aipos.aipospm.ui.theme.semanticColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class NotesDialogMode {
    VIEW,
    EDIT
}

/**
 * Full-screen encrypted notes viewer and editor (#28).
 *
 * Security properties:
 * - Inherits FLAG_SECURE from the host activity (`SecureFlagPolicy.Inherit`).
 * - Applies overlay & tapjacking protection (`filterTouchesWhenObscured` + API 31+ `setHideOverlayWindows`)
 *   to the dialog's own Android Window.
 * - Wraps inputs inside [IncognitoInputContainer] so keyboards never learn or cache note contents.
 * - Keeps draft note text strictly in volatile RAM (`remember`, never `rememberSaveable`).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullScreenNotesDialog(
    title: String,
    initialNotes: String,
    initialMode: NotesDialogMode,
    confirmLabel: String = "Save",
    showEncryptedBadge: Boolean = true,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val semantic = MaterialTheme.semanticColors
    val isDarkTheme = LocalIsDarkTheme.current

    var mode by remember { mutableStateOf(initialMode) }
    var draftNotes by remember { mutableStateOf(initialNotes) }
    var useMonospace by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var isCopied by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    val isDirty = mode == NotesDialogMode.EDIT && draftNotes != initialNotes
    val attemptClose = {
        if (isDirty) {
            showDiscardDialog = true
        } else {
            onDismiss()
        }
    }

    LaunchedEffect(isCopied) {
        if (isCopied) {
            delay(1500)
            isCopied = false
        }
    }

    LaunchedEffect(mode) {
        if (mode == NotesDialogMode.EDIT) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    Dialog(
        onDismissRequest = attemptClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            securePolicy = SecureFlagPolicy.Inherit
        )
    ) {
        val view = LocalView.current
        val surfaceColorArgb = MaterialTheme.colorScheme.surface.toArgb()
        if (!view.isInEditMode) {
            SideEffect {
                val dialogWindow = (view.parent as? DialogWindowProvider)?.window
                if (dialogWindow != null) {
                    dialogWindow.setLayout(
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.MATCH_PARENT
                    )
                    dialogWindow.setBackgroundDrawable(ColorDrawable(surfaceColorArgb))
                    dialogWindow.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
                    @Suppress("DEPRECATION")
                    dialogWindow.clearFlags(
                        WindowManager.LayoutParams.FLAG_DIM_BEHIND or
                            WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS or
                            WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION
                    )
                    dialogWindow.setDimAmount(0f)
                    @Suppress("DEPRECATION")
                    dialogWindow.statusBarColor = android.graphics.Color.TRANSPARENT
                    @Suppress("DEPRECATION")
                    dialogWindow.navigationBarColor = android.graphics.Color.TRANSPARENT
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        @Suppress("DEPRECATION")
                        dialogWindow.isStatusBarContrastEnforced = false
                        dialogWindow.isNavigationBarContrastEnforced = false
                    }
                    WindowCompat.setDecorFitsSystemWindows(dialogWindow, false)
                    @Suppress("DEPRECATION")
                    dialogWindow.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
                    WindowSecurityHelper.applyOverlayProtection(dialogWindow)
                    val controller = WindowCompat.getInsetsController(dialogWindow, view)
                    controller.isAppearanceLightStatusBars = !isDarkTheme
                    controller.isAppearanceLightNavigationBars = !isDarkTheme
                }
            }
        }

        IncognitoInputContainer {
            val charCount = draftNotes.length
            val lineCount = if (draftNotes.isEmpty()) 0 else draftNotes.count { it == '\n' } + 1
            val noteTextStyle = MaterialTheme.typography.bodyLarge.copy(
                fontFamily = if (useMonospace) FontFamily.Monospace else FontFamily.Default,
                lineHeight = 24.sp
            )

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.surface,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        title = {
                            Column {
                                Text(
                                    text = title.ifBlank { "Notes" },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (mode == NotesDialogMode.EDIT) "Editing notes" else "Notes",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        navigationIcon = {
                            IconButton(onClick = attemptClose) {
                                Icon(Icons.Default.Close, contentDescription = "Close")
                            }
                        },
                        actions = {
                            IconButton(onClick = { useMonospace = !useMonospace }) {
                                Icon(
                                    imageVector = Icons.Default.Code,
                                    contentDescription = if (useMonospace) "Switch to standard font" else "Switch to monospace font",
                                    tint = if (useMonospace) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (draftNotes.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        ClipboardHelper.copyAndScheduleClear(context, "Notes", draftNotes)
                                        isCopied = true
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Notes copied (clears in 30s)")
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (isCopied) Icons.Default.Check else Icons.Default.ContentCopy,
                                        contentDescription = if (isCopied) "Copied" else "Copy notes",
                                        tint = if (isCopied) semantic.success else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (mode == NotesDialogMode.VIEW) {
                                IconButton(onClick = { mode = NotesDialogMode.EDIT }) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Edit notes",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            } else {
                                TextButton(
                                    onClick = {
                                        onSave(draftNotes)
                                        onDismiss()
                                    }
                                ) {
                                    Text(
                                        text = confirmLabel,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    )
                },
                bottomBar = {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .imePadding()
                                .navigationBarsPadding()
                        ) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "$lineCount ${if (lineCount == 1) "line" else "lines"} • $charCount ${if (charCount == 1) "char" else "chars"}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (showEncryptedBadge) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.Lock,
                                            contentDescription = null,
                                            modifier = Modifier.size(13.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "AES-256-GCM Encrypted",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            ) { padding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .consumeWindowInsets(padding)
                ) {
                    if (mode == NotesDialogMode.VIEW) {
                        SelectionContainer {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 20.dp, vertical = 16.dp)
                            ) {
                                Text(
                                    text = draftNotes.ifEmpty { "No notes added yet." },
                                    style = noteTextStyle,
                                    color = if (draftNotes.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    } else {
                        TextField(
                            value = draftNotes,
                            onValueChange = { draftNotes = it },
                            placeholder = {
                                Text(
                                    text = "Write notes, recovery codes, or extra details...",
                                    style = noteTextStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                )
                            },
                            textStyle = noteTextStyle,
                            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                disabledContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                disabledIndicatorColor = Color.Transparent
                            ),
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 4.dp)
                                .focusRequester(focusRequester)
                        )
                    }
                }
            }

            if (showDiscardDialog) {
                AlertDialog(
                    onDismissRequest = { showDiscardDialog = false },
                    title = { Text("Discard Changes?") },
                    text = { Text("You have unsaved edits to these notes. Discard them?") },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                showDiscardDialog = false
                                onDismiss()
                            }
                        ) {
                            Text("Discard", color = MaterialTheme.colorScheme.error)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showDiscardDialog = false }) {
                            Text("Keep Editing")
                        }
                    }
                )
            }
        }
    }
}

