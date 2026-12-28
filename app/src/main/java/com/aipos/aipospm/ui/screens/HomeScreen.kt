package com.aipos.aipospm.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.outlined.Password
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.runtime.Immutable
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.aipos.aipospm.ui.components.AdaptiveCenteredBox
import com.aipos.aipospm.ui.components.VaultIconRegistry
import com.aipos.aipospm.ui.theme.semanticColors
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aipos.aipospm.MainActivity
import com.aipos.aipospm.data.ApiKeyEntry
import com.aipos.aipospm.data.PasswordEntry
import com.aipos.aipospm.data.ReleaseChangelogCatalog
import com.aipos.aipospm.data.VaultPreferencesManager
import com.aipos.aipospm.ui.components.WhatsNewBottomSheet
import com.aipos.aipospm.ui.theme.DangerRed
import com.aipos.aipospm.ui.theme.SecurityGreen
import com.aipos.aipospm.ui.theme.WarningAmber
import kotlinx.coroutines.launch
import com.aipos.aipospm.ui.viewmodels.ApiKeyViewModel
import com.aipos.aipospm.ui.viewmodels.CategoryViewModel
import com.aipos.aipospm.ui.viewmodels.PasskeyViewModel
import com.aipos.aipospm.ui.viewmodels.PasswordViewModel
import com.aipos.aipospm.security.ClipboardHelper
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.aipos.aipospm.ui.components.bounceClick
import com.aipos.aipospm.ui.components.pressScale
import androidx.compose.ui.platform.LocalContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    passwordViewModel: PasswordViewModel,
    apiKeyViewModel: ApiKeyViewModel,
    categoryViewModel: CategoryViewModel,
    passkeyViewModel: PasskeyViewModel? = null,
    onLockVault: () -> Unit = {},
    onNavigateToSettings: () -> Unit,
    onNavigateToAddPassword: () -> Unit,
    onNavigateToAddApiKey: () -> Unit,
    onNavigateToPasswordDetail: (Int) -> Unit,
    onNavigateToApiKeyDetail: (Int) -> Unit,
    onNavigateToPasswordGenerator: () -> Unit,
    onNavigateToPasskeys: () -> Unit = {}
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    // Automatic one-time post-unlock "What's New" sheet when upgraded to a newer versionCode
    val vaultPrefs = remember(context) { VaultPreferencesManager.getInstance(context) }
    var selectedTab by rememberSaveable { mutableIntStateOf(vaultPrefs.getDefaultLandingTab().tabIndex) }

    val passwordCount by passwordViewModel.passwordCount.collectAsStateWithLifecycle()
    val apiKeyCount by apiKeyViewModel.apiKeyCount.collectAsStateWithLifecycle()
    val passkeyCount by (passkeyViewModel?.passkeyCount ?: remember { kotlinx.coroutines.flow.MutableStateFlow(0) }).collectAsStateWithLifecycle()
    val favoritePasswords by passwordViewModel.favoritePasswords.collectAsStateWithLifecycle()
    val favoriteApiKeys by apiKeyViewModel.favoriteApiKeys.collectAsStateWithLifecycle()
    val breachedPasswordCount by passwordViewModel.breachedPasswordCount.collectAsStateWithLifecycle()
    val reusedPasswordCount by passwordViewModel.reusedPasswordCount.collectAsStateWithLifecycle()
    val uniqueIssueCount by passwordViewModel.uniqueIssueCount.collectAsStateWithLifecycle()
    val auditablePasswordCount by passwordViewModel.auditablePasswordCount.collectAsStateWithLifecycle()

    val (currentVersionCode, currentVersionName) = remember(context) {
        VaultPreferencesManager.resolveAppVersionInfo(context)
    }
    var showWhatsNewSheet by remember {
        mutableStateOf(
            VaultPreferencesManager.shouldShowWhatsNew(
                lastSeenVersionCode = vaultPrefs.getLastSeenVersionCode(),
                currentVersionCode = currentVersionCode
            )
        )
    }

    if (showWhatsNewSheet) {
        WhatsNewBottomSheet(
            currentVersionName = currentVersionName,
            onDismiss = {
                vaultPrefs.setLastSeenVersionCode(currentVersionCode)
                showWhatsNewSheet = false
            },
            onOpenGitHubReleases = {
                vaultPrefs.setLastSeenVersionCode(currentVersionCode)
                showWhatsNewSheet = false
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ReleaseChangelogCatalog.GITHUB_RELEASES_URL)))
                } catch (_: Exception) {
                    scope.launch {
                        snackbarHostState.showSnackbar("No browser found to open link")
                    }
                }
            }
        )
    }

    // Dynamic top bar title per tab
    val topBarTitle = when (selectedTab) {
        1 -> "Passwords"
        2 -> "API Keys"
        else -> "AIPOS"
    }

    val topBarSubtitle = when (selectedTab) {
        0 -> "Password Manager"
        else -> null
    }

    val topBarScrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(topBarScrollBehavior.nestedScrollConnection),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = topBarTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        if (topBarSubtitle != null) {
                            Text(
                                text = topBarSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onLockVault) {
                        Icon(Icons.Default.Lock, contentDescription = "Lock vault")
                    }
                    IconButton(onClick = onNavigateToSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                },
                scrollBehavior = topBarScrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainer
            ) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = {
                        Icon(
                            imageVector = if (selectedTab == 0) Icons.Default.Shield else Icons.Outlined.Shield,
                            contentDescription = "Home"
                        )
                    },
                    label = { Text("Home") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = {
                        passwordViewModel.setShowCompromisedOnlyFilter(false)
                        passwordViewModel.setShowReusedOnlyFilter(false)
                        selectedTab = 1
                    },
                    icon = {
                        Icon(
                            imageVector = if (selectedTab == 1) Icons.Default.Password else Icons.Outlined.Password,
                            contentDescription = "Passwords"
                        )
                    },
                    label = { Text("Passwords") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = {
                        Icon(
                            imageVector = if (selectedTab == 2) Icons.Default.VpnKey else Icons.Outlined.VpnKey,
                            contentDescription = "API Keys"
                        )
                    },
                    label = { Text("API Keys") }
                )
            }
        },
        floatingActionButton = {
            when (selectedTab) {
                0 -> {
                    val interactionSource = remember { MutableInteractionSource() }
                    ExtendedFloatingActionButton(
                        onClick = onNavigateToAddPassword,
                        interactionSource = interactionSource,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.pressScale(interactionSource)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add")
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Add New")
                    }
                }
                1 -> {
                    val interactionSource = remember { MutableInteractionSource() }
                    FloatingActionButton(
                        onClick = onNavigateToAddPassword,
                        interactionSource = interactionSource,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.pressScale(interactionSource)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add Password")
                    }
                }
                2 -> {
                    val interactionSource = remember { MutableInteractionSource() }
                    FloatingActionButton(
                        onClick = onNavigateToAddApiKey,
                        interactionSource = interactionSource,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.pressScale(interactionSource)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add API Key")
                    }
                }
            }
        }
    ) { padding ->
        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = {
                fadeIn(animationSpec = tween(200)) togetherWith
                        fadeOut(animationSpec = tween(200))
            },
            label = "tabContent"
        ) { tab ->
            when (tab) {
                0 -> DashboardContent(
                    passwordCount = passwordCount,
                    apiKeyCount = apiKeyCount,
                    passkeyCount = passkeyCount,
                    favoritePasswords = favoritePasswords,
                    favoriteApiKeys = favoriteApiKeys,
                    breachedPasswordCount = breachedPasswordCount,
                    reusedPasswordCount = reusedPasswordCount,
                    uniqueIssueCount = uniqueIssueCount,
                    auditablePasswordCount = auditablePasswordCount,
                    onNavigateToPasswords = {
                        if (breachedPasswordCount > 0) {
                            passwordViewModel.setShowCompromisedOnlyFilter(true)
                        } else if (reusedPasswordCount > 0) {
                            passwordViewModel.setShowReusedOnlyFilter(true)
                        } else {
                            passwordViewModel.setShowCompromisedOnlyFilter(false)
                            passwordViewModel.setShowReusedOnlyFilter(false)
                        }
                        selectedTab = 1
                    },
                    onNavigateToApiKeys = { selectedTab = 2 },
                    onNavigateToPasswordDetail = onNavigateToPasswordDetail,
                    onNavigateToApiKeyDetail = onNavigateToApiKeyDetail,
                    onNavigateToPasswordGenerator = onNavigateToPasswordGenerator,
                    onNavigateToPasskeys = onNavigateToPasskeys,
                    onNavigateToAddPassword = onNavigateToAddPassword,
                    onNavigateToAddApiKey = onNavigateToAddApiKey,
                    onCopyUsername = { entry ->
                        val identifier = entry.displayIdentifier
                        if (identifier.isNotBlank()) {
                            ClipboardHelper.copyAndScheduleClear(context, "Username", identifier)
                            scope.launch {
                                snackbarHostState.showSnackbar("Copied (clears in 30s)")
                            }
                        }
                    },
                    onCopyApiKey = { entry ->
                        apiKeyViewModel.decryptApiKeyAsync(entry) { decrypted ->
                            ClipboardHelper.copyAndScheduleClear(context, "API Key", decrypted)
                            scope.launch {
                                snackbarHostState.showSnackbar("API Key copied (clears in 30s)")
                            }
                        }
                    },
                    modifier = Modifier.padding(padding)
                )
                1 -> PasswordListContent(
                    passwordViewModel = passwordViewModel,
                    categoryViewModel = categoryViewModel,
                    onNavigateToDetail = onNavigateToPasswordDetail,
                    snackbarHostState = snackbarHostState,
                    modifier = Modifier
                        .padding(padding)
                        .consumeWindowInsets(padding)
                        .imePadding()
                )
                2 -> ApiKeyListContent(
                    apiKeyViewModel = apiKeyViewModel,
                    categoryViewModel = categoryViewModel,
                    onNavigateToDetail = onNavigateToApiKeyDetail,
                    snackbarHostState = snackbarHostState,
                    modifier = Modifier
                        .padding(padding)
                        .consumeWindowInsets(padding)
                        .imePadding()
                )
            }
        }
    }
}

