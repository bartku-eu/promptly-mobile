package bartku.promptly.mobile.core.domain

enum class ContentModality {
    TEXT,
    IMAGE,
    FILE,
}

enum class Capability {
    STREAMING,
    VISION,
    FILES,
    PDF,
    REASONING,
    TOOLS,
    WEB_SEARCH,
}

enum class Support {
    SUPPORTED,
    UNSUPPORTED,
    UNKNOWN,
}

data class ModelInfo(
    val providerId: String,
    val modelId: String,
    val displayName: String,
    val description: String? = null,
    val contextWindow: Long? = null,
    val maxOutputTokens: Long? = null,
    val inputModalities: Set<ContentModality> = setOf(ContentModality.TEXT),
    val outputModalities: Set<ContentModality> = setOf(ContentModality.TEXT),
    val capabilities: Map<Capability, Support> = emptyMap(),
    val effortValues: Map<EffortLevel, String>? = null,
    val defaultEffort: EffortLevel? = null,
    val inputCostPerMillionUsd: Double? = null,
    val outputCostPerMillionUsd: Double? = null,
) {
    fun estimateCostUsd(inputTokens: Int?, outputTokens: Int?): Double? {
        val inputPrice = inputCostPerMillionUsd
        val outputPrice = outputCostPerMillionUsd
        if (inputPrice == null && outputPrice == null) return null
        if (inputTokens == null && outputTokens == null) return null
        val inputCost = if (inputTokens != null && inputPrice != null) {
            inputTokens / 1_000_000.0 * inputPrice
        } else {
            0.0
        }
        val outputCost = if (outputTokens != null && outputPrice != null) {
            outputTokens / 1_000_000.0 * outputPrice
        } else {
            0.0
        }
        return inputCost + outputCost
    }

    val supportedEfforts: Set<EffortLevel>?
        get() = effortValues?.keys

    fun support(capability: Capability): Support =
        capabilities[capability] ?: Support.UNKNOWN

    fun supportsEffort(level: EffortLevel): Boolean {
        if (support(Capability.REASONING) == Support.UNSUPPORTED) return false
        val values = effortValues ?: return true
        return level in values
    }
}
