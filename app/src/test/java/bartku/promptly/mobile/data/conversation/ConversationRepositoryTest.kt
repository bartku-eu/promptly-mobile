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
