package com.aipos.aipospm.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aipos.aipospm.security.ClipboardHelper
import com.aipos.aipospm.security.GeneratorMode
import com.aipos.aipospm.security.PasswordGeneratorEngine
import com.aipos.aipospm.security.RobustnessLevel
import com.aipos.aipospm.security.SeparatorPreset
import com.aipos.aipospm.ui.components.AdaptiveCenteredBox
import com.aipos.aipospm.ui.theme.semanticColors
import com.aipos.aipospm.ui.viewmodels.PasswordGeneratorViewModel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PasswordGeneratorScreen(
    generatorViewModel: PasswordGeneratorViewModel,
    onNavigateBack: () -> Unit,
    onUsePassword: ((String) -> Unit)? = null
) {
    val uiState by generatorViewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val semantic = MaterialTheme.semanticColors

    val strengthProgress by animateFloatAsState(
        targetValue = uiState.robustness.progress,
        animationSpec = tween(350),
        label = "strength"
    )

    val strengthColor by animateColorAsState(
        targetValue = when (uiState.robustness.level) {
            RobustnessLevel.NONE -> MaterialTheme.colorScheme.outline
            RobustnessLevel.VERY_WEAK, RobustnessLevel.WEAK -> semantic.danger
            RobustnessLevel.FAIR -> semantic.warning
            RobustnessLevel.STRONG, RobustnessLevel.VERY_STRONG -> semantic.success
        },
        animationSpec = tween(350),
        label = "strengthColor"
    )

    val topBarScrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(topBarScrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text("Password Generator", fontWeight = FontWeight.Bold) },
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
                    .padding(horizontal = 16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Spacer(modifier = Modifier.height(12.dp))

                // Mode selector: Password vs Passphrase (#27)
                val modes = GeneratorMode.entries
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    modes.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = uiState.mode == mode,
                            onClick = { generatorViewModel.setMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = modes.size
                            )
                        ) {
                            Text(mode.label)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Editable generated password / passphrase hero card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Top metadata bar: editable indicator + length/word count
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.28f),
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = null,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (uiState.isManuallyEdited) "Edited manually" else "Tap to edit",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }

                            val activePwdSep = PasswordGeneratorEngine.resolveSeparator(
                                uiState.passwordSeparatorPreset,
                                uiState.passwordCustomSeparator
                            )
                            val countSummary = when {
                                uiState.mode == GeneratorMode.PASSPHRASE -> {
                                    val wCount = uiState.wordChecks.size
                                    "$wCount ${if (wCount == 1) "word" else "words"} • ${uiState.generatedPassword.length} chars"
                                }
                                !uiState.isManuallyEdited && activePwdSep.isNotEmpty() && uiState.generatedPassword.length > uiState.length -> {
                                    "${uiState.length} chars (${uiState.generatedPassword.length} total)"
                                }
                                else -> {
                                    val len = uiState.generatedPassword.length
                                    "$len ${if (len == 1) "char" else "chars"}"
                                }
                            }
                            Text(
                                text = countSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Directly editable generated password / passphrase field (#27 follow-up)
                        val fontSizeSp = when {
                            uiState.generatedPassword.length > 120 -> 13.sp
                            uiState.generatedPassword.length > 56 -> 14.sp
                            uiState.generatedPassword.length > 32 -> 16.sp
                            else -> 18.sp
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.18f))
                                .padding(horizontal = 12.dp, vertical = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            BasicTextField(
                                value = uiState.generatedPassword,
                                onValueChange = { generatorViewModel.onManualPasswordChanged(it) },
                                textStyle = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = fontSizeSp,
                                    lineHeight = (fontSizeSp.value + 6f).sp,
                                    letterSpacing = 0.8.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    textAlign = TextAlign.Center
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.onPrimaryContainer),
                                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                                modifier = Modifier.fillMaxWidth(),
                                decorationBox = { innerTextField ->
                                    Box(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (uiState.generatedPassword.isEmpty()) {
                                            Text(
                                                text = if (uiState.mode == GeneratorMode.PASSPHRASE) {
                                                    "Type or generate a passphrase..."
                                                } else {
                                                    "Type or generate a password..."
                                                },
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f),
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                        innerTextField()
                                    }
                                }
                            )
                        }

                        if (!uiState.poolWarning.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = if (uiState.generatedPassword.isEmpty()) semantic.danger else semantic.warning,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = uiState.poolWarning.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Robustness bar & bit-level entropy score (#27)
                        LinearProgressIndicator(
                            progress = { strengthProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = strengthColor,
                            trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f),
                            strokeCap = StrokeCap.Round
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        val entropyRounded = uiState.robustness.entropyBits.roundToInt()
                        val robustnessSummary = when {
                            uiState.robustness.level == RobustnessLevel.NONE -> ""
                            uiState.robustness.isBreached -> "Compromised • Common/breached password"
                            uiState.robustness.isEstimatedCustom -> "${uiState.robustness.label} • Est. ~$entropyRounded bits"
                            else -> "${uiState.robustness.label} • $entropyRounded bits"
                        }
                        if (robustnessSummary.isNotEmpty()) {
                            Text(
                                text = robustnessSummary,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = strengthColor
                            )
                        }

                        // Passphrase manual-edit wordlist verification (#27 follow-up)
                        val showWordChecks = uiState.mode == GeneratorMode.PASSPHRASE &&
                            uiState.wordChecks.isNotEmpty() &&
                            (uiState.isManuallyEdited || uiState.wordChecks.any { !it.inWordlist })
                        AnimatedVisibility(
                            visible = showWordChecks,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                val matchedCount = uiState.wordChecks.count { it.inWordlist }
                                val totalWords = uiState.wordChecks.size
                                val allInList = matchedCount == totalWords
                                Text(
                                    text = if (allInList) {
                                        "All $totalWords words found in offline wordlist (${uiState.wordlistSize} words)"
                                    } else {
                                        "$matchedCount/$totalWords words in offline wordlist — unknown words highlighted"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (allInList) semantic.success else semantic.warning,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    uiState.wordChecks.forEach { check ->
                                        val pillBg = if (check.inWordlist) {
                                            MaterialTheme.colorScheme.surface.copy(alpha = 0.35f)
                                        } else {
                                            semantic.warningContainer
                                        }
                                        val pillFg = if (check.inWordlist) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            semantic.onWarningContainer
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = pillBg,
                                            contentColor = pillFg
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = if (check.inWordlist) Icons.Default.Check else Icons.Default.Warning,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(12.dp),
                                                    tint = if (check.inWordlist) semantic.success else semantic.onWarningContainer
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = if (check.inWordlist) {
                                                        check.rawToken
                                                    } else {
                                                        "${check.rawToken} (not in list)"
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontFamily = FontFamily.Monospace
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    generatorViewModel.recordCurrentPasswordInHistory()
                                    ClipboardHelper.copyAndScheduleClear(context, "Generated Password", uiState.generatedPassword)
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Copied to clipboard (clears in 30s)")
                                    }
                                },
                                enabled = uiState.generatedPassword.isNotBlank(),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    Icons.Default.ContentCopy,
                                    contentDescription = "Copy",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copy")
                            }

                            FilledTonalButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    generatorViewModel.recordCurrentPasswordInHistory()
                                    generatorViewModel.generatePassword()
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    Icons.Default.Casino,
                                    contentDescription = "Regenerate",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Regenerate")
                            }
                        }

                        if (onUsePassword != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    generatorViewModel.recordCurrentPasswordInHistory()
                                    onUsePassword(uiState.generatedPassword)
                                },
                                enabled = uiState.generatedPassword.isNotBlank(),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (uiState.mode == GeneratorMode.PASSPHRASE) {
                                        "Use This Passphrase"
                                    } else {
                                        "Use This Password"
                                    },
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (uiState.mode == GeneratorMode.PASSWORD) {
                    // Length card (8..100 with smooth slider + 1-char stepper buttons)
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Length",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { generatorViewModel.updateLength(uiState.length - 1) },
                                        enabled = uiState.length > PasswordGeneratorEngine.MIN_PASSWORD_LENGTH,
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Remove,
                                            contentDescription = "Decrease length",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Text(
                                        text = "${uiState.length} chars",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 6.dp)
                                    )
                                    IconButton(
                                        onClick = { generatorViewModel.updateLength(uiState.length + 1) },
                                        enabled = uiState.length < PasswordGeneratorEngine.MAX_PASSWORD_LENGTH,
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Add,
                                            contentDescription = "Increase length",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Slider(
                                value = uiState.length.toFloat(),
                                onValueChange = { generatorViewModel.updateLength(it.roundToInt()) },
                                valueRange = PasswordGeneratorEngine.MIN_PASSWORD_LENGTH.toFloat()..PasswordGeneratorEngine.MAX_PASSWORD_LENGTH.toFloat()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("8", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                                Text("100", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Character types & excluded characters card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Text(
                                text = "Character Types",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(8.dp))

                            ToggleRow(
                                label = "Uppercase (A–Z)",
                                checked = uiState.useUppercase,
                                onCheckedChange = { generatorViewModel.toggleUppercase(it) }
                            )
                            ToggleRow(
                                label = "Lowercase (a–z)",
                                checked = uiState.useLowercase,
                                onCheckedChange = { generatorViewModel.toggleLowercase(it) }
                            )
                            ToggleRow(
                                label = "Digits (0–9)",
                                checked = uiState.useDigits,
                                onCheckedChange = { generatorViewModel.toggleDigits(it) }
                            )
                            ToggleRow(
                                label = "Symbols (!@#\$%...)",
                                checked = uiState.useSymbols,
                                onCheckedChange = { generatorViewModel.toggleSymbols(it) }
                            )

                            Spacer(modifier = Modifier.height(10.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            Spacer(modifier = Modifier.height(14.dp))

                            OutlinedTextField(
                                value = uiState.excludedChars,
                                onValueChange = { generatorViewModel.updateExcludedChars(it) },
                                label = { Text("Exclude Characters") },
                                placeholder = { Text("e.g. O0l1I\"'\\") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                                trailingIcon = if (uiState.excludedChars.isNotEmpty()) {
                                    {
                                        IconButton(onClick = { generatorViewModel.updateExcludedChars("") }) {
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = "Clear excluded characters",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                } else null,
                                shape = RoundedCornerShape(12.dp)
                            )

                            Spacer(modifier = Modifier.height(8.dp))
                            val ambiguousExcluded = PasswordGeneratorEngine.AMBIGUOUS_CHARS.all { it in uiState.excludedChars }
                            FilterChip(
                                selected = ambiguousExcluded,
                                onClick = { generatorViewModel.toggleAmbiguousExclusion() },
                                label = { Text("Exclude ambiguous (${PasswordGeneratorEngine.AMBIGUOUS_CHARS})") },
                                leadingIcon = if (ambiguousExcluded) {
                                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Password separator & grouping card
                    SeparatorSelectorCard(
                        title = "Separator & Grouping",
                        subtitle = "Insert a separator every X characters, or choose None",
                        selectedPreset = uiState.passwordSeparatorPreset,
                        customSeparator = uiState.passwordCustomSeparator,
                        onSelectPreset = { generatorViewModel.setPasswordSeparatorPreset(it) },
                        onCustomSeparatorChange = { generatorViewModel.updatePasswordCustomSeparator(it) }
                    ) {
                        val activeSep = PasswordGeneratorEngine.resolveSeparator(
                            uiState.passwordSeparatorPreset,
                            uiState.passwordCustomSeparator
                        )
                        AnimatedVisibility(
                            visible = activeSep.isNotEmpty(),
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            Column(modifier = Modifier.padding(top = 12.dp)) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Group every",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "${uiState.passwordGroupSize} characters",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Slider(
                                    value = uiState.passwordGroupSize.toFloat(),
                                    onValueChange = { generatorViewModel.updatePasswordGroupSize(it.roundToInt()) },
                                    valueRange = PasswordGeneratorEngine.MIN_GROUP_SIZE.toFloat()..PasswordGeneratorEngine.MAX_GROUP_SIZE.toFloat(),
                                    steps = PasswordGeneratorEngine.MAX_GROUP_SIZE - PasswordGeneratorEngine.MIN_GROUP_SIZE - 1
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("${PasswordGeneratorEngine.MIN_GROUP_SIZE}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                                    Text("${PasswordGeneratorEngine.MAX_GROUP_SIZE}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                                }
                            }
                        }
                    }
                } else {
                    // Passphrase word count card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Word Count",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { generatorViewModel.updateWordCount(uiState.wordCount - 1) },
                                        enabled = uiState.wordCount > PasswordGeneratorEngine.MIN_WORD_COUNT,
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Remove,
                                            contentDescription = "Decrease words",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Text(
                                        text = "${uiState.wordCount} words",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 6.dp)
                                    )
                                    IconButton(
                                        onClick = { generatorViewModel.updateWordCount(uiState.wordCount + 1) },
                                        enabled = uiState.wordCount < PasswordGeneratorEngine.MAX_WORD_COUNT,
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Add,
                                            contentDescription = "Increase words",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Slider(
                                value = uiState.wordCount.toFloat(),
                                onValueChange = { generatorViewModel.updateWordCount(it.roundToInt()) },
                                valueRange = PasswordGeneratorEngine.MIN_WORD_COUNT.toFloat()..PasswordGeneratorEngine.MAX_WORD_COUNT.toFloat(),
                                steps = PasswordGeneratorEngine.MAX_WORD_COUNT - PasswordGeneratorEngine.MIN_WORD_COUNT - 1
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("${PasswordGeneratorEngine.MIN_WORD_COUNT}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                                Text(
                                    text = "Offline EFF wordlist (${uiState.wordlistSize} words)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text("${PasswordGeneratorEngine.MAX_WORD_COUNT}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Passphrase formatting options card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Text(
                                text = "Passphrase Options",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            ToggleRow(
                                label = "Capitalize Words",
                                checked = uiState.capitalizeWords,
                                onCheckedChange = { generatorViewModel.toggleCapitalizeWords(it) }
                            )
                            ToggleRow(
                                label = "Include Number",
                                checked = uiState.includeNumber,
                                onCheckedChange = { generatorViewModel.toggleIncludeNumber(it) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Passphrase word separator card (including None)
                    SeparatorSelectorCard(
                        title = "Word Separator",
                        subtitle = "Choose a separator between words, or None for no separator",
                        selectedPreset = uiState.passphraseSeparatorPreset,
                        customSeparator = uiState.passphraseCustomSeparator,
                        onSelectPreset = { generatorViewModel.setPassphraseSeparatorPreset(it) },
                        onCustomSeparatorChange = { generatorViewModel.updatePassphraseCustomSeparator(it) }
                    )
                }

                if (uiState.history.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Text(
                                text = "History",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            uiState.history.forEach { hist ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = hist,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = FontFamily.Monospace
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            ClipboardHelper.copyAndScheduleClear(context, "Generated Password", hist)
                                            scope.launch {
                                                snackbarHostState.showSnackbar("Copied to clipboard (clears in 30s)")
                                            }
                                        }
                                    ) {
                                        Icon(
                                            Icons.Default.ContentCopy,
                                            contentDescription = "Copy from history",
                                            modifier = Modifier.size(20.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SeparatorSelectorCard(
    title: String,
    subtitle: String,
    selectedPreset: SeparatorPreset,
    customSeparator: String,
    onSelectPreset: (SeparatorPreset) -> Unit,
    onCustomSeparatorChange: (String) -> Unit,
    extraContent: (@Composable () -> Unit)? = null
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SeparatorPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = selectedPreset == preset,
                        onClick = { onSelectPreset(preset) },
                        label = { Text(preset.label) },
                        leadingIcon = if (selectedPreset == preset) {
                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null
                    )
                }
            }

            AnimatedVisibility(
                visible = selectedPreset == SeparatorPreset.CUSTOM,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                OutlinedTextField(
                    value = customSeparator,
                    onValueChange = onCustomSeparatorChange,
                    label = { Text("Custom separator (1 char)") },
                    placeholder = { Text("e.g. / or : or ~") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                    shape = RoundedCornerShape(12.dp)
                )
            }

            extraContent?.invoke()
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}
