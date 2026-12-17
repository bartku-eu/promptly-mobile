package bartku.promptly.mobile.data.model

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import bartku.promptly.mobile.core.domain.AccountIdentity
import bartku.promptly.mobile.core.domain.AuthMethod
import bartku.promptly.mobile.core.domain.Capability
import bartku.promptly.mobile.core.domain.ChatRequest
import bartku.promptly.mobile.core.domain.ChatStreamEvent
import bartku.promptly.mobile.core.domain.EffortLevel
import bartku.promptly.mobile.core.domain.GeneratedImage
import bartku.promptly.mobile.core.domain.GeneratedImages
import bartku.promptly.mobile.core.domain.ImageGenerationAdapter
import bartku.promptly.mobile.core.domain.ImageGenerationRequest
import bartku.promptly.mobile.core.domain.ImageModelInfo
import bartku.promptly.mobile.core.domain.ModelInfo
import bartku.promptly.mobile.core.domain.ProviderAdapter
import bartku.promptly.mobile.core.domain.ProviderCredentials
import bartku.promptly.mobile.core.domain.ProviderDescriptor
import bartku.promptly.mobile.core.domain.ProviderFailure
import bartku.promptly.mobile.core.domain.ProviderRegistry
import bartku.promptly.mobile.core.domain.ProviderResult
import bartku.promptly.mobile.core.domain.Support
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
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
        val imageAdapter = FakeCatalogueImageAdapter()
        val registry = ProviderRegistry(
            listOf(MockProviderAdapter { "reply" }, imageAdapter),
        )
        accounts = AccountRepository(
            accountDao = database.accountDao(),
            secretStore = FakeSecretStore(),
            registry = registry,
            clock = { now },
            idGenerator = { "account-1" },
        )
        catalogue = ModelCatalogueRepository(
            modelDao = database.modelDao(),
            imageModelDao = database.imageModelDao(),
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

    @Test
    fun refreshCachesDiscoveredImageModelsSeparatelyFromChatModels() = runBlocking {
        val accountResult = accounts.addAccount(
            providerId = "fake-image",
            label = "Images",
            authMethod = AuthMethod.API_KEY,
            credentials = ProviderCredentials.ApiKey("valid-key"),
        )
        val accountId = (accountResult as ProviderResult.Success).value.id

        val result = catalogue.refresh("fake-image", accountId)

        assertTrue(result is ProviderResult.Success)
        assertEquals(listOf("fake-chat"), (result as ProviderResult.Success).value.map { it.modelId })
        assertEquals(listOf("fake-chat"), catalogue.modelsForProvider("fake-image").map { it.modelId })
        val discovered = catalogue.imageModelsForProvider("fake-image").single()
        assertEquals("remote-image", discovered.modelId)
        assertEquals("Remote Image", discovered.displayName)
        assertEquals(true, discovered.supportsReferenceImages)
        assertEquals(1, discovered.minReferenceImages)
        assertEquals(listOf("1:1", "16:9"), discovered.aspectRatios)
        assertEquals(listOf("1K", "2K"), discovered.resolutions)
        assertEquals(listOf("low", "high"), discovered.qualities)
        assertEquals(4, discovered.maxImages)
        assertEquals(mapOf("low" to 0.02, "high" to 0.05), discovered.costs)
        assertEquals(mapOf("low|1K" to 0.012), discovered.costMatrix)
        assertEquals(mapOf("2K" to 2.0), discovered.sizeMultipliers)
        assertEquals(
            listOf("remote-image"),
            catalogue.observeImageModels().first()["fake-image"].orEmpty().map { it.modelId },
        )
    }

    private class FakeCatalogueImageAdapter : ProviderAdapter, ImageGenerationAdapter {
        override val providerId: String = "fake-image"
        override val descriptor = ProviderDescriptor(
            id = "fake-image",
            displayName = "Fake Images",
            description = "Fake image provider",
            authMethods = listOf(AuthMethod.API_KEY),
        )

        override suspend fun validate(
            credentials: ProviderCredentials?,
        ): ProviderResult<AccountIdentity> = ProviderResult.Success(
            AccountIdentity(providerAccountId = null, displayName = "Fake"),
        )

        override suspend fun listModels(
            credentials: ProviderCredentials?,
        ): ProviderResult<List<ModelInfo>> = ProviderResult.Success(
            listOf(
                ModelInfo(
                    providerId = providerId,
                    modelId = "fake-chat",
                    displayName = "Fake Chat",
                    capabilities = mapOf(Capability.STREAMING to Support.SUPPORTED),
                ),
            ),
        )

        override fun stream(
            request: ChatRequest,
            credentials: ProviderCredentials?,
        ): Flow<ChatStreamEvent> = emptyFlow()

        override fun imageModels(): List<ImageModelInfo> = listOf(
            ImageModelInfo(
                providerId = providerId,
                modelId = "curated-image",
                displayName = "Curated Image",
            ),
        )

        override suspend fun listImageModels(
            credentials: ProviderCredentials?,
        ): ProviderResult<List<ImageModelInfo>> = ProviderResult.Success(
            listOf(
                ImageModelInfo(
                    providerId = providerId,
                    modelId = "remote-image",
                    displayName = "Remote Image",
                    description = "Discovered",
                    supportsReferenceImages = true,
                    minReferenceImages = 1,
                    aspectRatios = listOf("1:1", "16:9"),
                    resolutions = listOf("1K", "2K"),
                    qualities = listOf("low", "high"),
                    maxImages = 4,
                    costs = mapOf("low" to 0.02, "high" to 0.05),
                    costMatrix = mapOf("low|1K" to 0.012),
                    sizeMultipliers = mapOf("2K" to 2.0),
                ),
            ),
        )

        override suspend fun generateImage(
            request: ImageGenerationRequest,
            credentials: ProviderCredentials?,
        ): ProviderResult<GeneratedImages> = ProviderResult.Success(
            GeneratedImages(listOf(GeneratedImage(byteArrayOf(1), "image/png"))),
        )
    }
}
