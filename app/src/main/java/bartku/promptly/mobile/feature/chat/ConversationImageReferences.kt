package bartku.promptly.mobile.feature.chat

import androidx.compose.runtime.staticCompositionLocalOf
import bartku.promptly.mobile.application.attachment.AttachmentKind

data class IndexedConversationImage(
    val index: Int,
    val attachment: UiAttachment,
    val context: String?,
)

val LocalConversationImages = staticCompositionLocalOf<Map<Int, ByteArray>> { emptyMap() }

object ConversationImageReferences {
    fun collect(messages: List<UiMessage>): List<IndexedConversationImage> {
        val images = mutableListOf<IndexedConversationImage>()
        var previousUserText = ""
        messages.forEach { message ->
            if (message.role == ChatRole.USER && message.text.isNotBlank()) {
                previousUserText = message.text.trim()
            }
            message.attachments
                .filter { it.kind == AttachmentKind.IMAGE && it.imageBytes != null }
                .forEach { attachment ->
                    val rawContext = when (message.role) {
                        ChatRole.USER -> message.text.takeIf { it.isNotBlank() }
                        ChatRole.ASSISTANT -> previousUserText.takeIf { it.isNotBlank() }
                    }
                    images += IndexedConversationImage(
                        index = images.size + 1,
                        attachment = attachment,
                        context = rawContext
                            ?.replace(Regex("\\s+"), " ")
                            ?.trim()
                            ?.take(120)
                            ?.takeIf { it.isNotBlank() },
                    )
                }
        }
        return images
    }

    fun imageMap(messages: List<UiMessage>): Map<Int, ByteArray> =
        collect(messages).mapNotNull { reference ->
            reference.attachment.imageBytes?.let { reference.index to it }
        }.toMap()
}
