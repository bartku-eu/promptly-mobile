package bartku.promptly.mobile.core.domain

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

fun ToolDefinition.toJsonSchema(): JsonObject = buildJsonObject {
    put("type", "object")
    putJsonObject("properties") {
        parameters.forEach { parameter ->
            putJsonObject(parameter.name) {
                put("type", "string")
                put("description", parameter.description)
                if (parameter.enumValues.isNotEmpty()) {
                    putJsonArray("enum") {
                        parameter.enumValues.forEach { value ->
                            add(JsonPrimitive(value))
                        }
                    }
                }
            }
        }
    }
    val required = parameters.filter { it.required }
    if (required.isNotEmpty()) {
        putJsonArray("required") {
            required.forEach { parameter ->
                add(JsonPrimitive(parameter.name))
            }
        }
    }
}

fun ToolDefinition.toGeminiJsonSchema(): JsonObject = sanitizeGeminiSchema(toJsonSchema())

internal fun sanitizeGeminiSchema(schema: JsonObject): JsonObject = buildJsonObject {
    schema.forEach { (key, value) ->
        when (key) {
            "additionalProperties", "\$schema", "strict", "default", "title" -> Unit
            "properties" -> if (value is JsonObject) {
                putJsonObject("properties") {
                    value.forEach { (name, nested) ->
                        if (nested is JsonObject) {
                            put(name, sanitizeGeminiSchema(nested))
                        }
                    }
                }
            }
            "items" -> if (value is JsonObject) {
                put("items", sanitizeGeminiSchema(value))
            } else {
                put(key, value)
            }
            else -> put(key, value)
        }
    }
}

fun isToolsReasoningConflictError(message: String?): Boolean {
    val lower = message?.lowercase().orEmpty()
    if (lower.isBlank()) return false
    val mentionsTools = "tool" in lower || "function" in lower
    val mentionsReasoning = "reasoning" in lower
    val mentionsConflict = "not supported" in lower ||
        "unsupported" in lower ||
        "cannot" in lower ||
        "invalid" in lower
    return mentionsTools && mentionsReasoning && mentionsConflict
}

class ToolCallAccumulator {
    private var id: String? = null
    private var name: String? = null
    private val arguments = StringBuilder()

    fun update(
        id: String? = null,
        name: String? = null,
        argumentsDelta: String? = null,
    ) {
        if (!id.isNullOrBlank()) this.id = id
        if (!name.isNullOrBlank()) this.name = name
        if (!argumentsDelta.isNullOrEmpty()) arguments.append(argumentsDelta)
    }

    fun toEvent(fallbackId: String): ChatStreamEvent.ToolCall? {
        val toolName = name?.takeIf { it.isNotBlank() } ?: return null
        val toolId = id?.takeIf { it.isNotBlank() } ?: fallbackId
        return ChatStreamEvent.ToolCall(
            id = toolId,
            name = toolName,
            arguments = arguments.toString().takeIf { it.isNotBlank() } ?: "{}",
        )
    }
}
