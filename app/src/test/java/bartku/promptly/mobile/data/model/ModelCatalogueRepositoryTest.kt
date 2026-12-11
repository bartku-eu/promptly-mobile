package bartku.promptly.mobile.data.model

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import bartku.promptly.mobile.core.domain.AuthMethod
import bartku.promptly.mobile.core.domain.Capability
import bartku.promptly.mobile.core.domain.EffortLevel
import bartku.promptly.mobile.core.domain.ProviderCredentials
import bartku.promptly.mobile.core.domain.ProviderFailure
import bartku.promptly.mobile.core.domain.ProviderRegistry
import bartku.promptly.mobile.core.domain.ProviderResult
import bartku.promptly.mobile.core.domain.Support
import bartku.promptly.mobile.data.account.AccountRepository
import bartku.promptly.mobile.data.db.PromptlyDatabase
import bartku.promptly.mobile.data.security.FakeSecretStore
import bartku.promptly.mobile.provider.mock.MockProviderAdapter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ModelCatalogueRepositoryTest {
    private lateinit var database: PromptlyDatabase
    private lateinit var accounts: AccountRepository
    private lateinit var catalogue: ModelCatalogueRepository
    private var now = 10_000L

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, PromptlyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val registry = ProviderRegistry(listOf(MockProviderAdapter { "reply" }))
        accounts = AccountRepository(
            accountDao = database.accountDao(),
            secretStore = FakeSecretStore(),
            registry = registry,
            clock = { now },
            idGenerator = { "account-1" },
        )
        catalogue = ModelCatalogueRepository(
            modelDao = database.modelDao(),
            registry = registry,
            accountRepository = accounts,
            clock = { now },
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun connectedAccountId(): String {
        val result = accounts.addAccount(
            providerId = "mock",
            label = "Work",
            authMethod = AuthMethod.API_KEY,
            credentials = ProviderCredentials.ApiKey("valid-key"),
        )
        return (result as ProviderResult.Success).value.id
    }

    @Test
    fun refreshCachesModelsWithCapabilities() = runBlocking {
        val accountId = connectedAccountId()

        val result = catalogue.refresh("mock", accountId)

        assertTrue(result is ProviderResult.Success)
        assertEquals(3, (result as ProviderResult.Success).value.size)
        val cached = catalogue.observeModels().first()
        assertEquals(3, cached.size)
        val vision = cached.first { it.modelId == "mock-vision" }
        assertEquals(Support.SUPPORTED, vision.support(Capability.VISION))
        assertEquals(Support.SUPPORTED, vision.support(Capability.PDF))
        val fast = cached.first { it.modelId == "mock-fast" }
        assertEquals(
            setOf(EffortLevel.LOW, EffortLevel.MEDIUM, EffortLevel.HIGH),
            fast.supportedEfforts,
        )
        assertEquals(EffortLevel.MEDIUM, fast.defaultEffort)
        assertEquals(now, catalogue.lastFetchedAt("mock"))
        assertFalse(catalogue.isStale("mock"))
    }

    @Test
    fun cacheBecomesStaleAfterThreshold() = runBlocking {
        val accountId = connectedAccountId()
        catalogue.refresh("mock", accountId)

        now += ModelCatalogueRepository.STALE_AFTER_MILLIS + 1

        assertTrue(catalogue.isStale("mock"))
    }

    @Test
    fun failedRefreshKeepsExistingCache() = runBlocking {
        val accountId = connectedAccountId()
        catalogue.refresh("mock", accountId)

        val result = catalogue.refresh("mock", accountId = null)

        assertEquals(
            ProviderFailure.AuthInvalid,
            (result as ProviderResult.Failure).failure,
        )
        assertEquals(3, catalogue.modelsForProvider("mock").size)
    }

    @Test
    fun unknownProviderIsRejected() = runBlocking {
        val result = catalogue.refresh("unknown", accountId = null)
        assertTrue(result is ProviderResult.Failure)
    }
}
