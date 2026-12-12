package bartku.promptly.mobile.core.domain

import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlinx.coroutines.CancellationException

object ProviderErrorMapper {
    fun fromHttpStatus(
        statusCode: Int,
        retryAfterSeconds: Long? = null,
        providerMessage: String? = null,
    ): ProviderFailure = when (statusCode) {
        401, 403 -> ProviderFailure.AuthInvalid
        402 -> ProviderFailure.QuotaExceeded
        408 -> ProviderFailure.Timeout
        429 -> ProviderFailure.RateLimited(retryAfterSeconds)
        in 400..499 -> ProviderFailure.InvalidRequest(sanitize(providerMessage))
        in 500..599 -> ProviderFailure.ServerError(statusCode)
        else -> ProviderFailure.Unknown(sanitize(providerMessage))
    }

    fun fromThrowable(error: Throwable): ProviderFailure = when (error) {
        is CancellationException -> ProviderFailure.Cancelled
        is SocketTimeoutException -> ProviderFailure.Timeout
        is UnknownHostException,
        is ConnectException,
        is NoRouteToHostException,
        -> ProviderFailure.NoNetwork
        is SocketException -> ProviderFailure.StreamInterrupted
        is IOException -> ProviderFailure.StreamInterrupted
        else -> ProviderFailure.Unknown(sanitize(error.message))
    }

    fun sanitize(message: String?): String? {
        if (message.isNullOrBlank()) return null
        return message
            .replace(Regex("(?i)bearer\\s+\\S+"), "Bearer [redacted]")
            .replace(Regex("sk-[A-Za-z0-9_-]{8,}"), "[redacted]")
            .take(200)
    }
}
