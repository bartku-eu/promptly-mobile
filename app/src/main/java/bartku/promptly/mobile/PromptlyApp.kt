package bartku.promptly.mobile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import bartku.promptly.mobile.core.domain.EffortLevel
import bartku.promptly.mobile.data.settings.AppSettings
import bartku.promptly.mobile.data.settings.ThemeMode
import bartku.promptly.mobile.feature.chat.ChatRoute
import bartku.promptly.mobile.feature.settings.SettingsRoute

private object Routes {
    const val CHAT = "chat"
    const val SETTINGS = "settings"
}

@Composable
fun PromptlyApp(
    appSettings: AppSettings,
    languageTag: String,
    openConversationId: String? = null,
    onOpenConversationConsumed: () -> Unit = {},
    shortcutAction: AppShortcutAction? = null,
    onShortcutConsumed: () -> Unit = {},
    onThemeModeChange: (ThemeMode) -> Unit,
    onDefaultEffortChange: (EffortLevel) -> Unit,
    onDefaultWebSearchChange: (Boolean) -> Unit,
    onLanguageChange: (String) -> Unit,
) {
    val navController = rememberNavController()

    LaunchedEffect(openConversationId) {
        if (openConversationId != null) {
            navController.navigate(Routes.CHAT) {
                popUpTo(Routes.CHAT) { inclusive = false }
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(shortcutAction) {
        when (shortcutAction) {
            AppShortcutAction.SETTINGS -> {
                navController.navigate(Routes.SETTINGS) {
                    launchSingleTop = true
                }
                onShortcutConsumed()
            }
            AppShortcutAction.NEW_CHAT,
            AppShortcutAction.NEW_GRAPHICS,
            AppShortcutAction.ATTACH_FILE,
            -> navController.navigate(Routes.CHAT) {
                popUpTo(Routes.CHAT) { inclusive = false }
                launchSingleTop = true
            }
            null -> Unit
        }
    }

    NavHost(
        navController = navController,
        startDestination = Routes.CHAT,
    ) {
        composable(Routes.CHAT) {
            ChatRoute(
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                openConversationId = openConversationId,
                onOpenConversationConsumed = onOpenConversationConsumed,
                shortcutAction = shortcutAction?.takeIf {
                    it != AppShortcutAction.SETTINGS
                },
                onShortcutConsumed = onShortcutConsumed,
            )
        }
        composable(Routes.SETTINGS) {
            SettingsRoute(
                themeMode = appSettings.themeMode,
                defaultEffort = appSettings.defaultEffort,
                defaultWebSearch = appSettings.defaultWebSearchEnabled,
                languageTag = languageTag,
                onThemeModeChange = onThemeModeChange,
                onDefaultEffortChange = onDefaultEffortChange,
                onDefaultWebSearchChange = onDefaultWebSearchChange,
                onLanguageChange = onLanguageChange,
                onBack = { navController.popBackStack() },
            )
        }
    }
}
