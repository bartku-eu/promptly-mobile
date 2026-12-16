package bartku.promptly.mobile.feature.chat

import bartku.promptly.mobile.core.domain.ImageModelInfo
import bartku.promptly.mobile.core.domain.ToolDefinition
import bartku.promptly.mobile.core.domain.ToolParameter
import kotlin.math.abs
import kotlin.math.max
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

internal data class ImageToolRequest(
    val prompt: String,
    val aspectRatio: String?,
    val resolution: String?,
    val size: String?,
    val quality: String?,
    val estimatedCostUsd: Double?,
)

internal sealed interface ImageToolResolution {
    data class Ready(val request: ImageToolRequest) : ImageToolResolution
    data class Error(val message: String) : ImageToolResolution
}

internal data class ImageToolModelOption(
    val key: String,
    val displayName: String,
    val providerName: String,
    val model: ImageModelInfo,
)

internal object ImageGenerationTool {
    const val NAME = "generate_image"
    const val COST_CONFIRM_THRESHOLD_USD = 0.10
    private const val DEFAULT_ASPECT = "1:1"
    private const val DEFAULT_RESOLUTION = "1K"

    private val json = Json { ignoreUnknownKeys = true }

    fun definition(
        model: ImageModelInfo,
        availableModels: List<ImageToolModelOption> = emptyList(),
        defaultModelKey: String? = null,
    ): ToolDefinition {
        val aspects = buildList {
            addAll(model.aspectRatios)
            availableModels.forEach { addAll(it.model.aspectRatios) }
        }.distinct()
        val resolutions = buildList {
            addAll(model.resolutions)
            availableModels.forEach { addAll(it.model.resolutions) }
        }.distinct()
        val parameters = buildList {
            add(
                ToolParameter(
                    name = "prompt",
                    description = "Detailed description of the image to generate or how to edit the reference image.",
                    required = true,
                ),
            )
            if (availableModels.isNotEmpty()) {
                val availableText = availableModels.joinToString(", ") { option ->
                    "${option.key} = ${option.displayName} — ${option.providerName}"
                }
                val modelValues = buildList {
                    availableModels.forEach { option ->
                        add(option.key)
                        add(option.displayName)
                    }
                }.distinct()
                add(
                    ToolParameter(
                        name = "model",
                        description = "Optional graphics model to use. Omit to use the default graphics model" +
                            (defaultModelKey?.let { " ($it)" } ?: "") +
                            ". If the user names a provider, pass its provider-qualified key; if the user names " +
                            "only a model without a provider, pass just the model name and the app will prefer " +
                            "the native provider (OpenAI or Google Gemini), then OpenRouter, then OpenCode. " +
                            "Available models: $availableText",
                        enumValues = modelValues,
                    ),
                )
            }
            add(
                ToolParameter(
                    name = "aspect_ratio",
                    description = "Optional aspect ratio. Defaults to 1:1.",
                    enumValues = aspects,
                ),
            )
            add(
                ToolParameter(
                    name = "resolution",
                    description = "Optional output resolution. Defaults to 1K.",
                    enumValues = resolutions,
                ),
            )
        }
        return ToolDefinition(
            name = NAME,
            description = "Generate or edit an image with the configured graphics model. " +
                "Use when the user asks to create, draw, generate or edit an image. " +
                "If the user attached an image in the current message, it is passed as a reference. " +
                "If the user asks for a specific graphics model, pass its model key from the available list; " +
                "if the user names a provider like OpenRouter or Google Gemini, choose the key from that provider; " +
                "if the user names only a model with no provider, pass just the model name so the app prefers " +
                "the native provider before OpenRouter or OpenCode. " +
                "Otherwise omit the model argument to use the default graphics model. " +
                "Omit aspect_ratio and resolution when the user did not request specific values.",
            parameters = parameters,
        )
    }

    fun requestedModel(rawArguments: String): String? {
        val arguments = parseArguments(rawArguments) ?: return null
        return arguments.stringValue("model")?.trim()?.takeIf { it.isNotBlank() }
    }

