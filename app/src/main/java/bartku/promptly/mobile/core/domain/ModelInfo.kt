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
) {
    fun support(capability: Capability): Support =
        capabilities[capability] ?: Support.UNKNOWN
}
