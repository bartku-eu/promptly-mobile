package bartku.promptly.mobile.feature.chat

import bartku.promptly.mobile.core.domain.ChatMessage
import bartku.promptly.mobile.core.domain.DomainChatRole
import bartku.promptly.mobile.core.domain.ToolDefinition
import bartku.promptly.mobile.core.domain.ToolParameter
import java.text.Normalizer
import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

enum class ImagePromptIntent {
    EDIT,
    NEW,
    AMBIGUOUS,
}

enum class ImageIntentOverride {
    EDIT_LAST,
    NEW,
}

internal object ImagePromptIntentClassifier {
    private val NEW_PHRASES = listOf(
        "nowy obraz",
        "nowe zdjecie",
        "nowa grafika",
        "nowy rysunek",
        "nowa ilustracja",
        "od zera",
        "od nowa",
        "wygeneruj nowy",
        "wygeneruj nowe",
        "stworz nowy",
        "stworz nowe",
        "narysuj nowy",
        "narysuj nowe",
        "inny obraz",
        "inne zdjecie",
        "kolejny obraz",
        "kolejne zdjecie",
        "nastepny obraz",
        "nastepne zdjecie",
        "new image",
        "new picture",
        "another image",
        "another picture",
        "different image",
        "from scratch",
        "generate a new",
        "create a new",
        "make a new image",
        "brand new",
        "start over",
    )

    private val EDIT_WORDS = Regex(
        "\\b(" +
            "zmien|zmienie|zmienic|zmieniaj|zmienila|zmienil|popraw|poprawie|poprawic|" +
            "przerob|przerobic|przerabiaj|edytuj|edytowac|edycja|edycji|edycje|editing|dodaj|dodac|dorysuj|dorysowac|" +
            "usun|usunac|wymaz|wymazac|podmien|podmienic|zamien|zamienic|przesun|przesunac|" +
            "powieksz|powiekszyc|pomniejsz|pomniejszyc|obroc|obrocic|odwroc|odbij|" +
            "rozmyj|rozmyc|wyostrz|wyostrzyc|pokoloruj|przemaluj|przebuduj|uzupelnij|wypelnij|" +
            "wyczysc|wykadruj|przytnij|skadruj|zwieksz|zmniejsz|" +
            "change|edit|modify|adjust|fix|improve|update|add|remove|delete|replace|move|" +
            "resize|rotate|crop|blur|sharpen|brighten|darken|recolor|recolour|turn|" +
            "give|put|place" +
            ")\\b",
    )

    private val EDIT_PHRASES = listOf(
        "na tym obrazie",
        "na tym zdjeciu",
        "na obrazie",
        "na zdjeciu",
        "ten obraz",
        "tego obrazu",
        "te zdjecie",
        "tego zdjecia",
        "ostatni obraz",
        "ostatnie zdjecie",
        "poprzedni obraz",
        "poprzednie zdjecie",
        "z tego",
        "z niego",
        "z tej grafiki",
        "this image",
        "this picture",
        "the image",
        "the picture",
        "last image",
        "last picture",
        "previous image",
        "same image",
        "in this picture",
        "on the image",
        "in the image",
        "make it",
        "make the",
    )

    private val IMAGE_TOPIC_WORDS = Regex("\\b(tlo|background|kolor|color|colour|ksztalt|shape)\\b")

    private val GENERATION_WORDS = Regex(
        "\\b(" +
            "narysuj|narysowac|wygeneruj|wygenerowac|stworz|tworzyc|zrob|wyprodukuj|" +
            "generate|create|draw|render|paint" +
            ")\\b",
    )

