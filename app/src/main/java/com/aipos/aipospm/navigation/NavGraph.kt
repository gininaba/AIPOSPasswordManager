package com.aipos.aipospm.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.aipos.aipospm.ui.screens.AddEditApiKeyScreen
import com.aipos.aipospm.ui.screens.AddEditPasswordScreen
import com.aipos.aipospm.ui.screens.ApiKeyDetailScreen
import com.aipos.aipospm.ui.screens.ApiKeyListScreen
import com.aipos.aipospm.ui.screens.AuthScreen
import com.aipos.aipospm.ui.screens.HomeScreen
import com.aipos.aipospm.ui.screens.PasswordDetailScreen
import com.aipos.aipospm.ui.screens.PasswordGeneratorScreen
import com.aipos.aipospm.ui.screens.PasswordListScreen
import com.aipos.aipospm.ui.screens.SetupScreen
import com.aipos.aipospm.ui.screens.SettingsScreen
import com.aipos.aipospm.ui.screens.CategoryManagerScreen
import com.aipos.aipospm.ui.screens.PasskeysScreen
import com.aipos.aipospm.ui.viewmodels.ApiKeyViewModel
import com.aipos.aipospm.ui.viewmodels.AuthViewModel
import com.aipos.aipospm.ui.viewmodels.CategoryViewModel
import com.aipos.aipospm.ui.viewmodels.PasskeyViewModel
import com.aipos.aipospm.ui.viewmodels.PasswordGeneratorViewModel
import com.aipos.aipospm.ui.viewmodels.PasswordViewModel

