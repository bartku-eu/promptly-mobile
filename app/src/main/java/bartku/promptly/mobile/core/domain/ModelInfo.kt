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
) {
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
