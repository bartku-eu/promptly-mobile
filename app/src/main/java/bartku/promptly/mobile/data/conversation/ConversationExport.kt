package bartku.promptly.mobile.data.conversation

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

enum class ConversationExportFormat(val extension: String, val mimeType: String) {
    MARKDOWN("md", "text/markdown"),
    JSON("json", "application/json"),
}

data class ConversationExport(
    val format: ConversationExportFormat,
    val fileName: String,
    val mimeType: String,
    val content: String,
)

object ConversationExporter {
    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
    }

    fun build(
        summary: ConversationSummary,
        messages: List<StoredMessage>,
        format: ConversationExportFormat,
        exportedAt: Long = System.currentTimeMillis(),
    ): ConversationExport {
        val baseName = safeBaseName(summary.title)
        val fileName = "promptly-$baseName.${format.extension}"
        val content = when (format) {
            ConversationExportFormat.MARKDOWN -> markdown(summary, messages, exportedAt)
            ConversationExportFormat.JSON -> json(summary, messages, exportedAt)
        }
        return ConversationExport(
            format = format,
            fileName = fileName,
            mimeType = format.mimeType,
            content = content,
        )
    }

    private fun markdown(
        summary: ConversationSummary,
        messages: List<StoredMessage>,
        exportedAt: Long,
    ): String = buildString {
        appendLine("# ${summary.title.ifBlank { "Conversation" }}")
        appendLine()
        appendLine("_Exported: ${timestamp(exportedAt)}_")
        appendLine()
        messages.forEach { message ->
            val role = when (message.role) {
                StoredMessageRole.USER -> "User"
                StoredMessageRole.ASSISTANT -> "Assistant"
            }
            appendLine("## $role")
            appendLine()
            if (message.text.isNotBlank()) {
                appendLine(message.text.trimEnd())
                appendLine()
            }
            if (message.errorText != null) {
                appendLine("> Error: ${message.errorText}")
                appendLine()
            }
            if (message.status == StoredMessageStatus.STOPPED) {
                appendLine("_Stopped_")
                appendLine()
            }
            if (message.attachments.isNotEmpty()) {
                appendLine("Attachments:")
                message.attachments.forEach { attachment ->
                    val details = buildString {
                        append("- ${attachment.kind.name.lowercase()}: ${attachment.displayName}")
                        append(" (${attachment.mimeType}, ${attachment.sizeBytes} B)")
                        attachment.sourceLabel
                            ?.takeIf { it.isNotBlank() }
                            ?.let { append(" — $it") }
                    }
                    appendLine(details)
                }
                appendLine()
            }
        }
    }.trimEnd() + "\n"

    private fun json(
        summary: ConversationSummary,
        messages: List<StoredMessage>,
        exportedAt: Long,
    ): String {
        val root = buildJsonObject {
            put("title", summary.title)
            put("exportedAt", timestamp(exportedAt))
            put(
                "messages",
                buildJsonArray {
                    messages.forEach { message ->
                        add(
                            buildJsonObject {
                                put("role", message.role.name.lowercase())
                                put("text", message.text)
                                put("status", message.status.name.lowercase())
                                message.errorText?.let { put("error", it) }
                                put(
                                    "attachments",
                                    buildJsonArray {
                                        message.attachments.forEach { attachment ->
                                            add(
                                                buildJsonObject {
                                                    put("kind", attachment.kind.name.lowercase())
                                                    put("displayName", attachment.displayName)
                                                    put("mimeType", attachment.mimeType)
                                                    put("sizeBytes", attachment.sizeBytes)
                                                    attachment.sourceLabel?.let {
                                                        put("sourceLabel", it)
                                                    }
                                                },
                                            )
                                        }
                                    },
                                )
                            },
                        )
                    }
                },
            )
        }
        return json.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), root) + "\n"
    }

    private fun safeBaseName(title: String): String {
        val cleaned = title
            .trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("[^\\p{L}\\p{N}]+"), "-")
            .trim('-')
            .take(48)
        return cleaned.ifBlank { "conversation" }
    }

    private fun timestamp(millis: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }
            .format(Date(millis))
}
