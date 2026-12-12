package bartku.promptly.mobile.core.domain

import java.io.IOException
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderErrorMapperTest {
    @Test
    fun mapsCommonHttpStatuses() {
        assertEquals(ProviderFailure.AuthInvalid, ProviderErrorMapper.fromHttpStatus(401))
        assertEquals(ProviderFailure.AuthInvalid, ProviderErrorMapper.fromHttpStatus(403))
        assertEquals(ProviderFailure.QuotaExceeded, ProviderErrorMapper.fromHttpStatus(402))
        assertEquals(ProviderFailure.Timeout, ProviderErrorMapper.fromHttpStatus(408))
        assertEquals(ProviderFailure.RateLimited(30), ProviderErrorMapper.fromHttpStatus(429, 30))
        assertEquals(ProviderFailure.InvalidRequest(), ProviderErrorMapper.fromHttpStatus(400))
        assertEquals(
            ProviderFailure.InvalidRequest("bad image edit"),
            ProviderErrorMapper.fromHttpStatus(400, providerMessage = "bad image edit"),
        )
        assertEquals(ProviderFailure.ServerError(503), ProviderErrorMapper.fromHttpStatus(503))
    }

    @Test
    fun mapsTransportFailures() {
        assertEquals(ProviderFailure.Timeout, ProviderErrorMapper.fromThrowable(SocketTimeoutException()))
        assertEquals(ProviderFailure.NoNetwork, ProviderErrorMapper.fromThrowable(UnknownHostException()))
        assertEquals(ProviderFailure.NoNetwork, ProviderErrorMapper.fromThrowable(ConnectException()))
        assertEquals(ProviderFailure.StreamInterrupted, ProviderErrorMapper.fromThrowable(IOException()))
        assertEquals(ProviderFailure.StreamInterrupted, ProviderErrorMapper.fromThrowable(SocketException()))
        assertEquals(ProviderFailure.Cancelled, ProviderErrorMapper.fromThrowable(CancellationException()))
    }

    @Test
    fun sanitizesSecretsFromMessages() {
        val sanitized = ProviderErrorMapper.sanitize(
            "Authorization: Bearer sk-or-v1-abcdefghijklmnop and sk-1234567890",
        )
        assertFalse(sanitized!!.contains("abcdefghijklmnop"))
        assertFalse(sanitized.contains("1234567890"))
        assertTrue(sanitized.contains("[redacted]"))
    }
}
