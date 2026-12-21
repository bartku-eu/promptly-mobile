package bartku.promptly.mobile.core.domain

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolSchemaTest {
    private val tool = ToolDefinition(
        name = "generate_image",
        description = "Generate an image",
        parameters = listOf(
            ToolParameter("prompt", "Image prompt", required = true),
            ToolParameter("style", "Optional style", enumValues = listOf("photo", "sketch")),
        ),
    )

    @Test
    fun jsonSchemaIsPortableAndOmitsForbiddenKeywords() {
        val schema = tool.toJsonSchema()
        assertFalse(schema.containsKey("additionalProperties"))
        assertEquals("object", schema["type"]?.jsonPrimitive?.content)
        val prompt = schema["properties"]?.jsonObject?.get("prompt")?.jsonObject
        assertEquals("string", prompt?.get("type")?.jsonPrimitive?.content)
        val style = schema["properties"]?.jsonObject?.get("style")?.jsonObject
        assertEquals(2, style?.get("enum")?.jsonArray?.size)
        assertEquals(listOf("prompt"), schema["required"]?.jsonArray?.map {
            it.jsonPrimitive.content
        })
    }

    @Test
    fun jsonSchemaOmitsEmptyRequiredList() {
        val optional = ToolDefinition(
            name = "ping",
            description = "Ping",
            parameters = listOf(ToolParameter("note", "Optional note")),
        )
        assertNull(optional.toJsonSchema()["required"])
    }

    @Test
    fun geminiSchemaSanitizerRemovesUnsupportedKeysRecursively() {
        val raw = buildJsonObject {
            put("type", "object")
            put("additionalProperties", false)
            put("\$schema", "https://json-schema.org/draft/2020-12/schema")
            put("properties", buildJsonObject {
                put("prompt", buildJsonObject {
                    put("type", "string")
                    put("additionalProperties", false)
                })
            })
            put("required", kotlinx.serialization.json.buildJsonArray {
                add(JsonPrimitive("prompt"))
            })
        }
        val sanitized = sanitizeGeminiSchema(raw)
        assertFalse(sanitized.containsKey("additionalProperties"))
        assertFalse(sanitized.containsKey("\$schema"))
        val prompt = sanitized["properties"]?.jsonObject?.get("prompt")?.jsonObject
        assertFalse(prompt?.containsKey("additionalProperties") ?: true)
        assertEquals("string", prompt?.get("type")?.jsonPrimitive?.content)
        assertFalse(tool.toGeminiJsonSchema().containsKey("additionalProperties"))
    }

    @Test
    fun detectsToolsAndReasoningConflictMessages() {
        assertTrue(
            isToolsReasoningConflictError(
                "Function tools with reasoning_effort are not supported for gpt-6-luna in /v1/chat/completions.",
            ),
        )
        assertFalse(
            isToolsReasoningConflictError(
                "Invalid JSON payload received. Unknown name \"additionalProperties\"",
            ),
        )
        assertFalse(isToolsReasoningConflictError(null))
    }
}
