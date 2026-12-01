package com.aipos.aipospm.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.Color
import kotlin.math.absoluteValue
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import com.aipos.aipospm.ui.components.CategoryPill
import com.aipos.aipospm.ui.components.StatusPill
import com.aipos.aipospm.ui.components.VaultIconRegistry
import com.aipos.aipospm.ui.theme.semanticColors
import com.aipos.aipospm.ui.components.getCategoryColors
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.rememberModalBottomSheetState
import com.aipos.aipospm.data.SortOption
import com.aipos.aipospm.ui.components.SortBottomSheet
import com.aipos.aipospm.ui.components.VaultSectionHeader
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aipos.aipospm.data.PasswordEntry
import com.aipos.aipospm.ui.theme.DangerRed
import com.aipos.aipospm.ui.theme.SecurityGreen
import com.aipos.aipospm.ui.theme.WarningAmber
import com.aipos.aipospm.ui.viewmodels.CategoryViewModel
import com.aipos.aipospm.ui.viewmodels.PasswordViewModel
import kotlinx.coroutines.launch

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import com.aipos.aipospm.data.VaultPreferencesManager
import com.aipos.aipospm.ui.components.dragReorderPointerInput
import com.aipos.aipospm.ui.components.pressScale
import com.aipos.aipospm.ui.components.rememberDragReorderState
import com.aipos.aipospm.security.ClipboardHelper
import androidx.compose.ui.platform.LocalContext

private val PasswordCardShape = RoundedCornerShape(16.dp)
private val PasswordAvatarShape = RoundedCornerShape(12.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PasswordListScreen(
    passwordViewModel: PasswordViewModel,
    categoryViewModel: CategoryViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToAdd: () -> Unit,
    onNavigateToDetail: (Int) -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Passwords", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        floatingActionButton = {
            val interactionSource = remember { MutableInteractionSource() }
            FloatingActionButton(
                onClick = onNavigateToAdd,
                interactionSource = interactionSource,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.pressScale(interactionSource)
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Password")
            }
        }
    ) { padding ->
        PasswordListContent(
            passwordViewModel = passwordViewModel,
            categoryViewModel = categoryViewModel,
            onNavigateToDetail = onNavigateToDetail,
            snackbarHostState = snackbarHostState,
            modifier = Modifier
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
        )
    }
}

