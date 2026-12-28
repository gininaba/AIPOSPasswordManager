package com.aipos.aipospm.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Star
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import com.aipos.aipospm.data.CategoryPresets
import com.aipos.aipospm.data.CategoryType
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.rememberModalBottomSheetState
import com.aipos.aipospm.ui.components.IconPickerBottomSheet
import com.aipos.aipospm.ui.components.VaultIconRegistry
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.aipos.aipospm.data.VaultCustomField
import com.aipos.aipospm.ui.components.AdaptiveCenteredBox
import com.aipos.aipospm.ui.components.CustomFieldsEditorSection
import com.aipos.aipospm.ui.components.FullScreenNotesDialog
import com.aipos.aipospm.ui.components.NotesDialogMode
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aipos.aipospm.ui.viewmodels.ApiKeyViewModel
import com.aipos.aipospm.ui.viewmodels.CategoryViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditApiKeyScreen(
    apiKeyViewModel: ApiKeyViewModel,
    categoryViewModel: CategoryViewModel,
    apiKeyId: Int?,
    onNavigateBack: () -> Unit
) {
    val uiState by apiKeyViewModel.uiState.collectAsStateWithLifecycle()
    val categories by categoryViewModel.apiKeyCategories.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var serviceName by rememberSaveable { mutableStateOf("") }
    var apiKey by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var customFields by remember { mutableStateOf<List<VaultCustomField>>(emptyList()) }
    var selectedCategoryId by rememberSaveable { mutableStateOf<Int?>(null) }
    var isFavorite by rememberSaveable { mutableStateOf(false) }
    var keyVisible by remember { mutableStateOf(false) }
    val isEditing = apiKeyId != null && apiKeyId > 0
    var hasLoadedInitialData by remember { mutableStateOf(false) }
    var iconId by rememberSaveable { mutableStateOf<String?>(null) }
    var showIconPicker by rememberSaveable { mutableStateOf(false) }
    var showFullScreenNotes by remember { mutableStateOf(false) }
    val iconPickerSheetState = rememberModalBottomSheetState()

    var dropdownExpanded by remember { mutableStateOf(false) }
    var showCreateCategoryDialog by remember { mutableStateOf(false) }
    var newCatName by remember { mutableStateOf("") }

    LaunchedEffect(apiKeyId) {
        if (isEditing) {
            apiKeyViewModel.loadApiKey(apiKeyId)
        }
    }

    LaunchedEffect(
        uiState.selectedApiKey,
        uiState.decryptedApiKey,
        uiState.decryptedNotes,
        uiState.decryptedCustomFields,
        hasLoadedInitialData
    ) {
        if (isEditing && !hasLoadedInitialData) {
            val entry = uiState.selectedApiKey
            if (entry != null && entry.id == apiKeyId && !uiState.isLoading) {
                serviceName = entry.serviceName
                apiKey = uiState.decryptedApiKey
                notes = uiState.decryptedNotes
                customFields = uiState.decryptedCustomFields
                selectedCategoryId = entry.categoryId
                isFavorite = entry.isFavorite
                iconId = entry.icon
                hasLoadedInitialData = true
            }
        }
    }

    LaunchedEffect(uiState.saveSuccess) {
        if (uiState.saveSuccess) {
            apiKeyViewModel.resetSaveSuccess()
            onNavigateBack()
        }
    }

    LaunchedEffect(uiState.error) {
        uiState.error?.let {
            snackbarHostState.showSnackbar(it)
            apiKeyViewModel.clearError()
        }
    }

    // Dialog to create a quick new category
    if (showCreateCategoryDialog) {
        AlertDialog(
            onDismissRequest = { showCreateCategoryDialog = false },
            title = { Text("New Category") },
            text = {
                OutlinedTextField(
                    value = newCatName,
                    onValueChange = { newCatName = it },
                    label = { Text("Category Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newCatName.trim().isNotEmpty()) {
                            categoryViewModel.addCategory(
                                name = newCatName.trim(),
                                type = com.aipos.aipospm.data.CategoryType.API_KEY,
                                onCreated = { newId ->
                                    selectedCategoryId = newId
                                }
                            )
                            newCatName = ""
                        }
                        showCreateCategoryDialog = false
                    }
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateCategoryDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    val topBarScrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(topBarScrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (isEditing) "Edit API Key" else "Add API Key",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { isFavorite = !isFavorite }) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Default.Star
                            else Icons.Default.StarBorder,
                            contentDescription = "Favorite",
                            tint = if (isFavorite) MaterialTheme.colorScheme.secondary
                            else MaterialTheme.colorScheme.onSurfaceVariant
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
            Spacer(modifier = Modifier.height(8.dp))

            if (showIconPicker) {
                IconPickerBottomSheet(
                    sheetState = iconPickerSheetState,
                    currentIconId = iconId,
                    defaultIconVector = Icons.Default.VpnKey,
                    defaultLabel = "Default (Key)",
                    onIconSelected = { iconId = it },
                    onDismissRequest = { showIconPicker = false }
                )
            }

            // Custom Icon Selection Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { showIconPicker = true },
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val selectedIcon = VaultIconRegistry.getIcon(iconId) ?: Icons.Default.VpnKey
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = selectedIcon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Custom Icon",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = VaultIconRegistry.getIconItem(iconId)?.label ?: "Default (Key)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    OutlinedButton(
                        onClick = { showIconPicker = true },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Choose")
                    }

                    if (iconId != null) {
                        IconButton(onClick = { iconId = null }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Reset Icon",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = serviceName,
                onValueChange = { serviceName = it },
                label = { Text("Service Name *") },
                placeholder = { Text("e.g., OpenAI, Stripe, AWS") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Material 3 ExposedDropdownMenuBox for Category Folder
            val selectedCategoryName = categories.firstOrNull { it.id == selectedCategoryId }?.name ?: "None"
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                ExposedDropdownMenuBox(
                    expanded = dropdownExpanded,
                    onExpandedChange = { dropdownExpanded = it },
                    modifier = Modifier.weight(1f)
                ) {
                    OutlinedTextField(
                        value = selectedCategoryName,
                        onValueChange = {},
                        readOnly = true,
                        singleLine = true,
                        label = { Text("Category") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = dropdownExpanded,
                        onDismissRequest = { dropdownExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("None") },
                            modifier = Modifier.semantics { selected = selectedCategoryId == null },
                            trailingIcon = if (selectedCategoryId == null) {
                                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                            } else null,
                            onClick = {
                                selectedCategoryId = null
                                dropdownExpanded = false
                            }
                        )
                        categories.forEach { category ->
                            val isSelected = selectedCategoryId == category.id
                            DropdownMenuItem(
                                text = { Text(category.name) },
                                modifier = Modifier.semantics { selected = isSelected },
                                trailingIcon = if (isSelected) {
                                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                                } else null,
                                onClick = {
                                    selectedCategoryId = category.id
                                    dropdownExpanded = false
                                }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(
                    onClick = { showCreateCategoryDialog = true },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Create Category",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Smart Category Suggestion Pill
            val suggestedCategoryName = remember(serviceName, selectedCategoryId) {
                if (selectedCategoryId == null && serviceName.isNotBlank()) {
                    CategoryPresets.suggestCategory(serviceName, CategoryType.API_KEY)
                } else null
            }
            val matchingCat = remember(suggestedCategoryName, categories) {
                if (suggestedCategoryName != null) {
                    categories.find { it.name.equals(suggestedCategoryName, ignoreCase = true) }
                } else null
            }

            AnimatedVisibility(
                visible = suggestedCategoryName != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                if (suggestedCategoryName != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, start = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SuggestionChip(
                            onClick = {
                                if (matchingCat != null) {
                                    selectedCategoryId = matchingCat.id
                                } else {
                                    categoryViewModel.addCategory(suggestedCategoryName, CategoryType.API_KEY) { newId ->
                                        selectedCategoryId = newId
                                    }
                                }
                            },
                            label = {
                                Text(
                                    text = if (matchingCat != null) "Suggested: ${matchingCat.name}"
                                    else "Create Folder: $suggestedCategoryName",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            icon = {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                            },
                            colors = SuggestionChipDefaults.suggestionChipColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                                labelColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.3f))
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text("API Key *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                visualTransformation = if (keyVisible) VisualTransformation.None
                else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    autoCorrectEnabled = false
                ),
                trailingIcon = {
                    IconButton(onClick = { keyVisible = !keyVisible }) {
                        Icon(
                            imageVector = if (keyVisible) Icons.Default.VisibilityOff
                            else Icons.Default.Visibility,
                            contentDescription = if (keyVisible) "Hide" else "Show"
                        )
                    }
                },
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (notes.isNotEmpty()) "Notes (${notes.length} chars)" else "Notes",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(
                    onClick = { showFullScreenNotes = true }
                ) {
                    Icon(
                        imageVector = Icons.Default.OpenInFull,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Full Screen")
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                placeholder = { Text("Description, environment, etc.") },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 220.dp),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                shape = RoundedCornerShape(12.dp)
            )

            if (showFullScreenNotes) {
                FullScreenNotesDialog(
                    title = serviceName.ifBlank { "Notes" },
                    initialNotes = notes,
                    initialMode = NotesDialogMode.EDIT,
                    confirmLabel = "Done",
                    showEncryptedBadge = true,
                    onSave = { updated -> notes = updated },
                    onDismiss = { showFullScreenNotes = false }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            CustomFieldsEditorSection(
                fields = customFields,
                onFieldsChange = { customFields = it }
            )

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = {
                    if (serviceName.isBlank() || apiKey.isBlank()) return@Button
                    apiKeyViewModel.saveApiKey(
                        id = if (isEditing) apiKeyId else null,
                        serviceName = serviceName.trim(),
                        apiKey = apiKey,
                        notes = notes.trim(),
                        categoryId = selectedCategoryId,
                        isFavorite = isFavorite,
                        icon = iconId,
                        customFields = customFields
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(16.dp),
                enabled = serviceName.isNotBlank() && apiKey.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Text(
                    text = if (isEditing) "Update API Key" else "Save API Key",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}
