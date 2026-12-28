package bartku.promptly.mobile

import android.content.Context
import androidx.room.Room
import bartku.promptly.mobile.application.ChatService
import bartku.promptly.mobile.application.attachment.AttachmentProcessor
import bartku.promptly.mobile.application.notification.ResponseNotifier
import bartku.promptly.mobile.core.domain.ProviderRegistry
import bartku.promptly.mobile.core.network.HttpClients
import bartku.promptly.mobile.data.account.AccountRepository
import bartku.promptly.mobile.data.conversation.AttachmentStore
import bartku.promptly.mobile.data.conversation.ConversationRepository
import bartku.promptly.mobile.data.db.PromptlyDatabase
import bartku.promptly.mobile.data.model.ModelCatalogueRepository
import bartku.promptly.mobile.data.security.AndroidKeystoreCipher
import bartku.promptly.mobile.data.security.FileSecretStore
import bartku.promptly.mobile.data.settings.DraftRepository
import bartku.promptly.mobile.data.settings.SettingsRepository
import bartku.promptly.mobile.data.workspace.WorkspaceRepository
import bartku.promptly.mobile.provider.anthropic.AnthropicAdapter
import bartku.promptly.mobile.provider.gemini.GeminiAdapter
import bartku.promptly.mobile.provider.mock.MockProviderAdapter
import bartku.promptly.mobile.provider.openai.OpenAiAdapter
import bartku.promptly.mobile.provider.ollama.OllamaAdapter
import bartku.promptly.mobile.provider.opencode.OpenCodeAdapter
import bartku.promptly.mobile.provider.openrouter.OpenRouterAdapter
import java.io.File
import okhttp3.HttpUrl.Companion.toHttpUrl

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    private val database: PromptlyDatabase = Room.databaseBuilder(
        appContext,
        PromptlyDatabase::class.java,
        "promptly.db",
    )
        .addMigrations(
            PromptlyDatabase.MIGRATION_1_2,
            PromptlyDatabase.MIGRATION_2_3,
            PromptlyDatabase.MIGRATION_3_4,
            PromptlyDatabase.MIGRATION_4_5,
            PromptlyDatabase.MIGRATION_5_6,
            PromptlyDatabase.MIGRATION_6_7,
            PromptlyDatabase.MIGRATION_7_8,
            PromptlyDatabase.MIGRATION_8_9,
            PromptlyDatabase.MIGRATION_9_10,
            PromptlyDatabase.MIGRATION_10_11,
        )
        .build()

    private val secretStore = FileSecretStore(
        directory = File(appContext.filesDir, "secrets"),
        cipher = AndroidKeystoreCipher(),
    )

    val settingsRepository = SettingsRepository(appContext)
    val draftRepository = DraftRepository(appContext)
    val workspaceRepository = WorkspaceRepository(File(appContext.filesDir, "workspace"))
    val responseNotifier = ResponseNotifier(appContext)
    val attachmentProcessor = AttachmentProcessor(appContext)
    val attachmentStore = AttachmentStore(File(appContext.filesDir, "attachments"))
    val conversationRepository = ConversationRepository(
        database = database,
        attachmentStore = attachmentStore,
    )

    val providerRegistry = ProviderRegistry(
        listOf(
            OpenRouterAdapter(
                client = HttpClients.openRouter,
                baseUrl = "https://openrouter.ai/api/v1/".toHttpUrl(),
            ),
            OpenAiAdapter(
                client = HttpClients.openRouter,
                baseUrl = "https://api.openai.com/v1/".toHttpUrl(),
            ),
            AnthropicAdapter(
                client = HttpClients.openRouter,
                baseUrl = "https://api.anthropic.com/v1/".toHttpUrl(),
            ),
            GeminiAdapter(
                client = HttpClients.openRouter,
                baseUrl = "https://generativelanguage.googleapis.com/v1beta/".toHttpUrl(),
            ),
            OpenCodeAdapter(
                client = HttpClients.openRouter,
                inferenceBaseUrl = "https://opencode.ai/inference/".toHttpUrl(),
                consoleBaseUrl = "https://opencode.ai/console/".toHttpUrl(),
            ),
            OllamaAdapter(
                client = HttpClients.openRouter,
                baseUrl = "https://ollama.com/".toHttpUrl(),
            ),
            MockProviderAdapter { appContext.getString(R.string.mock_reply) },
        ),
    )

    val accountRepository = AccountRepository(
        accountDao = database.accountDao(),
        secretStore = secretStore,
        registry = providerRegistry,
    )

    val modelCatalogueRepository = ModelCatalogueRepository(
        modelDao = database.modelDao(),
        imageModelDao = database.imageModelDao(),
        registry = providerRegistry,
        accountRepository = accountRepository,
    )

    val chatService = ChatService(
        registry = providerRegistry,
        credentialsProvider = { accountId -> accountRepository.credentialsFor(accountId) },
    )
}
