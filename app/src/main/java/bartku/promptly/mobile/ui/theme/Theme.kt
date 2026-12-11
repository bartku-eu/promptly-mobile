package bartku.promptly.mobile.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import bartku.promptly.mobile.data.settings.ThemeMode

val LocalPromptlyDarkTheme = staticCompositionLocalOf { false }

@Composable
fun PromptlyTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    CompositionLocalProvider(LocalPromptlyDarkTheme provides dark) {
        MaterialTheme(
            colorScheme = if (dark) PromptlyDarkColors else PromptlyLightColors,
            typography = PromptlyTypography,
            shapes = PromptlyShapes,
            content = content,
        )
    }
}