    fun resolve(
        model: ImageModelInfo,
        rawArguments: String,
    ): ImageToolResolution {
        val arguments = parseArguments(rawArguments) ?: return ImageToolResolution.Error(
            "Invalid arguments: expected a JSON object.",
        )
        val prompt = arguments.stringValue("prompt")?.trim().orEmpty()
        if (prompt.isBlank()) {
            return ImageToolResolution.Error("The prompt argument is required.")
        }
        val requestedAspect = arguments.stringValue("aspect_ratio", "aspectRatio")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
        val aspect = if (requestedAspect == null) {
            DEFAULT_ASPECT.takeIf { it in model.aspectRatios }
                ?: model.aspectRatios.firstOrNull()
        } else {
            requestedAspect.takeIf { it in model.aspectRatios }
                ?: return ImageToolResolution.Error(
                    "Aspect ratio '$requestedAspect' is not supported by ${model.displayName}. " +
                        "Supported aspect ratios: ${model.aspectRatios.joinToString()}.",
                )
        }
        val requestedResolution = arguments.stringValue("resolution", "size")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
        val resolution = if (requestedResolution == null) {
            defaultResolution(model, aspect)
        } else {
            normalizeResolution(model, requestedResolution, aspect)
                ?: return ImageToolResolution.Error(
                    "Resolution '$requestedResolution' is not supported by ${model.displayName}. " +
                        "Supported resolutions: ${model.resolutions.joinToString()}.",
                )
        }
        val quality = "medium".takeIf { it in model.qualities }
            ?: model.qualities.firstOrNull()
        val size = resolution?.takeIf { model.qualities.isNotEmpty() }
        val cost = model.estimateCost(
            quality = quality,
            resolution = resolution,
            count = 1,
        )
        return ImageToolResolution.Ready(
            ImageToolRequest(
                prompt = prompt,
                aspectRatio = aspect,
                resolution = resolution,
                size = size,
                quality = quality,
                estimatedCostUsd = cost,
            ),
        )
    }

    private fun parseArguments(rawArguments: String): JsonObject? =
        runCatching { json.parseToJsonElement(rawArguments).jsonObject }.getOrNull()

    private fun JsonObject.stringValue(vararg names: String): String? {
        names.forEach { name ->
            val element: JsonElement = this[name] ?: return@forEach
            val primitive = element as? JsonPrimitive ?: return@forEach
            primitive.contentOrNull?.let { return it }
        }
        return null
    }

    private fun defaultResolution(
        model: ImageModelInfo,
        aspect: String?,
    ): String? {
        if (model.resolutions.isEmpty()) return null
        if (DEFAULT_RESOLUTION in model.resolutions) return DEFAULT_RESOLUTION
        return aspect?.let(model::sizeForAspect) ?: model.resolutions.firstOrNull()
    }

    private fun normalizeResolution(
        model: ImageModelInfo,
        requested: String,
        aspect: String?,
    ): String? {
        if (requested in model.resolutions) return requested

        val kMatch = K_RESOLUTION.matchEntire(requested)
        if (kMatch != null) {
            val target = kMatch.groupValues[1].toDouble() * 1024.0
            val pixelResolutions = model.resolutions.mapNotNull { value ->
                parseSize(value)?.let { Triple(value, it.first, it.second) }
            }
            if (pixelResolutions.isNotEmpty()) {
                val matchingAspect = aspect?.let { requested ->
                    pixelResolutions.filter { (_, width, height) ->
                        matchesAspect(width, height, requested)
                    }
                }.orEmpty()
                val pool = matchingAspect.ifEmpty { pixelResolutions }
                return pool.minByOrNull { (_, width, height) ->
                    abs(max(width, height) - target)
                }?.first
            }
        }

        val pixelMatch = PIXEL_SIZE.matchEntire(requested)
        if (pixelMatch != null) {
            val target = max(
                pixelMatch.groupValues[1].toIntOrNull() ?: 0,
                pixelMatch.groupValues[2].toIntOrNull() ?: 0,
            )
            val kResolutions = model.resolutions.mapNotNull { value ->
                K_RESOLUTION.matchEntire(value)?.let { match ->
                    value to match.groupValues[1].toDouble() * 1024.0
                }
            }
            if (kResolutions.isNotEmpty() && target > 0) {
                return kResolutions.minByOrNull { (_, pixels) ->
                    abs(pixels - target)
                }?.first
            }
        }
        return null
    }

    private fun parseSize(value: String): Pair<Int, Int>? {
        val match = PIXEL_SIZE.matchEntire(value) ?: return null
        val width = match.groupValues[1].toIntOrNull() ?: return null
        val height = match.groupValues[2].toIntOrNull() ?: return null
        if (width <= 0 || height <= 0) return null
        return width to height
    }

    private fun matchesAspect(width: Int, height: Int, aspect: String): Boolean {
        val parts = aspect.split(':')
        if (parts.size != 2) return false
        val aspectWidth = parts[0].toIntOrNull() ?: return false
        val aspectHeight = parts[1].toIntOrNull() ?: return false
        return width.toLong() * aspectHeight.toLong() ==
            height.toLong() * aspectWidth.toLong()
    }

    private val K_RESOLUTION = Regex("""^(\d+(?:\.\d+)?)K$""", RegexOption.IGNORE_CASE)
    private val PIXEL_SIZE = Regex("""^(\d+)x(\d+)$""", RegexOption.IGNORE_CASE)
}
