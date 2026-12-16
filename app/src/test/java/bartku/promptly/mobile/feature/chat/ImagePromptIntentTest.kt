package bartku.promptly.mobile.feature.chat

import bartku.promptly.mobile.application.attachment.AttachmentKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImagePromptIntentTest {
    @Test
    fun classifiesPolishEditPrompts() {
        assertEquals(
            ImagePromptIntent.EDIT,
            ImagePromptIntentClassifier.classify("zmień hulajnogę na rower"),
        )
        assertEquals(
            ImagePromptIntent.EDIT,
            ImagePromptIntentClassifier.classify("zmien jukajnoge na rower"),
        )
        assertEquals(
            ImagePromptIntent.EDIT,
            ImagePromptIntentClassifier.classify("dodaj zieloną czapkę"),
        )
        assertEquals(
            ImagePromptIntent.EDIT,
            ImagePromptIntentClassifier.classify("usuń tło"),
        )
        assertEquals(
            ImagePromptIntent.EDIT,
            ImagePromptIntentClassifier.classify("popraw tło na plażę"),
        )
        assertEquals(
            ImagePromptIntent.EDIT,
            ImagePromptIntentClassifier.classify("przerób to na plakat"),
        )
    }

    @Test
    fun classifiesNewImagePrompts() {
        assertEquals(
            ImagePromptIntent.NEW,
            ImagePromptIntentClassifier.classify("nowy obraz psa na łące"),
        )
        assertEquals(
            ImagePromptIntent.NEW,
            ImagePromptIntentClassifier.classify("wygeneruj nowy obraz smoka"),
        )
        assertEquals(
            ImagePromptIntent.NEW,
            ImagePromptIntentClassifier.classify("wygeneruj smoka na rowerze"),
        )
        assertEquals(
            ImagePromptIntent.NEW,
            ImagePromptIntentClassifier.classify("make a new image of a dog"),
        )
    }

    @Test
    fun ambiguousPromptsNeedChoice() {
        assertEquals(
            ImagePromptIntent.AMBIGUOUS,
            ImagePromptIntentClassifier.classify("a teraz pies na łące"),
        )
        assertEquals(
            ImagePromptIntent.AMBIGUOUS,
            ImagePromptIntentClassifier.classify("pies na łące"),
        )
    }

    @Test
    fun classifiesEnglishPrompts() {
        assertEquals(
            ImagePromptIntent.EDIT,
            ImagePromptIntentClassifier.classify("change the background to blue"),
        )
        assertEquals(
            ImagePromptIntent.EDIT,
            ImagePromptIntentClassifier.classify("edit this image, add a hat"),
        )
        assertEquals(
            ImagePromptIntent.NEW,
            ImagePromptIntentClassifier.classify("create a dog on a skateboard"),
        )
    }

    @Test
    fun routerParsesEditWithReferenceAndNew() {
        val edit = ImageIntentRouter.parse("""{"action":"edit","reference":"image:2"}""")
        assertEquals(ImageIntentRouter.Decision(edit = true, referenceIndex = 2), edit)

        val editLatest = ImageIntentRouter.parse("""{"action":"edit"}""")
        assertEquals(ImageIntentRouter.Decision(edit = true, referenceIndex = null), editLatest)

        val new = ImageIntentRouter.parse("""{"action":"new"}""")
        assertEquals(ImageIntentRouter.Decision(edit = false, referenceIndex = null), new)

        assertNull(ImageIntentRouter.parse("""{"action":"edit","reference":"nope"}"""))
        assertNull(ImageIntentRouter.parse("""{"action":"other"}"""))
        assertNull(ImageIntentRouter.parse("not json"))
    }

    @Test
    fun routerMessagesIncludeImagesAndPrompt() {
        val image = UiAttachment(
            id = "img-1",
            kind = AttachmentKind.IMAGE,
            displayName = "pizza.png",
            mimeType = "image/png",
            sizeBytes = 3,
            imageBytes = byteArrayOf(1, 2, 3),
        )
        val messages = ImageIntentRouter.messages(
            prompt = "zmień ser na wegański",
            images = listOf(
                IndexedConversationImage(
                    index = 1,
                    attachment = image,
                    context = "Zdjęcie pizzy",
                ),
            ),
            recentUserMessages = listOf("Wygeneruj pizzę"),
        )

        assertEquals(2, messages.size)
        val text = messages.last().parts.first().toString()
        assertTrue(text.contains("image:1"))
        assertTrue(text.contains("pizza.png"))
        assertTrue(text.contains("Zdjęcie pizzy"))
        assertTrue(text.contains("zmień ser na wegański"))
        assertEquals(ImageIntentRouter.TOOL_NAME, ImageIntentRouter.tool.name)
        assertFalse(ImageIntentRouter.tool.parameters.none { it.name == "action" })
    }
}
