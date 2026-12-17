package bartku.promptly.mobile.core.domain

data class ImageModelInfo(
    val providerId: String,
    val modelId: String,
    val displayName: String,
    val description: String? = null,
    val supportsReferenceImages: Boolean = false,
    val minReferenceImages: Int = 0,
    val aspectRatios: List<String> = listOf("1:1"),
    val resolutions: List<String> = emptyList(),
    val qualities: List<String> = emptyList(),
    val maxImages: Int = 1,
    val costs: Map<String, Double> = emptyMap(),
    val costMatrix: Map<String, Double> = emptyMap(),
    val sizeMultipliers: Map<String, Double> = emptyMap(),
) {
    fun estimateCost(
        quality: String?,
        resolution: String?,
        count: Int = 1,
    ): Double? {
        val selectedQuality = quality?.takeIf { it in qualities }
        val selectedResolution = resolution?.takeIf { it in resolutions }
        val key = selectedQuality ?: selectedResolution
        val sizeMultiplier = resolution?.let { sizeMultipliers[it] } ?: 1.0
        if (key != null) {
            costs[key]?.let { return it * sizeMultiplier * count }
        } else {
            (costs["default"] ?: costs.values.firstOrNull())?.let { return it * count }
        }
        val matrixCandidates = buildList {
            if (selectedQuality != null && selectedResolution != null) {
                add("$selectedQuality|$selectedResolution")
            }
            if (selectedResolution != null) add("*|$selectedResolution")
            if (selectedQuality != null) add("$selectedQuality|*")
            add("*|*")
            if (selectedResolution != null && selectedQuality != null) {
                add("$selectedQuality|")
                add("|$selectedResolution")
            }
        }
        matrixCandidates.forEach { candidate ->
            costMatrix[candidate]?.let { return it * count }
        }
        if (key != null) {
            costs["default"]?.let { return it * count }
        }
        return null
    }

    fun sizeForAspect(aspect: String): String? =
        resolutions.firstOrNull { sizeAspect(it) == aspect }

    fun aspectForSize(size: String): String? = sizeAspect(size)

    private fun sizeAspect(size: String): String? {
        val parts = size.lowercase().split('x')
        if (parts.size != 2) return null
        val width = parts[0].toIntOrNull() ?: return null
        val height = parts[1].toIntOrNull() ?: return null
        if (width <= 0 || height <= 0) return null
        val divisor = gcd(width, height)
        return "${width / divisor}:${height / divisor}"
    }

    private fun gcd(a: Int, b: Int): Int {
        var x = a
        var y = b
        while (y != 0) {
            val remainder = x % y
            x = y
            y = remainder
        }
        return x.coerceAtLeast(1)
    }
}

data class ImageGenerationRequest(
    val requestId: String,
    val modelId: String,
    val prompt: String,
    val count: Int = 1,
    val aspectRatio: String? = null,
    val resolution: String? = null,
    val size: String? = null,
    val quality: String? = null,
    val referenceImages: List<ContentPart.Image> = emptyList(),
)

data class GeneratedImage(
    val bytes: ByteArray,
    val mimeType: String,
    val costUsd: Double? = null,
)

data class GeneratedImages(
    val images: List<GeneratedImage>,
    val costUsd: Double? = null,
)

interface ImageGenerationAdapter {
    val providerId: String

    fun imageModels(): List<ImageModelInfo>

    suspend fun listImageModels(
        credentials: ProviderCredentials?,
    ): ProviderResult<List<ImageModelInfo>> = ProviderResult.Success(emptyList())

    suspend fun generateImage(
        request: ImageGenerationRequest,
        credentials: ProviderCredentials?,
    ): ProviderResult<GeneratedImages>
}

fun mergeImageModels(
    curated: List<ImageModelInfo>,
    discovered: List<ImageModelInfo>,
): List<ImageModelInfo> {
    if (discovered.isEmpty()) return curated
    val discoveredById = discovered.associateBy { it.modelId }
    val curatedIds = curated.mapTo(mutableSetOf()) { it.modelId }
    val merged = curated.map { model ->
        val remote = discoveredById[model.modelId] ?: return@map model
        model.copy(
            description = model.description ?: remote.description,
            supportsReferenceImages = model.supportsReferenceImages || remote.supportsReferenceImages,
            minReferenceImages = maxOf(model.minReferenceImages, remote.minReferenceImages),
            aspectRatios = remote.aspectRatios,
            resolutions = remote.resolutions,
            qualities = remote.qualities,
            maxImages = remote.maxImages,
            costs = remote.costs + model.costs,
            costMatrix = remote.costMatrix + model.costMatrix,
            sizeMultipliers = if (model.sizeMultipliers.isNotEmpty()) {
                model.sizeMultipliers
            } else {
                remote.sizeMultipliers
            },
        )
    }.toMutableList()
    discovered.forEach { remote ->
        if (remote.modelId !in curatedIds) merged += remote
    }
    return merged
}