/**
 * Dashboard tab content — vault health, summary cards, quick actions, favorites.
 */
@Composable
private fun DashboardContent(
    passwordCount: Int,
    apiKeyCount: Int,
    passkeyCount: Int = 0,
    favoritePasswords: List<PasswordEntry>,
    favoriteApiKeys: List<ApiKeyEntry>,
    breachedPasswordCount: Int,
    reusedPasswordCount: Int = 0,
    uniqueIssueCount: Int = (breachedPasswordCount + reusedPasswordCount),
    auditablePasswordCount: Int = passwordCount,
    onNavigateToPasswords: () -> Unit,
    onNavigateToApiKeys: () -> Unit,
    onNavigateToPasswordDetail: (Int) -> Unit,
    onNavigateToApiKeyDetail: (Int) -> Unit,
    onNavigateToPasswordGenerator: () -> Unit,
    onNavigateToPasskeys: () -> Unit = {},
    onNavigateToAddPassword: () -> Unit,
    onNavigateToAddApiKey: () -> Unit,
    onCopyUsername: (PasswordEntry) -> Unit,
    onCopyApiKey: (ApiKeyEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    val totalEntries = passwordCount + apiKeyCount + passkeyCount
    val issueCount = uniqueIssueCount.coerceAtMost(auditablePasswordCount)
    val score = if (auditablePasswordCount == 0) 100 else (((auditablePasswordCount - issueCount).toFloat() / auditablePasswordCount) * 100).toInt()

    val isCompromised = breachedPasswordCount > 0
    val isReused = reusedPasswordCount > 0

    val statusTitle = when {
        totalEntries == 0 -> "Welcome to AIPOS"
        isCompromised -> "Action Required"
        isReused -> "Review Recommended"
        else -> "Vault Protected"
    }

    val statusDesc = when {
        totalEntries == 0 -> "Your credentials vault is empty. Tap to add your first entry."
        isCompromised -> "$breachedPasswordCount weak or compromised passwords detected. Review them immediately."
        isReused -> "$reusedPasswordCount reused passwords detected across your accounts."
        else -> "All local credentials and API keys are fully encrypted and secure."
    }

    val semantic = MaterialTheme.semanticColors
    val ringColor = when {
        totalEntries == 0 -> MaterialTheme.colorScheme.primary
        isCompromised -> semantic.danger
        isReused -> semantic.warning
        score == 100 -> semantic.success
        score >= 70 -> semantic.warning
        else -> semantic.danger
    }

    // Entrance animation state
    var isVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { isVisible = true }

    // Combined Favorites List
    val favoritesList = remember(favoritePasswords, favoriteApiKeys) {
        val list = mutableListOf<FavoriteItem>()
        favoritePasswords.forEach { list.add(FavoriteItem.Password(it)) }
        favoriteApiKeys.forEach { list.add(FavoriteItem.ApiKey(it)) }
        list.sortBy { it.title.lowercase() }
        list
    }

    AdaptiveCenteredBox(modifier = modifier, maxWidth = 840.dp) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Vault Health Card — clean M3 tonal surface without stacked border + gradient + shadow
            item(key = "vault_health", contentType = "vault_health") {
                AnimatedVisibility(
                    visible = isVisible,
                    enter = fadeIn(tween(350)) + slideInVertically(tween(350)) { -24 }
                ) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize()
                            .bounceClick { onNavigateToPasswords() },
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            VaultScoreRing(
                                score = score,
                                color = ringColor,
                                totalEntries = totalEntries,
                                modifier = Modifier.size(76.dp)
                            )

                            Spacer(modifier = Modifier.width(16.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(ringColor)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = statusTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = statusDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

        // Summary Cards Grid
        item {
            AnimatedVisibility(
                visible = isVisible,
                enter = fadeIn(tween(500, delayMillis = 100)) + slideInVertically(tween(500, delayMillis = 100)) { -30 }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SummaryCard(
                        title = "Passwords",
                        count = passwordCount,
                        icon = Icons.Default.Password,
                        containerColor = MaterialTheme.colorScheme.primary,
                        onClick = onNavigateToPasswords,
                        onAddClick = onNavigateToAddPassword,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryCard(
                        title = "API Keys",
                        count = apiKeyCount,
                        icon = Icons.Default.VpnKey,
                        containerColor = MaterialTheme.colorScheme.secondary,
                        onClick = onNavigateToApiKeys,
                        onAddClick = onNavigateToAddApiKey,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Password Generator Row
        item {
            AnimatedVisibility(
                visible = isVisible,
                enter = fadeIn(tween(500, delayMillis = 150)) + slideInVertically(tween(500, delayMillis = 150)) { -30 }
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .bounceClick { onNavigateToPasswordGenerator() },
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Key,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Password Generator",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Create strong, random passwords locally",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Passkeys Row (Offline FIDO2 / WebAuthn Passkeys)
        item {
            AnimatedVisibility(
                visible = isVisible,
                enter = fadeIn(tween(500, delayMillis = 175)) + slideInVertically(tween(500, delayMillis = 175)) { -30 }
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .bounceClick { onNavigateToPasskeys() },
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Fingerprint,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (passkeyCount > 0) "Passkeys ($passkeyCount)" else "Passkeys",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Offline FIDO2 / WebAuthn passkeys (Android 14+)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Unified Favorites Section
        if (favoritesList.isNotEmpty()) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Favorites (${favoritesList.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            items(
                items = favoritesList,
                key = { if (it.isPassword) "pwd_${it.id}" else "key_${it.id}" },
                contentType = { "favorite_item" }
            ) { item ->
                FavoriteItemCard(
                    item = item,
                    onClick = {
                        if (item.isPassword) {
                            onNavigateToPasswordDetail(item.id)
                        } else {
                            onNavigateToApiKeyDetail(item.id)
                        }
                    },
                    onCopy = {
                        if (item.isPassword) {
                            onCopyUsername((item as FavoriteItem.Password).entry)
                        } else {
                            onCopyApiKey((item as FavoriteItem.ApiKey).entry)
                        }
                    },
                    modifier = Modifier.animateItem()
                )
            }
        }

        // Empty state
        if (passwordCount == 0 && apiKeyCount == 0) {
            item(key = "empty_vault", contentType = "empty_vault") {
                AnimatedVisibility(
                    visible = isVisible,
                    enter = fadeIn(tween(500, delayMillis = 150))
                ) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(80.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Shield,
                                    contentDescription = null,
                                    modifier = Modifier.size(40.dp),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Spacer(modifier = Modifier.height(20.dp))
                            Text(
                                text = "Your vault is ready!",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Start by adding your first credential.\nEverything stays encrypted and offline.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
fun VaultScoreRing(
    score: Int,
    color: Color,
    totalEntries: Int,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = if (totalEntries == 0) 1.0f else (score / 100f),
        animationSpec = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
        label = "scoreRingProgress"
    )

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 6.dp.toPx()
            
            // Draw background track ring
            drawArc(
                color = color.copy(alpha = 0.12f),
                startAngle = -210f,
                sweepAngle = 240f,
                useCenter = false,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            
            // Draw progress sweep
            drawArc(
                color = color,
                startAngle = -210f,
                sweepAngle = 240f * animatedProgress,
                useCenter = false,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }
        
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = if (totalEntries == 0) "-" else "$score",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (totalEntries == 0) MaterialTheme.colorScheme.onSurfaceVariant else color
            )
            Text(
                text = "Score",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun SummaryCard(
    title: String,
    count: Int,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    containerColor: Color,
    onClick: () -> Unit,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .animateContentSize()
            .bounceClick(onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(containerColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = containerColor
                    )
                }

                val addBtnInteractionSource = remember { MutableInteractionSource() }
                IconButton(
                    onClick = onAddClick,
                    interactionSource = addBtnInteractionSource,
                    modifier = Modifier.pressScale(addBtnInteractionSource)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(containerColor.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Add $title",
                            modifier = Modifier.size(18.dp),
                            tint = containerColor
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun FavoriteItemCard(
    item: FavoriteItem,
    onClick: () -> Unit,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val customIcon = VaultIconRegistry.getIcon(item.icon)
            val icon = customIcon ?: if (item.isPassword) Icons.Default.Shield else Icons.Default.VpnKey
            val iconColor = if (item.isPassword) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
            val iconBg = if (item.isPassword) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer
            val iconTint = if (item.isPassword) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer

            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(40.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(iconColor)
            )

            Spacer(modifier = Modifier.width(10.dp))

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(onClick = onCopy) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = "Copy",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Immutable
sealed interface FavoriteItem {
    val id: Int
    val title: String
    val subtitle: String
    val isPassword: Boolean
    val icon: String?

    data class Password(val entry: PasswordEntry) : FavoriteItem {
        override val id = entry.id
        override val title = entry.title
        override val subtitle = entry.displayIdentifier
        override val isPassword = true
        override val icon = entry.icon
    }

    data class ApiKey(val entry: ApiKeyEntry) : FavoriteItem {
        override val id = entry.id
        override val title = entry.serviceName
        override val subtitle = "API Key"
        override val isPassword = false
        override val icon = entry.icon
    }
}