    fun classify(prompt: String): ImagePromptIntent {
        val normalized = normalize(prompt)
        if (normalized.isBlank()) return ImagePromptIntent.NEW
        if (NEW_PHRASES.any { normalized.contains(it) }) {
            return ImagePromptIntent.NEW
        }
        if (EDIT_PHRASES.any { normalized.contains(it) }) {
            return ImagePromptIntent.EDIT
        }
        if (EDIT_WORDS.containsMatchIn(normalized)) {
            return ImagePromptIntent.EDIT
        }
        if (IMAGE_TOPIC_WORDS.containsMatchIn(normalized) &&
            GENERATION_WORDS.containsMatchIn(normalized).not()
        ) {
            return ImagePromptIntent.EDIT
        }
        if (GENERATION_WORDS.containsMatchIn(normalized)) {
            return ImagePromptIntent.NEW
        }
        return ImagePromptIntent.AMBIGUOUS
    }

    private fun normalize(prompt: String): String {
        val lower = prompt.lowercase(Locale.ROOT).replace('ł', 'l')
        val decomposed = Normalizer.normalize(lower, Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}

internal object ImageIntentRouter {
    const val TOOL_NAME = "route_image_prompt"
    private const val REFERENCE_PATTERN = """^image\s*:\s*(\d+)$"""
    private val referenceRegex = Regex(REFERENCE_PATTERN, RegexOption.IGNORE_CASE)
    private val json = Json { ignoreUnknownKeys = true }

    val tool = ToolDefinition(
        name = TOOL_NAME,
        description = "Decide whether the user's prompt edits an existing conversation image or creates a new image. Always call this tool.",
        parameters = listOf(
            ToolParameter(
                name = "action",
                description = "Use 'edit' to modify an existing conversation image, or 'new' to generate a new image.",
                required = true,
                enumValues = listOf("edit", "new"),
            ),
            ToolParameter(
                name = "reference",
                description = "When action is 'edit', the chosen image reference such as image:1. Omit to use the most recent image.",
            ),
        ),
    )

    data class Decision(
        val edit: Boolean,
        val referenceIndex: Int?,
    )

    fun messages(
        prompt: String,
        images: List<IndexedConversationImage>,
        recentUserMessages: List<String>,
    ): List<ChatMessage> = listOf(
        ChatMessage.text(
            DomainChatRole.SYSTEM,
            "You route prompts in an image conversation. Always call $TOOL_NAME. " +
                "Choose action='edit' when the user wants to modify, correct, restyle, add to or remove " +
                "something from an existing image from this conversation. Choose action='new' when the user " +
                "wants a brand-new image without modifying an existing one. For edit, pick the most relevant " +
                "image reference from the list, or omit reference to use the most recent image. " +
                "Do not answer with regular text; only call the tool.",
        ),
        ChatMessage.text(
            DomainChatRole.USER,
            buildString {
                appendLine("Conversation images:")
                if (images.isEmpty()) {
                    appendLine("- none")
                } else {
                    images.forEach { reference ->
                        append("- image:${reference.index} = ${reference.attachment.displayName}")
                        reference.context?.takeIf { it.isNotBlank() }?.let {
                            append(" (context: \"$it\")")
                        }
                        appendLine()
                    }
                }
                if (recentUserMessages.isNotEmpty()) {
                    appendLine("Recent user prompts:")
                    recentUserMessages.forEach { line ->
                        appendLine("- $line")
                    }
                }
                appendLine()
                appendLine("Latest user prompt:")
                append(prompt)
            },
        ),
    )

    fun parse(arguments: String): Decision? {
        val obj = runCatching {
            json.parseToJsonElement(arguments) as? JsonObject
        }.getOrNull() ?: return null
        val action = obj.stringValue("action")?.trim()?.lowercase(Locale.ROOT) ?: return null
        val edit = when (action) {
            "edit" -> true
            "new" -> false
            else -> return null
        }
        val reference = obj.stringValue("reference")?.trim()?.takeIf { it.isNotBlank() }
        val referenceIndex = reference?.let { raw ->
            referenceRegex.matchEntire(raw)?.groupValues?.get(1)?.toIntOrNull()
        }
        if (edit && reference != null && referenceIndex == null) return null
        return Decision(edit = edit, referenceIndex = referenceIndex)
    }

    private fun JsonObject.stringValue(name: String): String? {
        val element = this[name] ?: return null
        val primitive = element as? JsonPrimitive ?: return null
        return primitive.contentOrNull
    }
}
