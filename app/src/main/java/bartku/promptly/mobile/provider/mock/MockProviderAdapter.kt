package bartku.promptly.mobile.provider.mock

import bartku.promptly.mobile.core.domain.AccountIdentity
import bartku.promptly.mobile.core.domain.Capability
import bartku.promptly.mobile.core.domain.ChatRequest
import bartku.promptly.mobile.core.domain.ChatStreamEvent
import bartku.promptly.mobile.core.domain.ContentModality
import bartku.promptly.mobile.core.domain.EffortLevel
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

class MockProviderAdapter(
    private val reply: () -> String,
) : ProviderAdapter {
    override val descriptor = ProviderDescriptor(
        id = PROVIDER_ID,
        displayName = "Development mock",
        description = "Development-only provider for testing accounts and capabilities.",
        authMethods = listOf(bartku.promptly.mobile.core.domain.AuthMethod.API_KEY),
        isDevelopmentOnly = true,
    )

    override suspend fun validate(credentials: ProviderCredentials?): ProviderResult<AccountIdentity> {
        val key = (credentials as? ProviderCredentials.ApiKey)?.key?.trim()
        return when {
            key.isNullOrEmpty() -> ProviderResult.Failure(ProviderFailure.AuthInvalid)
            key == "invalid" -> ProviderResult.Failure(ProviderFailure.AuthInvalid)
            key == "expired" -> ProviderResult.Failure(ProviderFailure.AuthExpired)
            key == "ratelimit" -> ProviderResult.Failure(ProviderFailure.RateLimited(30))
            key == "quota" -> ProviderResult.Failure(ProviderFailure.QuotaExceeded)
            else -> ProviderResult.Success(
                AccountIdentity("mock-account", "Mock account"),
            )
        }
    }

    override suspend fun listModels(credentials: ProviderCredentials?): ProviderResult<List<ModelInfo>> {
        val key = (credentials as? ProviderCredentials.ApiKey)?.key?.trim()
        if (key.isNullOrEmpty() || key == "invalid") {
            return ProviderResult.Failure(ProviderFailure.AuthInvalid)
        }
        return ProviderResult.Success(MODELS)
    }

    override fun stream(
        request: ChatRequest,
        credentials: ProviderCredentials?,
    ): Flow<ChatStreamEvent> = flow {
        val key = (credentials as? ProviderCredentials.ApiKey)?.key?.trim()
        if (key.isNullOrEmpty() || key == "invalid") {
            emit(ChatStreamEvent.Failed(ProviderFailure.AuthInvalid))
            return@flow
        }
        val model = MODELS.firstOrNull { it.modelId == request.modelId }
        if (model == null) {
            emit(ChatStreamEvent.Failed(ProviderFailure.ModelUnavailable(request.modelId)))
            return@flow
        }

        emit(ChatStreamEvent.Started)
        if (key == "stream-error") {
            emit(ChatStreamEvent.Failed(ProviderFailure.StreamInterrupted))
            return@flow
        }
        if (request.effort != null && model.support(Capability.REASONING) == Support.SUPPORTED) {
            emit(ChatStreamEvent.ReasoningDelta("Mock reasoning at ${request.effort.name} effort."))
        }

        if (model.support(Capability.STREAMING) == Support.SUPPORTED) {
            reply().chunked(4).forEach { chunk ->
                emit(ChatStreamEvent.TextDelta(chunk))
                delay(16)
            }
        } else {
            emit(ChatStreamEvent.TextDelta(reply()))
        }
        emit(ChatStreamEvent.Completed)
    }

    companion object {
        const val PROVIDER_ID = "mock"

        private val textOnly = mapOf(
            Capability.STREAMING to Support.SUPPORTED,
            Capability.REASONING to Support.SUPPORTED,
            Capability.VISION to Support.UNSUPPORTED,
            Capability.FILES to Support.UNSUPPORTED,
            Capability.PDF to Support.UNSUPPORTED,
            Capability.WEB_SEARCH to Support.SUPPORTED,
        )

        val MODELS = listOf(
            ModelInfo(
                providerId = PROVIDER_ID,
                modelId = "mock-fast",
                displayName = "Mock Fast",
                description = "Fast text model for capability tests.",
                contextWindow = 32_000,
                maxOutputTokens = 4_000,
                inputModalities = setOf(ContentModality.TEXT),
                capabilities = textOnly,
                effortValues = mapOf(
                    EffortLevel.LOW to "low",
                    EffortLevel.MEDIUM to "medium",
                    EffortLevel.HIGH to "high",
                ),
                defaultEffort = EffortLevel.MEDIUM,
            ),
            ModelInfo(
                providerId = PROVIDER_ID,
                modelId = "mock-vision",
                displayName = "Mock Vision",
                description = "Vision and PDF model for capability tests.",
                contextWindow = 128_000,
                maxOutputTokens = 8_000,
                inputModalities = setOf(ContentModality.TEXT, ContentModality.IMAGE, ContentModality.FILE),
                capabilities = mapOf(
                    Capability.STREAMING to Support.SUPPORTED,
                    Capability.REASONING to Support.UNSUPPORTED,
                    Capability.VISION to Support.SUPPORTED,
                    Capability.FILES to Support.SUPPORTED,
                    Capability.PDF to Support.SUPPORTED,
                    Capability.WEB_SEARCH to Support.SUPPORTED,
                ),
            ),
            ModelInfo(
                providerId = PROVIDER_ID,
                modelId = "mock-batch",
                displayName = "Mock Batch",
                description = "Non-streaming text model for fallback tests.",
                contextWindow = 16_000,
                maxOutputTokens = 2_000,
                inputModalities = setOf(ContentModality.TEXT),
                capabilities = mapOf(
                    Capability.STREAMING to Support.UNSUPPORTED,
                    Capability.REASONING to Support.UNKNOWN,
                    Capability.VISION to Support.UNSUPPORTED,
                    Capability.FILES to Support.UNSUPPORTED,
                    Capability.PDF to Support.UNSUPPORTED,
                ),
            ),
        )
    }
}