@Composable
fun NavGraph(
    navController: NavHostController,
    startDestination: String,
    authViewModel: AuthViewModel,
    passwordViewModel: PasswordViewModel,
    apiKeyViewModel: ApiKeyViewModel,
    categoryViewModel: CategoryViewModel,
    passkeyViewModel: PasskeyViewModel,
    generatorViewModel: PasswordGeneratorViewModel,
    canUseBiometric: Boolean,
    onLockVault: () -> Unit = {},
    onBiometricAuth: () -> Unit
) {
    val authState by authViewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(authState.isAuthenticated) {
        if (!authState.isAuthenticated && authState.isMasterPasswordSet) {
            val currentRoute = navController.currentBackStackEntry?.destination?.route
            if (currentRoute != Screen.Auth.route && currentRoute != Screen.Setup.route) {
                navController.navigate(Screen.Auth.route) {
                    popUpTo(0) { inclusive = true }
                }
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
        enterTransition = {
            slideIntoContainer(
                AnimatedContentTransitionScope.SlideDirection.Left,
                animationSpec = tween(350, easing = FastOutSlowInEasing)
            ) + fadeIn(animationSpec = tween(350))
        },
        exitTransition = {
            slideOutOfContainer(
                AnimatedContentTransitionScope.SlideDirection.Left,
                animationSpec = tween(350, easing = FastOutSlowInEasing)
            ) + fadeOut(animationSpec = tween(350))
        },
        popEnterTransition = {
            slideIntoContainer(
                AnimatedContentTransitionScope.SlideDirection.Right,
                animationSpec = tween(350, easing = FastOutSlowInEasing)
            ) + fadeIn(animationSpec = tween(350))
        },
        popExitTransition = {
            slideOutOfContainer(
                AnimatedContentTransitionScope.SlideDirection.Right,
                animationSpec = tween(350, easing = FastOutSlowInEasing)
            ) + fadeOut(animationSpec = tween(350))
        }
    ) {
        // Setup screen (first launch)
        composable(Screen.Setup.route) {
            SetupScreen(
                authViewModel = authViewModel,
                passwordViewModel = passwordViewModel,
                apiKeyViewModel = apiKeyViewModel,
                canUseBiometric = canUseBiometric,
                onSetupComplete = {
                    navController.navigate(Screen.Home.route) {
                        popUpTo(Screen.Setup.route) { inclusive = true }
                    }
                }
            )
        }

        // Auth/Lock screen
        composable(Screen.Auth.route) {
            AuthScreen(
                authViewModel = authViewModel,
                onAuthenticated = {
                    navController.navigate(Screen.Home.route) {
                        popUpTo(Screen.Auth.route) { inclusive = true }
                    }
                },
                onBiometricClick = onBiometricAuth
            )
        }

        // Home Dashboard (tab container)
        composable(Screen.Home.route) {
            HomeScreen(
                passwordViewModel = passwordViewModel,
                apiKeyViewModel = apiKeyViewModel,
                categoryViewModel = categoryViewModel,
                passkeyViewModel = passkeyViewModel,
                onLockVault = onLockVault,
                onNavigateToSettings = {
                    navController.navigate(Screen.Settings.route)
                },
                onNavigateToAddPassword = {
                    navController.navigate(Screen.AddEditPassword.createRoute())
                },
                onNavigateToAddApiKey = {
                    navController.navigate(Screen.AddEditApiKey.createRoute())
                },
                onNavigateToPasswordDetail = { id ->
                    navController.navigate(Screen.PasswordDetail.createRoute(id))
                },
                onNavigateToApiKeyDetail = { id ->
                    navController.navigate(Screen.ApiKeyDetail.createRoute(id))
                },
                onNavigateToPasswordGenerator = {
                    navController.navigate(Screen.PasswordGenerator.route)
                },
                onNavigateToPasskeys = {
                    navController.navigate(Screen.Passkeys.route)
                }
            )
        }

        // Password List
        composable(Screen.Passwords.route) {
            PasswordListScreen(
                passwordViewModel = passwordViewModel,
                categoryViewModel = categoryViewModel,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToAdd = {
                    navController.navigate(Screen.AddEditPassword.createRoute())
                },
                onNavigateToDetail = { id ->
                    navController.navigate(Screen.PasswordDetail.createRoute(id))
                }
            )
        }

        // API Key List
        composable(Screen.ApiKeys.route) {
            ApiKeyListScreen(
                apiKeyViewModel = apiKeyViewModel,
                categoryViewModel = categoryViewModel,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToAdd = {
                    navController.navigate(Screen.AddEditApiKey.createRoute())
                },
                onNavigateToDetail = { id ->
                    navController.navigate(Screen.ApiKeyDetail.createRoute(id))
                }
            )
        }

        // Add/Edit Password
        composable(
            route = Screen.AddEditPassword.route,
            arguments = listOf(
                navArgument("id") {
                    type = NavType.IntType
                    defaultValue = -1
                }
            )
        ) { backStackEntry ->
            val id = backStackEntry.arguments?.getInt("id") ?: -1
            val returnedPassword by generatorViewModel.pendingGeneratedPassword.collectAsStateWithLifecycle()

            AddEditPasswordScreen(
                passwordViewModel = passwordViewModel,
                categoryViewModel = categoryViewModel,
                generatorViewModel = generatorViewModel,
                passwordId = if (id > 0) id else null,
                initialGeneratedPassword = returnedPassword,
                onGeneratedPasswordConsumed = {
                    generatorViewModel.consumePendingGeneratedPassword()
                },
                onNavigateBack = { navController.popBackStack() },
                onNavigateToGenerator = {
                    navController.navigate(Screen.PasswordGenerator.route)
                }
            )
        }

        // Add/Edit API Key
        composable(
            route = Screen.AddEditApiKey.route,
            arguments = listOf(
                navArgument("id") {
                    type = NavType.IntType
                    defaultValue = -1
                }
            )
        ) { backStackEntry ->
            val id = backStackEntry.arguments?.getInt("id") ?: -1
            AddEditApiKeyScreen(
                apiKeyViewModel = apiKeyViewModel,
                categoryViewModel = categoryViewModel,
                apiKeyId = if (id > 0) id else null,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        // Password Detail
        composable(
            route = Screen.PasswordDetail.route,
            arguments = listOf(
                navArgument("id") { type = NavType.IntType }
            )
        ) { backStackEntry ->
            val id = backStackEntry.arguments?.getInt("id") ?: return@composable
            PasswordDetailScreen(
                passwordViewModel = passwordViewModel,
                passwordId = id,
                categoryViewModel = categoryViewModel,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToEdit = { editId ->
                    navController.navigate(Screen.AddEditPassword.createRoute(editId))
                }
            )
        }

        // API Key Detail
        composable(
            route = Screen.ApiKeyDetail.route,
            arguments = listOf(
                navArgument("id") { type = NavType.IntType }
            )
        ) { backStackEntry ->
            val id = backStackEntry.arguments?.getInt("id") ?: return@composable
            ApiKeyDetailScreen(
                apiKeyViewModel = apiKeyViewModel,
                apiKeyId = id,
                categoryViewModel = categoryViewModel,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToEdit = { editId ->
                    navController.navigate(Screen.AddEditApiKey.createRoute(editId))
                }
            )
        }

        // Password Generator
        composable(Screen.PasswordGenerator.route) {
            PasswordGeneratorScreen(
                generatorViewModel = generatorViewModel,
                onNavigateBack = { navController.popBackStack() },
                onUsePassword = { selectedPassword ->
                    generatorViewModel.selectGeneratedPassword(selectedPassword)
                    navController.popBackStack()
                }
            )
        }

        // Settings
        composable(Screen.Settings.route) {
            SettingsScreen(
                authViewModel = authViewModel,
                passwordViewModel = passwordViewModel,
                apiKeyViewModel = apiKeyViewModel,
                categoryViewModel = categoryViewModel,
                passkeyViewModel = passkeyViewModel,
                canUseBiometric = canUseBiometric,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToManageCategories = {
                    navController.navigate(Screen.CategoryManager.route)
                },
                onNavigateToTrash = {
                    navController.navigate(Screen.Trash.route)
                }
            )
        }

        // Category Manager
        composable(Screen.CategoryManager.route) {
            CategoryManagerScreen(
                categoryViewModel = categoryViewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        // Trash
        composable(Screen.Trash.route) {
            com.aipos.aipospm.ui.screens.TrashScreen(
                passwordViewModel = passwordViewModel,
                apiKeyViewModel = apiKeyViewModel,
                passkeyViewModel = passkeyViewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        // Passkeys
        composable(Screen.Passkeys.route) {
            PasskeysScreen(
                passkeyViewModel = passkeyViewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
}
