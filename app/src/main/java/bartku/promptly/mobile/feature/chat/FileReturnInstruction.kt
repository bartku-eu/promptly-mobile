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

    fun forRequest(text: String, attachments: List<UiAttachment>): String? {
        val documents = attachments.filter { attachment ->
            attachment.kind == AttachmentKind.DOCUMENT && !attachment.text.isNullOrBlank()
        }
        val lower = text.lowercase()
        val mentionsFile = FILE_WORD.containsMatchIn(text) ||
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
            if (documents.isNotEmpty()) {
                appendLine(
                    "Attached files: " +
                        documents.joinToString(", ") { it.displayName } +
                        ". Preserve the original filename when editing an attached file.",
                )
                if (documents.any { it.displayName.endsWith(".pdf", ignoreCase = true) }) {
                    appendLine(
                        "The attached PDF was extracted as text. Return edited PDF content " +
                            "as a Markdown .md file, not as a PDF.",
                    )
                }
            }
        }.trim()
    }
}
