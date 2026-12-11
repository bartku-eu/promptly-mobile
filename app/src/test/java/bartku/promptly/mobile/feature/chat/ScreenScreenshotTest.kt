package bartku.promptly.mobile.feature.chat

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import bartku.promptly.mobile.R
import bartku.promptly.mobile.data.settings.EffortLevel
import bartku.promptly.mobile.data.settings.ThemeMode
import bartku.promptly.mobile.feature.settings.SettingsScreen
import bartku.promptly.mobile.feature.settings.SettingsUiState
import bartku.promptly.mobile.ui.theme.PromptlyTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun sampleHistory(): List<String> = listOf(
        R.string.history_1,
        R.string.history_2,
        R.string.history_3,
        R.string.history_4,
        R.string.history_5,
    ).map(context::getString)

    private fun conversationState(): ChatUiState = ChatUiState(
        history = sampleHistory(),
        selectedHistoryIndex = 0,
        messages = listOf(
            UiMessage(
                id = 1,
                role = ChatRole.USER,
                text = context.getString(R.string.sample_user_1),
            ),
            UiMessage(
                id = 2,
                role = ChatRole.ASSISTANT,
                text = context.getString(R.string.sample_assistant_1),
            ),
            UiMessage(
                id = 3,
                role = ChatRole.USER,
                text = context.getString(R.string.sample_user_2),
            ),
            UiMessage(
                id = 4,
                role = ChatRole.ASSISTANT,
                text = context.getString(R.string.sample_assistant_2),
            ),
        ),
        effort = EffortLevel.MEDIUM,
    )

    private fun capture(
        name: String,
        themeMode: ThemeMode,
        content: @Composable () -> Unit,
    ) {
        composeRule.setContent {
            PromptlyTheme(themeMode = themeMode) {
                content()
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/screenshots/$name.png")
    }

    @Test
    fun emptyChatLight() {
        capture("chat-empty-light", ThemeMode.LIGHT) {
            ChatScreen(
                state = ChatUiState(history = sampleHistory()),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun emptyChatDark() {
        capture("chat-empty-dark", ThemeMode.DARK) {
            ChatScreen(
                state = ChatUiState(history = sampleHistory()),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun conversationLight() {
        capture("chat-conversation-light", ThemeMode.LIGHT) {
            ChatScreen(
                state = conversationState(),
                onDraftChange = {},
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun conversationDark() {
        capture("chat-conversation-dark", ThemeMode.DARK) {
            ChatScreen(
                state = conversationState(),
                onDraftChange = {},
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun drawerLight() {
        capture("chat-drawer-light", ThemeMode.LIGHT) {
            ChatScreen(
                state = conversationState(),
                drawerInitiallyOpen = true,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun drawerDark() {
        capture("chat-drawer-dark", ThemeMode.DARK) {
            ChatScreen(
                state = conversationState(),
                drawerInitiallyOpen = true,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    @Config(qualifiers = "pl-rPL-w411dp-h891dp-xxhdpi")
    fun emptyChatPolishDark() {
        capture("chat-empty-pl-dark", ThemeMode.DARK) {
            ChatScreen(
                state = ChatUiState(history = sampleHistory()),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    @Config(qualifiers = "pl-rPL-w360dp-h800dp-xxhdpi")
    fun emptyChatCompactPolishDark() {
        capture("chat-empty-compact-pl-dark", ThemeMode.DARK) {
            ChatScreen(
                state = ChatUiState(history = sampleHistory()),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h1700dp-xxhdpi")
    fun settingsAboutDark() {
        capture("settings-about-dark", ThemeMode.DARK) {
            SettingsScreen(
                state = SettingsUiState(
                    themeMode = ThemeMode.DARK,
                    defaultEffort = EffortLevel.MEDIUM,
                    languageTag = "pl",
                    phase = "Pre-Alpha",
                    buildId = "261211002",
                    versionName = "Pre-Alpha-261211002",
                ),
            )
        }
    }

    @Test
    fun settingsLight() {
        capture("settings-light", ThemeMode.LIGHT) {
            SettingsScreen(
                state = SettingsUiState(
                    themeMode = ThemeMode.LIGHT,
                    defaultEffort = EffortLevel.MEDIUM,
                    languageTag = "en",
                    phase = "Pre-Alpha",
                    buildId = "261211001",
                    versionName = "Pre-Alpha-261211001",
                ),
            )
        }
    }

    @Test
    fun settingsDark() {
        capture("settings-dark", ThemeMode.DARK) {
            SettingsScreen(
                state = SettingsUiState(
                    themeMode = ThemeMode.DARK,
                    defaultEffort = EffortLevel.MEDIUM,
                    languageTag = "pl",
                    phase = "Pre-Alpha",
                    buildId = "261211001",
                    versionName = "Pre-Alpha-261211001",
                ),
            )
        }
    }
}
