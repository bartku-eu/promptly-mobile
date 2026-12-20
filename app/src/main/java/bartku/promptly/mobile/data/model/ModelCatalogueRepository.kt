package bartku.promptly.mobile.data.model

import bartku.promptly.mobile.core.domain.Capability
import bartku.promptly.mobile.core.domain.ContentModality
import bartku.promptly.mobile.core.domain.EffortLevel
import bartku.promptly.mobile.core.domain.ImageGenerationAdapter
import bartku.promptly.mobile.core.domain.ImageModelInfo
import bartku.promptly.mobile.core.domain.ModelInfo
import bartku.promptly.mobile.core.domain.ProviderFailure
import bartku.promptly.mobile.core.domain.ProviderRegistry
import bartku.promptly.mobile.core.domain.ProviderResult
import bartku.promptly.mobile.core.domain.Support
import bartku.promptly.mobile.data.account.AccountRepository
import bartku.promptly.mobile.data.db.ImageModelDao
import bartku.promptly.mobile.data.db.ImageModelEntity
import bartku.promptly.mobile.data.db.ModelDao
import bartku.promptly.mobile.data.db.ModelEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ModelCatalogueRepository(
    private val modelDao: ModelDao,
    private val imageModelDao: ImageModelDao,
    private val registry: ProviderRegistry,
    private val accountRepository: AccountRepository,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    fun observeModels(): Flow<List<ModelInfo>> = modelDao.observeAll().map { entities ->
        entities.map { it.toDomain() }
    }

    fun observeImageModels(): Flow<Map<String, List<ImageModelInfo>>> =
        imageModelDao.observeAll().map { entities ->
            entities
                .map { it.toDomain() }
                .groupBy { it.providerId }
        }

    suspend fun imageModelsForProvider(providerId: String): List<ImageModelInfo> =
        imageModelDao.forProvider(providerId).map { it.toDomain() }

    suspend fun modelsForProvider(providerId: String): List<ModelInfo> =
        modelDao.forProvider(providerId).map { it.toDomain() }

    suspend fun lastFetchedAt(providerId: String): Long? =
        modelDao.lastFetchedAt(providerId)

    suspend fun isStale(providerId: String): Boolean {
        val fetchedAt = modelDao.lastFetchedAt(providerId) ?: return true
        return clock() - fetchedAt > STALE_AFTER_MILLIS
    }

    suspend fun refresh(
        providerId: String,
        accountId: String?,
    ): ProviderResult<List<ModelInfo>> {
        val adapter = registry.find(providerId)
            ?: return ProviderResult.Failure(
                ProviderFailure.Unknown("Unknown provider"),
            )

        val credentials = if (adapter.descriptor.authMethods.isEmpty()) {
            null
        } else {
            accountId?.let { accountRepository.credentialsFor(it) }
        }
        if (adapter.descriptor.authMethods.isNotEmpty() && credentials == null) {
            return ProviderResult.Failure(ProviderFailure.AuthInvalid)
        }

        return when (val result = adapter.listModels(credentials)) {
            is ProviderResult.Success -> {
                val now = clock()
                modelDao.deleteForProvider(providerId)
                modelDao.upsertAll(
                    result.value.map { model -> model.toEntity(now) },
                )
                if (adapter is ImageGenerationAdapter) {
                    when (val imageResult = adapter.listImageModels(credentials)) {
                        is ProviderResult.Success -> {
                            imageModelDao.deleteForProvider(providerId)
                            imageModelDao.upsertAll(
                                imageResult.value.map { model -> model.toImageEntity(now) },
                            )
                        }
                        is ProviderResult.Failure -> Unit
                    }
                }
                ProviderResult.Success(result.value)
            }
            is ProviderResult.Failure -> result
        }
    }

    private fun ModelInfo.toEntity(fetchedAt: Long): ModelEntity = ModelEntity(
        providerId = providerId,
        modelId = modelId,
        displayName = displayName,
        description = description,
        contextWindow = contextWindow,
        maxOutputTokens = maxOutputTokens,
        inputModalities = inputModalities.joinToString(",") { it.name },
        capabilities = capabilities.entries.joinToString(",") { entry ->
            "${entry.key.name}=${entry.value.name}"
        },
        effortValues = effortValues?.let { values ->
            if (values.isEmpty()) {
                ""
            } else {
                values.entries.joinToString(",") { "${it.key.name}=${it.value}" }
            }
        },
        defaultEffort = defaultEffort?.name,
        inputCostPerMillionUsd = inputCostPerMillionUsd,
        outputCostPerMillionUsd = outputCostPerMillionUsd,
        fetchedAt = fetchedAt,
    )

    private fun ModelEntity.toDomain(): ModelInfo = ModelInfo(
        providerId = providerId,
        modelId = modelId,
        displayName = displayName,
        description = description,
        contextWindow = contextWindow,
        maxOutputTokens = maxOutputTokens,
        inputModalities = inputModalities
            .split(',')
            .filter { it.isNotBlank() }
            .mapNotNull { runCatching { ContentModality.valueOf(it) }.getOrNull() }
            .toSet()
            .ifEmpty { setOf(ContentModality.TEXT) },
        capabilities = capabilities
            .split(',')
            .filter { it.isNotBlank() }
            .mapNotNull { entry ->
                val parts = entry.split('=', limit = 2)
                if (parts.size != 2) return@mapNotNull null
                val capability = runCatching { Capability.valueOf(parts[0]) }.getOrNull()
                    ?: return@mapNotNull null
                val support = runCatching { Support.valueOf(parts[1]) }.getOrNull()
                    ?: Support.UNKNOWN
                capability to support
            }
            .toMap(),
        effortValues = effortValues?.let { raw ->
            if (raw.isEmpty()) {
                emptyMap()
            } else {
                raw.split(',')
                    .filter { it.isNotBlank() }
                    .mapNotNull { entry ->
                        val parts = entry.split('=', limit = 2)
                        if (parts.size != 2) return@mapNotNull null
                        val level = runCatching { EffortLevel.valueOf(parts[0]) }.getOrNull()
                            ?: return@mapNotNull null
                        level to parts[1]
                    }
                    .toMap()
            }
        },
        defaultEffort = defaultEffort?.let { raw ->
            runCatching { EffortLevel.valueOf(raw) }.getOrNull()
        },
        inputCostPerMillionUsd = inputCostPerMillionUsd,
        outputCostPerMillionUsd = outputCostPerMillionUsd,
    )

    private fun ImageModelInfo.toImageEntity(fetchedAt: Long): ImageModelEntity =
        ImageModelEntity(
            providerId = providerId,
            modelId = modelId,
            displayName = displayName,
            description = description,
            supportsReferenceImages = supportsReferenceImages,
            minReferenceImages = minReferenceImages,
            aspectRatios = aspectRatios.joinToString(","),
            resolutions = resolutions.joinToString(","),
            qualities = qualities.joinToString(","),
            maxImages = maxImages,
            costs = encodeMap(costs),
            costMatrix = encodeMap(costMatrix),
            sizeMultipliers = encodeMap(sizeMultipliers),
            fetchedAt = fetchedAt,
        )

    private fun ImageModelEntity.toDomain(): ImageModelInfo = ImageModelInfo(
        providerId = providerId,
        modelId = modelId,
        displayName = displayName,
        description = description,
        supportsReferenceImages = supportsReferenceImages,
        minReferenceImages = minReferenceImages,
        aspectRatios = aspectRatios.splitList(),
        resolutions = resolutions.splitList(),
        qualities = qualities.splitList(),
        maxImages = maxImages,
        costs = decodeMap(costs),
        costMatrix = decodeMap(costMatrix),
        sizeMultipliers = decodeMap(sizeMultipliers),
    )

    private fun encodeMap(values: Map<String, Double>): String =
        values.entries.joinToString(",") { "${it.key}=${it.value}" }

    private fun decodeMap(raw: String): Map<String, Double> =
        raw.split(',')
            .filter { it.isNotBlank() }
            .mapNotNull { entry ->
                val parts = entry.split('=', limit = 2)
                if (parts.size != 2) return@mapNotNull null
                val value = parts[1].toDoubleOrNull() ?: return@mapNotNull null
                parts[0] to value
            }
            .toMap()

    private fun String.splitList(): List<String> =
        split(',').filter { it.isNotBlank() }

    companion object {
        const val STALE_AFTER_MILLIS: Long = 24L * 60L * 60L * 1000L
    }
}
