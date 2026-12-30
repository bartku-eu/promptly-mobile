package bartku.promptly.mobile.feature.chat

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import java.io.ByteArrayOutputStream
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import bartku.promptly.mobile.BuildConfig
import bartku.promptly.mobile.AppShortcutAction
import bartku.promptly.mobile.R
import bartku.promptly.mobile.application.attachment.AttachmentKind
import bartku.promptly.mobile.core.domain.AccountStatus
import bartku.promptly.mobile.data.conversation.ConversationKind
import bartku.promptly.mobile.data.conversation.ConversationSummary
import bartku.promptly.mobile.core.domain.AuthMethod
import bartku.promptly.mobile.core.domain.EffortLevel
import bartku.promptly.mobile.core.domain.ImageModelInfo
import bartku.promptly.mobile.data.settings.AiResponseStyle
import bartku.promptly.mobile.data.settings.ComposerMode
import bartku.promptly.mobile.data.settings.DraftRecord
import bartku.promptly.mobile.data.settings.EditorToolbarLayout
import bartku.promptly.mobile.data.settings.ModelSelection
import bartku.promptly.mobile.data.settings.NotificationContentMode
import bartku.promptly.mobile.data.settings.ThemeMode
import bartku.promptly.mobile.data.workspace.WorkspaceDocument
import bartku.promptly.mobile.feature.settings.AccountUi
import bartku.promptly.mobile.feature.settings.ModelSummaryUi
import bartku.promptly.mobile.feature.settings.ProviderChoiceUi
import bartku.promptly.mobile.feature.settings.SettingsScreen
import bartku.promptly.mobile.feature.settings.SettingsUiState
import bartku.promptly.mobile.feature.workspace.WorkspaceScreen
import bartku.promptly.mobile.feature.workspace.WorkspaceUiState
import bartku.promptly.mobile.ui.theme.PromptlyTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    private fun samplePng(): ByteArray {
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(57, 136, 245))
        val output = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        bitmap.recycle()
        return output.toByteArray()
    }

    private fun sampleImage(
        width: Int,
        height: Int,
        color: Int,
    ): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(color)
        val output = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        bitmap.recycle()
        return output.toByteArray()
    }

    private fun imageAttachment(
        id: String,
        width: Int,
        height: Int,
        color: Int,
    ): UiAttachment = UiAttachment(
        id = id,
        kind = AttachmentKind.IMAGE,
        displayName = "$id.png",
        mimeType = "image/png",
        sizeBytes = 512,
        imageBytes = sampleImage(width, height, color),
    )

    private fun sampleAttachments(): List<UiAttachment> = listOf(
        UiAttachment(
            id = "1",
            kind = AttachmentKind.IMAGE,
            displayName = "screen.png",
            mimeType = "image/png",
            sizeBytes = 512,
            imageBytes = samplePng(),
        ),
        UiAttachment(
            id = "2",
            kind = AttachmentKind.DOCUMENT,
            displayName = "notes.md",
            mimeType = "text/markdown",
            sizeBytes = 128,
            text = "# Notes",
        ),
    )

    private fun sampleHistory(): List<ConversationSummary> = listOf(
        ConversationSummary(
            "history-1",
            context.getString(R.string.history_1),
            1L,
            kind = ConversationKind.CHAT,
        ),
        ConversationSummary(
            "history-2",
            context.getString(R.string.history_2),
            2L,
            kind = ConversationKind.IMAGE,
        ),
        ConversationSummary(
            "history-3",
            context.getString(R.string.history_3),
            3L,
            kind = ConversationKind.MIXED,
        ),
        ConversationSummary(
            "history-4",
            context.getString(R.string.history_4),
            4L,
            kind = ConversationKind.CHAT,
        ),
        ConversationSummary(
            "history-5",
            context.getString(R.string.history_5),
            5L,
            kind = ConversationKind.CHAT,
        ),
    )

    private fun sampleDrafts(): List<DraftRecord> = listOf(
        DraftRecord(
            id = "draft-1",
            chatText = "Plan wakacji nad morzem",
            mode = ComposerMode.CHAT.storageKey,
            updatedAt = 5_000L,
        ),
        DraftRecord(
            id = "draft-2",
            imageText = "Plakat na koncert",
            mode = ComposerMode.IMAGE.storageKey,
            updatedAt = 4_000L,
        ),
    )

    private fun conversationState(): ChatUiState = ChatUiState(
        history = sampleHistory(),
        selectedConversationId = "history-1",
        messages = listOf(
            UiMessage(
                id = "1",
                role = ChatRole.USER,
                text = context.getString(R.string.sample_user_1),
            ),
            UiMessage(
                id = "2",
                role = ChatRole.ASSISTANT,
                text = context.getString(R.string.sample_assistant_1),
            ),
            UiMessage(
                id = "3",
                role = ChatRole.USER,
                text = context.getString(R.string.sample_user_2),
            ),
            UiMessage(
                id = "4",
                role = ChatRole.ASSISTANT,
                text = context.getString(R.string.sample_assistant_2),
            ),
        ),
        effort = EffortLevel.MEDIUM,
        isReady = true,
    )

    private fun imageConversationState(): ChatUiState = ChatUiState(
        history = sampleHistory(),
        selectedConversationId = "history-2",
        messages = listOf(
            UiMessage(
                id = "1",
                role = ChatRole.USER,
                text = "A red bicycle at sunset",
            ),
            UiMessage(
                id = "2",
                role = ChatRole.ASSISTANT,
                attachments = listOf(
                    UiAttachment(
                        id = "image-1",
                        kind = AttachmentKind.IMAGE,
                        displayName = "generated-1.png",
                        mimeType = "image/png",
                        sizeBytes = 512,
                        imageBytes = samplePng(),
                    ),
                ),
            ),
        ),
        effort = EffortLevel.MEDIUM,
        isReady = true,
    )

    private val richCode = """
fun greet(name: String): String {
    val message = "Hello, " + name // greeting
    return message
}
""".trimIndent()

    private fun richMarkdown(): String = """
# Rich rendering

This is **bold**, *italic*, ~~struck~~ and `inline code`.

## Checklist

- First item
- Second item with a [link](https://example.com)
  1. Nested step
  2. Another step

> A quote with **emphasis**.

| Element | Status |
| --- | --- |
| Parser | ready |
| Tests | 123 |

```kotlin
$richCode
```
""".trimIndent()

    private fun richState(): ChatUiState = ChatUiState(
        history = sampleHistory(),
        messages = listOf(
            UiMessage(
                id = "1",
                role = ChatRole.USER,
                text = "Show me rich rendering.",
            ),
            UiMessage(
                id = "2",
                role = ChatRole.ASSISTANT,
                text = richMarkdown(),
            ),
        ),
        effort = EffortLevel.MEDIUM,
    )

    private fun modelChoices(): List<ModelChoice> = listOf(
        ModelChoice(
            providerId = "mock",
            modelId = "mock-fast",
            accountId = "account-1",
            displayName = "Mock Fast",
            providerName = "Development mock",
            accountLabel = "Work",
        ),
        ModelChoice(
            providerId = "mock",
            modelId = "mock-vision",
            accountId = "account-1",
            displayName = "Mock Vision",
            providerName = "Development mock",
            accountLabel = "Work",
        ),
        ModelChoice(
            providerId = "openrouter",
            modelId = "openai/gpt-test",
            accountId = "account-2",
            displayName = "GPT Test",
            providerName = "OpenRouter",
            accountLabel = "Personal",
        ),
        ModelChoice(
            providerId = "openai",
            modelId = "gpt-6.2-astra",
            accountId = "account-3",
            displayName = "gpt-6.2-astra",
            providerName = "OpenAI",
            accountLabel = "Research",
        ),
        ModelChoice(
            providerId = "anthropic",
            modelId = "claude-opus-5-5",
            accountId = "account-4",
            displayName = "Claude Opus 5.5",
            providerName = "Anthropic",
            accountLabel = "Claude",
        ),
        ModelChoice(
            providerId = "gemini",
            modelId = "gemini-3.8-flash",
            accountId = "account-6",
            displayName = "Gemini 3.8 Flash",
            providerName = "Google Gemini",
            accountLabel = "Gemini",
        ),
        ModelChoice(
            providerId = "opencode",
            modelId = "paid-chat",
            accountId = "account-5",
            displayName = "Paid Chat",
            providerName = "OpenCode",
            accountLabel = "OpenCode",
        ),
    )

    private fun imageChoices(): List<ModelChoice> = listOf(
        ModelChoice(
            providerId = "openai",
            modelId = "gpt-image-2.5-flare",
            accountId = "account-3",
            displayName = "GPT Image 2.5 Flare",
            providerName = "OpenAI",
            accountLabel = "Research",
            imageModel = ImageModelInfo(
                providerId = "openai",
                modelId = "gpt-image-2.5-flare",
                displayName = "GPT Image 2.5 Flare",
                supportsReferenceImages = true,
                aspectRatios = listOf("1:1", "3:2", "2:3", "16:9", "9:16"),
                resolutions = listOf(
                    "1024x1024",
                    "1536x1024",
                    "1024x1536",
                    "1536x864",
                    "864x1536",
                    "2048x2048",
                    "2048x1152",
                    "1152x2048",
                    "3072x2048",
                    "2048x3072",
                    "3840x2160",
                    "2160x3840",
                ),
                qualities = listOf("low", "medium", "high", "xhigh", "max"),
                maxImages = 4,
                costs = mapOf(
                    "low" to 0.0059,
                    "medium" to 0.0132,
                    "high" to 0.0527,
                    "xhigh" to 0.0937,
                    "max" to 0.2107,
                ),
                sizeMultipliers = mapOf(
                    "1024x1024" to 1.0,
                    "1536x1024" to 0.78,
                    "1024x1536" to 0.78,
                    "1536x864" to 0.60,
                    "864x1536" to 0.60,
                    "2048x2048" to 2.04,
                    "2048x1152" to 1.22,
                    "1152x2048" to 1.22,
                    "3072x2048" to 4.7,
                    "2048x3072" to 4.7,
                    "3840x2160" to 2.0,
                    "2160x3840" to 2.0,
                ),
            ),
        ),
        ModelChoice(
            providerId = "gemini",
            modelId = "gemini-nano-banana-2.1",
            accountId = "account-6",
            displayName = "Nano Banana 2.1",
            providerName = "Google Gemini",
            accountLabel = "Gemini",
            imageModel = ImageModelInfo(
                providerId = "gemini",
                modelId = "gemini-nano-banana-2.1",
                displayName = "Nano Banana 2.1",
                supportsReferenceImages = true,
                aspectRatios = listOf("1:1", "16:9", "9:16"),
                resolutions = listOf("1K", "2K", "4K"),
                costs = mapOf("1K" to 0.0336, "2K" to 0.0504, "4K" to 0.113),
            ),
        ),
    )

    private fun settingsState(
        themeMode: ThemeMode,
        languageTag: String = "en",
        connected: Boolean = false,
    ): SettingsUiState = SettingsUiState(
        themeMode = themeMode,
        defaultEffort = EffortLevel.MEDIUM,
        languageTag = languageTag,
        phase = BuildConfig.PHASE,
        buildId = BuildConfig.BUILD_ID,
        versionName = BuildConfig.VERSION_NAME,
        providers = listOf(
            ProviderChoiceUi(
                id = "openrouter",
                displayName = "OpenRouter",
                description = "Access many model providers with an OpenRouter API key.",
                isDevelopmentOnly = false,
            ),
            ProviderChoiceUi(
                id = "openai",
                displayName = "OpenAI",
                description = "Use an OpenAI API key with the Chat Completions API.",
                isDevelopmentOnly = false,
            ),
            ProviderChoiceUi(
                id = "anthropic",
                displayName = "Anthropic",
                description = "Use an Anthropic API key with the Messages API.",
                isDevelopmentOnly = false,
            ),
            ProviderChoiceUi(
                id = "gemini",
                displayName = "Google Gemini",
                description = "Use a Gemini API key from Google AI Studio.",
                isDevelopmentOnly = false,
            ),
            ProviderChoiceUi(
                id = "opencode",
                displayName = "OpenCode",
                description = "Use an OpenCode Console API key.",
                isDevelopmentOnly = false,
            ),
            ProviderChoiceUi(
                id = "mock",
                displayName = "Development mock",
                description = "Development-only provider for testing accounts and capabilities.",
                isDevelopmentOnly = true,
            ),
        ),
        accounts = if (connected) {
            listOf(
                AccountUi(
                    id = "account-1",
                    label = "Work",
                    providerName = "Development mock",
                    status = AccountStatus.CONNECTED,
                    authMethod = AuthMethod.API_KEY,
                ),
                AccountUi(
                    id = "account-2",
                    label = "Personal",
                    providerName = "OpenRouter",
                    status = AccountStatus.CONNECTED,
                    authMethod = AuthMethod.API_KEY,
                ),
                AccountUi(
                    id = "account-3",
                    label = "Research",
                    providerName = "OpenAI",
                    status = AccountStatus.CONNECTED,
                    authMethod = AuthMethod.API_KEY,
                ),
                AccountUi(
                    id = "account-4",
                    label = "Claude",
                    providerName = "Anthropic",
                    status = AccountStatus.CONNECTED,
                    authMethod = AuthMethod.API_KEY,
                ),
                AccountUi(
                    id = "account-6",
                    label = "Gemini",
                    providerName = "Google Gemini",
                    status = AccountStatus.CONNECTED,
                    authMethod = AuthMethod.API_KEY,
                ),
                AccountUi(
                    id = "account-5",
                    label = "OpenCode",
                    providerName = "OpenCode",
                    status = AccountStatus.CONNECTED,
                    authMethod = AuthMethod.API_KEY,
                ),
            )
        } else {
            emptyList()
        },
        models = if (connected) {
            listOf(
                ModelSummaryUi("Development mock", "Mock Fast", "mock-fast"),
                ModelSummaryUi("OpenRouter", "GPT Test", "openai/gpt-test"),
                ModelSummaryUi("OpenAI", "gpt-6.2-astra", "gpt-6.2-astra"),
                ModelSummaryUi("Anthropic", "Claude Opus 5.5", "claude-opus-5-5"),
                ModelSummaryUi("Google Gemini", "Gemini 3.8 Flash", "gemini-3.8-flash"),
                ModelSummaryUi("OpenCode", "Paid Chat", "paid-chat"),
            )
        } else {
            emptyList()
        },
        activeModelLabel = if (connected) {
            "Gemini 3.8 Flash"
        } else {
            context.getString(R.string.no_model_selected)
        },
        notificationsEnabled = true,
        notificationPermissionGranted = true,
        notificationContentMode = NotificationContentMode.PREVIEW,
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

    private fun clickEditorFabAction(tag: String) {
        composeRule.onNodeWithTag("markdown_editor_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(tag).performClick()
        composeRule.waitForIdle()
    }

    private fun responseStyleState(style: AiResponseStyle): ChatUiState = ChatUiState(
        history = sampleHistory(),
        modelLabel = "Gemini 4 Hydrogen",
        isReady = true,
        responseStyle = style,
        messages = listOf(
            UiMessage(
                id = "style-1",
                role = ChatRole.USER,
                text = "A jak to zrobić inaczej? Czy nie da się jakoś łatwiej?",
            ),
            UiMessage(
                id = "style-2",
                role = ChatRole.ASSISTANT,
                text = "Jeśli nie chcesz ręcznie szukać ścieżek w Edytorze rejestru, są trzy znacznie łatwiejsze sposoby:\n\n" +
                    "**Sposób 1: Jedna komenda w PowerShell**\n\n" +
                    "Zamiast klikać po rejestrze, możesz użyć krótkiego polecenia, które automatycznie przeniesie autostart.\n\n" +
                    "1. Zaloguj się na swoje główne konto Microsoft.\n" +
                    "2. Kliknij prawym przyciskiem myszy ikonę Start i wybierz Terminal.",
            ),
        ),
    )

    @Test
    fun chatResponseStyleClassicLight() {
        capture("chat-response-style-classic-light", ThemeMode.LIGHT) {
            ChatScreen(state = responseStyleState(AiResponseStyle.CLASSIC), modifier = Modifier.fillMaxSize())
        }
    }

    @Test
    fun chatResponseStyleExpandedLight() {
        capture("chat-response-style-expanded-light", ThemeMode.LIGHT) {
            ChatScreen(state = responseStyleState(AiResponseStyle.EXPANDED), modifier = Modifier.fillMaxSize())
        }
    }

    @Test
    fun chatResponseStyleExpandedDark() {
        capture("chat-response-style-expanded-dark", ThemeMode.DARK) {
            ChatScreen(state = responseStyleState(AiResponseStyle.EXPANDED), modifier = Modifier.fillMaxSize())
        }
    }

    @Test
    @Config(qualifiers = "pl-rPL-w411dp-h891dp-xxhdpi")
    fun chatResponseStyleExpandedPolishDark() {
        capture("chat-response-style-expanded-pl-dark", ThemeMode.DARK) {
            ChatScreen(state = responseStyleState(AiResponseStyle.EXPANDED), modifier = Modifier.fillMaxSize())
        }
    }

    @Test
    fun chatResponseStylePlainLight() {
        capture("chat-response-style-plain-light", ThemeMode.LIGHT) {
            ChatScreen(state = responseStyleState(AiResponseStyle.PLAIN), modifier = Modifier.fillMaxSize())
        }
    }

    @Test
    fun chatResponseStylePlainDark() {
        capture("chat-response-style-plain-dark", ThemeMode.DARK) {
            ChatScreen(state = responseStyleState(AiResponseStyle.PLAIN), modifier = Modifier.fillMaxSize())
        }
    }

    @Test
    @Config(qualifiers = "pl-rPL-w411dp-h891dp-xxhdpi")
    fun chatResponseStylePlainPolishDark() {
        capture("chat-response-style-plain-pl-dark", ThemeMode.DARK) {
            ChatScreen(state = responseStyleState(AiResponseStyle.PLAIN), modifier = Modifier.fillMaxSize())
        }
    }

    @Test
    fun responseStylesKeepUserBubbleClassicAndCenterAssistantMargins() {
        var style by mutableStateOf(AiResponseStyle.CLASSIC)
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = responseStyleState(style),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        val rootWidth = composeRule.onRoot().fetchSemanticsNode().boundsInRoot.width
        val classicUser = composeRule.onNodeWithTag("message_bubble_style-1")
            .fetchSemanticsNode().boundsInRoot

        style = AiResponseStyle.EXPANDED
        composeRule.waitForIdle()
        val expandedUser = composeRule.onNodeWithTag("message_bubble_style-1")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(kotlin.math.abs(expandedUser.left - classicUser.left) <= 0.5f)
        assertTrue(kotlin.math.abs(expandedUser.right - classicUser.right) <= 0.5f)
        assertTrue(kotlin.math.abs(expandedUser.top - classicUser.top) <= 0.5f)
        assertTrue(kotlin.math.abs(expandedUser.bottom - classicUser.bottom) <= 0.5f)
        val expandedAssistant = composeRule.onNodeWithTag("message_bubble_style-2")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            kotlin.math.abs(
                expandedAssistant.left - (rootWidth - expandedAssistant.right),
            ) <= 1.5f,
        )

        style = AiResponseStyle.PLAIN
        composeRule.waitForIdle()
        val plainUser = composeRule.onNodeWithTag("message_bubble_style-1")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(kotlin.math.abs(plainUser.left - classicUser.left) <= 0.5f)
        assertTrue(kotlin.math.abs(plainUser.right - classicUser.right) <= 0.5f)
        val plainAssistant = composeRule.onNodeWithTag("message_bubble_style-2")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            kotlin.math.abs(plainAssistant.left - (rootWidth - plainAssistant.right)) <= 1.5f,
        )
    }

    @Test
    fun plainResponseStyleKeepsMessageMenu() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = responseStyleState(AiResponseStyle.PLAIN),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("message_bubble_style-2").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("message_menu_copy").assertExists()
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
    fun composerFocusExpandsAndKeepsFocus() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = ChatUiState(history = sampleHistory()),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("composer_input").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("composer_input").assertIsFocused()
    }

    @Test
    fun tapOutsideCollapsesComposer() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = ChatUiState(history = sampleHistory()),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("composer_input").performClick()
        composeRule.onNodeWithTag("composer_input").assertIsFocused()
        composeRule.onNodeWithTag("chat_content").performTouchInput { click() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("composer_input").assertIsNotFocused()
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
    fun composerExpandedLight() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = ChatUiState(
                        history = sampleHistory(),
                        draft = "Napisz wiadomość...",
                    ),
                    initiallyExpandedComposer = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/screenshots/composer-expanded-light.png")
    }

    @Test
    fun composerExpandedDark() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.DARK) {
                ChatScreen(
                    state = ChatUiState(
                        history = sampleHistory(),
                        draft = "Napisz wiadomość...",
                    ),
                    initiallyExpandedComposer = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/screenshots/composer-expanded-dark.png")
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
    fun errorStateDark() {
        capture("chat-error-dark", ThemeMode.DARK) {
            ChatScreen(
                state = ChatUiState(
                    history = sampleHistory(),
                    modelLabel = "Mock Fast",
                    modelProviderLabel = "Development mock",
                    messages = listOf(
                        UiMessage(
                            id = "1",
                            role = ChatRole.USER,
                            text = context.getString(R.string.sample_user_1),
                        ),
                        UiMessage(
                            id = "2",
                            role = ChatRole.ASSISTANT,
                            errorText = context.getString(R.string.error_auth_invalid),
                        ),
                    ),
                ),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun retryableErrorDark() {
        capture("chat-retry-dark", ThemeMode.DARK) {
            ChatScreen(
                state = ChatUiState(
                    history = sampleHistory(),
                    modelLabel = "Mock Fast",
                    modelProviderLabel = "Development mock",
                    messages = listOf(
                        UiMessage(
                            id = "1",
                            role = ChatRole.USER,
                            text = context.getString(R.string.sample_user_1),
                        ),
                        UiMessage(
                            id = "2",
                            role = ChatRole.ASSISTANT,
                            text = "Partial response",
                            errorText = context.getString(R.string.error_stream_interrupted),
                            canRetry = true,
                        ),
                    ),
                ),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun unavailableEffortDark() {
        capture("chat-effort-unavailable-dark", ThemeMode.DARK) {
            ChatScreen(
                state = ChatUiState(
                    history = sampleHistory(),
                    modelLabel = "Mock Vision",
                    modelProviderLabel = "Development mock",
                    effort = EffortLevel.HIGH,
                    effortSupported = false,
                    modelChoices = modelChoices(),
                ),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun openRouterModelSelectedDark() {
        capture("chat-openrouter-dark", ThemeMode.DARK) {
            ChatScreen(
                state = ChatUiState(
                    history = sampleHistory(),
                    modelLabel = "GPT Test",
                    modelProviderLabel = "OpenRouter",
                    effort = EffortLevel.HIGH,
                    supportedEfforts = setOf(
                        EffortLevel.LOW,
                        EffortLevel.MEDIUM,
                        EffortLevel.HIGH,
                    ),
                    modelChoices = modelChoices(),
                    activeSelection = ModelSelection(
                        providerId = "openrouter",
                        modelId = "openai/gpt-test",
                        accountId = "account-2",
                    ),
                ),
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
    fun drawerGeneratingDark() {
        capture("chat-drawer-generating-dark", ThemeMode.DARK) {
            ChatScreen(
                state = conversationState().copy(
                    generatingConversationIds = setOf("history-2", "history-3"),
                ),
                drawerInitiallyOpen = true,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun drawerPinnedLight() {
        capture("chat-drawer-pinned-light", ThemeMode.LIGHT) {
            ChatScreen(
                state = conversationState().copy(history = pinnedHistory()),
                drawerInitiallyOpen = true,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun drawerPinnedDark() {
        capture("chat-drawer-pinned-dark", ThemeMode.DARK) {
            ChatScreen(
                state = conversationState().copy(history = pinnedHistory()),
                drawerInitiallyOpen = true,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    @Config(qualifiers = "pl-rPL-w411dp-h891dp-xxhdpi")
    fun drawerPinnedPolishDark() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.DARK) {
                ChatScreen(
                    state = conversationState().copy(history = pinnedHistory()),
                    drawerInitiallyOpen = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            "build/screenshots/chat-drawer-pinned-pl-dark.png",
        )
    }

    @Test
    fun drawerPinnedFilterActiveLight() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = conversationState().copy(history = pinnedHistory()),
                    drawerInitiallyOpen = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_pinned_filter").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            "build/screenshots/chat-drawer-pinned-active-light.png",
        )
    }

    @Test
    @Config(qualifiers = "pl-rPL-w411dp-h891dp-xxhdpi")
    fun drawerPinnedFilterActivePolishDark() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.DARK) {
                ChatScreen(
                    state = conversationState().copy(history = pinnedHistory()),
                    drawerInitiallyOpen = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_pinned_filter").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            "build/screenshots/chat-drawer-pinned-active-pl-dark.png",
        )
    }

    private fun pinnedHistory(): List<ConversationSummary> {
        val history = sampleHistory()
        return listOf(history[1].copy(pinned = true)) + history.filterIndexed { index, _ ->
            index != 1
        }
    }

    @Test
    fun drawerSearchCallsCallbackAndClears() {
        var query = ""
        var lastState by mutableStateOf(conversationState())
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = lastState,
                    drawerInitiallyOpen = true,
                    onHistorySearchQueryChange = {
                        query = it
                        lastState = lastState.copy(historySearchQuery = it)
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_search_field").assertDoesNotExist()
        composeRule.onNodeWithTag("history_search_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_search_field").performTextInput("zurek")
        composeRule.waitForIdle()
        assertEquals("zurek", query)
        composeRule.onNodeWithTag("history_search_clear").performClick()
        composeRule.waitForIdle()
        assertEquals("", query)
        composeRule.onNodeWithTag("history_search_field").performTextInput("nie ma")
        composeRule.waitForIdle()
        composeRule
            .onNodeWithText(context.getString(R.string.history_no_results))
            .assertExists()
    }

    @Test
    fun drawerHidesPinFilterWhenNothingIsPinned() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = conversationState(),
                    drawerInitiallyOpen = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_pinned_filter").assertDoesNotExist()
        composeRule.onNodeWithTag("history_filter_all").assertDoesNotExist()
        composeRule.onNodeWithTag("history_filter_pinned").assertDoesNotExist()
    }

    @Test
    fun drawerWorkspaceRowCallsCallback() {
        var opened = false
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = conversationState(),
                    drawerInitiallyOpen = true,
                    onOpenWorkspace = { opened = true },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_workspace").performClick()
        composeRule.waitForIdle()
        assertTrue(opened)
    }

    @Test
    fun drawerShowsDraftsAndSelectsAndDeletesThem() {
        var selectedDraft: String? = null
        var deletedDraft: String? = null
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = conversationState().copy(drafts = sampleDrafts()),
                    drawerInitiallyOpen = true,
                    onSelectDraft = { selectedDraft = it },
                    onDeleteDraft = { deletedDraft = it },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(context.getString(R.string.draft_section)).assertExists()
        composeRule.onNodeWithText("Plan wakacji nad morzem").assertExists()
        composeRule.onNodeWithText("Plakat na koncert").assertExists()

        composeRule.onNodeWithText("Plan wakacji nad morzem").performClick()
        composeRule.waitForIdle()
        assertEquals("draft-1", selectedDraft)

        composeRule.onNodeWithTag("draft_menu_draft-2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("draft_delete_draft-2").performClick()
        composeRule.waitForIdle()
        assertEquals("draft-2", deletedDraft)
    }

    @Test
    fun drawerShowsDraftBadgeForConversationAndDeletesDraft() {
        var deletedConversationDraft: String? = null
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = conversationState().copy(conversationDraftIds = setOf("history-1")),
                    drawerInitiallyOpen = true,
                    onDeleteConversationDraft = { deletedConversationDraft = it },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag("history_menu_history-1").fetchSemanticsNodes().isNotEmpty()
        composeRule.onNodeWithTag("history_menu_history-1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(context.getString(R.string.delete_draft)).performClick()
        composeRule.waitForIdle()
        assertEquals("history-1", deletedConversationDraft)
    }

    @Test
    fun drawerDraftsLight() {
        capture("chat-drawer-drafts-light", ThemeMode.LIGHT) {
            ChatScreen(
                state = conversationState().copy(
                    drafts = sampleDrafts(),
                    conversationDraftIds = setOf("history-2"),
                ),
                drawerInitiallyOpen = true,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun drawerDraftsDark() {
        capture("chat-drawer-drafts-dark", ThemeMode.DARK) {
            ChatScreen(
                state = conversationState().copy(
                    drafts = sampleDrafts(),
                    conversationDraftIds = setOf("history-2"),
                ),
                drawerInitiallyOpen = true,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    @Config(qualifiers = "pl-rPL-w411dp-h891dp-xxhdpi")
    fun drawerDraftsPolishDark() {
        capture("chat-drawer-drafts-pl-dark", ThemeMode.DARK) {
            ChatScreen(
                state = conversationState().copy(
                    drafts = listOf(
                        DraftRecord(
                            id = "draft-1",
                            chatText = "Plan wakacji nad morzem",
                            updatedAt = 5_000L,
                        ),
                        DraftRecord(
                            id = "draft-2",
                            chatText = "Pomysł na artykuł o Androidzie",
                            updatedAt = 4_000L,
                        ),
                    ),
                    conversationDraftIds = setOf("history-2"),
                ),
                drawerInitiallyOpen = true,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun drawerSearchResultsLightAndDark() {
        capture("chat-drawer-search-light", ThemeMode.LIGHT) {
            ChatScreen(
                state = conversationState().copy(
                    historySearchQuery = "model",
                    historySearchResults = sampleHistory().take(2),
                ),
                drawerInitiallyOpen = true,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun drawerSearchResultsDark() {
        capture("chat-drawer-search-dark", ThemeMode.DARK) {
            ChatScreen(
                state = conversationState().copy(
                    historySearchQuery = "model",
                    historySearchResults = sampleHistory().take(2),
                ),
                drawerInitiallyOpen = true,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun drawerPinMenuCallsCallback() {
        var pinnedId: String? = null
        var pinned = false
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = conversationState(),
                    drawerInitiallyOpen = true,
                    onSetPinnedConversation = { id, value ->
                        pinnedId = id
                        pinned = value
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_menu_history-2").performClick()
        composeRule.waitForIdle()
        composeRule
            .onNodeWithText(context.getString(R.string.pin_conversation))
            .performClick()
        composeRule.waitForIdle()
        assertEquals("history-2", pinnedId)
        assertEquals(true, pinned)
    }

    @Test
    fun drawerPinnedFilterShowsOnlyPinnedConversations() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = conversationState().copy(history = pinnedHistory()),
                    drawerInitiallyOpen = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_filter_all").assertDoesNotExist()
        composeRule.onNodeWithTag("history_filter_pinned").assertDoesNotExist()
        composeRule.onNodeWithTag("history_pinned_filter").assertExists()
        composeRule.onNodeWithTag("history_pinned_filter").performClick()
        composeRule.waitForIdle()
        val pinned = pinnedHistory().first()
        composeRule.onNodeWithText(pinned.title).assertExists()
        composeRule.onNodeWithText(sampleHistory()[0].title).assertDoesNotExist()
        composeRule.onNodeWithTag("history_pinned_filter").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(sampleHistory()[0].title).assertExists()
    }

    @Test
    fun speedDialOpensFromLongPressAndClosesFromMainFab() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = conversationState(),
                    drawerInitiallyOpen = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("new_chat_mini_chat").assertDoesNotExist()
        composeRule.onNodeWithTag("new_chat_button").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("new_chat_mini_chat").assertExists()
        composeRule.onNodeWithTag("new_chat_mini_graphics").assertExists()
        composeRule.onNodeWithText(context.getString(R.string.speed_dial_open_label)).assertExists()
        composeRule
            .onNodeWithContentDescription(context.getString(R.string.speed_dial_close))
            .assertExists()

        composeRule.onNodeWithTag("new_chat_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("new_chat_mini_chat").assertDoesNotExist()
        composeRule.onNodeWithTag("new_chat_mini_graphics").assertDoesNotExist()
        composeRule
            .onNodeWithText(context.getString(R.string.speed_dial_open_label))
            .assertDoesNotExist()
    }

    @Test
    fun speedDialClosesOnScrimTap() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = conversationState(),
                    drawerInitiallyOpen = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("new_chat_button").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("new_chat_speed_dial_scrim").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("new_chat_mini_chat").assertDoesNotExist()
    }

    @Test
    fun drawerSpeedDialLight() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = conversationState(),
                    drawerInitiallyOpen = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("new_chat_button").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            "build/screenshots/chat-drawer-speed-dial-light.png",
        )
    }

    @Test
    fun drawerSpeedDialDark() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.DARK) {
                ChatScreen(
                    state = conversationState(),
                    drawerInitiallyOpen = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("new_chat_button").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            "build/screenshots/chat-drawer-speed-dial-dark.png",
        )
    }

    @Test
    @Config(qualifiers = "pl-rPL-w411dp-h891dp-xxhdpi")
    fun drawerSpeedDialPolishDark() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.DARK) {
                ChatScreen(
                    state = conversationState(),
                    drawerInitiallyOpen = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("new_chat_button").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            "build/screenshots/chat-drawer-speed-dial-pl-dark.png",
        )
    }

    @Test
    fun longPressNewChatOffersGraphics() {
        var graphicsRequested = false
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = conversationState(),
                    onNewGraphicsChat = { graphicsRequested = true },
                    drawerInitiallyOpen = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("new_chat_button").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule
            .onNodeWithTag("new_chat_mini_graphics")
            .performClick()
        composeRule.waitForIdle()
        assertEquals(true, graphicsRequested)
        composeRule
            .onNodeWithText(context.getString(R.string.model_sheet_title))
            .assertExists()
    }

    @Test
    fun newGraphicsWithSavedModelDoesNotOpenPicker() {
        val imageChoice = imageChoices().first()
        val state = conversationState().copy(
            modelChoices = imageChoices(),
            activeImageSelection = ModelSelection(
                providerId = imageChoice.providerId,
                modelId = imageChoice.modelId,
                accountId = imageChoice.accountId,
            ),
        )
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = state,
                    drawerInitiallyOpen = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("new_chat_button").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule
            .onNodeWithTag("new_chat_mini_graphics")
            .performClick()
        composeRule.waitForIdle()
        composeRule
            .onNodeWithText(context.getString(R.string.model_sheet_title))
            .assertDoesNotExist()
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
    @Config(qualifiers = "pl-rPL-w360dp-h800dp-xxhdpi")
    fun longModelNameCompactDark() {
        capture("chat-long-model-compact-dark", ThemeMode.DARK) {
            ChatScreen(
                state = ChatUiState(
                    history = sampleHistory(),
                    modelLabel = "Muse Ember 1.1 (free)",
                    modelProviderLabel = "OpenRouter",
                    effort = EffortLevel.HIGH,
                ),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun topBarNewConversationUsesCurrentMode() {
        var newChat = 0
        var newGraphics = 0
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = conversationState().copy(mode = ComposerMode.CHAT),
                    onNewChat = { newChat++ },
                    onNewGraphicsChat = { newGraphics++ },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("top_bar_new_chat").performClick()
        composeRule.waitForIdle()
        assertEquals(1, newChat)
        assertEquals(0, newGraphics)
    }

    @Test
    fun topBarNewConversationInGraphicsMode() {
        var newChat = 0
        var newGraphics = 0
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = conversationState().copy(mode = ComposerMode.IMAGE),
                    onNewChat = { newChat++ },
                    onNewGraphicsChat = { newGraphics++ },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("top_bar_new_chat").performClick()
        composeRule.waitForIdle()
        assertEquals(0, newChat)
        assertEquals(1, newGraphics)
    }

    @Test
    fun historyIconsPreview() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                Row(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.background)
                        .padding(24.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_history_chat),
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                    Icon(
                        imageVector = Icons.Outlined.Image,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                    Icon(
                        painter = painterResource(R.drawable.ic_history_mixed),
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                    Icon(
                        painter = painterResource(R.drawable.ic_history_chat),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Icon(
                        imageVector = Icons.Outlined.Image,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Icon(
                        painter = painterResource(R.drawable.ic_history_mixed),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/screenshots/history-icons-preview-v3.png")
    }

    @Test
    fun shortcutWaitsForSettingsBeforeOpeningPicker() {
        var consumed = false
        val state = mutableStateOf(
            conversationState().copy(hasDefaultChatModel = true, isReady = false),
        )
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = state.value,
                    shortcutAction = AppShortcutAction.NEW_CHAT,
                    onShortcutConsumed = { consumed = true },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        assertEquals(false, consumed)
        composeRule
            .onNodeWithText(context.getString(R.string.model_sheet_title))
            .assertDoesNotExist()

        composeRule.runOnIdle {
            state.value = state.value.copy(isReady = true)
        }
        composeRule.waitForIdle()
        assertEquals(true, consumed)
        composeRule
            .onNodeWithText(context.getString(R.string.model_sheet_title))
            .assertDoesNotExist()
    }

    @Test
    fun shortcutNewChatSkipsPickerWhenDefaultModelIsSet() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = conversationState().copy(hasDefaultChatModel = true),
                    shortcutAction = AppShortcutAction.NEW_CHAT,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule
            .onNodeWithText(context.getString(R.string.model_sheet_title))
            .assertDoesNotExist()
    }

    @Test
    fun shortcutNewGraphicsSkipsPickerWhenDefaultModelIsSet() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = conversationState().copy(hasDefaultImageModel = true),
                    shortcutAction = AppShortcutAction.NEW_GRAPHICS,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule
            .onNodeWithText(context.getString(R.string.model_sheet_title))
            .assertDoesNotExist()
    }

    @Test
    fun shortcutNewChatInvokesActionAndConsumes() {
        var newChat = false
        var consumed = false
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = conversationState(),
                    shortcutAction = AppShortcutAction.NEW_CHAT,
                    onNewChat = { newChat = true },
                    onShortcutConsumed = { consumed = true },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        assertEquals(true, newChat)
        assertEquals(true, consumed)
        composeRule
            .onNodeWithText(context.getString(R.string.model_sheet_title))
            .assertExists()
    }

    @Test
    fun shortcutNewGraphicsInvokesActionAndOpensPicker() {
        var newGraphics = false
        var consumed = false
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = conversationState(),
                    shortcutAction = AppShortcutAction.NEW_GRAPHICS,
                    onNewGraphicsChat = { newGraphics = true },
                    onShortcutConsumed = { consumed = true },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        assertEquals(true, newGraphics)
        assertEquals(true, consumed)
        composeRule
            .onNodeWithText(context.getString(R.string.model_sheet_title))
            .assertExists()
    }

    @Test
    fun shortcutIconsPreview() {
        val icons = listOf(
            R.drawable.ic_shortcut_chat,
            R.drawable.ic_shortcut_attach,
            R.drawable.ic_shortcut_image,
            R.drawable.ic_shortcut_edit_image,
        )
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.DARK) {
                Row(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.background)
                        .padding(24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    icons.forEach { icon ->
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(ComposeColor(0xFF1E222A), RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = painterResource(icon),
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot()
            .captureRoboImage("build/screenshots/shortcut-icons-preview-v10.png")
    }

    @Test
    fun collapsedComposerHidesWebSearchButton() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = conversationState().copy(
                        webSearchEnabled = true,
                        webSearchSupported = true,
                    ),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("web_search_button").assertDoesNotExist()
    }

    @Test
    fun webSearchEnabledComposerLight() {
        capture("chat-web-search-on-light", ThemeMode.LIGHT) {
            ChatScreen(
                state = conversationState().copy(
                    webSearchEnabled = true,
                    webSearchSupported = true,
                ),
                initiallyExpandedComposer = true,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun webSearchDisabledComposerDark() {
        capture("chat-web-search-off-dark", ThemeMode.DARK) {
            ChatScreen(
                state = conversationState().copy(
                    webSearchEnabled = false,
                    webSearchSupported = true,
                ),
                initiallyExpandedComposer = true,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun webSearchNoticeLight() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                var enabled by remember { mutableStateOf(false) }
                ChatScreen(
                    state = conversationState().copy(
                        webSearchEnabled = enabled,
                        webSearchSupported = true,
                    ),
                    onWebSearchChange = { enabled = !enabled },
                    initiallyExpandedComposer = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("web_search_button").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot()
            .captureRoboImage("build/screenshots/chat-web-search-notice-light.png")
    }

    @Test
    fun visionNoticeLight() {
        capture("chat-vision-notice-light", ThemeMode.LIGHT) {
            ChatScreen(
                state = imageConversationState().copy(visionUnsupported = true),
                initiallyExpandedComposer = true,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun visionNoticeDark() {
        capture("chat-vision-notice-dark", ThemeMode.DARK) {
            ChatScreen(
                state = imageConversationState().copy(visionUnsupported = true),
                initiallyExpandedComposer = true,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun visionNoticeShownOnlyWhenImagesExistAndModelLacksVision() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = imageConversationState().copy(visionUnsupported = true),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("vision_notice").assertExists()
        composeRule
            .onNodeWithText(context.getString(R.string.vision_model_notice))
            .assertExists()
    }

    @Test
    fun visionNoticeHiddenForVisionModelOrTextOnlyConversation() {
        var state by mutableStateOf(
            imageConversationState().copy(visionUnsupported = false),
        )
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = state,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("vision_notice").assertDoesNotExist()

        state = conversationState().copy(visionUnsupported = true)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("vision_notice").assertDoesNotExist()
    }

    @Test
    fun webSearchNoticeDoesNotShiftWelcomeContentAndIsCentered() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = ChatUiState(
                        history = sampleHistory(),
                        modelLabel = "Mock Fast",
                        effort = EffortLevel.MEDIUM,
                        isReady = true,
                        webSearchEnabled = false,
                        webSearchSupported = true,
                    ),
                    onWebSearchChange = {},
                    initiallyExpandedComposer = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        val before = composeRule
            .onNodeWithText(context.getString(R.string.welcome_title))
            .fetchSemanticsNode()
            .boundsInRoot
        composeRule.onNodeWithTag("web_search_button").performClick()
        composeRule.waitForIdle()
        val after = composeRule
            .onNodeWithText(context.getString(R.string.welcome_title))
            .fetchSemanticsNode()
            .boundsInRoot
        assertEquals(before.top, after.top, 0.5f)
        assertEquals(before.left, after.left, 0.5f)
        val notice = composeRule
            .onNodeWithTag("web_notice")
            .fetchSemanticsNode()
            .boundsInRoot
        val root = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
        assertEquals(
            (root.left + root.right) / 2f,
            (notice.left + notice.right) / 2f,
            2f,
        )
    }

    @Test
    fun webSearchNoticeDark() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.DARK) {
                var enabled by remember { mutableStateOf(false) }
                ChatScreen(
                    state = conversationState().copy(
                        webSearchEnabled = enabled,
                        webSearchSupported = true,
                    ),
                    onWebSearchChange = { enabled = !enabled },
                    initiallyExpandedComposer = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("web_search_button").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot()
            .captureRoboImage("build/screenshots/chat-web-search-notice-dark.png")
    }

    @Test
    fun webSearchToggleShowsNotice() {
        var toggled = false
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = conversationState().copy(
                        webSearchEnabled = false,
                        webSearchSupported = true,
                    ),
                    onWebSearchChange = { toggled = true },
                    initiallyExpandedComposer = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("web_search_button").performClick()
        composeRule.waitForIdle()
        assertEquals(true, toggled)
        composeRule
            .onNodeWithText(context.getString(R.string.web_search_enabled_notice))
            .assertExists()
    }

    @Test
    fun unsupportedWebSearchHidesGlobe() {
        var toggled = false
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = conversationState().copy(
                        webSearchEnabled = false,
                        webSearchSupported = false,
                    ),
                    onWebSearchChange = { toggled = true },
                    initiallyExpandedComposer = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        assertEquals(false, toggled)
        composeRule.onNodeWithTag("web_search_button").assertDoesNotExist()
    }

    @Test
    fun effortButtonOpensSheetWithoutVisibleLabel() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = conversationState(),
                    initiallyExpandedComposer = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("effort_button").performClick()
        composeRule.waitForIdle()
        composeRule
            .onNodeWithText(context.getString(R.string.effort_sheet_title))
            .assertExists()
    }

    @Test
    fun effortSheetLight() {
        capture("effort-sheet-light", ThemeMode.LIGHT) {
            EffortSheetPreview(effort = EffortLevel.MEDIUM, options = EffortLevel.entries)
        }
    }

    @Test
    fun effortSheetAdaptiveDark() {
        capture("effort-sheet-adaptive-dark", ThemeMode.DARK) {
            EffortSheetPreview(
                effort = EffortLevel.LOW,
                options = listOf(EffortLevel.LOW, EffortLevel.MEDIUM),
            )
        }
    }

    @Test
    fun effortSheetSelectsOption() {
        var selected: EffortLevel? = null
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                EffortSheetContent(
                    effort = EffortLevel.LOW,
                    options = EffortLevel.entries,
                    onSelect = { selected = it },
                    onDismiss = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Max").performClick()
        assertEquals(EffortLevel.MAX, selected)
    }

    @Test
    fun modelSheetLight() {
        capture("model-sheet-light", ThemeMode.LIGHT) {
            ModelSheetPreview(selected = ModelSelection("mock", "mock-fast", "account-1"))
        }
    }

    @Test
    fun modelSheetDark() {
        capture("model-sheet-dark", ThemeMode.DARK) {
            ModelSheetPreview(selected = ModelSelection("mock", "mock-fast", "account-1"))
        }
    }

    @Test
    fun modelSheetGearOpensProviderManagement() {
        var manageOpened = false
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ModelSheetContent(
                    choices = modelChoices(),
                    selected = ModelSelection("mock", "mock-fast", "account-1"),
                    onSelect = {},
                    onManageProviders = { manageOpened = true },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule
            .onNodeWithContentDescription(context.getString(R.string.model_sheet_manage))
            .performClick()
        assertEquals(true, manageOpened)
    }

    @Test
    fun modelSheetFavoritesLight() {
        val favorite = modelChoices()[2].favoriteKey
        capture("model-sheet-favorites-light", ThemeMode.LIGHT) {
            ModelSheetPreview(
                selected = ModelSelection("mock", "mock-fast", "account-1"),
                favoriteModelKeys = setOf(favorite),
            )
        }
    }

    @Test
    fun modelSheetFavoritesDark() {
        val favorite = modelChoices()[2].favoriteKey
        capture("model-sheet-favorites-dark", ThemeMode.DARK) {
            ModelSheetPreview(
                selected = ModelSelection("mock", "mock-fast", "account-1"),
                favoriteModelKeys = setOf(favorite),
            )
        }
    }

    @Test
    fun modelSheetPinsSelectedModelAndHidesItWhileSearching() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ModelSheetContent(
                    choices = modelChoices(),
                    selected = ModelSelection("mock", "mock-fast", "account-1"),
                    onSelect = {},
                    onManageProviders = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule
            .onNodeWithText("Mock Fast")
            .assertIsSelected()
        composeRule
            .onNodeWithContentDescription(context.getString(R.string.current_model))
            .assertExists()
        composeRule
            .onNodeWithText(context.getString(R.string.search_models))
            .assertDoesNotExist()

        composeRule.onNodeWithTag("model_sheet_search_toggle").performClick()
        composeRule.waitForIdle()
        composeRule
            .onNodeWithTag("model_sheet_search_field")
            .performTextInput("gpt")
        composeRule.waitForIdle()
        composeRule
            .onNodeWithContentDescription(context.getString(R.string.current_model))
            .assertDoesNotExist()
        composeRule.onNodeWithText("GPT Test").assertExists()

        composeRule.onNodeWithTag("model_sheet_search_clear").performClick()
        composeRule.waitForIdle()
        composeRule
            .onNodeWithText(context.getString(R.string.search_models))
            .assertExists()
        composeRule
            .onNodeWithText("Mock Fast")
            .assertIsSelected()
        composeRule
            .onNodeWithContentDescription(context.getString(R.string.current_model))
            .assertExists()

        composeRule.onNodeWithTag("model_sheet_search_toggle").performClick()
        composeRule.waitForIdle()
        composeRule
            .onNodeWithTag("model_sheet_search_field")
            .assertDoesNotExist()
        composeRule
            .onNodeWithText(context.getString(R.string.search_models))
            .assertDoesNotExist()
    }

    @Test
    fun modelSheetSearchExpandedLight() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    ModelSheetContent(
                        choices = modelChoices(),
                        selected = ModelSelection("mock", "mock-fast", "account-1"),
                        onSelect = {},
                        onManageProviders = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("model_sheet_search_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            "build/screenshots/model-sheet-search-light.png",
        )
    }

    @Test
    fun modelSheetSearchExpandedDark() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.DARK) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    ModelSheetContent(
                        choices = modelChoices(),
                        selected = ModelSelection("mock", "mock-fast", "account-1"),
                        onSelect = {},
                        onManageProviders = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("model_sheet_search_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            "build/screenshots/model-sheet-search-dark.png",
        )
    }

    @Test
    fun modelSheetProviderFilterTogglesChipsAndResetsOnHide() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ModelSheetContent(
                    choices = modelChoices(),
                    selected = ModelSelection("mock", "mock-fast", "account-1"),
                    onSelect = {},
                    onManageProviders = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("model_sheet_provider_chips").assertDoesNotExist()

        composeRule.onNodeWithTag("model_sheet_filters_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("model_sheet_provider_chips").assertExists()
        composeRule
            .onNodeWithTag("model_sheet_provider_chip_all")
            .assertIsSelected()
        composeRule
            .onNodeWithTag("model_sheet_provider_chip_openai")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule
            .onNodeWithTag("model_sheet_provider_chip_openai")
            .assertIsSelected()
        composeRule.onNodeWithText("gpt-6.2-astra").assertExists()
        composeRule.onNodeWithText("Mock Fast").assertDoesNotExist()
        composeRule
            .onNodeWithContentDescription(context.getString(R.string.current_model))
            .assertDoesNotExist()

        composeRule.onNodeWithTag("model_sheet_filters_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("model_sheet_provider_chips").assertDoesNotExist()
        composeRule
            .onNodeWithText("Mock Fast")
            .assertIsSelected()
        composeRule
            .onNodeWithContentDescription(context.getString(R.string.current_model))
            .assertExists()
    }

    @Test
    fun modelSheetProviderFiltersLight() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    ModelSheetContent(
                        choices = modelChoices(),
                        selected = ModelSelection("mock", "mock-fast", "account-1"),
                        onSelect = {},
                        onManageProviders = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("model_sheet_filters_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            "build/screenshots/model-sheet-filters-light.png",
        )
    }

    @Test
    fun modelSheetProviderFiltersDark() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.DARK) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    ModelSheetContent(
                        choices = modelChoices(),
                        selected = ModelSelection("mock", "mock-fast", "account-1"),
                        onSelect = {},
                        onManageProviders = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("model_sheet_filters_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            "build/screenshots/model-sheet-filters-dark.png",
        )
    }

    @Test
    fun modelSheetLongPressTogglesFavorite() {
        val choices = modelChoices()
        val favorites = mutableStateOf(emptySet<String>())
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    ModelSheetContent(
                        choices = choices,
                        selected = ModelSelection(),
                        onSelect = {},
                        onManageProviders = {},
                        favoriteModelKeys = favorites.value,
                        onToggleFavorite = { choice ->
                            favorites.value = if (choice.favoriteKey in favorites.value) {
                                favorites.value - choice.favoriteKey
                            } else {
                                favorites.value + choice.favoriteKey
                            }
                        },
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val first = choices.first()
        composeRule.onNodeWithText(first.displayName).performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule
            .onNodeWithContentDescription(context.getString(R.string.favorite_model))
            .assertExists()

        composeRule.onNodeWithText(first.displayName).performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule
            .onNodeWithContentDescription(context.getString(R.string.favorite_model))
            .assertDoesNotExist()
    }

    @Test
    fun selectedModelHasSelectedSemantics() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ModelSheetContent(
                    choices = modelChoices(),
                    selected = ModelSelection("mock", "mock-fast", "account-1"),
                    onSelect = {},
                    onManageProviders = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Mock Fast").assertIsSelected()
    }

    @Test
    fun noModelSelectedLight() {
        capture("chat-no-model-light", ThemeMode.LIGHT) {
            ChatScreen(
                state = ChatUiState(history = sampleHistory()),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h3000dp-xxhdpi")
    fun settingsRefreshMovedToProvidersAndModelPanelRemoved() {
        var refreshed = false
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(
                    state = settingsState(ThemeMode.LIGHT, connected = true),
                    onRefreshModels = { refreshed = true },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule
            .onNodeWithText(context.getString(R.string.section_models))
            .assertDoesNotExist()
        composeRule
            .onNodeWithText(context.getString(R.string.models_stale), substring = true)
            .assertDoesNotExist()
        composeRule.onNodeWithTag("refresh_models_button").performClick()
        composeRule.waitForIdle()
        assertEquals(true, refreshed)
    }

    @Test
    fun settingsModelRefreshNoticeDismissesOnTap() {
        var consumed = false
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(
                    state = settingsState(ThemeMode.LIGHT).copy(
                        modelRefreshNotice = "Refreshed 569 models.",
                    ),
                    onModelRefreshNoticeConsumed = { consumed = true },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule
            .onNodeWithText("Refreshed 569 models.")
            .assertExists()
        composeRule.onNodeWithTag("model_refresh_overlay").performClick()
        composeRule.waitForIdle()
        assertEquals(true, consumed)
    }

    @Test
    fun settingsModelRefreshNoticeLight() {
        capture("settings-refresh-notice-light", ThemeMode.LIGHT) {
            SettingsScreen(
                state = settingsState(ThemeMode.LIGHT).copy(
                    modelRefreshNotice = "Refreshed 569 models.",
                ),
            )
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h3000dp-xxhdpi")
    fun notificationContentDetailsExpandAndCollapse() {
        var mode by mutableStateOf(NotificationContentMode.PREVIEW)
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(
                    state = settingsState(ThemeMode.LIGHT).copy(
                        notificationContentMode = mode,
                    ),
                    onNotificationContentChange = { mode = it },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule
            .onNodeWithText(context.getString(R.string.notification_content_preview))
            .assertExists()
        composeRule
            .onNodeWithText(context.getString(R.string.notification_content_full))
            .assertDoesNotExist()
        composeRule.onNodeWithTag("notification_content_toggle").performClick()
        composeRule.waitForIdle()
        composeRule
            .onNodeWithText(context.getString(R.string.notification_content_full))
            .performClick()
        composeRule.waitForIdle()
        assertEquals(NotificationContentMode.FULL, mode)
        composeRule
            .onNodeWithText(context.getString(R.string.notification_content_full))
            .assertExists()
        composeRule
            .onNodeWithText(context.getString(R.string.notification_content_generic))
            .assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w411dp-h3800dp-xxhdpi")
    fun reasoningEffortDetailsExpandSelectAndCollapse() {
        var effort by mutableStateOf(EffortLevel.MEDIUM)
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(
                    state = settingsState(ThemeMode.LIGHT).copy(defaultEffort = effort),
                    onDefaultEffortChange = { effort = it },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule
            .onNodeWithText(context.getString(R.string.effort_setting))
            .assertExists()
        composeRule
            .onNodeWithText(context.getString(R.string.effort_default_body))
            .assertExists()
        composeRule
            .onNodeWithText(context.getString(R.string.effort_medium))
            .assertExists()
        composeRule
            .onNodeWithText(context.getString(R.string.effort_high))
            .assertDoesNotExist()
        composeRule.onNodeWithTag("effort_default_toggle").performClick()
        composeRule.waitForIdle()
        composeRule
            .onNodeWithText(context.getString(R.string.effort_high))
            .performClick()
        composeRule.waitForIdle()
        assertEquals(EffortLevel.HIGH, effort)
        composeRule
            .onNodeWithText(context.getString(R.string.effort_high))
            .assertExists()
        composeRule
            .onNodeWithText(context.getString(R.string.effort_low))
            .assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w411dp-h3800dp-xxhdpi")
    fun themeAndLanguageCollapseSelectAndCollapse() {
        var theme by mutableStateOf(ThemeMode.LIGHT)
        var language by mutableStateOf("en")
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(
                    state = settingsState(ThemeMode.LIGHT).copy(
                        themeMode = theme,
                        languageTag = language,
                    ),
                    onThemeModeChange = { theme = it },
                    onLanguageChange = { language = it },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule
            .onNodeWithText(context.getString(R.string.theme_light))
            .assertExists()
        composeRule
            .onNodeWithText(context.getString(R.string.theme_dark))
            .assertDoesNotExist()
        composeRule.onNodeWithTag("theme_selector_toggle").performClick()
        composeRule.waitForIdle()
        composeRule
            .onNodeWithText(context.getString(R.string.theme_dark))
            .performClick()
        composeRule.waitForIdle()
        assertEquals(ThemeMode.DARK, theme)
        composeRule
            .onNodeWithText(context.getString(R.string.theme_dark))
            .assertExists()
        composeRule
            .onNodeWithText(context.getString(R.string.theme_system))
            .assertDoesNotExist()

        composeRule
            .onNodeWithText(context.getString(R.string.language_english))
            .assertExists()
        composeRule
            .onNodeWithText(context.getString(R.string.language_polish))
            .assertDoesNotExist()
        composeRule.onNodeWithTag("language_selector_toggle").performClick()
        composeRule.waitForIdle()
        composeRule
            .onNodeWithText(context.getString(R.string.language_polish))
            .performClick()
        composeRule.waitForIdle()
        assertEquals("pl", language)
        composeRule
            .onNodeWithText(context.getString(R.string.language_polish))
            .assertExists()
        composeRule
            .onNodeWithText(context.getString(R.string.language_system))
            .assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w411dp-h3800dp-xxhdpi")
    fun settingsAuthorLight() {
        capture("settings-author-light", ThemeMode.LIGHT) {
            SettingsScreen(state = settingsState(ThemeMode.LIGHT))
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h3800dp-xxhdpi")
    fun settingsAuthorDark() {
        capture("settings-author-dark", ThemeMode.DARK) {
            SettingsScreen(state = settingsState(ThemeMode.DARK))
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h3800dp-xxhdpi")
    fun authorComingSoonShowsSnackbar() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(state = settingsState(ThemeMode.LIGHT))
            }
        }
        composeRule.waitForIdle()
        composeRule
            .onNodeWithContentDescription(context.getString(R.string.social_facebook))
            .performClick()
        composeRule.waitForIdle()
        composeRule
            .onNodeWithText(context.getString(R.string.link_coming_soon))
            .assertExists()
    }

    @Test
    @Config(qualifiers = "w411dp-h3800dp-xxhdpi")
    fun authorSectionShowsCurrentDeveloperAndLinks() {
        val opened = mutableListOf<String>()
        val uriHandler = object : UriHandler {
            override fun openUri(uri: String) {
                opened += uri
            }
        }
        composeRule.setContent {
            CompositionLocalProvider(LocalUriHandler provides uriHandler) {
                PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                    SettingsScreen(state = settingsState(ThemeMode.LIGHT))
                }
            }
        }
        composeRule.waitForIdle()
        composeRule
            .onNodeWithText(context.getString(R.string.app_name))
            .assertExists()
        composeRule.onNodeWithText("BARTKU.EU").assertExists()
        composeRule.onNodeWithText("BARTKU Dev Studio").assertDoesNotExist()
        composeRule
            .onNodeWithContentDescription(context.getString(R.string.social_website))
            .performClick()
        composeRule
            .onNodeWithContentDescription(context.getString(R.string.social_github))
            .performClick()
        assertEquals(listOf("https://bartku.eu", "https://github.bartku.eu"), opened)
        listOf(
            R.string.social_facebook,
            R.string.social_x,
        ).forEach { label ->
            composeRule
                .onNodeWithContentDescription(context.getString(label))
                .assertExists()
        }
        composeRule
            .onNodeWithContentDescription("Pinterest")
            .assertDoesNotExist()
    }

    @Composable
    private fun EffortSheetPreview(
        effort: EffortLevel,
        options: List<EffortLevel>,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(32.dp)
                                .height(4.dp)
                                .background(
                                    MaterialTheme.colorScheme.outlineVariant,
                                    CircleShape,
                                ),
                        )
                    }
                    EffortSheetContent(
                        effort = effort,
                        options = options,
                        onSelect = {},
                        onDismiss = {},
                    )
                }
            }
        }
    }

    @Composable
    private fun ModelSheetPreview(
        selected: ModelSelection,
        imageSelected: ModelSelection = ModelSelection(),
        initialTab: ComposerMode = ComposerMode.CHAT,
        choices: List<ModelChoice> = modelChoices(),
        favoriteModelKeys: Set<String> = emptySet(),
        onToggleFavorite: (ModelChoice) -> Unit = {},
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(32.dp)
                                .height(4.dp)
                                .background(
                                    MaterialTheme.colorScheme.outlineVariant,
                                    CircleShape,
                                ),
                        )
                    }
                    ModelSheetContent(
                        choices = choices,
                        selected = selected,
                        onSelect = {},
                        onManageProviders = {},
                        imageSelected = imageSelected,
                        initialTab = initialTab,
                        favoriteModelKeys = favoriteModelKeys,
                        onToggleFavorite = onToggleFavorite,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }

    @Test
    fun imageModelSheetLight() {
        capture("model-sheet-image-light", ThemeMode.LIGHT) {
            ModelSheetPreview(
                selected = ModelSelection("mock", "mock-fast", "account-1"),
                imageSelected = ModelSelection("openai", "gpt-image-2.5-flare", "account-3"),
                initialTab = ComposerMode.IMAGE,
                choices = modelChoices() + imageChoices(),
            )
        }
    }

    @Test
    fun imageComposerLight() {
        capture("chat-image-composer-light", ThemeMode.LIGHT) {
            ChatScreen(
                state = ChatUiState(
                    history = sampleHistory(),
                    mode = ComposerMode.IMAGE,
                    modelChoices = imageChoices(),
                    activeImageSelection = ModelSelection(
                        providerId = "openai",
                        modelId = "gpt-image-2.5-flare",
                        accountId = "account-3",
                    ),
                    imageLabel = "GPT Image 2.5 Flare",
                    imageDraft = "A red bicycle at sunset",
                    imageResolution = "1024x1024",
                    imageQuality = "medium",
                    imageCostUsd = 0.0132,
                ),
                initiallyExpandedImageComposer = true,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun tappingOutsideCollapsesImageComposer() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = ChatUiState(
                        history = sampleHistory(),
                        mode = ComposerMode.IMAGE,
                        modelChoices = imageChoices(),
                        activeImageSelection = ModelSelection(
                            providerId = "openai",
                            modelId = "gpt-image-2.5-flare",
                            accountId = "account-3",
                        ),
                        imageLabel = "GPT Image 2.5 Flare",
                        imageDraft = "A red bicycle",
                        imageResolution = "1024x1024",
                        imageQuality = "medium",
                        imageCostUsd = 0.0132,
                    ),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("image_composer_input").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("image_composer_expanded").assertExists()
        composeRule.onNodeWithTag("chat_content").performTouchInput { click() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("image_composer_collapsed").assertExists()
    }

    @Test
    fun fullScreenImageLight() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = ChatUiState(
                        history = sampleHistory(),
                        mode = ComposerMode.IMAGE,
                        modelChoices = imageChoices(),
                        activeImageSelection = ModelSelection(
                            providerId = "openai",
                            modelId = "gpt-image-2.5-flare",
                            accountId = "account-3",
                        ),
                        imageLabel = "GPT Image 2.5 Flare",
                        messages = listOf(
                            UiMessage(
                                id = "1",
                                role = ChatRole.ASSISTANT,
                                attachments = listOf(
                                    UiAttachment(
                                        id = "image-full",
                                        kind = AttachmentKind.IMAGE,
                                        displayName = "generated-full.png",
                                        mimeType = "image/png",
                                        sizeBytes = 512,
                                        imageBytes = samplePng(),
                                    ),
                                ),
                            ),
                        ),
                    ),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("message_image_image-full").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("full_screen_image_viewer").assertExists()
        composeRule.onRoot().captureRoboImage("build/screenshots/full-screen-image-light.png")
        composeRule.onNodeWithTag("full_screen_close").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("full_screen_image_viewer").assertDoesNotExist()
    }

    @Test
    fun imageSettingsSheetLight() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = ChatUiState(
                        history = sampleHistory(),
                        mode = ComposerMode.IMAGE,
                        modelChoices = imageChoices(),
                        activeImageSelection = ModelSelection(
                            providerId = "openai",
                            modelId = "gpt-image-2.5-flare",
                            accountId = "account-3",
                        ),
                        imageLabel = "GPT Image 2.5 Flare",
                        imageDraft = "A red bicycle",
                        imageResolution = "1024x1024",
                        imageQuality = "medium",
                        imageCostUsd = 0.0132,
                    ),
                    initiallyExpandedImageComposer = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("image_settings_button").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/screenshots/image-settings-light.png")
    }

    @Test
    fun userCanScrollDuringStreamingAndReturnToLatest() {
        val longText = (1..80).joinToString("\n") { index ->
            "Line $index: streamed content the user is reading."
        }
        val streamedText = mutableStateOf(longText)
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = ChatUiState(
                        history = sampleHistory(),
                        modelLabel = "Mock Fast",
                        messages = listOf(
                            UiMessage(
                                id = "user-1",
                                role = ChatRole.USER,
                                text = "Write a long answer.",
                            ),
                            UiMessage(
                                id = "assistant-1",
                                role = ChatRole.ASSISTANT,
                                text = streamedText.value,
                                isStreaming = true,
                            ),
                        ),
                    ),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("message_list").performTouchInput { swipeDown() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("scroll_to_latest").assertExists()
        composeRule.onRoot()
            .captureRoboImage("build/screenshots/chat-streaming-scrolled-light.png")

        composeRule.runOnIdle {
            streamedText.value += "\nLine 81: a new token arrived while reading."
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("scroll_to_latest").assertExists()

        composeRule.onNodeWithTag("scroll_to_latest").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("scroll_to_latest").assertDoesNotExist()
    }

    @Test
    fun typingDotsLight() {
        capture("chat-typing-dots-light", ThemeMode.LIGHT) {
            ChatScreen(
                state = ChatUiState(
                    history = sampleHistory(),
                    modelLabel = "Mock Fast",
                    messages = listOf(
                        UiMessage(
                            id = "1",
                            role = ChatRole.USER,
                            text = "Co o tym myślisz?",
                        ),
                        UiMessage(
                            id = "2",
                            role = ChatRole.ASSISTANT,
                            isStreaming = true,
                        ),
                    ),
                ),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun typingDotsDark() {
        capture("chat-typing-dots-dark", ThemeMode.DARK) {
            ChatScreen(
                state = ChatUiState(
                    history = sampleHistory(),
                    modelLabel = "Gemini 4 Hydrogen",
                    messages = listOf(
                        UiMessage(
                            id = "1",
                            role = ChatRole.USER,
                            text = "Co o tym myślisz?",
                        ),
                        UiMessage(
                            id = "2",
                            role = ChatRole.ASSISTANT,
                            isStreaming = true,
                        ),
                    ),
                ),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun imageComposerCollapsedLight() {
        capture("chat-image-composer-collapsed-light", ThemeMode.LIGHT) {
            ChatScreen(
                state = ChatUiState(
                    history = sampleHistory(),
                    mode = ComposerMode.IMAGE,
                    modelChoices = imageChoices(),
                    activeImageSelection = ModelSelection(
                        providerId = "openai",
                        modelId = "gpt-image-2.5-flare",
                        accountId = "account-3",
                    ),
                    imageLabel = "GPT Image 2.5 Flare",
                    imageDraft = "A red bicycle at sunset",
                    imageResolution = "1024x1024",
                    imageQuality = "medium",
                    imageCostUsd = 0.0132,
                ),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun imageResultLight() {
        capture("chat-image-result-light", ThemeMode.LIGHT) {
            ChatScreen(
                state = ChatUiState(
                    history = sampleHistory(),
                    mode = ComposerMode.IMAGE,
                    modelChoices = imageChoices(),
                    activeImageSelection = ModelSelection(
                        providerId = "openai",
                        modelId = "gpt-image-2.5-flare",
                        accountId = "account-3",
                    ),
                    imageLabel = "GPT Image 2.5 Flare",
                    imageResolution = "1024x1024",
                    imageQuality = "medium",
                    imageCostUsd = 0.0132,
                    messages = listOf(
                        UiMessage(
                            id = "1",
                            role = ChatRole.USER,
                            text = "A red bicycle at sunset",
                        ),
                        UiMessage(
                            id = "2",
                            role = ChatRole.ASSISTANT,
                            attachments = listOf(
                                UiAttachment(
                                    id = "image-1",
                                    kind = AttachmentKind.IMAGE,
                                    displayName = "generated-1.png",
                                    mimeType = "image/png",
                                    sizeBytes = 512,
                                    imageBytes = samplePng(),
                                ),
                            ),
                        ),
                    ),
                ),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun imageComposerShowsSquareReferenceTiles() {
        capture("chat-image-references-light", ThemeMode.LIGHT) {
            ChatScreen(
                state = ChatUiState(
                    history = sampleHistory(),
                    mode = ComposerMode.IMAGE,
                    modelChoices = imageChoices(),
                    activeImageSelection = ModelSelection(
                        providerId = "openai",
                        modelId = "gpt-image-2.5-flare",
                        accountId = "account-3",
                    ),
                    imageLabel = "GPT Image 2.5 Flare",
                    imageDraft = "Połącz te dwa zdjęcia",
                    imageReferences = listOf(
                        imageAttachment("ref-1", 400, 400, Color.rgb(57, 136, 245)),
                        imageAttachment("ref-2", 400, 500, Color.rgb(240, 160, 70)),
                        imageAttachment("ref-3", 500, 400, Color.rgb(90, 190, 120)),
                    ),
                ),
                initiallyExpandedImageComposer = true,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun referenceTileOpensViewerWithoutEditAction() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = ChatUiState(
                        history = sampleHistory(),
                        mode = ComposerMode.IMAGE,
                        modelChoices = imageChoices(),
                        imageReferences = listOf(
                            imageAttachment("ref-1", 400, 400, Color.rgb(57, 136, 245)),
                        ),
                    ),
                    initiallyExpandedImageComposer = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reference_image_ref-1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("full_screen_image_viewer").assertExists()
        composeRule.onNodeWithText("ref-1.png").assertExists()
        composeRule
            .onNodeWithContentDescription(context.getString(R.string.image_edit))
            .assertDoesNotExist()
        composeRule
            .onNodeWithContentDescription(context.getString(R.string.image_save))
            .assertExists()
    }

    @Test
    fun referenceTileRemovesCorrectImage() {
        var removed: String? = null
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = ChatUiState(
                        history = sampleHistory(),
                        mode = ComposerMode.IMAGE,
                        modelChoices = imageChoices(),
                        imageReferences = listOf(
                            imageAttachment("ref-1", 400, 400, Color.rgb(57, 136, 245)),
                            imageAttachment("ref-2", 400, 400, Color.rgb(240, 160, 70)),
                        ),
                    ),
                    onRemoveImageReference = { removed = it },
                    initiallyExpandedImageComposer = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reference_remove_ref-2").performClick()
        assertEquals("ref-2", removed)
    }

    @Test
    fun twoReferenceImagesUseTwoColumns() {
        capture("chat-gallery-two-light", ThemeMode.LIGHT) {
            ChatScreen(
                state = ChatUiState(
                    history = sampleHistory(),
                    messages = listOf(
                        UiMessage(
                            id = "1",
                            role = ChatRole.USER,
                            text = "Połącz te dwa zdjęcia",
                            attachments = listOf(
                                imageAttachment("two-a", 400, 300, Color.rgb(57, 136, 245)),
                                imageAttachment("two-b", 300, 400, Color.rgb(240, 160, 70)),
                            ),
                        ),
                    ),
                ),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun threeReferenceImagesUseLargeTopAndTwoBelow() {
        capture("chat-gallery-three-light", ThemeMode.LIGHT) {
            ChatScreen(
                state = ChatUiState(
                    history = sampleHistory(),
                    messages = listOf(
                        UiMessage(
                            id = "1",
                            role = ChatRole.USER,
                            text = "Połącz trzy zdjęcia",
                            attachments = listOf(
                                imageAttachment("three-a", 640, 400, Color.rgb(57, 136, 245)),
                                imageAttachment("three-b", 400, 400, Color.rgb(240, 160, 70)),
                                imageAttachment("three-c", 400, 500, Color.rgb(90, 190, 120)),
                            ),
                        ),
                    ),
                ),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun fourReferenceImagesUseGrid() {
        capture("chat-gallery-four-light", ThemeMode.LIGHT) {
            ChatScreen(
                state = ChatUiState(
                    history = sampleHistory(),
                    messages = listOf(
                        UiMessage(
                            id = "1",
                            role = ChatRole.USER,
                            text = "Połącz cztery zdjęcia",
                            attachments = listOf(
                                imageAttachment("four-a", 400, 400, Color.rgb(57, 136, 245)),
                                imageAttachment("four-b", 400, 300, Color.rgb(240, 160, 70)),
                                imageAttachment("four-c", 300, 400, Color.rgb(90, 190, 120)),
                                imageAttachment("four-d", 400, 400, Color.rgb(180, 110, 220)),
                            ),
                        ),
                    ),
                ),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun threeReferenceImagesDark() {
        capture("chat-gallery-three-dark", ThemeMode.DARK) {
            ChatScreen(
                state = ChatUiState(
                    history = sampleHistory(),
                    messages = listOf(
                        UiMessage(
                            id = "1",
                            role = ChatRole.USER,
                            text = "Połącz trzy zdjęcia",
                            attachments = listOf(
                                imageAttachment("three-a", 640, 400, Color.rgb(57, 136, 245)),
                                imageAttachment("three-b", 400, 400, Color.rgb(240, 160, 70)),
                                imageAttachment("three-c", 400, 500, Color.rgb(90, 190, 120)),
                            ),
                        ),
                    ),
                ),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun generatedImageHasEditAction() {
        var edited: UiAttachment? = null
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = ChatUiState(
                        history = sampleHistory(),
                        messages = listOf(
                            UiMessage(
                                id = "1",
                                role = ChatRole.ASSISTANT,
                                attachments = listOf(
                                    UiAttachment(
                                        id = "image-1",
                                        kind = AttachmentKind.IMAGE,
                                        displayName = "generated-1.png",
                                        mimeType = "image/png",
                                        sizeBytes = 512,
                                        imageBytes = samplePng(),
                                    ),
                                ),
                            ),
                        ),
                    ),
                    onUseImageAsReference = { edited = it },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule
            .onNodeWithContentDescription(context.getString(R.string.image_edit))
            .performClick()
        assertEquals("image-1", edited?.id)
    }

    @Test
    fun generatedImageHasSaveAction() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = ChatUiState(
                        history = sampleHistory(),
                        messages = listOf(
                            UiMessage(
                                id = "1",
                                role = ChatRole.ASSISTANT,
                                attachments = listOf(
                                    UiAttachment(
                                        id = "image-1",
                                        kind = AttachmentKind.IMAGE,
                                        displayName = "generated-1.png",
                                        mimeType = "image/png",
                                        sizeBytes = 512,
                                        imageBytes = samplePng(),
                                    ),
                                ),
                            ),
                        ),
                    ),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule
            .onNodeWithContentDescription(context.getString(R.string.image_save))
            .assertExists()
    }

    @Test
    fun fileCardLight() {
        capture("file-card-light", ThemeMode.LIGHT) {
            ChatScreen(
                state = ChatUiState(
                    history = sampleHistory(),
                    modelLabel = "Mock Fast",
                    messages = listOf(
                        UiMessage(
                            id = "file-1",
                            role = ChatRole.ASSISTANT,
                            text = "Gotowe.\n\n" +
                                "```markdown filename=\"Promptly-Project.md\"\n" +
                                "# Promptly\n\nNowa zawartość pliku.\n" +
                                "```",
                        ),
                    ),
                ),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun fileCardWithNestedCodeLight() {
        capture("file-card-nested-light", ThemeMode.LIGHT) {
            ChatScreen(
                state = ChatUiState(
                    history = sampleHistory(),
                    modelLabel = "Mock Fast",
                    messages = listOf(
                        UiMessage(
                            id = "file-1",
                            role = ChatRole.ASSISTANT,
                            text = "Gotowe.\n\n" +
                                "```markdown filename=\"Czym-jest-HTML.md\"\n" +
                                "# HTML\n\n" +
                                "```html\n<h1>Hello</h1>\n```\n\n" +
                                "## Podsumowanie\nHTML jest fundamentem stron.\n" +
                                "```",
                        ),
                    ),
                ),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun fileCardDark() {
        capture("file-card-dark", ThemeMode.DARK) {
            ChatScreen(
                state = ChatUiState(
                    history = sampleHistory(),
                    modelLabel = "Mock Fast",
                    messages = listOf(
                        UiMessage(
                            id = "file-1",
                            role = ChatRole.ASSISTANT,
                            text = "Gotowe.\n\n" +
                                "```markdown filename=\"Promptly-Project.md\"\n" +
                                "# Promptly\n\nNowa zawartość pliku.\n" +
                                "```",
                        ),
                    ),
                ),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun pdfFileCardLight() {
        capture("file-card-pdf-light", ThemeMode.LIGHT) {
            ChatScreen(
                state = ChatUiState(
                    history = sampleHistory(),
                    modelLabel = "Mock Fast",
                    messages = listOf(
                        UiMessage(
                            id = "file-1",
                            role = ChatRole.ASSISTANT,
                            text = "Gotowe.\n\n" +
                                "```markdown filename=\"przepis-na-pizze.pdf\"\n" +
                                "# Przepis na pizzę\n\n" +
                                "![Pizza z mozzarellą](image:1)\n\n" +
                                "## Składniki\n\n- Mąka\n- Pomidory\n" +
                                "```",
                        ),
                    ),
                ),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun pdfFileCardDark() {
        capture("file-card-pdf-dark", ThemeMode.DARK) {
            ChatScreen(
                state = ChatUiState(
                    history = sampleHistory(),
                    modelLabel = "Mock Fast",
                    messages = listOf(
                        UiMessage(
                            id = "file-1",
                            role = ChatRole.ASSISTANT,
                            text = "Gotowe.\n\n" +
                                "```markdown filename=\"instrukcja.pdf\"\n" +
                                "# Instrukcja\n\nTreść dokumentu.\n" +
                                "```",
                        ),
                    ),
                ),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun pdfFileCardOffersSaveOnly() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = ChatUiState(
                        history = sampleHistory(),
                        messages = listOf(
                            UiMessage(
                                id = "file-1",
                                role = ChatRole.ASSISTANT,
                                text = "Gotowe.\n\n" +
                                    "```markdown filename=\"przepis.pdf\"\n" +
                                    "# Przepis\n\nTreść.\n" +
                                    "```",
                            ),
                        ),
                    ),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule
            .onNodeWithContentDescription(context.getString(R.string.file_card_save_pdf))
            .assertExists()
        composeRule
            .onNodeWithContentDescription(context.getString(R.string.file_card_preview))
            .assertDoesNotExist()
        composeRule
            .onNodeWithContentDescription(context.getString(R.string.code_block_copy))
            .assertDoesNotExist()
    }

    @Test
    fun fileCardExpandsToPreview() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = ChatUiState(
                        history = sampleHistory(),
                        modelLabel = "Mock Fast",
                        messages = listOf(
                            UiMessage(
                                id = "file-1",
                                role = ChatRole.ASSISTANT,
                                text = "Gotowe.\n\n" +
                                    "```markdown filename=\"Promptly-Project.md\"\n" +
                                    "# Promptly\n\nNowa zawartość pliku.\n" +
                                    "```",
                            ),
                        ),
                    ),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule
            .onNodeWithContentDescription(context.getString(R.string.file_card_preview))
            .performClick()
        composeRule
            .onNodeWithContentDescription(context.getString(R.string.file_card_hide))
            .assertExists()
        composeRule
            .onNodeWithText("Nowa zawartość pliku.", substring = true)
            .assertExists()
    }

    @Test
    @Config(qualifiers = "w411dp-h3000dp-xxhdpi")
    fun settingsAboutDark() {
        capture("settings-about-dark", ThemeMode.DARK) {
            SettingsScreen(state = settingsState(ThemeMode.DARK, languageTag = "pl"))
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h3800dp-xxhdpi")
    fun aboutSectionShowsAppInfoPanelAndFooter() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(state = settingsState(ThemeMode.LIGHT))
            }
        }
        composeRule.waitForIdle()
        val state = settingsState(ThemeMode.LIGHT)
        composeRule
            .onNodeWithText(context.getString(R.string.copyright_author))
            .assertExists()
        composeRule
            .onNodeWithText(context.getString(R.string.app_name))
            .assertExists()
        composeRule
            .onNodeWithText(context.getString(R.string.about_body))
            .assertExists()
        composeRule
            .onNodeWithText(
                context.getString(
                    R.string.about_build_footer,
                    state.buildId,
                    state.phase,
                ),
            )
            .assertExists()
        composeRule
            .onNodeWithText(context.getString(R.string.section_info).uppercase())
            .assertExists()
    }

    @Test
    @Config(qualifiers = "w411dp-h1700dp-xxhdpi")
    fun settingsConnectedDark() {
        capture("settings-connected-dark", ThemeMode.DARK) {
            SettingsScreen(
                state = settingsState(ThemeMode.DARK, connected = true),
            )
        }
    }

    @Test
    fun newChatIconPreview() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                Row(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.background)
                        .padding(24.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_new_chat),
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .background(
                                MaterialTheme.colorScheme.primary,
                                RoundedCornerShape(14.dp),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_new_chat),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                            tint = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                    Icon(
                        painter = painterResource(R.drawable.ic_new_chat),
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/screenshots/new-chat-icon-preview-v33-square-plus.png")
    }

    @Test
    fun settingsLight() {
        capture("settings-light", ThemeMode.LIGHT) {
            SettingsScreen(state = settingsState(ThemeMode.LIGHT))
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h3800dp-xxhdpi")
    fun settingsGroupsChatAndGraphicsInOrder() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(state = settingsState(ThemeMode.LIGHT, connected = true))
            }
        }
        composeRule.waitForIdle()

        val orderedNodes = listOf(
            composeRule.onNodeWithText(context.getString(R.string.section_chat).uppercase()),
            composeRule.onNodeWithText(context.getString(R.string.default_chat_model)),
            composeRule.onNodeWithText(context.getString(R.string.chat_image_tools)),
            composeRule.onNodeWithText(context.getString(R.string.chat_image_model)),
            composeRule.onNodeWithText(context.getString(R.string.web_search_default)),
            composeRule.onNodeWithTag("effort_default_toggle"),
            composeRule.onNodeWithText(context.getString(R.string.section_graphics).uppercase()),
            composeRule.onNodeWithText(context.getString(R.string.default_image_model)),
            composeRule.onNodeWithText(context.getString(R.string.image_intent_llm)),
            composeRule.onNodeWithText(context.getString(R.string.image_router_model)),
        )
        val tops = orderedNodes.map { it.fetchSemanticsNode().boundsInRoot.top }
        for (index in 0 until tops.lastIndex) {
            assertTrue(
                "Expected node $index above node ${index + 1}",
                tops[index] < tops[index + 1],
            )
        }
    }

    @Test
    fun chatImageToolsToggleCallsCallback() {
        var enabled: Boolean? = null
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(
                    state = settingsState(ThemeMode.LIGHT).copy(
                        chatImageToolsEnabled = true,
                    ),
                    onChatImageToolsEnabledChange = { enabled = it },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_image_tools_switch").performClick()
        composeRule.waitForIdle()
        assertEquals(false, enabled)
        composeRule
            .onNodeWithText(context.getString(R.string.chat_image_tools))
            .assertExists()
    }

    @Test
    @Config(qualifiers = "w411dp-h3000dp-xxhdpi")
    fun imageIntentLlmToggleCallsCallback() {
        var enabled: Boolean? = null
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(
                    state = settingsState(ThemeMode.LIGHT).copy(
                        imageIntentLlmRouterEnabled = false,
                    ),
                    onImageIntentLlmRouterEnabledChange = { enabled = it },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("image_intent_llm_switch").performClick()
        composeRule.waitForIdle()
        assertEquals(true, enabled)
        composeRule
            .onNodeWithText(context.getString(R.string.image_intent_llm))
            .assertExists()
    }

    @Test
    @Config(qualifiers = "w411dp-h3800dp-xxhdpi")
    fun dedicatedGraphicsModelTogglesCallCallbacks() {
        var chatImageEnabled: Boolean? = null
        var routerEnabled: Boolean? = null
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(
                    state = settingsState(ThemeMode.LIGHT),
                    onChatImageModelEnabledChange = { chatImageEnabled = it },
                    onImageRouterModelEnabledChange = { routerEnabled = it },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_image_model_switch").performClick()
        composeRule.waitForIdle()
        assertEquals(true, chatImageEnabled)
        composeRule.onNodeWithTag("image_router_model_switch").performClick()
        composeRule.waitForIdle()
        assertEquals(true, routerEnabled)
    }

    @Test
    fun generatedImageSourceLight() {
        capture("generated-image-source-light", ThemeMode.LIGHT) {
            ChatScreen(
                state = imageConversationState().copy(
                    messages = listOf(
                        UiMessage(
                            id = "1",
                            role = ChatRole.USER,
                            text = "Zielony słoń na deskorolce",
                        ),
                        UiMessage(
                            id = "2",
                            role = ChatRole.ASSISTANT,
                            text = "Wygenerowałem obraz.",
                            attachments = listOf(
                                UiAttachment(
                                    id = "image-1",
                                    kind = AttachmentKind.IMAGE,
                                    displayName = "generated-1.png",
                                    mimeType = "image/png",
                                    sizeBytes = 512,
                                    imageBytes = samplePng(),
                                    sourceLabel = "Nano Banana 3 · Google Gemini",
                                ),
                            ),
                        ),
                    ),
                ),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun generatedImageShowsProviderAttribution() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = imageConversationState().copy(
                        messages = listOf(
                            UiMessage(
                                id = "1",
                                role = ChatRole.USER,
                                text = "Zielony słoń na deskorolce",
                            ),
                            UiMessage(
                                id = "2",
                                role = ChatRole.ASSISTANT,
                                attachments = listOf(
                                    UiAttachment(
                                        id = "image-1",
                                        kind = AttachmentKind.IMAGE,
                                        displayName = "generated-1.png",
                                        mimeType = "image/png",
                                        sizeBytes = 512,
                                        imageBytes = samplePng(),
                                        sourceLabel = "Nano Banana 3 · Google Gemini",
                                    ),
                                ),
                            ),
                        ),
                    ),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Nano Banana 3 · Google Gemini").assertExists()
        composeRule.onNodeWithTag("generated_image_source").assertExists()
    }

    @Test
    fun imageIntentEditStatusLight() {
        capture("image-intent-edit-light", ThemeMode.LIGHT) {
            ChatScreen(
                state = imageConversationState().copy(
                    mode = ComposerMode.IMAGE,
                    imageDraft = "zmień hulajnogę na rower",
                    imageIntentPreview = ImagePromptIntent.EDIT,
                ),
                initiallyExpandedImageComposer = true,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun imageIntentAmbiguousChoiceCallsCallbacks() {
        var choseEdit = false
        var choseNew = false
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = imageConversationState().copy(
                        mode = ComposerMode.IMAGE,
                        imageDraft = "a teraz pies na łące",
                        imageIntentPreview = ImagePromptIntent.AMBIGUOUS,
                    ),
                    onChooseEditImageIntent = { choseEdit = true },
                    onChooseNewImageIntent = { choseNew = true },
                    initiallyExpandedImageComposer = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("image_intent_choose_edit").performClick()
        composeRule.waitForIdle()
        assertEquals(true, choseEdit)
        composeRule.onNodeWithTag("image_intent_choose_new").performClick()
        composeRule.waitForIdle()
        assertEquals(true, choseNew)
        composeRule
            .onNodeWithText(context.getString(R.string.image_intent_ambiguous))
            .assertExists()
    }

    @Test
    fun imageToolConfirmationLight() {
        capture("chat-image-tool-confirm-light", ThemeMode.LIGHT) {
            ChatScreen(
                state = conversationState().copy(
                    pendingImageToolConfirmation = ImageToolConfirmation(
                        prompt = "A red bicycle at sunset",
                        modelLabel = "GPT Image 2.5 Flare",
                        estimatedCostUsd = 0.132,
                        aspectRatio = "16:9",
                        resolution = "2K",
                    ),
                ),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun imageToolConfirmationCallsCallbacks() {
        var confirmed = false
        var cancelled = false
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = conversationState().copy(
                        pendingImageToolConfirmation = ImageToolConfirmation(
                            prompt = "A red bicycle at sunset",
                            modelLabel = "GPT Image 2.5 Flare",
                            estimatedCostUsd = 0.132,
                            aspectRatio = "16:9",
                            resolution = "2K",
                        ),
                    ),
                    onConfirmImageTool = { confirmed = true },
                    onCancelImageTool = { cancelled = true },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule
            .onNodeWithText(context.getString(R.string.image_generate))
            .performClick()
        composeRule.waitForIdle()
        assertEquals(true, confirmed)

        composeRule
            .onNodeWithText(context.getString(R.string.cancel))
            .performClick()
        composeRule.waitForIdle()
        assertEquals(true, cancelled)
    }

    @Test
    fun toolStatusIsShownAboveComposer() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = conversationState().copy(
                        toolStatus = "Generating image with GPT Image 2.5 Flare…",
                    ),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tool_status").assertExists()
    }

    @Test
    fun settingsConnectedLight() {
        capture("settings-connected-light", ThemeMode.LIGHT) {
            SettingsScreen(state = settingsState(ThemeMode.LIGHT, connected = true))
        }
    }

    @Test
    fun pendingAttachmentsDark() {
        capture("chat-attachments-dark", ThemeMode.DARK) {
            ChatScreen(
                state = ChatUiState(
                    history = sampleHistory(),
                    draft = "Analyze the screenshot and notes",
                    pendingAttachments = sampleAttachments(),
                ),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun messageAttachmentsLight() {
        capture("chat-message-attachments-light", ThemeMode.LIGHT) {
            ChatScreen(
                state = ChatUiState(
                    history = sampleHistory(),
                    messages = listOf(
                        UiMessage(
                            id = "1",
                            role = ChatRole.USER,
                            text = "Analyze the screenshot and notes",
                            attachments = sampleAttachments(),
                        ),
                        UiMessage(
                            id = "2",
                            role = ChatRole.ASSISTANT,
                            text = context.getString(R.string.sample_assistant_1),
                        ),
                    ),
                ),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h1500dp-xxhdpi")
    fun richMessageLight() {
        capture("chat-rich-light", ThemeMode.LIGHT) {
            ChatScreen(
                state = richState(),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h1500dp-xxhdpi")
    fun richMessageDark() {
        capture("chat-rich-dark", ThemeMode.DARK) {
            ChatScreen(
                state = richState(),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    @Config(qualifiers = "pl-rPL-w360dp-h1700dp-xxhdpi")
    fun richMessageCompactPolishDark() {
        capture("chat-rich-compact-pl-dark", ThemeMode.DARK) {
            ChatScreen(
                state = richState(),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun streamingCodeBlockLight() {
        capture("chat-streaming-code-light", ThemeMode.LIGHT) {
            ChatScreen(
                state = ChatUiState(
                    history = sampleHistory(),
                    messages = listOf(
                        UiMessage(
                            id = "1",
                            role = ChatRole.USER,
                            text = "Write a Kotlin function.",
                        ),
                        UiMessage(
                            id = "2",
                            role = ChatRole.ASSISTANT,
                            text = "Here is the code:\n\n```kotlin\nfun main() {",
                        ),
                    ),
                ),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h1500dp-xxhdpi")
    fun codeBlockCopyWritesToClipboard() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = richState(),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule
            .onNodeWithContentDescription(context.getString(R.string.code_block_copy))
            .performClick()
        composeRule.waitForIdle()
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        assertEquals(
            richCode,
            clipboard.primaryClip?.getItemAt(0)?.text?.toString(),
        )
    }

    @Test
    fun settingsDark() {
        capture("settings-dark", ThemeMode.DARK) {
            SettingsScreen(
                state = settingsState(ThemeMode.DARK, languageTag = "pl"),
            )
        }
    }
    private fun reasoningState(showReasoning: Boolean = true): ChatUiState = ChatUiState(
        history = sampleHistory(),
        selectedConversationId = "history-1",
        messages = listOf(
            UiMessage(
                id = "1",
                role = ChatRole.USER,
                text = "Explain the trade-offs briefly.",
            ),
            UiMessage(
                id = "2",
                role = ChatRole.ASSISTANT,
                text = "Option A is faster, while option B is easier to maintain.",
                reasoning = "Compare latency, complexity and maintenance cost before answering.",
                usage = MessageUsage(
                    inputTokens = 1240,
                    outputTokens = 86,
                    elapsedMs = 2400,
                    costUsd = 0.00124,
                ),
            ),
        ),
        showReasoning = showReasoning,
        effort = EffortLevel.MEDIUM,
        isReady = true,
    )

    private fun markdownEditorState(): ChatUiState = ChatUiState(
        history = sampleHistory(),
        selectedConversationId = "history-1",
        messages = listOf(
            UiMessage(
                id = "1",
                role = ChatRole.USER,
                text = "Create a short plan in notes.md",
            ),
            UiMessage(
                id = "2",
                role = ChatRole.ASSISTANT,
                text = "Here is the file:\n\n````markdown filename=\"notes.md\"\n# Plan\n\n- First step\n- Second step\n````",
            ),
        ),
        effort = EffortLevel.MEDIUM,
        isReady = true,
    )

    private fun sampleWorkspaceState(): WorkspaceUiState = WorkspaceUiState(
        documents = listOf(
            WorkspaceDocument("notes.md", 512, 1710000000000L),
            WorkspaceDocument("plan.md", 2048, 1710003600000L),
            WorkspaceDocument("przepis.md", 1024, 1709996400000L),
        ),
        isLoading = false,
    )

    @Test
    fun messageActionsCallCallbacksViaLongPressMenu() {
        var regenerated = false
        var editedId: String? = null
        var editedText: String? = null
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = conversationState(),
                    onRegenerateLastResponse = { regenerated = true },
                    onEditLastUserMessage = { id, text ->
                        editedId = id
                        editedText = text
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("regenerate_last_response").assertDoesNotExist()
        composeRule.onNodeWithTag("edit_last_message").assertDoesNotExist()

        composeRule.onNodeWithTag("message_bubble_4").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("message_menu_regenerate").performClick()
        composeRule.waitForIdle()
        assertTrue(regenerated)

        composeRule.onNodeWithTag("message_bubble_3").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("message_menu_edit").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("edit_message_field").performTextReplacement("Edited question")
        composeRule.onNodeWithTag("edit_message_save").performClick()
        composeRule.waitForIdle()
        assertEquals("3", editedId)
        assertEquals("Edited question", editedText)
    }

    @Test
    fun messageMenuShowsOnlyAllowedActions() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = conversationState(),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("message_bubble_2").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("message_menu_copy").assertExists()
        composeRule.onNodeWithTag("message_menu_regenerate").assertDoesNotExist()
        composeRule.onNodeWithTag("message_menu_edit").assertDoesNotExist()
        composeRule.onNodeWithTag("message_menu_copy").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("message_bubble_3").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("message_menu_copy").assertExists()
        composeRule.onNodeWithTag("message_menu_edit").assertExists()
        composeRule.onNodeWithTag("message_menu_regenerate").assertDoesNotExist()
        composeRule.onNodeWithTag("message_menu_edit").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("edit_message_save").assertExists()
    }

    @Test
    fun messageCopyLongPressWritesClipboard() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = conversationState(),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("message_bubble_3").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("message_menu_copy").performClick()
        composeRule.waitForIdle()
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        assertEquals(
            context.getString(R.string.sample_user_2),
            clipboard.primaryClip?.getItemAt(0)?.text?.toString(),
        )
    }

    @Test
    fun messageTapExpandsMetricsAndOnlyOneAtATime() {
        val state = ChatUiState(
            history = sampleHistory(),
            selectedConversationId = "history-1",
            messages = listOf(
                UiMessage(id = "1", role = ChatRole.USER, text = "First question"),
                UiMessage(
                    id = "2",
                    role = ChatRole.ASSISTANT,
                    text = "First answer",
                    usage = MessageUsage(10, 5, 1_000, 0.001),
                ),
                UiMessage(id = "3", role = ChatRole.USER, text = "Second question"),
                UiMessage(
                    id = "4",
                    role = ChatRole.ASSISTANT,
                    text = "Second answer",
                    usage = MessageUsage(20, 6, 2_000, 0.002),
                ),
            ),
            effort = EffortLevel.MEDIUM,
            isReady = true,
        )
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = state,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("message_metrics").assertDoesNotExist()

        composeRule.onNodeWithTag("message_bubble_2").performClick()
        composeRule.waitForIdle()
        assertEquals(1, composeRule.onAllNodesWithTag("message_metrics").fetchSemanticsNodes().size)

        composeRule.onNodeWithTag("message_bubble_4").performClick()
        composeRule.waitForIdle()
        assertEquals(1, composeRule.onAllNodesWithTag("message_metrics").fetchSemanticsNodes().size)

        composeRule.onNodeWithTag("message_bubble_4").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("message_metrics").assertDoesNotExist()
    }

    @Test
    fun reasoningAndMetricsLight() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = reasoningState(),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("message_metrics").assertDoesNotExist()
        composeRule.onNodeWithTag("message_bubble_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("message_metrics").assertExists()
        composeRule.onRoot().captureRoboImage(
            "build/screenshots/chat-reasoning-metrics-light.png",
        )
    }

    @Test
    fun reasoningAndMetricsDark() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.DARK) {
                ChatScreen(
                    state = reasoningState(),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("message_bubble_2").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            "build/screenshots/chat-reasoning-metrics-dark.png",
        )
    }

    @Test
    @Config(qualifiers = "pl-rPL-w411dp-h1100dp-xxhdpi")
    fun reasoningAndMetricsPolishDark() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.DARK) {
                ChatScreen(
                    state = reasoningState().copy(
                        messages = listOf(
                            UiMessage(
                                id = "1",
                                role = ChatRole.USER,
                                text = "Krótko wyjaśnij kompromisy.",
                            ),
                            UiMessage(
                                id = "2",
                                role = ChatRole.ASSISTANT,
                                text = "Opcja A jest szybsza, a opcja B łatwiejsza w utrzymaniu.",
                                reasoning = "Porównaj opóźnienie, złożoność i koszt utrzymania.",
                                usage = MessageUsage(
                                    inputTokens = 1240,
                                    outputTokens = 86,
                                    elapsedMs = 2400,
                                    costUsd = 0.00124,
                                ),
                            ),
                        ),
                    ),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("message_bubble_2").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            "build/screenshots/chat-reasoning-metrics-pl-dark.png",
        )
    }

    @Test
    fun reasoningPanelHiddenWhenDisabled() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = reasoningState(showReasoning = false),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("message_reasoning").assertDoesNotExist()
        composeRule.onNodeWithTag("message_metrics").assertDoesNotExist()
        composeRule.onNodeWithTag("message_bubble_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("message_metrics").assertExists()
    }

    @Test
    fun fileCardOpensMarkdownEditorAndPreviews() {
        var savedName: String? = null
        var savedContent: String? = null
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = markdownEditorState(),
                    onSaveToWorkspace = { name, content ->
                        savedName = name
                        savedContent = content
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("file_card_edit").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("markdown_preview").assertExists()
        composeRule.onNodeWithTag("markdown_format_toolbar").assertDoesNotExist()
        clickEditorFabAction("editor_action_toggle_preview")
        composeRule.onNodeWithTag("markdown_editor_input").assertExists()
        composeRule.onNodeWithTag("markdown_format_toolbar").assertExists()
        composeRule.onNodeWithTag("markdown_editor_input").performTextReplacement("# Edited plan")
        clickEditorFabAction("editor_action_toggle_preview")
        composeRule.onNodeWithTag("markdown_preview").assertExists()
        clickEditorFabAction("editor_action_save")
        assertEquals("notes.md", savedName)
        assertEquals("# Edited plan", savedContent)
    }

    @Test
    fun markdownEditorPreviewLight() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = markdownEditorState(),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("file_card_edit").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            "build/screenshots/markdown-editor-preview-light.png",
        )
    }

    @Test
    fun markdownEditorPreviewDark() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.DARK) {
                ChatScreen(
                    state = markdownEditorState(),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("file_card_edit").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            "build/screenshots/markdown-editor-preview-dark.png",
        )
    }

    @Test
    fun markdownEditorToolbarFormatsLinesAndPreviewHidesIt() {
        var content by mutableStateOf("Title")
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                WorkspaceScreen(
                    initialPreviewOverride = false,
                    state = WorkspaceUiState(
                        editingName = "doc.md",
                        editingContent = content,
                        isDirty = true,
                    ),
                    onEditorContentChange = { content = it },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("markdown_format_toolbar").assertExists()
        composeRule.onNodeWithTag("editor_toolbar_heading").performClick()
        composeRule.waitForIdle()
        assertEquals("# Title", content)

        composeRule.onNodeWithTag("markdown_editor_input").performTextReplacement("Item")
        composeRule.onNodeWithTag("editor_toolbar_bullet").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("- Item", content)

        composeRule.onNodeWithTag("markdown_editor_input").performTextReplacement("Item")
        composeRule.onNodeWithTag("editor_toolbar_numbered").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("1. Item", content)

        composeRule.onNodeWithTag("markdown_editor_input").performTextReplacement("Item")
        composeRule.onNodeWithTag("editor_toolbar_quote").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("> Item", content)

        composeRule.onNodeWithTag("markdown_editor_input").performTextReplacement("")
        composeRule.onNodeWithTag("editor_toolbar_bold").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("markdown_editor_input").performTextInput("abc")
        composeRule.waitForIdle()
        assertEquals("**abc**", content)

        clickEditorFabAction("editor_action_toggle_preview")
        composeRule.onNodeWithTag("markdown_format_toolbar").assertDoesNotExist()
        composeRule.onNodeWithTag("markdown_preview").assertExists()
        clickEditorFabAction("editor_action_toggle_preview")
        composeRule.onNodeWithTag("markdown_format_toolbar").assertExists()
    }

    @Test
    fun markdownEditorFabSearchAndAppearance() {
        var content by mutableStateOf("jeden dwa jeden")
        var fontSize by mutableStateOf(14f)
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                WorkspaceScreen(
                    initialPreviewOverride = false,
                    state = WorkspaceUiState(
                        editingName = "doc.md",
                        editingContent = content,
                        editorFontSize = fontSize,
                        isDirty = true,
                    ),
                    onEditorContentChange = { content = it },
                    onEditorFontSizeChange = { fontSize = it },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("markdown_editor_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("editor_action_search").assertExists()
        composeRule.onNodeWithTag("editor_action_appearance").assertExists()
        composeRule.onNodeWithTag("editor_action_search").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("editor_header_search_row").assertExists()
        composeRule.onNodeWithTag("editor_search_field").performTextInput("jeden")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("1/2").assertExists()
        composeRule.onNodeWithTag("editor_search_next").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("2/2").assertExists()
        composeRule.onNodeWithTag("editor_search_close").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("editor_search_field").assertDoesNotExist()

        clickEditorFabAction("editor_action_appearance")
        composeRule.onNodeWithTag("editor_font_increase").performClick()
        composeRule.waitForIdle()
        assertEquals(15f, fontSize)
        composeRule.onNodeWithTag("editor_font_reset").performClick()
        composeRule.waitForIdle()
        assertEquals(14f, fontSize)
        composeRule.onNodeWithTag("editor_appearance_close").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun markdownEditorSearchKeepsPreviewModeAndHidesToolbar() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                WorkspaceScreen(
                    initialPreviewOverride = false,
                    state = WorkspaceUiState(
                        editingName = "plan.md",
                        editingContent = "Plan kroku\n\nDrugi plan",
                    ),
                )
            }
        }
        composeRule.waitForIdle()
        clickEditorFabAction("editor_action_toggle_preview")
        composeRule.onNodeWithTag("markdown_preview").assertExists()
        composeRule.onNodeWithTag("markdown_format_toolbar").assertDoesNotExist()

        clickEditorFabAction("editor_action_search")
        composeRule.onNodeWithTag("editor_header_search_row").assertExists()
        composeRule.onNodeWithTag("markdown_preview").assertExists()
        composeRule.onNodeWithTag("markdown_format_toolbar").assertDoesNotExist()
        composeRule.onNodeWithTag("editor_search_field").performTextInput("plan")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("1/2").assertExists()
        composeRule.onNodeWithTag("editor_search_next").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("2/2").assertExists()
        composeRule.onNodeWithTag("markdown_preview").assertExists()
        composeRule.onNodeWithTag("markdown_format_toolbar").assertDoesNotExist()
        composeRule.onNodeWithTag("editor_search_close").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("markdown_preview").assertExists()
        composeRule.onNodeWithTag("markdown_format_toolbar").assertDoesNotExist()
    }

    @Test
    fun editorSearchIsHeaderExtensionAndHeaderIsBlurredBehindMenu() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.DARK) {
                WorkspaceScreen(
                    initialPreviewOverride = false,
                    state = WorkspaceUiState(
                        editingName = "plan.md",
                        editingContent = "# Plan\n\nTreść dokumentu",
                    ),
                )
            }
        }
        composeRule.waitForIdle()
        clickEditorFabAction("editor_action_search")
        val rootWidth = composeRule.onRoot().fetchSemanticsNode().boundsInRoot.width
        val searchBounds = composeRule.onNodeWithTag("editor_header_search_row")
            .fetchSemanticsNode().boundsInRoot
        assertEquals(rootWidth, searchBounds.width, 0.5f)
        composeRule.onNodeWithTag("editor_search_close").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("markdown_editor_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("editor_fab_scrim").assertExists()
    }

    @Test
    fun workspaceEditorFabActionsCallCallbacks() {
        var saved = false
        var favorite: String? = null
        var renamed: Pair<String, String>? = null
        var deleted: String? = null
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                WorkspaceScreen(
                    initialPreviewOverride = false,
                    state = sampleWorkspaceState().copy(
                        editingName = "plan.md",
                        editingContent = "# Plan",
                        isDirty = true,
                        favorites = setOf("plan.md"),
                    ),
                    onSave = { saved = true },
                    onToggleFavorite = { favorite = it },
                    onRename = { old, new -> renamed = old to new },
                    onDelete = { deleted = it },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("markdown_format_toolbar").assertExists()
        composeRule.onNodeWithTag("workspace_editor_save").assertDoesNotExist()
        clickEditorFabAction("editor_action_save")
        assertTrue(saved)

        clickEditorFabAction("editor_action_favorite")
        assertEquals("plan.md", favorite)

        clickEditorFabAction("editor_action_export")
        composeRule.onNodeWithTag("editor_export_pdf").assertExists()
        composeRule.onNodeWithTag("editor_export_share_md").assertExists()
        Espresso.pressBack()
        composeRule.waitForIdle()

        clickEditorFabAction("editor_action_rename")
        composeRule.onNodeWithTag("workspace_rename_field").performTextReplacement("nowy.md")
        composeRule.onNodeWithText(context.getString(R.string.save)).performClick()
        composeRule.waitForIdle()
        assertEquals("plan.md" to "nowy.md", renamed)

        clickEditorFabAction("editor_action_delete")
        composeRule.onNodeWithText(context.getString(R.string.delete)).performClick()
        composeRule.waitForIdle()
        assertEquals("plan.md", deleted)
    }

    @Test
    fun workspaceListFavoriteActionCallsCallback() {
        var toggled: String? = null
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                WorkspaceScreen(
                    initialPreviewOverride = false,
                    state = sampleWorkspaceState().copy(favorites = setOf("notes.md")),
                    onToggleFavorite = { toggled = it },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("workspace_favorite_notes.md", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("workspace_menu_plan.md").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(context.getString(R.string.editor_favorite_add)).performClick()
        composeRule.waitForIdle()
        assertEquals("plan.md", toggled)
    }

    @Test
    fun editorToolbarScrollShowsWholeIconsAndFixedExtend() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                WorkspaceScreen(
                    initialPreviewOverride = false,
                    state = WorkspaceUiState(
                        editingName = "doc.md",
                        editingContent = "test",
                        editorToolbarLayout = EditorToolbarLayout.SCROLL,
                    ),
                )
            }
        }
        composeRule.waitForIdle()
        val toolbarTags = listOf(
            "editor_toolbar_cut",
            "editor_toolbar_copy",
            "editor_toolbar_paste",
            "editor_toolbar_bold",
            "editor_toolbar_italic",
            "editor_toolbar_heading",
            "editor_toolbar_bullet",
            "editor_toolbar_inline_code",
            "editor_toolbar_link",
            "editor_toolbar_strikethrough",
            "editor_toolbar_numbered",
            "editor_toolbar_quote",
            "editor_toolbar_code_block",
        )
        val fullButtonWidth = composeRule.onNodeWithTag("editor_toolbar_heading")
            .fetchSemanticsNode().boundsInRoot.width
        fun assertNoPartialIcons(phase: String) {
            val viewport = composeRule.onNodeWithTag("editor_toolbar_scroll")
                .fetchSemanticsNode().boundsInRoot
            toolbarTags.forEach { tag ->
                val bounds = composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
                val fullyVisible = kotlin.math.abs(bounds.width - fullButtonWidth) <= 0.5f &&
                    bounds.left >= viewport.left - 0.5f &&
                    bounds.right <= viewport.right + 0.5f
                val fullyHidden = bounds.width <= 0.5f
                assertTrue(
                    "$phase $tag partially visible: $bounds vs $viewport",
                    fullyVisible || fullyHidden,
                )
            }
        }
        val scrollBounds = composeRule.onNodeWithTag("editor_toolbar_scroll")
            .fetchSemanticsNode().boundsInRoot
        val headingBounds = composeRule.onNodeWithTag("editor_toolbar_heading")
            .fetchSemanticsNode().boundsInRoot
        val bulletInitial = composeRule.onNodeWithTag("editor_toolbar_bullet")
            .fetchSemanticsNode().boundsInRoot
        val extendBounds = composeRule.onNodeWithTag("editor_toolbar_extend")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(headingBounds.right <= scrollBounds.right + 0.5f)
        assertTrue(bulletInitial.width <= 0.5f)
        assertTrue(extendBounds.width > 0.5f)
        assertTrue(extendBounds.left >= scrollBounds.right - 0.5f)
        assertNoPartialIcons("initial")

        composeRule.onNodeWithTag("editor_toolbar_scroll").performTouchInput {
            down(center)
            moveBy(androidx.compose.ui.geometry.Offset(-180f, 0f), delayMillis = 250)
            up()
        }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(1_500)
        composeRule.waitForIdle()
        assertNoPartialIcons("after drag")
        val extendAfterDrag = composeRule.onNodeWithTag("editor_toolbar_extend")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            kotlin.math.abs(extendAfterDrag.left - extendBounds.left) <= 0.5f &&
                kotlin.math.abs(extendAfterDrag.right - extendBounds.right) <= 0.5f,
        )

        composeRule.onNodeWithTag("editor_toolbar_code_block").performScrollTo()
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(1_500)
        composeRule.waitForIdle()
        val endScrollBounds = composeRule.onNodeWithTag("editor_toolbar_scroll")
            .fetchSemanticsNode().boundsInRoot
        val inlineCodeBounds = composeRule.onNodeWithTag("editor_toolbar_inline_code")
            .fetchSemanticsNode().boundsInRoot
        val codeBlockBounds = composeRule.onNodeWithTag("editor_toolbar_code_block")
            .fetchSemanticsNode().boundsInRoot
        val extendAtEnd = composeRule.onNodeWithTag("editor_toolbar_extend")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(inlineCodeBounds.width > 0.5f)
        assertTrue(inlineCodeBounds.left >= endScrollBounds.left - 0.5f)
        assertTrue(codeBlockBounds.width > 0.5f)
        assertTrue(codeBlockBounds.right <= endScrollBounds.right + 0.5f)
        assertTrue(extendAtEnd.left >= endScrollBounds.right - 0.5f)
        assertNoPartialIcons("at end")
    }

    @Test
    fun editorToolbarFixedExtendExpandsToAlignedSevenColumnGrid() {
        var layout by mutableStateOf(EditorToolbarLayout.SCROLL)
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                WorkspaceScreen(
                    initialPreviewOverride = false,
                    state = WorkspaceUiState(
                        editingName = "doc.md",
                        editingContent = "test",
                        editorToolbarLayout = layout,
                    ),
                    onEditorToolbarLayoutChange = { layout = it },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("editor_toolbar_scroll").assertExists()
        val topRow = listOf(
            "editor_toolbar_cut",
            "editor_toolbar_copy",
            "editor_toolbar_paste",
            "editor_toolbar_bold",
            "editor_toolbar_italic",
            "editor_toolbar_heading",
            "editor_toolbar_extend",
        )
        val initialTop = topRow.associateWith {
            composeRule.onNodeWithTag(it).fetchSemanticsNode().boundsInRoot
        }
        composeRule.onNodeWithTag("editor_toolbar_extend").assertExists()
        composeRule.onNodeWithTag("editor_toolbar_extend").performClick()
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.waitForIdle()
        assertEquals(EditorToolbarLayout.TWO_ROWS, layout)
        composeRule.onNodeWithTag("editor_toolbar_scroll").assertDoesNotExist()
        composeRule.onNodeWithTag("editor_toolbar_layout_scroll").assertDoesNotExist()
        topRow.forEach { tag ->
            val initial = initialTop.getValue(tag)
            val expanded = composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
            assertTrue(
                "$tag moved: $initial -> $expanded",
                kotlin.math.abs(initial.left - expanded.left) <= 0.5f &&
                    kotlin.math.abs(initial.top - expanded.top) <= 0.5f &&
                    kotlin.math.abs(initial.right - expanded.right) <= 0.5f &&
                    kotlin.math.abs(initial.bottom - expanded.bottom) <= 0.5f,
            )
        }
        val bottomRow = listOf(
            "editor_toolbar_bullet",
            "editor_toolbar_inline_code",
            "editor_toolbar_link",
            "editor_toolbar_strikethrough",
            "editor_toolbar_numbered",
            "editor_toolbar_quote",
            "editor_toolbar_code_block",
        )
        val boundsTop = topRow.map { composeRule.onNodeWithTag(it).fetchSemanticsNode().boundsInRoot }
        val boundsBottom = bottomRow.map {
            composeRule.onNodeWithTag(it).fetchSemanticsNode().boundsInRoot
        }
        topRow.indices.forEach { index ->
            val first = boundsTop[index]
            val second = boundsBottom[index]
            assertTrue(
                "${topRow[index]} vs ${bottomRow[index]} not aligned: $first vs $second",
                kotlin.math.abs(first.left - second.left) <= 1.5f &&
                    kotlin.math.abs(first.right - second.right) <= 1.5f &&
                    second.top > first.top,
            )
        }
        val centers = boundsTop.map { (it.left + it.right) / 2f }
        val gap = centers[1] - centers[0]
        centers.zipWithNext { left, right ->
            assertTrue("Grid columns uneven: $centers", kotlin.math.abs((right - left) - gap) <= 1f)
        }

        composeRule.onNodeWithTag("editor_toolbar_extend").performClick()
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.waitForIdle()
        assertEquals(EditorToolbarLayout.SCROLL, layout)
        composeRule.onNodeWithTag("editor_toolbar_scroll").assertExists()
        val collapsedExtend = composeRule.onNodeWithTag("editor_toolbar_extend")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(collapsedExtend.width > 0.5f)
        assertTrue(
            kotlin.math.abs(collapsedExtend.left - initialTop.getValue("editor_toolbar_extend").left) <= 0.5f,
        )
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-xxhdpi")
    fun editorToolbarTwoRowsFitsNarrowScreen() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                WorkspaceScreen(
                    initialPreviewOverride = false,
                    state = WorkspaceUiState(
                        editingName = "doc.md",
                        editingContent = "test",
                        editorToolbarLayout = EditorToolbarLayout.TWO_ROWS,
                    ),
                )
            }
        }
        composeRule.waitForIdle()
        val toolbarBounds = composeRule.onNodeWithTag("markdown_format_toolbar")
            .fetchSemanticsNode().boundsInRoot
        listOf(
            "editor_toolbar_cut",
            "editor_toolbar_copy",
            "editor_toolbar_paste",
            "editor_toolbar_bold",
            "editor_toolbar_italic",
            "editor_toolbar_heading",
            "editor_toolbar_bullet",
            "editor_toolbar_inline_code",
            "editor_toolbar_link",
            "editor_toolbar_strikethrough",
            "editor_toolbar_numbered",
            "editor_toolbar_quote",
            "editor_toolbar_code_block",
            "editor_toolbar_extend",
        ).forEach { tag ->
            val bounds = composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
            assertTrue("$tag out of toolbar: $bounds vs $toolbarBounds", bounds.width > 0.5f)
            assertTrue(
                "$tag clipped: $bounds vs $toolbarBounds",
                bounds.left >= toolbarBounds.left - 0.5f &&
                    bounds.right <= toolbarBounds.right + 0.5f,
            )
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h3000dp-xxhdpi")
    fun settingsEditorToolbarLayoutToggleChangesLayout() {
        var layout by mutableStateOf(EditorToolbarLayout.SCROLL)
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(
                    state = settingsState(ThemeMode.LIGHT).copy(
                        editorToolbarLayout = layout,
                    ),
                    onEditorToolbarLayoutChange = { layout = it },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(context.getString(R.string.editor_toolbar_scroll))
            .assertExists()
        composeRule.onNodeWithTag("editor_toolbar_layout_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(context.getString(R.string.editor_toolbar_two_rows))
            .performClick()
        composeRule.waitForIdle()
        assertEquals(EditorToolbarLayout.TWO_ROWS, layout)
        composeRule.onNodeWithText(context.getString(R.string.editor_toolbar_two_rows))
            .assertExists()
    }

    @Test
    @Config(qualifiers = "w411dp-h3000dp-xxhdpi")
    fun settingsResponseStyleChanges() {
        var style by mutableStateOf(AiResponseStyle.CLASSIC)
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(
                    state = settingsState(ThemeMode.LIGHT).copy(responseStyle = style),
                    onResponseStyleChange = { style = it },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(context.getString(R.string.response_style_classic))
            .assertExists()
        composeRule.onNodeWithTag("response_style_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(context.getString(R.string.response_style_expanded))
            .assertExists()
        composeRule.onNodeWithText(context.getString(R.string.response_style_plain))
            .performClick()
        composeRule.waitForIdle()
        assertEquals(AiResponseStyle.PLAIN, style)
    }

    @Test
    fun workspaceEditorTwoRowsLight() {
        capture("workspace-editor-two-rows-light", ThemeMode.LIGHT) {
            WorkspaceScreen(
                initialPreviewOverride = false,
                state = WorkspaceUiState(
                    editingName = "plan.md",
                    editingContent = "# Plan\n\n- Pierwszy krok\n- Drugi krok",
                    editorToolbarLayout = EditorToolbarLayout.TWO_ROWS,
                ),
            )
        }
    }

    @Test
    fun workspaceEditorTwoRowsDark() {
        capture("workspace-editor-two-rows-dark", ThemeMode.DARK) {
            WorkspaceScreen(
                initialPreviewOverride = false,
                state = WorkspaceUiState(
                    editingName = "plan.md",
                    editingContent = "# Plan\n\n- Pierwszy krok\n- Drugi krok",
                    editorToolbarLayout = EditorToolbarLayout.TWO_ROWS,
                ),
            )
        }
    }

    @Test
    @Config(qualifiers = "pl-rPL-w411dp-h891dp-xxhdpi")
    fun workspaceEditorTwoRowsPolishDark() {
        capture("workspace-editor-two-rows-pl-dark", ThemeMode.DARK) {
            WorkspaceScreen(
                initialPreviewOverride = false,
                state = WorkspaceUiState(
                    editingName = "plan.md",
                    editingContent = "# Plan\n\n- Pierwszy krok\n- Drugi krok",
                    editorToolbarLayout = EditorToolbarLayout.TWO_ROWS,
                ),
            )
        }
    }

    @Test
    fun workspaceMarkdownFileOpensInPreviewByDefault() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                WorkspaceScreen(
                    state = WorkspaceUiState(
                        editingName = "plan.md",
                        editingContent = "# Plan\n\n- Krok pierwszy",
                    ),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("markdown_preview").assertExists()
        composeRule.onNodeWithTag("markdown_format_toolbar").assertDoesNotExist()
        composeRule.onNodeWithTag("markdown_editor_input").assertDoesNotExist()
        clickEditorFabAction("editor_action_toggle_preview")
        composeRule.onNodeWithTag("markdown_editor_input").assertExists()
        composeRule.onNodeWithTag("markdown_format_toolbar").assertExists()
        composeRule.onNodeWithTag("markdown_preview").assertDoesNotExist()
    }

    @Test
    fun workspaceTxtOpensInEditModeByDefault() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                WorkspaceScreen(
                    state = WorkspaceUiState(
                        editingName = "notes.txt",
                        editingContent = "Plain text",
                    ),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("markdown_editor_input").assertExists()
        composeRule.onNodeWithTag("markdown_format_toolbar").assertExists()
    }

    @Test
    fun workspaceEmptyMarkdownOpensInEditModeByDefault() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                WorkspaceScreen(
                    state = WorkspaceUiState(
                        editingName = "empty.md",
                        editingContent = "",
                    ),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("markdown_editor_input").assertExists()
        composeRule.onNodeWithTag("markdown_format_toolbar").assertExists()
    }

    @Test
    fun workspaceDirtyEditorCloseShowsDialogCancelAndDiscard() {
        var closeCalls = 0
        var saveCloseCalls = 0
        var state by mutableStateOf(
            WorkspaceUiState(
                editingName = "plan.md",
                editingContent = "Changed",
                isDirty = true,
            ),
        )
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                WorkspaceScreen(
                    state = state,
                    onCloseEditor = {
                        closeCalls++
                        state = state.copy(editingName = null, editingContent = "", isDirty = false)
                    },
                    onSaveAndCloseEditor = {
                        saveCloseCalls++
                        state = state.copy(editingName = null, editingContent = "", isDirty = false)
                    },
                    initialPreviewOverride = false,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("workspace_editor_back").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("unsaved_changes_dialog").assertExists()
        composeRule.onNodeWithTag("workspace_editor_back").assertExists()
        composeRule.onNodeWithTag("unsaved_changes_cancel").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("unsaved_changes_dialog").assertDoesNotExist()
        composeRule.onNodeWithTag("markdown_editor_input").assertExists()
        assertEquals(0, closeCalls)
        assertEquals(0, saveCloseCalls)

        composeRule.onNodeWithTag("workspace_editor_back").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("unsaved_changes_discard").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("unsaved_changes_dialog").assertDoesNotExist()
        composeRule.onNodeWithTag("markdown_editor_input").assertDoesNotExist()
        assertEquals(1, closeCalls)
        assertEquals(0, saveCloseCalls)
    }

    @Test
    fun workspaceDirtyEditorCloseSaveInvokesSaveAndClose() {
        var closeCalls = 0
        var saveCloseCalls = 0
        var state by mutableStateOf(
            WorkspaceUiState(
                editingName = "plan.md",
                editingContent = "Changed",
                isDirty = true,
            ),
        )
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                WorkspaceScreen(
                    state = state,
                    onCloseEditor = { closeCalls++ },
                    onSaveAndCloseEditor = {
                        saveCloseCalls++
                        state = state.copy(editingName = null, editingContent = "", isDirty = false)
                    },
                    initialPreviewOverride = false,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("workspace_editor_back").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("unsaved_changes_dialog").assertExists()
        composeRule.onNodeWithTag("unsaved_changes_save").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("unsaved_changes_dialog").assertDoesNotExist()
        composeRule.onNodeWithTag("markdown_editor_input").assertDoesNotExist()
        assertEquals(0, closeCalls)
        assertEquals(1, saveCloseCalls)
    }

    @Test
    fun fileCardEditorPromptsForUnsavedChangesDiscardAndSave() {
        var savedName: String? = null
        var savedContent: String? = null
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                ChatScreen(
                    state = markdownEditorState(),
                    onSaveToWorkspace = { name, content ->
                        savedName = name
                        savedContent = content
                    },
                    openMarkdownInPreview = false,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("file_card_edit").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("markdown_editor_input").performTextReplacement("# Changed")
        composeRule.onNodeWithTag("markdown_editor_close").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("unsaved_changes_dialog").assertExists()
        composeRule.onNodeWithTag("unsaved_changes_cancel").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("unsaved_changes_dialog").assertDoesNotExist()
        composeRule.onNodeWithTag("markdown_editor_input").assertExists()

        composeRule.onNodeWithTag("markdown_editor_close").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("unsaved_changes_discard").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("markdown_editor_input").assertDoesNotExist()
        assertNull(savedName)

        composeRule.onNodeWithTag("file_card_edit").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("markdown_editor_input").performTextReplacement("# Changed")
        composeRule.onNodeWithTag("markdown_editor_close").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("unsaved_changes_save").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("markdown_editor_input").assertDoesNotExist()
        assertEquals("notes.md", savedName)
        assertEquals("# Changed", savedContent)
    }

    @Test
    fun workspaceEditorDefaultPreviewLight() {
        capture("workspace-editor-default-preview-light", ThemeMode.LIGHT) {
            WorkspaceScreen(
                state = sampleWorkspaceState().copy(
                    editingName = "plan.md",
                    editingContent = "# Plan\n\n- Pierwszy krok\n- Drugi krok",
                ),
            )
        }
    }

    @Test
    fun workspaceEditorDefaultPreviewDark() {
        capture("workspace-editor-default-preview-dark", ThemeMode.DARK) {
            WorkspaceScreen(
                state = sampleWorkspaceState().copy(
                    editingName = "plan.md",
                    editingContent = "# Plan\n\n- Pierwszy krok\n- Drugi krok",
                ),
            )
        }
    }

    @Test
    fun unsavedChangesDialogLight() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                WorkspaceScreen(
                    state = WorkspaceUiState(
                        editingName = "plan.md",
                        editingContent = "Changed",
                        isDirty = true,
                    ),
                    initialPreviewOverride = false,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("workspace_editor_back").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/screenshots/unsaved-changes-dialog-light.png")
    }

    @Test
    fun unsavedChangesDialogDark() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.DARK) {
                WorkspaceScreen(
                    state = WorkspaceUiState(
                        editingName = "plan.md",
                        editingContent = "Changed",
                        isDirty = true,
                    ),
                    initialPreviewOverride = false,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("workspace_editor_back").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/screenshots/unsaved-changes-dialog-dark.png")
    }

    @Test
    @Config(qualifiers = "pl-rPL-w411dp-h891dp-xxhdpi")
    fun unsavedChangesDialogPolishDark() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.DARK) {
                WorkspaceScreen(
                    state = WorkspaceUiState(
                        editingName = "plan.md",
                        editingContent = "Changed",
                        isDirty = true,
                    ),
                    initialPreviewOverride = false,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("workspace_editor_back").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            "build/screenshots/unsaved-changes-dialog-pl-dark.png",
        )
    }

    @Test
    fun workspaceEditorFabLight() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                WorkspaceScreen(
                    initialPreviewOverride = false,
                    state = sampleWorkspaceState().copy(
                        editingName = "plan.md",
                        editingContent = "# Plan\n\n- Pierwszy krok\n- Drugi krok",
                        favorites = setOf("plan.md"),
                    ),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("markdown_editor_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            "build/screenshots/workspace-editor-fab-light.png",
        )
    }

    @Test
    fun workspaceEditorFabDark() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.DARK) {
                WorkspaceScreen(
                    initialPreviewOverride = false,
                    state = sampleWorkspaceState().copy(
                        editingName = "plan.md",
                        editingContent = "# Plan\n\n- Pierwszy krok\n- Drugi krok",
                        favorites = setOf("plan.md"),
                    ),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("markdown_editor_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            "build/screenshots/workspace-editor-fab-dark.png",
        )
    }

    @Test
    @Config(qualifiers = "pl-rPL-w411dp-h891dp-xxhdpi")
    fun workspaceEditorFabPolishDark() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.DARK) {
                WorkspaceScreen(
                    initialPreviewOverride = false,
                    state = sampleWorkspaceState().copy(
                        editingName = "plan.md",
                        editingContent = "# Plan\n\n- Pierwszy krok\n- Drugi krok",
                        favorites = setOf("plan.md"),
                    ),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("markdown_editor_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            "build/screenshots/workspace-editor-fab-pl-dark.png",
        )
    }

    @Test
    fun workspaceEditorSearchLight() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                WorkspaceScreen(
                    initialPreviewOverride = false,
                    state = sampleWorkspaceState().copy(
                        editingName = "plan.md",
                        editingContent = "# Plan\n\n- Krok pierwszy\n- Krok drugi\n- Krok trzeci",
                    ),
                )
            }
        }
        composeRule.waitForIdle()
        clickEditorFabAction("editor_action_search")
        composeRule.onNodeWithTag("editor_search_field").performTextInput("Krok")
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            "build/screenshots/workspace-editor-search-light.png",
        )
    }

    @Test
    fun markdownEditorToolbarPastesClipboard() {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("test", "Świat"))
        var content by mutableStateOf("Hello ")
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                WorkspaceScreen(
                    initialPreviewOverride = false,
                    state = WorkspaceUiState(
                        editingName = "doc.md",
                        editingContent = content,
                        isDirty = true,
                    ),
                    onEditorContentChange = { content = it },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("markdown_editor_input").performTextReplacement("Hello ")
        composeRule.onNodeWithTag("editor_toolbar_paste").performClick()
        composeRule.waitForIdle()
        assertEquals("Hello Świat", content)
    }

    @Test
    fun markdownEditorToolbarStaysFixedWhenScrolling() {
        val longContent = (1..80).joinToString("\n") { "Linia $it — przykładowy tekst dokumentu." }
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.DARK) {
                WorkspaceScreen(
                    initialPreviewOverride = false,
                    state = WorkspaceUiState(
                        editingName = "doc.md",
                        editingContent = longContent,
                    ),
                )
            }
        }
        composeRule.waitForIdle()
        val toolbarBounds = composeRule.onNodeWithTag("markdown_format_toolbar")
            .fetchSemanticsNode().boundsInRoot
        val inputBounds = composeRule.onNodeWithTag("markdown_editor_input")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(inputBounds.top <= toolbarBounds.top)
        assertTrue(inputBounds.bottom >= toolbarBounds.bottom)

        composeRule.onNodeWithTag("markdown_editor_input").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        val afterScroll = composeRule.onNodeWithTag("markdown_format_toolbar")
            .fetchSemanticsNode().boundsInRoot
        assertEquals(toolbarBounds, afterScroll)
    }

    @Test
    fun workspaceEditorScrolledLight() {
        val longContent = buildString {
            appendLine("# Plan projektu")
            appendLine()
            repeat(30) { index ->
                appendLine("- Punkt ${index + 1}: przykładowa treść zadania do wykonania.")
            }
        }
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                WorkspaceScreen(
                    initialPreviewOverride = false,
                    state = sampleWorkspaceState().copy(
                        editingName = "plan.md",
                        editingContent = longContent,
                    ),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("markdown_editor_input").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            "build/screenshots/workspace-editor-scrolled-light.png",
        )
    }

    @Test
    fun workspaceFavoritesFilterTogglesAndShowsEmptyState() {
        var toggled = false
        var state by mutableStateOf(
            sampleWorkspaceState().copy(
                favorites = setOf("notes.md"),
                favoritesOnly = false,
            ),
        )
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                WorkspaceScreen(
                    initialPreviewOverride = false,
                    state = state,
                    onToggleFavoritesOnly = {
                        toggled = true
                        state = state.copy(favoritesOnly = !state.favoritesOnly)
                    },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("workspace_favorites_filter").performClick()
        composeRule.waitForIdle()
        assertTrue(toggled)
        assertTrue(state.favoritesOnly)
        composeRule.onNodeWithTag("workspace_favorites_filter")
            .assertExists()
    }

    @Test
    fun workspaceFavoritesEmptyState() {
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                WorkspaceScreen(
                    initialPreviewOverride = false,
                    state = sampleWorkspaceState().copy(
                        documents = emptyList(),
                        favoritesOnly = true,
                    ),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(context.getString(R.string.workspace_no_favorites))
            .assertExists()
    }

    @Test
    fun workspaceFavoritesFilterLight() {
        capture("workspace-favorites-filter-light", ThemeMode.LIGHT) {
            WorkspaceScreen(
                initialPreviewOverride = false,
                state = sampleWorkspaceState().copy(
                    documents = listOf(
                        WorkspaceDocument("notes.md", 512, 1710000000000L),
                    ),
                    favorites = setOf("notes.md"),
                    favoritesOnly = true,
                ),
            )
        }
    }

    @Test
    fun workspaceFavoritesFilterDark() {
        capture("workspace-favorites-filter-dark", ThemeMode.DARK) {
            WorkspaceScreen(
                initialPreviewOverride = false,
                state = sampleWorkspaceState().copy(
                    documents = listOf(
                        WorkspaceDocument("notes.md", 512, 1710000000000L),
                    ),
                    favorites = setOf("notes.md"),
                    favoritesOnly = true,
                ),
            )
        }
    }

    @Test
    @Config(qualifiers = "pl-rPL-w411dp-h891dp-xxhdpi")
    fun workspaceFavoritesFilterPolishDark() {
        capture("workspace-favorites-filter-pl-dark", ThemeMode.DARK) {
            WorkspaceScreen(
                initialPreviewOverride = false,
                state = sampleWorkspaceState().copy(
                    documents = listOf(
                        WorkspaceDocument("notatki.md", 512, 1710000000000L),
                    ),
                    favorites = setOf("notatki.md"),
                    favoritesOnly = true,
                ),
            )
        }
    }

    @Test
    fun workspaceLight() {
        capture("workspace-light", ThemeMode.LIGHT) {
            WorkspaceScreen(state = sampleWorkspaceState(), initialPreviewOverride = false)
        }
    }

    @Test
    fun workspaceDark() {
        capture("workspace-dark", ThemeMode.DARK) {
            WorkspaceScreen(state = sampleWorkspaceState(), initialPreviewOverride = false)
        }
    }

    @Test
    @Config(qualifiers = "pl-rPL-w411dp-h891dp-xxhdpi")
    fun workspacePolishDark() {
        capture("workspace-pl-dark", ThemeMode.DARK) {
            WorkspaceScreen(
                initialPreviewOverride = false,
                state = sampleWorkspaceState().copy(
                    documents = listOf(
                        WorkspaceDocument("notatki.md", 512, 1710000000000L),
                        WorkspaceDocument("plan.md", 2048, 1710003600000L),
                        WorkspaceDocument("przepis.md", 1024, 1709996400000L),
                    ),
                ),
            )
        }
    }

    @Test
    fun workspaceEditorLight() {
        capture("workspace-editor-light", ThemeMode.LIGHT) {
            WorkspaceScreen(
                initialPreviewOverride = false,
                state = sampleWorkspaceState().copy(
                    editingName = "plan.md",
                    editingContent = "# Plan\n\n- Pierwszy krok\n- Drugi krok",
                    isDirty = true,
                ),
            )
        }
    }

    @Test
    fun workspaceSearchAndActions() {
        var query = ""
        var newClicked = false
        var opened: String? = null
        var renamed: Pair<String, String>? = null
        var lastState by mutableStateOf(sampleWorkspaceState())
        composeRule.setContent {
            PromptlyTheme(themeMode = ThemeMode.LIGHT) {
                WorkspaceScreen(
                    initialPreviewOverride = false,
                    state = lastState,
                    onQueryChange = {
                        query = it
                        lastState = lastState.copy(query = it)
                    },
                    onNewDocument = { newClicked = true },
                    onOpenDocument = { opened = it },
                    onRename = { old, new -> renamed = old to new },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("workspace_search_field").assertDoesNotExist()
        composeRule.onNodeWithTag("workspace_search_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("workspace_search_field").performTextInput("plan")
        composeRule.waitForIdle()
        assertEquals("plan", query)

        composeRule.onNodeWithTag("workspace_new").performClick()
        composeRule.waitForIdle()
        assertTrue(newClicked)

        composeRule.onNodeWithText("notes.md").performClick()
        composeRule.waitForIdle()
        assertEquals("notes.md", opened)

        composeRule.onNodeWithTag("workspace_menu_notes.md").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(context.getString(R.string.rename)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("workspace_rename_field").performTextReplacement("renamed.md")
        composeRule.onNodeWithText(context.getString(R.string.save)).performClick()
        composeRule.waitForIdle()
        assertEquals("notes.md" to "renamed.md", renamed)
    }

}
