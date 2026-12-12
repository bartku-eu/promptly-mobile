package bartku.promptly.mobile.core.domain

enum class AuthMethod {
    API_KEY,
    OAUTH_PKCE,
    CUSTOM_ENDPOINT,
}

data class ProviderDescriptor(
    val id: String,
    val displayName: String,
    val description: String,
    val authMethods: List<AuthMethod> = emptyList(),
    val isDevelopmentOnly: Boolean = false,
)

sealed interface ProviderCredentials {
    data class ApiKey(val key: String) : ProviderCredentials
    data class CustomEndpoint(val baseUrl: String, val apiKey: String) : ProviderCredentials
}

data class AccountIdentity(
    val providerAccountId: String?,
    val displayName: String?,
)

enum class AccountStatus {
    CONNECTED,
    INVALID,
    EXPIRED,
    UNVERIFIED,
}

data class Account(
    val id: String,
    val providerId: String,
    val providerName: String,
    val label: String,
    val authMethod: AuthMethod,
    val status: AccountStatus,
    val createdAt: Long,
    val lastValidatedAt: Long?,
)

sealed interface ProviderFailure {
    data object NoNetwork : ProviderFailure
    data object Timeout : ProviderFailure
    data object AuthInvalid : ProviderFailure
    data object AuthExpired : ProviderFailure
    data class RateLimited(val retryAfterSeconds: Long? = null) : ProviderFailure
    data object QuotaExceeded : ProviderFailure
    data class ModelUnavailable(val modelId: String) : ProviderFailure
    data class UnsupportedCapability(val capability: Capability) : ProviderFailure
    data class UnsupportedEffort(val effort: EffortLevel) : ProviderFailure
    data object UnsupportedAuthMethod : ProviderFailure
    data object ContextTooLarge : ProviderFailure
    data class InvalidRequest(val detail: String? = null) : ProviderFailure
    data class ServerError(val statusCode: Int? = null) : ProviderFailure
    data object StreamInterrupted : ProviderFailure
    data object Cancelled : ProviderFailure
    data class Unknown(val safeMessage: String? = null) : ProviderFailure
}

sealed interface ProviderResult<out T> {
    data class Success<T>(val value: T) : ProviderResult<T>
    data class Failure(val failure: ProviderFailure) : ProviderResult<Nothing>
}

fun <T> ProviderResult<T>.failureOrNull(): ProviderFailure? =
    (this as? ProviderResult.Failure)?.failure
