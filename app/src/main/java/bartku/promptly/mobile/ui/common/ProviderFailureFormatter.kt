package bartku.promptly.mobile.ui.common

import android.content.Context
import bartku.promptly.mobile.R
import bartku.promptly.mobile.core.domain.ProviderFailure

class ProviderFailureFormatter(private val context: Context) {
    fun text(failure: ProviderFailure): String = when (failure) {
        ProviderFailure.NoNetwork -> context.getString(R.string.error_no_network)
        ProviderFailure.Timeout -> context.getString(R.string.error_timeout)
        ProviderFailure.AuthInvalid -> context.getString(R.string.error_auth_invalid)
        ProviderFailure.AuthExpired -> context.getString(R.string.error_auth_expired)
        is ProviderFailure.RateLimited -> failure.retryAfterSeconds?.let { seconds ->
            context.getString(R.string.error_rate_limited_seconds, seconds)
        } ?: context.getString(R.string.error_rate_limited)
        ProviderFailure.QuotaExceeded -> context.getString(R.string.error_quota)
        is ProviderFailure.ModelUnavailable -> context.getString(R.string.error_model_unavailable)
        is ProviderFailure.UnsupportedCapability -> context.getString(R.string.error_unsupported_capability)
        is ProviderFailure.UnsupportedEffort -> context.getString(R.string.error_unsupported_effort)
        ProviderFailure.UnsupportedAuthMethod -> context.getString(R.string.error_unsupported_auth)
        ProviderFailure.ContextTooLarge -> context.getString(R.string.error_context_too_large)
        is ProviderFailure.InvalidRequest -> failure.detail?.let { detail ->
            context.getString(R.string.error_invalid_request_detail, detail)
        } ?: context.getString(R.string.error_invalid_request)
        is ProviderFailure.ServerError -> context.getString(R.string.error_server)
        ProviderFailure.StreamInterrupted -> context.getString(R.string.error_stream_interrupted)
        ProviderFailure.Cancelled -> context.getString(R.string.error_cancelled)
        is ProviderFailure.Unknown -> context.getString(R.string.error_unknown)
    }
}
