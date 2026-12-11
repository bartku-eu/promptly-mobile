package bartku.promptly.mobile

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import bartku.promptly.mobile.data.settings.AppSettings
import bartku.promptly.mobile.data.settings.EffortLevel
import bartku.promptly.mobile.data.settings.ThemeMode
import bartku.promptly.mobile.feature.chat.ChatRoute
import bartku.promptly.mobile.feature.settings.SettingsScreen
import bartku.promptly.mobile.feature.settings.SettingsUiState

private object Routes {
    const val CHAT = "chat"
    const val SETTINGS = "settings"
}

@Composable
fun PromptlyApp(
    appSettings: AppSettings,
    languageTag: String,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDefaultEffortChange: (EffortLevel) -> Unit,
    onLanguageChange: (String) -> Unit,
) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = Routes.CHAT,
    ) {
        composable(Routes.CHAT) {
            ChatRoute(
                defaultEffort = appSettings.defaultEffort,
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                state = SettingsUiState(
                    themeMode = appSettings.themeMode,
                    defaultEffort = appSettings.defaultEffort,
                    languageTag = languageTag,
                    phase = BuildConfig.PHASE,
                    buildId = BuildConfig.BUILD_ID,
                    versionName = BuildConfig.VERSION_NAME,
                ),
                onBack = { navController.popBackStack() },
                onThemeModeChange = onThemeModeChange,
                onDefaultEffortChange = onDefaultEffortChange,
                onLanguageChange = onLanguageChange,
            )
        }
    }
}
