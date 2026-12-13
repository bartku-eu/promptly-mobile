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
}
