package bartku.promptly.mobile.feature.chat

import bartku.promptly.mobile.application.attachment.AttachmentKind
import bartku.promptly.mobile.core.domain.ChatMessage
import bartku.promptly.mobile.core.domain.ContentPart
import bartku.promptly.mobile.core.domain.DomainChatRole

internal object ChatHistoryMapper {
    const val ATTACHED_IMAGE_HISTORY_NOTE = "[Image attachment]"
    const val GENERATED_IMAGE_CONTEXT_NOTE =
        "Generated image from the previous assistant response:"

    private val INTERNAL_IMAGE_MARKERS = Regex(
        """(?i)\[\s*(?:Generated image|Image attachment)\s*\]""",
    )

    fun sanitizeAssistantText(text: String): String =
        text.replace(INTERNAL_IMAGE_MARKERS, "").trimEnd()

    fun map(
        messages: List<UiMessage>,
        supportsVision: Boolean,
        imagePart: (UiAttachment, ByteArray) -> ContentPart.Image,
    ): List<ChatMessage> = buildList {
        messages.forEach { message ->
            when (message.role) {
                ChatRole.USER -> {
                    val parts = userParts(message, supportsVision, imagePart)
                    if (parts.isNotEmpty()) {
                        add(ChatMessage(DomainChatRole.USER, parts))
                    }
                }

                ChatRole.ASSISTANT -> {
                    val generatedImages = message.attachments.filter {
                        it.kind == AttachmentKind.IMAGE
                    }
                    val assistantParts = buildList {
                        val cleanedText = sanitizeAssistantText(message.text)
                        if (cleanedText.isNotBlank()) {
                            add(ContentPart.Text(cleanedText))
                        }
                        message.attachments
                            .filter { it.kind == AttachmentKind.DOCUMENT }
                            .forEach { document ->
                                document.text?.let { extracted ->
                                    add(
                                        ContentPart.Text(
                                            "[Document: ${document.displayName}]\n$extracted",
                                        ),
                                    )
                                }
                            }
                    }
                    if (assistantParts.isNotEmpty()) {
                        add(ChatMessage(DomainChatRole.ASSISTANT, assistantParts))
                    }
                    if (supportsVision && generatedImages.isNotEmpty()) {
                        val imageParts = generatedImages.mapNotNull { attachment ->
                            attachment.imageBytes?.let { bytes ->
                                imagePart(attachment, bytes)
                            }
                        }
                        if (imageParts.isNotEmpty()) {
                            add(
                                ChatMessage(
                                    role = DomainChatRole.USER,
                                    parts = listOf(
                                        ContentPart.Text(GENERATED_IMAGE_CONTEXT_NOTE),
                                    ) + imageParts,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }

    private fun userParts(
        message: UiMessage,
        supportsVision: Boolean,
        imagePart: (UiAttachment, ByteArray) -> ContentPart.Image,
    ): List<ContentPart> = buildList {
        if (message.text.isNotBlank()) {
            add(ContentPart.Text(message.text))
        }
        message.attachments.forEach { attachment ->
            when (attachment.kind) {
                AttachmentKind.IMAGE -> if (supportsVision) {
                    attachment.imageBytes?.let { bytes ->
                        add(imagePart(attachment, bytes))
                    }
                }

                AttachmentKind.DOCUMENT -> attachment.text?.let { extracted ->
                    add(
                        ContentPart.Text(
                            "[Document: ${attachment.displayName}]\n$extracted",
                        ),
                    )
                }
            }
        }
        if (!supportsVision && message.attachments.any { it.kind == AttachmentKind.IMAGE }) {
            add(ContentPart.Text(ATTACHED_IMAGE_HISTORY_NOTE))
        }
    }
}
