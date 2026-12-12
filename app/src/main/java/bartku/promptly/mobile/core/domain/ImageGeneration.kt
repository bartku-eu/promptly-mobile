package bartku.promptly.mobile.core.domain

data class ImageModelInfo(
    val providerId: String,
    val modelId: String,
    val displayName: String,
    val description: String? = null,
    val supportsReferenceImages: Boolean = false,
    val aspectRatios: List<String> = listOf("1:1"),
    val resolutions: List<String> = emptyList(),
    val qualities: List<String> = emptyList(),
    val maxImages: Int = 1,
    val costs: Map<String, Double> = emptyMap(),
    val sizeMultipliers: Map<String, Double> = emptyMap(),
) {
    fun estimateCost(
        quality: String?,
        resolution: String?,
        count: Int = 1,
    ): Double? {
        val key = quality?.takeIf { it in qualities }
            ?: resolution?.takeIf { it in resolutions }
        val unit = key?.let(costs::get)
            ?: costs.values.firstOrNull()
            ?: return null
        val sizeMultiplier = resolution?.let { sizeMultipliers[it] } ?: 1.0
        return unit * sizeMultiplier * count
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

    suspend fun generateImage(
        request: ImageGenerationRequest,
        credentials: ProviderCredentials?,
    ): ProviderResult<GeneratedImages>
}
