package bartku.promptly.mobile.feature.chat

import bartku.promptly.mobile.application.attachment.AttachmentKind
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConversationImageReferencesTest {
    private fun image(id: String, bytes: ByteArray) = UiAttachment(
        id = id,
        kind = AttachmentKind.IMAGE,
        displayName = "$id.png",
        mimeType = "image/png",
        sizeBytes = bytes.size.toLong(),
        imageBytes = bytes,
    )

    @Test
    fun numbersImagesChronologicallyAndKeepsContext() {
        val messages = listOf(
            UiMessage(
                id = "1",
                role = ChatRole.USER,
                text = "To jest pizza",
                attachments = listOf(image("pizza", byteArrayOf(1, 2))),
            ),
            UiMessage(
                id = "2",
                role = ChatRole.ASSISTANT,
                attachments = listOf(image("burger", byteArrayOf(3, 4))),
            ),
            UiMessage(
                id = "3",
                role = ChatRole.USER,
                text = "Narysuj psa",
                attachments = listOf(image("dog", byteArrayOf(5, 6))),
            ),
        )

        val refs = ConversationImageReferences.collect(messages)

        assertEquals(listOf(1, 2, 3), refs.map { it.index })
        assertEquals(listOf("pizza.png", "burger.png", "dog.png"), refs.map { it.attachment.displayName })
        assertEquals("To jest pizza", refs[0].context)
        assertEquals("To jest pizza", refs[1].context)
        assertEquals("Narysuj psa", refs[2].context)

        val map = ConversationImageReferences.imageMap(messages)
        assertArrayEquals(byteArrayOf(1, 2), map[1])
        assertArrayEquals(byteArrayOf(3, 4), map[2])
        assertArrayEquals(byteArrayOf(5, 6), map[3])
    }

    @Test
    fun ignoresAttachmentsWithoutBytesAndNonImages() {
        val messages = listOf(
            UiMessage(
                id = "1",
                role = ChatRole.USER,
                attachments = listOf(
                    UiAttachment(
                        id = "doc",
                        kind = AttachmentKind.DOCUMENT,
                        displayName = "notes.md",
                        mimeType = "text/markdown",
                        sizeBytes = 10,
                        text = "# Notes",
                    ),
                    UiAttachment(
                        id = "broken",
                        kind = AttachmentKind.IMAGE,
                        displayName = "broken.png",
                        mimeType = "image/png",
                        sizeBytes = 0,
                        imageBytes = null,
                    ),
                ),
            ),
        )

        assertEquals(emptyList<IndexedConversationImage>(), ConversationImageReferences.collect(messages))
        assertNull(ConversationImageReferences.imageMap(messages)[1])
    }
}
