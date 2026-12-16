package bartku.promptly.mobile.feature.chat

import bartku.promptly.mobile.application.attachment.AttachmentKind
import bartku.promptly.mobile.core.domain.ContentPart
import bartku.promptly.mobile.core.domain.DomainChatRole
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatHistoryMapperTest {
    private val generatedImage = UiAttachment(
        id = "generated-1",
        kind = AttachmentKind.IMAGE,
        displayName = "generated-1.png",
        mimeType = "image/png",
        sizeBytes = 3,
        imageBytes = byteArrayOf(1, 2, 3),
    )

    private val attachedImage = UiAttachment(
        id = "attached-1",
        kind = AttachmentKind.IMAGE,
        displayName = "photo.jpg",
        mimeType = "image/jpeg",
        sizeBytes = 3,
        imageBytes = byteArrayOf(4, 5, 6),
    )

    private fun imagePart(attachment: UiAttachment, bytes: ByteArray): ContentPart.Image =
        ContentPart.Image(
            bytes = bytes,
            mimeType = attachment.mimeType,
            displayName = attachment.displayName,
        )

    @Test
    fun visionModelSeesGeneratedImageAsSyntheticUserMessage() {
        val messages = listOf(
            UiMessage(id = "1", role = ChatRole.USER, text = "Narysuj kota"),
            UiMessage(
                id = "2",
                role = ChatRole.ASSISTANT,
                attachments = listOf(generatedImage),
            ),
        )

        val mapped = ChatHistoryMapper.map(messages, supportsVision = true, ::imagePart)

        assertEquals(3, mapped.size)
        assertEquals(DomainChatRole.USER, mapped[0].role)
        assertEquals(DomainChatRole.ASSISTANT, mapped[1].role)
        assertEquals(
            listOf(ContentPart.Text(ChatHistoryMapper.GENERATED_IMAGE_HISTORY_NOTE)),
            mapped[1].parts,
        )
        assertEquals(DomainChatRole.USER, mapped[2].role)
        assertEquals(
            ChatHistoryMapper.GENERATED_IMAGE_CONTEXT_NOTE,
            (mapped[2].parts.first() as ContentPart.Text).text,
        )
        val image = mapped[2].parts.filterIsInstance<ContentPart.Image>().single()
        assertArrayEquals(byteArrayOf(1, 2, 3), image.bytes)
        assertEquals("image/png", image.mimeType)
    }

    @Test
    fun nonVisionModelGetsOnlyPlaceholderForGeneratedImage() {
        val messages = listOf(
            UiMessage(id = "1", role = ChatRole.USER, text = "Narysuj kota"),
            UiMessage(
                id = "2",
                role = ChatRole.ASSISTANT,
                attachments = listOf(generatedImage),
            ),
            UiMessage(id = "3", role = ChatRole.USER, text = "Co dalej?"),
        )

        val mapped = ChatHistoryMapper.map(messages, supportsVision = false, ::imagePart)

        assertEquals(3, mapped.size)
        assertTrue(mapped.flatMap { it.parts }.none { it is ContentPart.Image })
        assertEquals(
            listOf(ContentPart.Text(ChatHistoryMapper.GENERATED_IMAGE_HISTORY_NOTE)),
            mapped[1].parts,
        )
        assertEquals(
            listOf(ContentPart.Text("Co dalej?")),
            mapped[2].parts,
        )
    }

    @Test
    fun visionModelSeesUserAttachedImage() {
        val messages = listOf(
            UiMessage(
                id = "1",
                role = ChatRole.USER,
                text = "Co jest na zdjęciu?",
                attachments = listOf(attachedImage),
            ),
        )

        val mapped = ChatHistoryMapper.map(messages, supportsVision = true, ::imagePart)

        val parts = mapped.single().parts
        assertEquals(ContentPart.Text("Co jest na zdjęciu?"), parts.first())
        val image = parts.filterIsInstance<ContentPart.Image>().single()
        assertArrayEquals(byteArrayOf(4, 5, 6), image.bytes)
        assertEquals("image/jpeg", image.mimeType)
    }

    @Test
    fun nonVisionModelIgnoresUserAttachedImageInHistory() {
        val messages = listOf(
            UiMessage(
                id = "1",
                role = ChatRole.USER,
                text = "Co jest na zdjęciu?",
                attachments = listOf(attachedImage),
            ),
            UiMessage(id = "2", role = ChatRole.USER, text = "Kontynuujmy"),
        )

        val mapped = ChatHistoryMapper.map(messages, supportsVision = false, ::imagePart)

        assertTrue(mapped.flatMap { it.parts }.none { it is ContentPart.Image })
        assertTrue(
            (mapped[0].parts.last() as ContentPart.Text)
                .text == ChatHistoryMapper.ATTACHED_IMAGE_HISTORY_NOTE,
        )
        assertEquals(listOf(ContentPart.Text("Kontynuujmy")), mapped[1].parts)
    }

    @Test
    fun multipleGeneratedImagesStayTogetherInOneUserContextMessage() {
        val secondImage = generatedImage.copy(id = "generated-2")
        val messages = listOf(
            UiMessage(
                id = "1",
                role = ChatRole.ASSISTANT,
                attachments = listOf(generatedImage, secondImage),
            ),
        )

        val mapped = ChatHistoryMapper.map(messages, supportsVision = true, ::imagePart)

        assertEquals(2, mapped.size)
        assertEquals(2, mapped[1].parts.filterIsInstance<ContentPart.Image>().size)
    }
}
