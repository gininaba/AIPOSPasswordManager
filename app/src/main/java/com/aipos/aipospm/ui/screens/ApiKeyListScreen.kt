package com.aipos.aipospm.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.rememberModalBottomSheetState
import com.aipos.aipospm.data.SortOption
import com.aipos.aipospm.ui.components.SortBottomSheet
import com.aipos.aipospm.ui.components.CategoryPill
import com.aipos.aipospm.ui.components.VaultIconRegistry
import com.aipos.aipospm.ui.components.VaultSectionHeader
import com.aipos.aipospm.ui.components.getCategoryColors
import androidx.compose.material.icons.filled.VpnKey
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
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.aipos.aipospm.data.ApiKeyEntry
import com.aipos.aipospm.ui.theme.DangerRed
import com.aipos.aipospm.ui.viewmodels.ApiKeyViewModel
import com.aipos.aipospm.ui.viewmodels.CategoryViewModel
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

private val ApiKeyCardShape = RoundedCornerShape(16.dp)
private val ApiKeyAvatarShape = RoundedCornerShape(12.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApiKeyListScreen(
    apiKeyViewModel: ApiKeyViewModel,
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
                title = { Text("API Keys", fontWeight = FontWeight.Bold) },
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
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.pressScale(interactionSource)
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add API Key")
            }
        }
    ) { padding ->
        ApiKeyListContent(
            apiKeyViewModel = apiKeyViewModel,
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
 * Reusable API key list body (search bar, category chips, and list).
 * Can be embedded inside HomeScreen tabs or used standalone via ApiKeyListScreen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApiKeyListContent(
    apiKeyViewModel: ApiKeyViewModel,
    categoryViewModel: CategoryViewModel,
    onNavigateToDetail: (Int) -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    modifier: Modifier = Modifier
) {
    val apiKeys by apiKeyViewModel.apiKeys.collectAsStateWithLifecycle()
    val categories by categoryViewModel.apiKeyCategories.collectAsStateWithLifecycle()
    val selectedCategoryIdFilter by apiKeyViewModel.selectedCategoryIdFilter.collectAsStateWithLifecycle()
    val searchQuery by apiKeyViewModel.searchQuery.collectAsStateWithLifecycle()
    val sortOption by apiKeyViewModel.sortOption.collectAsStateWithLifecycle()
    val pinFavorites by apiKeyViewModel.pinFavorites.collectAsStateWithLifecycle()
    var showSortSheet by rememberSaveable { mutableStateOf(false) }
    val sortSheetState = rememberModalBottomSheetState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    if (showSortSheet) {
        SortBottomSheet(
            sheetState = sortSheetState,
            currentSortOption = sortOption,
            pinFavorites = pinFavorites,
            onSortOptionSelected = { apiKeyViewModel.setSortOption(it) },
            onPinFavoritesToggled = { apiKeyViewModel.setPinFavorites(it) },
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
                        onValueChange = { apiKeyViewModel.updateSearchQuery(it) },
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
                                            text = "Search API keys...",
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    innerTextField()
                                }
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { apiKeyViewModel.updateSearchQuery("") }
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
                                MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Sort,
                        contentDescription = "Sort API Keys",
                        tint = if (sortOption != SortOption.UPDATED_DESC || pinFavorites)
                            MaterialTheme.colorScheme.onSecondaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Category filter chips
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = selectedCategoryIdFilter == null,
                        onClick = { apiKeyViewModel.selectCategoryFilter(null) },
                        label = { Text("All") }
                    )
                }
                items(categories, key = { it.id }) { category ->
                    FilterChip(
                        selected = selectedCategoryIdFilter == category.id,
                        onClick = { apiKeyViewModel.selectCategoryFilter(category.id) },
                        label = { Text(category.name) }
                    )
                }
            }

            if (apiKeys.isEmpty()) {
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
                            .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.1f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.VpnKey,
                            contentDescription = null,
                            modifier = Modifier.size(36.dp),
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = if (searchQuery.isNotEmpty() || selectedCategoryIdFilter != null) "No results found"
                        else "No API keys saved yet",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (searchQuery.isNotEmpty() || selectedCategoryIdFilter != null) "Try a different search or filter"
                        else "Tap the + button to add your first API key",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            } else {
                val categoryMap = remember(categories) { categories.associateBy { it.id } }
                val vaultPrefs = remember(context) { VaultPreferencesManager.getInstance(context) }
                val swipeToDeleteEnabled by vaultPrefs.swipeToDeleteEnabled.collectAsStateWithLifecycle()
                val haptic = LocalHapticFeedback.current
                val lazyListState = rememberLazyListState()

                val isCustomReorderEnabled = sortOption == SortOption.CUSTOM && searchQuery.isEmpty()

                val displayApiKeys = remember { mutableStateListOf<ApiKeyEntry>() }
                val dragState = rememberDragReorderState(
                    lazyListState = lazyListState,
                    haptic = haptic,
                    onPreviewMove = { fromIndex, toIndex ->
                        if (fromIndex !in displayApiKeys.indices || toIndex !in displayApiKeys.indices) {
                            false
                        } else if (pinFavorites && displayApiKeys[fromIndex].isFavorite != displayApiKeys[toIndex].isFavorite) {
                            false
                        } else {
                            val moved = displayApiKeys.removeAt(fromIndex)
                            displayApiKeys.add(toIndex, moved)
                            true
                        }
                    },
                    onDragComplete = { startIndex, endIndex ->
                        apiKeyViewModel.reorderApiKeys(apiKeys, startIndex, endIndex)
                    },
                    onDragCancel = {
                        displayApiKeys.clear()
                        displayApiKeys.addAll(apiKeys)
                    }
                )

                androidx.compose.runtime.LaunchedEffect(apiKeys, isCustomReorderEnabled) {
                    if (isCustomReorderEnabled && !dragState.isDragging) {
                        displayApiKeys.clear()
                        displayApiKeys.addAll(apiKeys)
                    }
                }

                val activeList: List<ApiKeyEntry> = if (isCustomReorderEnabled && displayApiKeys.isNotEmpty()) {
                    displayApiKeys
                } else {
                    apiKeys
                }
                val favoriteCount = remember(apiKeys, displayApiKeys.size, pinFavorites) {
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
                            if (isHeaderRow) "api_key_header_item" else "api_key_item"
                        }
                    ) { index, entry ->
                        val isFirstFavorite = hasBoth && index == 0 && entry.isFavorite
                        val isFirstNonFavorite = hasBoth && !entry.isFavorite && (index == 0 || activeList[index - 1].isFavorite)
                        val isBeingDragged = isCustomReorderEnabled && dragState.draggingItemKey == entry.id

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
                        val onFavoriteClick = remember(entry) { { apiKeyViewModel.toggleFavorite(entry) } }
                        val onCopyName = remember(entry.id, entry.serviceName) {
                            {
                                ClipboardHelper.copyAndScheduleClear(context, "Service Name", entry.serviceName)
                                scope.launch {
                                    snackbarHostState.showSnackbar("Service name copied (clears in 30s)")
                                }
                                Unit
                            }
                        }

                        val onMoveUp = if (canMoveUp) {
                            { apiKeyViewModel.moveApiKey(activeList.toList(), index, -1) }
                        } else null
                        val onMoveDown = if (canMoveDown) {
                            { apiKeyViewModel.moveApiKey(activeList.toList(), index, 1) }
                        } else null
                        val categoryName = categoryMap[entry.categoryId]?.name

                        if (!isFirstFavorite && !isFirstNonFavorite && !swipeToDeleteEnabled) {
                            ApiKeyCard(
                                entry = entry,
                                categoryName = categoryName,
                                onClick = onItemClick,
                                onFavoriteClick = onFavoriteClick,
                                onCopyName = onCopyName,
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
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                } else if (isFirstNonFavorite) {
                                    VaultSectionHeader(
                                        title = "All API Keys",
                                        count = nonFavoriteCount,
                                        icon = Icons.Default.VpnKey,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (swipeToDeleteEnabled) {
                                    @Suppress("DEPRECATION")
                                    val dismissState = rememberSwipeToDismissBoxState(
                                        positionalThreshold = { distance -> distance * 0.5f },
                                        confirmValueChange = { dismissValue ->
                                            if (dismissValue == SwipeToDismissBoxValue.EndToStart) {
                                                apiKeyViewModel.deleteApiKey(entry)
                                                scope.launch {
                                                    val result = snackbarHostState.showSnackbar(
                                                        message = "API key '${entry.serviceName}' deleted",
                                                        actionLabel = "Undo"
                                                    )
                                                    if (result == SnackbarResult.ActionPerformed) {
                                                        apiKeyViewModel.restoreApiKey(entry)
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
                                                        .clip(ApiKeyCardShape)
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
                                        ApiKeyCard(
                                            entry = entry,
                                            categoryName = categoryName,
                                            onClick = onItemClick,
                                            onFavoriteClick = onFavoriteClick,
                                            onCopyName = onCopyName,
                                            onMoveUp = onMoveUp,
                                            onMoveDown = onMoveDown
                                        )
                                    }
                                } else {
                                    ApiKeyCard(
                                        entry = entry,
                                        categoryName = categoryName,
                                        onClick = onItemClick,
                                        onFavoriteClick = onFavoriteClick,
                                        onCopyName = onCopyName,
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
private fun ApiKeyCard(
    entry: ApiKeyEntry,
    categoryName: String?,
    onClick: () -> Unit,
    onFavoriteClick: () -> Unit,
    onCopyName: () -> Unit,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val barColor = MaterialTheme.colorScheme.secondary
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = ApiKeyCardShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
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
            Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(ApiKeyAvatarShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    val iconVector = VaultIconRegistry.getIcon(entry.icon) ?: Icons.Default.VpnKey
                    Icon(
                        imageVector = iconVector,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.serviceName,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (entry.notes.isNotEmpty()) {
                        Text(
                            text = entry.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (categoryName != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        CategoryPill(categoryName = categoryName)
                    }
                }

                // 48dp accessible touch targets (Material 3 default IconButton sizing)
                IconButton(onClick = onCopyName) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = "Copy service name",
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(onClick = onFavoriteClick) {
                    Icon(
                        imageVector = if (entry.isFavorite) Icons.Default.Star
                        else Icons.Default.StarBorder,
                        contentDescription = if (entry.isFavorite) "Remove from favorites" else "Add to favorites",
                        modifier = Modifier.size(20.dp),
                        tint = if (entry.isFavorite) MaterialTheme.colorScheme.secondary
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
                                tint = if (onMoveUp != null) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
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
                                tint = if (onMoveDown != null) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                            )
                        }
                    }
                }
        }
    }
}
