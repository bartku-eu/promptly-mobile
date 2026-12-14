package bartku.promptly.mobile

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.core.os.LocaleListCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import bartku.promptly.mobile.application.notification.ResponseNotifier
import bartku.promptly.mobile.data.settings.AppSettings
import bartku.promptly.mobile.ui.theme.LocalPromptlyDarkTheme
import bartku.promptly.mobile.ui.theme.PromptlyTheme
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private val pendingConversationId = mutableStateOf<String?>(null)
    private val pendingShortcut = mutableStateOf<AppShortcutAction?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        handleIntent(intent)

        val settingsRepository = (application as PromptlyApplication).container.settingsRepository

        setContent {
            val appSettings by settingsRepository.settings
                .collectAsStateWithLifecycle(initialValue = AppSettings())

            PromptlyTheme(themeMode = appSettings.themeMode) {
                SystemBarAppearanceEffect()

                PromptlyApp(
                    appSettings = appSettings,
                    languageTag = AppCompatDelegate.getApplicationLocales().toLanguageTags(),
                    openConversationId = pendingConversationId.value,
                    onOpenConversationConsumed = { pendingConversationId.value = null },
                    shortcutAction = pendingShortcut.value,
                    onShortcutConsumed = { pendingShortcut.value = null },
                    onThemeModeChange = { mode ->
                        lifecycleScope.launch { settingsRepository.setThemeMode(mode) }
                    },
                    onDefaultEffortChange = { level ->
                        lifecycleScope.launch { settingsRepository.setDefaultEffort(level) }
                    },
                    onDefaultWebSearchChange = { enabled ->
                        lifecycleScope.launch {
                            settingsRepository.setDefaultWebSearchEnabled(enabled)
                        }
                    },
                    onLanguageChange = { tag ->
                        val locales = if (tag.isBlank()) {
                            LocaleListCompat.getEmptyLocaleList()
                        } else {
                            LocaleListCompat.forLanguageTags(tag)
                        }
                        AppCompatDelegate.setApplicationLocales(locales)
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        AppShortcutAction.fromUri(intent?.data)?.let { action ->
            pendingConversationId.value = null
            pendingShortcut.value = action
            return
        }
        intent?.getStringExtra(ResponseNotifier.EXTRA_CONVERSATION_ID)?.let {
            pendingShortcut.value = null
            pendingConversationId.value = it
        }
    }

    @Composable
    private fun SystemBarAppearanceEffect() {
        val dark = LocalPromptlyDarkTheme.current

        SideEffect {
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
}
