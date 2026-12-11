package bartku.promptly.mobile

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.core.os.LocaleListCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import bartku.promptly.mobile.data.settings.AppSettings
import bartku.promptly.mobile.ui.theme.LocalPromptlyDarkTheme
import bartku.promptly.mobile.ui.theme.PromptlyTheme
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val settingsRepository = (application as PromptlyApplication).container.settingsRepository

        setContent {
            val appSettings by settingsRepository.settings
                .collectAsStateWithLifecycle(initialValue = AppSettings())

            PromptlyTheme(themeMode = appSettings.themeMode) {
                SystemBarAppearanceEffect()

                PromptlyApp(
                    appSettings = appSettings,
                    languageTag = AppCompatDelegate.getApplicationLocales().toLanguageTags(),
                    onThemeModeChange = { mode ->
                        lifecycleScope.launch { settingsRepository.setThemeMode(mode) }
                    },
                    onDefaultEffortChange = { level ->
                        lifecycleScope.launch { settingsRepository.setDefaultEffort(level) }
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
