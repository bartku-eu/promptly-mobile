package bartku.promptly.mobile.feature.chat

import bartku.promptly.mobile.application.attachment.AttachmentKind

/**
 * Adds a small system instruction when the user is working with files.
 *
 * Providers currently return only text. The instruction asks the model to
 * return a complete file in a fenced block with a filename so the app can show
 * a saveable file card instead of a generic code snippet.
 */
object FileReturnInstruction {
    private val FILE_EXTENSION = Regex(
        """\.(md|markdown|txt|kt|kts|java|json|yaml|yml|csv|html|css|js|ts|tsx|jsx|py|xml|pdf|sql|sh)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val FILE_WORD = Regex(
        """\b(plik|pliku|pliki|file|files)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val FILE_SIGNAL = listOf(
        "save as",
        "zapisz jako",
        "utwórz plik",
        "utworz plik",
        "create file",
        "wygeneruj plik",
        "generate file",
        "zwróć plik",
        "zwroc plik",
        "return file",
    )
    private val PDF_WORD = Regex("""\bpdf\b""", RegexOption.IGNORE_CASE)

    fun forRequest(
        text: String,
        attachments: List<UiAttachment>,
        conversationImages: List<IndexedConversationImage> = emptyList(),
    ): String? {
        val documents = attachments.filter { attachment ->
            attachment.kind == AttachmentKind.DOCUMENT && !attachment.text.isNullOrBlank()
        }
        val lower = text.lowercase()
        val mentionsPdf = PDF_WORD.containsMatchIn(text)
        val mentionsFile = mentionsPdf ||
            FILE_WORD.containsMatchIn(text) ||
            FILE_SIGNAL.any { lower.contains(it) } ||
            FILE_EXTENSION.containsMatchIn(text)
        if (documents.isEmpty() && !mentionsFile) return null

        return buildString {
            appendLine("You can return files to the user as fenced code blocks.")
            appendLine(
                "When the user asks you to create, edit, or return a complete file, " +
                    "reply with the complete final file content in a fenced code block.",
            )
            appendLine("Put the language after the opening backticks and the filename in the info string.")
            appendLine("Use four backticks so nested code fences stay inside the file:")
            appendLine("````markdown filename=\"Promptly-Project.md\"")
            appendLine("...complete file content...")
            appendLine("````")
            appendLine(
                "Return each complete file in a separate block with its own filename. " +
                    "Do not truncate the file, do not return a diff and do not add commentary inside the block.",
            )
            if (mentionsPdf) {
                appendLine(
                    "For a PDF request, the app renders the PDF locally from Markdown. " +
                        "Return the complete document as Markdown in a fenced block whose filename ends in .pdf. " +
                        "Never return raw PDF bytes or base64.",
                )
                appendLine("Example PDF block:")
                appendLine("````markdown filename=\"przepis.pdf\"")
                appendLine("# Przepis\n\nTreść dokumentu...")
                appendLine("````")
                if (conversationImages.isNotEmpty()) {
                    appendLine(
                        "To embed an image from this conversation, put a Markdown image on its own line " +
                            "exactly where it should appear in the document: ![Opis](image:N). " +
                            "Select only images that are relevant to the document and omit unrelated images. " +
                            "Do not invent image references that are not listed below.",
                    )
                    appendLine("Available conversation images:")
                    conversationImages.forEach { reference ->
                        val context = reference.context
                            ?.takeIf { it.isNotBlank() }
                            ?.let { " (context: \"$it\")" }
                            .orEmpty()
                        appendLine(
                            "- image:${reference.index} = ${reference.attachment.displayName}$context",
                        )
                    }
                } else {
                    appendLine(
                        "No images are available in this conversation; do not include image references.",
                    )
                }
            }
            if (documents.isNotEmpty()) {
                appendLine(
                    "Attached files: " +
                        documents.joinToString(", ") { it.displayName } +
                        ". Preserve the original filename when editing an attached file.",
                )
                if (documents.any { it.displayName.endsWith(".pdf", ignoreCase = true) }) {
                    appendLine(
                        "The attached PDF was extracted as text. If the user asks for a new or updated PDF, " +
                            "return the complete content as Markdown in a .pdf file block; otherwise return " +
                            "edited content as a Markdown .md file.",
                    )
                }
            }
        }.trim()
    }
}