/**
 * Reusable password list body (search bar, category chips, and list).
 * Can be embedded inside HomeScreen tabs or used standalone via PasswordListScreen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PasswordListContent(
    passwordViewModel: PasswordViewModel,
    categoryViewModel: CategoryViewModel,
    onNavigateToDetail: (Int) -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    modifier: Modifier = Modifier
) {
    val passwords by passwordViewModel.passwords.collectAsStateWithLifecycle()
    val categories by categoryViewModel.passwordCategories.collectAsStateWithLifecycle()
    val selectedCategoryIdFilter by passwordViewModel.selectedCategoryIdFilter.collectAsStateWithLifecycle()
    val showCompromisedOnlyFilter by passwordViewModel.showCompromisedOnlyFilter.collectAsStateWithLifecycle()
    val showReusedOnlyFilter by passwordViewModel.showReusedOnlyFilter.collectAsStateWithLifecycle()
    val breachedPasswordCount by passwordViewModel.breachedPasswordCount.collectAsStateWithLifecycle()
    val reusedPasswordCount by passwordViewModel.reusedPasswordCount.collectAsStateWithLifecycle()
    val reusedPasswordIds by passwordViewModel.reusedPasswordIds.collectAsStateWithLifecycle()
    val compromisedPasswordIds by passwordViewModel.compromisedPasswordIds.collectAsStateWithLifecycle()
    val searchQuery by passwordViewModel.searchQuery.collectAsStateWithLifecycle()
    val sortOption by passwordViewModel.sortOption.collectAsStateWithLifecycle()
    val pinFavorites by passwordViewModel.pinFavorites.collectAsStateWithLifecycle()
    var showSortSheet by rememberSaveable { mutableStateOf(false) }
    val sortSheetState = rememberModalBottomSheetState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    if (showSortSheet) {
        SortBottomSheet(
            sheetState = sortSheetState,
            currentSortOption = sortOption,
            pinFavorites = pinFavorites,
            onSortOptionSelected = { passwordViewModel.setSortOption(it) },
            onPinFavoritesToggled = { passwordViewModel.setPinFavorites(it) },
            onDismissRequest = { showSortSheet = false }
        )
    }

    Box(modifier = modifier) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Material 3 Pill Search Bar & Sort Button Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(28.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { passwordViewModel.updateSearchQuery(it) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                        decorationBox = { innerTextField ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(vertical = 10.dp)
                                ) {
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            text = "Search passwords...",
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    innerTextField()
                                }
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { passwordViewModel.updateSearchQuery("") }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Clear,
                                            contentDescription = "Clear search",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                } else {
                                    Spacer(modifier = Modifier.width(12.dp))
                                }
                            }
                        }
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(
                    onClick = { showSortSheet = true },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (sortOption != SortOption.UPDATED_DESC || pinFavorites)
                                MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Sort,
                        contentDescription = "Sort Passwords",
                        tint = if (sortOption != SortOption.UPDATED_DESC || pinFavorites)
                            MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Category & Security filter chips
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (breachedPasswordCount > 0 || showCompromisedOnlyFilter) {
                    item {
                        FilterChip(
                            selected = showCompromisedOnlyFilter,
                            onClick = {
                                passwordViewModel.setShowCompromisedOnlyFilter(!showCompromisedOnlyFilter)
                            },
                            label = { Text("Compromised ($breachedPasswordCount)") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Shield,
                                    contentDescription = null,
                                    tint = DangerRed,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = DangerRed.copy(alpha = 0.15f),
                                selectedLabelColor = DangerRed,
                                selectedLeadingIconColor = DangerRed,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = showCompromisedOnlyFilter,
                                selectedBorderColor = DangerRed.copy(alpha = 0.5f)
                            )
                        )
                    }
                }
                if (reusedPasswordCount > 0 || showReusedOnlyFilter) {
                    item {
                        FilterChip(
                            selected = showReusedOnlyFilter,
                            onClick = {
                                passwordViewModel.setShowReusedOnlyFilter(!showReusedOnlyFilter)
                            },
                            label = { Text("Reused ($reusedPasswordCount)") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Repeat,
                                    contentDescription = null,
                                    tint = WarningAmber,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = WarningAmber.copy(alpha = 0.15f),
                                selectedLabelColor = WarningAmber,
                                selectedLeadingIconColor = WarningAmber,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = showReusedOnlyFilter,
                                selectedBorderColor = WarningAmber.copy(alpha = 0.5f)
                            )
                        )
                    }
                }
                item {
                    FilterChip(
                        selected = selectedCategoryIdFilter == null && !showCompromisedOnlyFilter && !showReusedOnlyFilter,
                        onClick = {
                            passwordViewModel.setShowCompromisedOnlyFilter(false)
                            passwordViewModel.setShowReusedOnlyFilter(false)
                            passwordViewModel.selectCategoryFilter(null)
                        },
                        label = { Text("All") }
                    )
                }
                items(categories, key = { it.id }) { category ->
                    FilterChip(
                        selected = selectedCategoryIdFilter == category.id && !showCompromisedOnlyFilter && !showReusedOnlyFilter,
                        onClick = {
                            passwordViewModel.setShowCompromisedOnlyFilter(false)
                            passwordViewModel.setShowReusedOnlyFilter(false)
                            passwordViewModel.selectCategoryFilter(category.id)
                        },
                        label = { Text(category.name) }
                    )
                }
            }

            if (passwords.isEmpty()) {
                // Empty state
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    showCompromisedOnlyFilter -> DangerRed.copy(alpha = 0.1f)
                                    showReusedOnlyFilter -> WarningAmber.copy(alpha = 0.1f)
                                    else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when {
                                showCompromisedOnlyFilter -> Icons.Default.Shield
                                showReusedOnlyFilter -> Icons.Default.Repeat
                                else -> Icons.Default.Password
                            },
                            contentDescription = null,
                            modifier = Modifier.size(36.dp),
                            tint = when {
                                showCompromisedOnlyFilter -> DangerRed
                                showReusedOnlyFilter -> WarningAmber
                                else -> MaterialTheme.colorScheme.primary
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = when {
                            showCompromisedOnlyFilter -> "No compromised passwords!"
                            showReusedOnlyFilter -> "No reused passwords!"
                            searchQuery.isNotEmpty() || selectedCategoryIdFilter != null -> "No results found"
                            else -> "No passwords saved yet"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when {
                            showCompromisedOnlyFilter -> "All your saved passwords are clean and secure."
                            showReusedOnlyFilter -> "All your saved passwords are unique across your accounts."
                            searchQuery.isNotEmpty() || selectedCategoryIdFilter != null -> "Try a different search or filter"
                            else -> "Tap the + button to add your first password"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    if (showCompromisedOnlyFilter || showReusedOnlyFilter) {
                        Spacer(modifier = Modifier.height(16.dp))
                        androidx.compose.material3.TextButton(
                            onClick = {
                                passwordViewModel.setShowCompromisedOnlyFilter(false)
                                passwordViewModel.setShowReusedOnlyFilter(false)
                            }
                        ) {
                            Text("Show All Passwords")
                        }
                    }
                }
            } else {
                val categoryMap = remember(categories) { categories.associateBy { it.id } }
                val vaultPrefs = remember(context) { VaultPreferencesManager.getInstance(context) }
                val swipeToDeleteEnabled by vaultPrefs.swipeToDeleteEnabled.collectAsStateWithLifecycle()
                val haptic = LocalHapticFeedback.current
                val lazyListState = rememberLazyListState()

                val isCustomReorderEnabled = sortOption == SortOption.CUSTOM &&
                    searchQuery.isEmpty() &&
                    !showCompromisedOnlyFilter &&
                    !showReusedOnlyFilter

                val displayPasswords = remember { mutableStateListOf<PasswordEntry>() }
                val dragState = rememberDragReorderState(
                    lazyListState = lazyListState,
                    haptic = haptic,
                    onPreviewMove = { fromIndex, toIndex ->
                        if (fromIndex !in displayPasswords.indices || toIndex !in displayPasswords.indices) {
                            false
                        } else if (pinFavorites && displayPasswords[fromIndex].isFavorite != displayPasswords[toIndex].isFavorite) {
                            false
                        } else {
                            val moved = displayPasswords.removeAt(fromIndex)
                            displayPasswords.add(toIndex, moved)
                            true
                        }
                    },
                    onDragComplete = { startIndex, endIndex ->
                        passwordViewModel.reorderPasswords(passwords, startIndex, endIndex)
                    },
                    onDragCancel = {
                        displayPasswords.clear()
                        displayPasswords.addAll(passwords)
                    }
                )

                androidx.compose.runtime.LaunchedEffect(passwords, isCustomReorderEnabled) {
                    if (isCustomReorderEnabled && !dragState.isDragging) {
                        displayPasswords.clear()
                        displayPasswords.addAll(passwords)
                    }
                }

                // Use passwords directly outside Custom Order mode (zero SnapshotStateList copy overhead)
                val activeList: List<PasswordEntry> = if (isCustomReorderEnabled && displayPasswords.isNotEmpty()) {
                    displayPasswords
                } else {
                    passwords
                }
                val favoriteCount = remember(passwords, displayPasswords.size, pinFavorites) {
                    if (pinFavorites) activeList.count { it.isFavorite } else 0
                }
                val nonFavoriteCount = activeList.size - favoriteCount
                val hasBoth = pinFavorites && favoriteCount > 0 && nonFavoriteCount > 0

                LazyColumn(
                    state = lazyListState,
                    modifier = Modifier.dragReorderPointerInput(
                        enabled = isCustomReorderEnabled,
                        state = dragState
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(
                        items = activeList,
                        key = { _, it -> it.id },
                        contentType = { index, entry ->
                            val isHeaderRow = hasBoth && (
                                (index == 0 && entry.isFavorite) ||
                                    (!entry.isFavorite && (index == 0 || activeList[index - 1].isFavorite))
                                )
                            if (isHeaderRow) "password_header_item" else "password_item"
                        }
                    ) { index, entry ->
                        val isFirstFavorite = hasBoth && index == 0 && entry.isFavorite
                        val isFirstNonFavorite = hasBoth && !entry.isFavorite && (index == 0 || activeList[index - 1].isFavorite)
                        val isBeingDragged = isCustomReorderEnabled && dragState.draggingItemKey == entry.id

                        val isBreached = entry.id in compromisedPasswordIds
                        val isReused = entry.id in reusedPasswordIds
                        val canMoveUp = isCustomReorderEnabled && index > 0 &&
                            (!pinFavorites || entry.isFavorite == activeList[index - 1].isFavorite)
                        val canMoveDown = isCustomReorderEnabled && index < activeList.size - 1 &&
                            (!pinFavorites || entry.isFavorite == activeList[index + 1].isFavorite)

                        val itemModifier = if (isBeingDragged) {
                            Modifier
                                .fillMaxWidth()
                                .zIndex(1f)
                                .graphicsLayer {
                                    translationY = dragState.draggingItemOffset
                                    scaleX = 1.02f
                                    scaleY = 1.02f
                                    shadowElevation = 12f
                                }
                        } else if (isCustomReorderEnabled) {
                            Modifier
                                .fillMaxWidth()
                                .animateItem()
                        } else {
                            Modifier.fillMaxWidth()
                        }

                        val onItemClick = remember(entry.id) { { onNavigateToDetail(entry.id) } }
                        val onFavoriteClick = remember(entry) { { passwordViewModel.toggleFavorite(entry) } }
                        val onCopyUsername = remember(entry.id, entry.username) {
                            {
                                ClipboardHelper.copyAndScheduleClear(context, "Username", entry.username)
                                scope.launch {
                                    snackbarHostState.showSnackbar("Username copied (clears in 30s)")
                                }
                                Unit
                            }
                        }

                        val onMoveUp = if (canMoveUp) {
                            { passwordViewModel.movePassword(activeList.toList(), index, -1) }
                        } else null
                        val onMoveDown = if (canMoveDown) {
                            { passwordViewModel.movePassword(activeList.toList(), index, 1) }
                        } else null
                        val categoryName = categoryMap[entry.categoryId]?.name

                        if (!isFirstFavorite && !isFirstNonFavorite && !swipeToDeleteEnabled) {
                            PasswordCard(
                                entry = entry,
                                categoryName = categoryName,
                                isBreached = isBreached,
                                isReused = isReused,
                                onClick = onItemClick,
                                onFavoriteClick = onFavoriteClick,
                                onCopyUsername = onCopyUsername,
                                onMoveUp = onMoveUp,
                                onMoveDown = onMoveDown,
                                modifier = itemModifier
                            )
                        } else {
                            Column(modifier = itemModifier) {
                                if (isFirstFavorite) {
                                    VaultSectionHeader(
                                        title = "Favorites",
                                        count = favoriteCount,
                                        icon = Icons.Default.Star,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                } else if (isFirstNonFavorite) {
                                    VaultSectionHeader(
                                        title = "All Passwords",
                                        count = nonFavoriteCount,
                                        icon = Icons.Default.Password,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (swipeToDeleteEnabled) {
                                    @Suppress("DEPRECATION")
                                    val dismissState = rememberSwipeToDismissBoxState(
                                        positionalThreshold = { distance -> distance * 0.5f },
                                        confirmValueChange = { dismissValue ->
                                            if (dismissValue == SwipeToDismissBoxValue.EndToStart) {
                                                passwordViewModel.deletePassword(entry)
                                                scope.launch {
                                                    val result = snackbarHostState.showSnackbar(
                                                        message = "Password '${entry.title}' deleted",
                                                        actionLabel = "Undo"
                                                    )
                                                    if (result == SnackbarResult.ActionPerformed) {
                                                        passwordViewModel.restorePassword(entry)
                                                    }
                                                }
                                                true
                                            } else false
                                        }
                                    )

                                    SwipeToDismissBox(
                                        state = dismissState,
                                        backgroundContent = {
                                            if (dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart ||
                                                dismissState.targetValue == SwipeToDismissBoxValue.EndToStart
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .padding(vertical = 4.dp)
                                                        .clip(PasswordCardShape)
                                                        .background(
                                                            Brush.horizontalGradient(
                                                                colors = listOf(
                                                                    Color.Transparent,
                                                                    DangerRed.copy(alpha = 0.15f)
                                                                )
                                                            )
                                                        ),
                                                    contentAlignment = Alignment.CenterEnd
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Delete,
                                                        contentDescription = "Delete",
                                                        tint = DangerRed,
                                                        modifier = Modifier
                                                            .padding(end = 16.dp)
                                                            .size(24.dp)
                                                    )
                                                }
                                            }
                                        },
                                        enableDismissFromStartToEnd = false,
                                        enableDismissFromEndToStart = !dragState.isDragging
                                    ) {
                                        PasswordCard(
                                            entry = entry,
                                            categoryName = categoryName,
                                            isBreached = isBreached,
                                            isReused = isReused,
                                            onClick = onItemClick,
                                            onFavoriteClick = onFavoriteClick,
                                            onCopyUsername = onCopyUsername,
                                            onMoveUp = onMoveUp,
                                            onMoveDown = onMoveDown
                                        )
                                    }
                                } else {
                                    PasswordCard(
                                        entry = entry,
                                        categoryName = categoryName,
                                        isBreached = isBreached,
                                        isReused = isReused,
                                        onClick = onItemClick,
                                        onFavoriteClick = onFavoriteClick,
                                        onCopyUsername = onCopyUsername,
                                        onMoveUp = onMoveUp,
                                        onMoveDown = onMoveDown
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PasswordCard(
    entry: PasswordEntry,
    categoryName: String?,
    isBreached: Boolean,
    isReused: Boolean = false,
    onClick: () -> Unit,
    onFavoriteClick: () -> Unit,
    onCopyUsername: () -> Unit,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val semantic = MaterialTheme.semanticColors
    val barColor = when {
        isBreached -> semantic.danger
        isReused -> semantic.warning
        else -> MaterialTheme.colorScheme.primary
    }
    val borderStroke = when {
        isBreached -> BorderStroke(1.dp, semantic.danger.copy(alpha = 0.45f))
        isReused -> BorderStroke(1.dp, semantic.warning.copy(alpha = 0.45f))
        else -> null
    }

    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = PasswordCardShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = borderStroke
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRect(
                        color = barColor,
                        size = Size(4.dp.toPx(), size.height)
                    )
                }
                .padding(start = 16.dp, top = 10.dp, end = 6.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Lightweight tonal avatar tile (single-pass layout, zero nested Cards, zero IntrinsicSize.Min)
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(PasswordAvatarShape)
                        .background(
                            when {
                                isBreached -> semantic.dangerContainer
                                isReused -> semantic.warningContainer
                                else -> MaterialTheme.colorScheme.primaryContainer
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isBreached -> {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = "Compromised",
                                tint = semantic.onDangerContainer,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        isReused -> {
                            Icon(
                                imageVector = Icons.Default.Repeat,
                                contentDescription = "Reused",
                                tint = semantic.onWarningContainer,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        else -> {
                            val customIcon = VaultIconRegistry.getIcon(entry.icon)
                            if (customIcon != null) {
                                Icon(
                                    imageVector = customIcon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(22.dp)
                                )
                            } else {
                                Text(
                                    text = entry.title.take(1).uppercase(),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (entry.username.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = entry.username,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else if (entry.notes.isNotBlank()) {
                        val notePreview = remember(entry.notes) {
                            entry.notes.lineSequence().firstOrNull()?.trim().orEmpty()
                        }
                        Text(
                            text = notePreview,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    val showNoteBadge = !isBreached && !isReused && entry.username.isBlank() && entry.notes.isNotBlank()
                    if (isBreached || isReused || showNoteBadge || categoryName != null) {
                        Row(
                            modifier = Modifier.padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isBreached) {
                                StatusPill(
                                    text = "Compromised",
                                    containerColor = semantic.dangerContainer,
                                    contentColor = semantic.onDangerContainer,
                                    icon = Icons.Default.Shield,
                                    bold = true
                                )
                            } else if (isReused) {
                                StatusPill(
                                    text = "Reused",
                                    containerColor = semantic.warningContainer,
                                    contentColor = semantic.onWarningContainer,
                                    icon = Icons.Default.Repeat,
                                    bold = true
                                )
                            } else if (showNoteBadge) {
                                StatusPill(
                                    text = "Note",
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }

                            if (categoryName != null) {
                                CategoryPill(categoryName = categoryName)
                            }
                        }
                    }
                }

                // 48dp accessible touch targets (Material 3 default IconButton sizing)
                if (entry.username.isNotBlank()) {
                    IconButton(onClick = onCopyUsername) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Copy username",
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                IconButton(onClick = onFavoriteClick) {
                    Icon(
                        imageVector = if (entry.isFavorite) Icons.Default.Star
                        else Icons.Default.StarBorder,
                        contentDescription = if (entry.isFavorite) "Remove from favorites" else "Add to favorites",
                        modifier = Modifier.size(20.dp),
                        tint = if (entry.isFavorite) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (onMoveUp != null || onMoveDown != null) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(start = 2.dp)
                    ) {
                        IconButton(
                            onClick = { onMoveUp?.invoke() },
                            enabled = onMoveUp != null,
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowUp,
                                contentDescription = "Move up",
                                modifier = Modifier.size(18.dp),
                                tint = if (onMoveUp != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                            )
                        }
                        IconButton(
                            onClick = { onMoveDown?.invoke() },
                            enabled = onMoveDown != null,
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Move down",
                                modifier = Modifier.size(18.dp),
                                tint = if (onMoveDown != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                            )
                        }
                    }
                }
        }
    }
}
