package bartku.promptly.mobile.feature.chat

import bartku.promptly.mobile.application.attachment.AttachmentKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FileReturnInstructionTest {
    private fun document(name: String) = UiAttachment(
        id = name,
        kind = AttachmentKind.DOCUMENT,
        displayName = name,
        mimeType = "text/markdown",
        sizeBytes = 10,
        text = "# Project",
    )

    @Test
    fun documentAttachmentAlwaysAddsInstruction() {
        val instruction = FileReturnInstruction.forRequest(
            text = "Co poprawić w tym pliku?",
            attachments = listOf(document("Promptly-Project.md")),
        )
        assertTrue(instruction != null)
        assertTrue(instruction!!.contains("Promptly-Project.md"))
        assertTrue(instruction.contains("filename="))
    }

    @Test
    fun fileRequestWithoutAttachmentAddsInstruction() {
        val instruction = FileReturnInstruction.forRequest(
            text = "Utwórz plik notes.md z krótką notatką",
            attachments = emptyList(),
        )
        assertTrue(instruction != null)
        assertTrue(instruction!!.contains("complete final file"))
    }

    @Test
    fun normalConversationHasNoInstruction() {
        assertNull(
            FileReturnInstruction.forRequest(
                text = "Wyjaśnij, czym jest Kotlin",
                attachments = emptyList(),
            ),
        )
        assertNull(
            FileReturnInstruction.forRequest(
                text = "Opowiedz o moim profile",
                attachments = emptyList(),
            ),
        )
    }

    @Test
    fun instructionListsMultipleAttachedFiles() {
        val instruction = FileReturnInstruction.forRequest(
            text = "Popraw oba pliki",
            attachments = listOf(document("a.md"), document("b.md")),
        )
        assertEquals(true, instruction?.contains("a.md"))
        assertEquals(true, instruction?.contains("b.md"))
    }

    @Test
    fun pdfRequestAddsMarkdownPdfAndImageReferences() {
        val images = listOf(
            IndexedConversationImage(
                index = 1,
                attachment = UiAttachment(
                    id = "img-1",
                    kind = AttachmentKind.IMAGE,
                    displayName = "pizza.png",
                    mimeType = "image/png",
                    sizeBytes = 10,
                    imageBytes = byteArrayOf(1, 2, 3),
                ),
                context = "Zdjęcie pizzy",
            ),
            IndexedConversationImage(
                index = 2,
                attachment = UiAttachment(
                    id = "img-2",
                    kind = AttachmentKind.IMAGE,
                    displayName = "dog.jpg",
                    mimeType = "image/jpeg",
                    sizeBytes = 10,
                    imageBytes = byteArrayOf(4, 5, 6),
                ),
                context = "Pies",
            ),
        )

        val instruction = FileReturnInstruction.forRequest(
            text = "Przygotuj przepis na pizzę jako PDF",
            attachments = emptyList(),
            conversationImages = images,
        )

        assertTrue(instruction != null)
        val text = instruction!!
        assertTrue(text.contains(".pdf"))
        assertTrue(text.contains("Markdown"))
        assertTrue(text.contains("image:1"))
        assertTrue(text.contains("pizza.png"))
        assertTrue(text.contains("Zdjęcie pizzy"))
        assertTrue(text.contains("image:2"))
        assertTrue(text.contains("dog.jpg"))
        assertTrue(text.contains("relevant"))
        assertTrue(text.contains("base64"))
    }

    @Test
    fun pdfRequestWithoutImagesForbidsImageReferences() {
        val instruction = FileReturnInstruction.forRequest(
            text = "Zrób instrukcję PDF",
            attachments = emptyList(),
        )
        assertTrue(instruction != null)
        assertTrue(instruction!!.contains("No images are available"))
    }
}
