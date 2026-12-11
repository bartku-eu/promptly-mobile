package bartku.promptly.mobile.provider.demo

import bartku.promptly.mobile.core.domain.AccountIdentity
import bartku.promptly.mobile.core.domain.Capability
import bartku.promptly.mobile.core.domain.ChatRequest
import bartku.promptly.mobile.core.domain.ChatStreamEvent
import bartku.promptly.mobile.core.domain.ContentModality
import bartku.promptly.mobile.core.domain.ModelInfo
import bartku.promptly.mobile.core.domain.ProviderAdapter
import bartku.promptly.mobile.core.domain.ProviderCredentials
import bartku.promptly.mobile.core.domain.ProviderDescriptor
import bartku.promptly.mobile.core.domain.ProviderFailure
import bartku.promptly.mobile.core.domain.ProviderResult
import bartku.promptly.mobile.core.domain.Support
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

class DemoProviderAdapter(
    private val reply: () -> String,
) : ProviderAdapter {
    override val descriptor = ProviderDescriptor(
        id = PROVIDER_ID,
        displayName = "Promptly Demo",
        description = "Local demonstration provider. No network requests are made.",
        authMethods = emptyList(),
        isDevelopmentOnly = true,
    )

    override suspend fun validate(credentials: ProviderCredentials?): ProviderResult<AccountIdentity> =
        ProviderResult.Success(AccountIdentity(null, "Demo"))

    override suspend fun listModels(credentials: ProviderCredentials?): ProviderResult<List<ModelInfo>> =
        ProviderResult.Success(listOf(MODEL))

    override fun stream(
        request: ChatRequest,
        credentials: ProviderCredentials?,
    ): Flow<ChatStreamEvent> = flow {
        if (request.modelId != MODEL_ID) {
            emit(ChatStreamEvent.Failed(ProviderFailure.ModelUnavailable(request.modelId)))
            return@flow
        }
        emit(ChatStreamEvent.Started)
        reply().chunked(4).forEach { chunk ->
            emit(ChatStreamEvent.TextDelta(chunk))
            delay(16)
        }
        emit(ChatStreamEvent.Completed)
    }

    companion object {
        const val PROVIDER_ID = "demo"
        const val MODEL_ID = "demo-model"

        val MODEL = ModelInfo(
            providerId = PROVIDER_ID,
            modelId = MODEL_ID,
            displayName = "Demo model",
            description = "Local demonstration model",
            contextWindow = null,
            maxOutputTokens = null,
            inputModalities = setOf(ContentModality.TEXT),
            capabilities = mapOf(
                Capability.STREAMING to Support.SUPPORTED,
                Capability.REASONING to Support.UNKNOWN,
                Capability.VISION to Support.UNSUPPORTED,
                Capability.FILES to Support.UNSUPPORTED,
                Capability.PDF to Support.UNSUPPORTED,
            ),
        )
    }
}
