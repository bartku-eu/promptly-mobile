package bartku.promptly.mobile.core.domain

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

fun ToolDefinition.toJsonSchema() = buildJsonObject {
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
    putJsonArray("required") {
        parameters.filter { it.required }.forEach { parameter ->
            add(JsonPrimitive(parameter.name))
        }
    }
    put("additionalProperties", false)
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
