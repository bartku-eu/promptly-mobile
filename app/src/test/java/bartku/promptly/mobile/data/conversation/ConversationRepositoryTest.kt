package bartku.promptly.mobile.data.conversation

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import bartku.promptly.mobile.application.attachment.AttachmentKind
import bartku.promptly.mobile.data.db.PromptlyDatabase
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ConversationRepositoryTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var database: PromptlyDatabase
    private lateinit var repository: ConversationRepository
    private lateinit var attachmentsRoot: File
    private var now = 1_000L

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, PromptlyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        attachmentsRoot = temporaryFolder.newFolder("attachments")
        repository = ConversationRepository(
            database = database,
            attachmentStore = AttachmentStore(attachmentsRoot),
            clock = { now },
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun persistsConversationMessagesAndAttachments() = runBlocking {
        val conversationId = repository.createConversation(
            title = "Test conversation",
            providerId = "mock",
            accountId = "account-1",
            modelId = "mock-fast",
        )
        val imageBytes = byteArrayOf(1, 2, 3, 4)
        repository.appendMessage(
            conversationId = conversationId,
            messageId = "message-1",
            role = StoredMessageRole.USER,
            text = "Describe this",
            status = StoredMessageStatus.COMPLETE,
            attachments = listOf(
                StoredAttachmentInput(
                    id = "attachment-1",
                    kind = AttachmentKind.IMAGE,
                    displayName = "photo.png",
                    mimeType = "image/png",
                    sizeBytes = imageBytes.size.toLong(),
                    imageBytes = imageBytes,
                    sourceLabel = "Nano Banana 3 · Google Gemini",
                ),
                StoredAttachmentInput(
                    id = "attachment-2",
                    kind = AttachmentKind.DOCUMENT,
                    displayName = "notes.md",
                    mimeType = "text/markdown",
                    sizeBytes = 10,
                    text = "# Notes",
                ),
            ),
        )
        now = 2_000L
        repository.appendMessage(
            conversationId = conversationId,
            messageId = "message-2",
            role = StoredMessageRole.ASSISTANT,
            text = "Answer",
            status = StoredMessageStatus.COMPLETE,
        )

        val messages = repository.messages(conversationId)
        assertEquals(2, messages.size)
        assertEquals("Describe this", messages[0].text)
        assertEquals(2, messages[0].attachments.size)
        assertArrayEquals(imageBytes, messages[0].attachments[0].imageBytes)
        assertEquals("Nano Banana 3 · Google Gemini", messages[0].attachments[0].sourceLabel)
        assertEquals("# Notes", messages[0].attachments[1].text)
        assertEquals("Answer", messages[1].text)

        val conversation = repository.observeConversations().first().single()
        assertEquals("Test conversation", conversation.title)
        assertEquals(2_000L, conversation.updatedAt)
    }

    @Test
    fun renamesAndDeletesConversationWithAttachmentFiles() = runBlocking {
        val conversationId = repository.createConversation(
            title = "Old title",
            providerId = null,
            accountId = null,
            modelId = null,
        )
        repository.appendMessage(
            conversationId = conversationId,
            messageId = "message-1",
            role = StoredMessageRole.USER,
            text = "Image",
            status = StoredMessageStatus.COMPLETE,
            attachments = listOf(
                StoredAttachmentInput(
                    id = "attachment-1",
                    kind = AttachmentKind.IMAGE,
                    displayName = "photo.png",
                    mimeType = "image/png",
                    sizeBytes = 3,
                    imageBytes = byteArrayOf(1, 2, 3),
                ),
            ),
        )
        assertTrue(File(attachmentsRoot, conversationId).exists())

        repository.renameConversation(conversationId, "New title")
        assertEquals("New title", repository.observeConversations().first().single().title)

        repository.deleteConversation(conversationId)
        assertTrue(repository.messages(conversationId).isEmpty())
        assertTrue(repository.observeConversations().first().isEmpty())
        assertFalse(File(attachmentsRoot, conversationId).exists())
    }

    @Test
    fun tracksChatAndImageTurnsForHistoryKind() = runBlocking {
        val conversationId = repository.createConversation(
            title = "Mixed",
            providerId = "mock",
            accountId = null,
            modelId = "mock-fast",
        )
        var summary = repository.observeConversations().first().single()
        assertFalse(summary.hasChatTurns)
        assertFalse(summary.hasImageTurns)

        repository.markChatTurn(conversationId)
        summary = repository.observeConversations().first().single()
        assertTrue(summary.hasChatTurns)
        assertFalse(summary.hasImageTurns)

        repository.markImageTurn(conversationId)
        summary = repository.observeConversations().first().single()
        assertTrue(summary.hasChatTurns)
        assertTrue(summary.hasImageTurns)
    }

    @Test
    fun pinsConversationsAndSearchesTitlesAndMessagesWithPolishNormalization() = runBlocking {
        now = 1_000L
        val polishId = repository.createConversation(
            title = "Zażółć gęślą jaźń",
            providerId = "mock",
            accountId = null,
            modelId = "mock-fast",
        )
        now = 2_000L
        val cookingId = repository.createConversation(
            title = "Gotowanie",
            providerId = "mock",
            accountId = null,
            modelId = "mock-fast",
        )
        repository.appendMessage(
            conversationId = cookingId,
            role = StoredMessageRole.USER,
            text = "Podaj przepis na żurek",
            status = StoredMessageStatus.COMPLETE,
        )
        now = 3_000L
        val thirdId = repository.createConversation(
            title = "Trzecia rozmowa",
            providerId = "mock",
            accountId = null,
            modelId = "mock-fast",
        )

        assertEquals("zazolc gesla jazn", normalizeSearchText("Zażółć gęślą jaźń"))
        assertEquals(
            listOf(polishId),
            repository.searchConversations("zazolc").map { it.id },
        )
        assertEquals(
            listOf(cookingId),
            repository.searchConversations("zurek").map { it.id },
        )
        assertEquals(
            listOf(cookingId),
            repository.searchConversations("GOTOW").map { it.id },
        )
        assertTrue(repository.searchConversations("nie istnieje").isEmpty())

        repository.setPinned(polishId, true)
        val pinned = repository.observeConversations().first()
        assertEquals(listOf(polishId, thirdId, cookingId), pinned.map { it.id })
        assertTrue(pinned.first().pinned)
        assertEquals(
            listOf(polishId),
            repository.searchConversations("zazolc").map { it.id },
        )

        repository.setPinned(polishId, false)
        assertEquals(
            listOf(thirdId, cookingId, polishId),
            repository.observeConversations().first().map { it.id },
        )
    }

    @Test
    fun persistsConversationWebSearchState() = runBlocking {
        val conversationId = repository.createConversation(
            title = "Web chat",
            providerId = "mock",
            accountId = null,
            modelId = "mock-fast",
        )
        repository.updateConversationWebSearch(conversationId, true)

        val summary = repository.observeConversations().first().single()
        assertEquals(true, summary.webSearchEnabled)

        repository.updateConversationWebSearch(conversationId, false)
        assertEquals(
            false,
            repository.observeConversations().first().single().webSearchEnabled,
        )
    }

    @Test
    fun persistsConversationImageSettings() = runBlocking {
        val conversationId = repository.createConversation(
            title = "Image settings",
            providerId = "openai",
            accountId = null,
            modelId = "gpt-image-test",
        )

        repository.updateConversationImageSettings(
            conversationId = conversationId,
            aspect = "16:9",
            resolution = "2K",
            quality = "high",
        )

        val summary = repository.observeConversations().first().single()
        assertEquals("16:9", summary.imageAspect)
        assertEquals("2K", summary.imageResolution)
        assertEquals("high", summary.imageQuality)

        repository.updateConversationImageSettings(
            conversationId = conversationId,
            aspect = "1:1",
            resolution = "1K",
            quality = "medium",
        )
        val updated = repository.observeConversations().first().single()
        assertEquals("1:1", updated.imageAspect)
        assertEquals("1K", updated.imageResolution)
        assertEquals("medium", updated.imageQuality)
    }

    @Test
    fun completesImageMessageWithAttachments() = runBlocking {
        val conversationId = repository.createConversation(
            title = "Image",
            providerId = "openai",
            accountId = null,
            modelId = "gpt-image-test",
        )
        val bytes = byteArrayOf(7, 8, 9)
        repository.appendMessage(
            conversationId = conversationId,
            messageId = "assistant-1",
            role = StoredMessageRole.ASSISTANT,
            text = "",
            status = StoredMessageStatus.STREAMING,
        )

        repository.completeMessageWithAttachments(
            conversationId = conversationId,
            messageId = "assistant-1",
            attachments = listOf(
                StoredAttachmentInput(
                    id = "image-1",
                    kind = AttachmentKind.IMAGE,
                    displayName = "generated.png",
                    mimeType = "image/png",
                    sizeBytes = bytes.size.toLong(),
                    imageBytes = bytes,
                ),
            ),
        )

        val message = repository.messages(conversationId).single()
        assertEquals(StoredMessageStatus.COMPLETE, message.status)
        assertArrayEquals(bytes, message.attachments.single().imageBytes)
    }

    @Test
    fun editsLastUserMessageDeletesMessageAndPersistsUsage() = runBlocking {
        val conversationId = repository.createConversation(
            title = "Usage",
            providerId = "mock",
            accountId = null,
            modelId = "mock-fast",
        )
        repository.appendMessage(
            conversationId = conversationId,
            messageId = "user-1",
            role = StoredMessageRole.USER,
            text = "Original",
            status = StoredMessageStatus.COMPLETE,
        )
        repository.appendMessage(
            conversationId = conversationId,
            messageId = "assistant-1",
            role = StoredMessageRole.ASSISTANT,
            text = "Old answer",
            status = StoredMessageStatus.STREAMING,
        )
        repository.updateUserMessage(conversationId, "user-1", "Edited")
        repository.completeMessageWithAttachments(
            conversationId = conversationId,
            messageId = "assistant-1",
            attachments = emptyList(),
            text = "New answer",
            status = StoredMessageStatus.COMPLETE,
            usage = StoredMessageUsage(
                inputTokens = 120,
                outputTokens = 45,
                elapsedMs = 2300,
                costUsd = 0.0012,
            ),
        )

        val stored = repository.messages(conversationId)
        assertEquals(2, stored.size)
        assertEquals("Edited", stored[0].text)
        assertEquals("New answer", stored[1].text)
        assertEquals(120, stored[1].usage.inputTokens)
        assertEquals(45, stored[1].usage.outputTokens)
        assertEquals(2300L, stored[1].usage.elapsedMs)
        assertEquals(0.0012, stored[1].usage.costUsd!!, 1e-9)

        repository.deleteMessage(conversationId, "assistant-1")
        assertEquals(listOf("user-1"), repository.messages(conversationId).map { it.id })
        repository.deleteMessage(conversationId, "user-1")
        assertTrue(repository.messages(conversationId).isEmpty())
    }

    @Test
    fun marksStreamingMessagesStoppedAndClearsEverything() = runBlocking {
        val conversationId = repository.createConversation(
            title = "Streaming",
            providerId = null,
            accountId = null,
            modelId = null,
        )
        repository.appendMessage(
            conversationId = conversationId,
            messageId = "message-1",
            role = StoredMessageRole.ASSISTANT,
            text = "Part",
            status = StoredMessageStatus.STREAMING,
        )

        repository.markStreamingMessagesAsStopped()
        assertEquals(
            StoredMessageStatus.STOPPED,
            repository.messages(conversationId).single().status,
        )

        repository.clearAll()
        assertTrue(repository.observeConversations().first().isEmpty())
    }
}
