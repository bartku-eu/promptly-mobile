package bartku.promptly.mobile.data.account

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import bartku.promptly.mobile.core.domain.AccountStatus
import bartku.promptly.mobile.core.domain.AuthMethod
import bartku.promptly.mobile.core.domain.ProviderCredentials
import bartku.promptly.mobile.core.domain.ProviderFailure
import bartku.promptly.mobile.core.domain.ProviderRegistry
import bartku.promptly.mobile.core.domain.ProviderResult
import bartku.promptly.mobile.data.db.PromptlyDatabase
import bartku.promptly.mobile.data.security.FakeSecretStore
import bartku.promptly.mobile.provider.mock.MockProviderAdapter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AccountRepositoryTest {
    private lateinit var database: PromptlyDatabase
    private lateinit var secrets: FakeSecretStore
    private lateinit var repository: AccountRepository
    private var now = 1_000L
    private var nextId = 0

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, PromptlyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        secrets = FakeSecretStore()
        val registry = ProviderRegistry(listOf(MockProviderAdapter { "reply" }))
        repository = AccountRepository(
            accountDao = database.accountDao(),
            secretStore = secrets,
            registry = registry,
            clock = { now },
            idGenerator = { "account-${++nextId}" },
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun addAccountValidatesAndStoresSecret() = runBlocking {
        val result = repository.addAccount(
            providerId = "mock",
            label = "Work",
            authMethod = AuthMethod.API_KEY,
            credentials = ProviderCredentials.ApiKey("valid-key"),
        )

        assertTrue(result is ProviderResult.Success)
        val account = (result as ProviderResult.Success).value
        assertEquals("Work", account.label)
        assertEquals(AccountStatus.CONNECTED, account.status)
        assertEquals("valid-key", secrets.values["account:${account.id}"])
        assertEquals(1, repository.observeAccounts().first().size)
        assertEquals(
            ProviderCredentials.ApiKey("valid-key"),
            repository.credentialsFor(account.id),
        )
    }

    @Test
    fun secretStorageFailureIsNormalizedInsteadOfCrashing() = runBlocking {
        val throwingStore = object : bartku.promptly.mobile.data.security.SecretStore {
            override suspend fun put(alias: String, secret: String) {
                throw IllegalStateException("Keystore unavailable")
            }

            override suspend fun get(alias: String): String? = null
            override suspend fun delete(alias: String) = Unit
            override suspend fun clearAll() = Unit
        }
        val safeRepository = AccountRepository(
            accountDao = database.accountDao(),
            secretStore = throwingStore,
            registry = ProviderRegistry(listOf(MockProviderAdapter { "reply" })),
            clock = { now },
            idGenerator = { "account-failed" },
        )

        val result = safeRepository.addAccount(
            providerId = "mock",
            label = "Work",
            authMethod = AuthMethod.API_KEY,
            credentials = ProviderCredentials.ApiKey("valid-key"),
        )

        assertTrue(result is ProviderResult.Failure)
        assertTrue(safeRepository.observeAccounts().first().isEmpty())
    }

    @Test
    fun invalidKeyIsNotStored() = runBlocking {
        val result = repository.addAccount(
            providerId = "mock",
            label = "Work",
            authMethod = AuthMethod.API_KEY,
            credentials = ProviderCredentials.ApiKey("invalid"),
        )

        assertEquals(
            ProviderFailure.AuthInvalid,
            (result as ProviderResult.Failure).failure,
        )
        assertTrue(secrets.values.isEmpty())
        assertTrue(repository.observeAccounts().first().isEmpty())
    }

    @Test
    fun unsupportedAuthMethodIsRejected() = runBlocking {
        val result = repository.addAccount(
            providerId = "mock",
            label = "Work",
            authMethod = AuthMethod.CUSTOM_ENDPOINT,
            credentials = ProviderCredentials.CustomEndpoint("https://example.test", "key"),
        )

        assertEquals(
            ProviderFailure.UnsupportedAuthMethod,
            (result as ProviderResult.Failure).failure,
        )
    }

    @Test
    fun validateUpdatesStatusAndTimestamp() = runBlocking {
        val account = repository.addAccount(
            providerId = "mock",
            label = "Work",
            authMethod = AuthMethod.API_KEY,
            credentials = ProviderCredentials.ApiKey("valid-key"),
        ).let { (it as ProviderResult.Success).value }

        now = 2_000L
        val validation = repository.validateAccount(account.id)

        assertTrue(validation is ProviderResult.Success)
        val updated = (validation as ProviderResult.Success).value
        assertEquals(AccountStatus.CONNECTED, updated.status)
        assertEquals(2_000L, updated.lastValidatedAt)
    }

    @Test
    fun invalidCredentialsMarkAccountAsInvalid() = runBlocking {
        val account = repository.addAccount(
            providerId = "mock",
            label = "Work",
            authMethod = AuthMethod.API_KEY,
            credentials = ProviderCredentials.ApiKey("valid-key"),
        ).let { (it as ProviderResult.Success).value }

        secrets.values["account:${account.id}"] = "invalid"
        val validation = repository.validateAccount(account.id)

        assertEquals(
            ProviderFailure.AuthInvalid,
            (validation as ProviderResult.Failure).failure,
        )
        val stored = repository.observeAccounts().first().single()
        assertEquals(AccountStatus.INVALID, stored.status)
    }

    @Test
    fun disconnectRemovesSecretAndMetadata() = runBlocking {
        val account = repository.addAccount(
            providerId = "mock",
            label = "Work",
            authMethod = AuthMethod.API_KEY,
            credentials = ProviderCredentials.ApiKey("valid-key"),
        ).let { (it as ProviderResult.Success).value }

        repository.disconnect(account.id)

        assertTrue(repository.observeAccounts().first().isEmpty())
        assertNull(repository.credentialsFor(account.id))
        assertTrue(secrets.values.isEmpty())
    }
}
