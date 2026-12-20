package bartku.promptly.mobile.data.conversation

import bartku.promptly.mobile.application.attachment.AttachmentKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationExportTest {
    private val summary = ConversationSummary(
        id = "conversation-1",
        title = "Zażółć gęślą jaźń",
        updatedAt = 1000L,
    )
    private val messages = listOf(
        StoredMessage(
            id = "user-1",
            role = StoredMessageRole.USER,
            text = "Hello world",
            status = StoredMessageStatus.COMPLETE,
            errorText = null,
            attachments = listOf(
                StoredAttachment(
                    id = "att-1",
                    kind = AttachmentKind.IMAGE,
                    displayName = "photo.png",
                    mimeType = "image/png",
                    sizeBytes = 42,
                    sourceLabel = "Test model",
                ),
            ),
        ),
        StoredMessage(
            id = "assistant-1",
            role = StoredMessageRole.ASSISTANT,
            text = "Answer",
            status = StoredMessageStatus.COMPLETE,
            errorText = null,
            attachments = emptyList(),
        ),
    )

    @Test
    fun buildsMarkdownExportWithMessagesAndAttachments() {
        val export = ConversationExporter.build(
            summary = summary,
            messages = messages,
            format = ConversationExportFormat.MARKDOWN,
            exportedAt = 0L,
        )
        assertTrue(export.fileName.endsWith(".md"))
        assertEquals("text/markdown", export.mimeType)
        assertTrue(export.content.contains("# Zażółć gęślą jaźń"))
        assertTrue(export.content.contains("## User"))
        assertTrue(export.content.contains("Hello world"))
        assertTrue(export.content.contains("## Assistant"))
        assertTrue(export.content.contains("Answer"))
        assertTrue(export.content.contains("photo.png"))
        assertTrue(export.content.contains("Test model"))
    }

    @Test
    fun buildsJsonExportWithStructuredMessages() {
        val export = ConversationExporter.build(
            summary = summary,
            messages = messages,
            format = ConversationExportFormat.JSON,
            exportedAt = 0L,
        )
        assertTrue(export.fileName.endsWith(".json"))
        assertEquals("application/json", export.mimeType)
        assertTrue(export.content.contains("\"title\": \"Zażółć gęślą jaźń\""))
        assertTrue(export.content.contains("\"role\": \"user\""))
        assertTrue(export.content.contains("\"role\": \"assistant\""))
        assertTrue(export.content.contains("\"displayName\": \"photo.png\""))
    }
}
