package bartku.promptly.mobile.application.attachment

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AttachmentProcessorTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val processor = AttachmentProcessor(context)

    @Test
    fun readsTextFile() = runBlocking {
        val file = temporaryFolder.newFile("notes.md")
        file.writeText("# Notes\nSome text")

        val result = processor.prepare(Uri.fromFile(file))

        assertTrue(result is AttachmentPreparation.Success)
        val attachment = (result as AttachmentPreparation.Success).attachment
        assertTrue(attachment is PreparedAttachment.Document)
        assertEquals("# Notes\nSome text", (attachment as PreparedAttachment.Document).text)
    }

    @Test
    fun rejectsUnsupportedFile() = runBlocking {
        val file = temporaryFolder.newFile("program.exe")
        file.writeBytes(byteArrayOf(0, 1, 2, 3))

        val result = processor.prepare(Uri.fromFile(file))

        assertEquals(
            AttachmentPreparation.Failure(AttachmentFailure.UnsupportedType),
            result,
        )
    }

    @Test
    fun rejectsOversizedTextFile() = runBlocking {
        val file = temporaryFolder.newFile("large.txt")
        file.writeBytes(ByteArray((AttachmentLimits.MAX_TEXT_BYTES + 1).toInt()) { 'a'.code.toByte() })

        val result = processor.prepare(Uri.fromFile(file))

        assertEquals(
            AttachmentPreparation.Failure(AttachmentFailure.TooLarge),
            result,
        )
    }

    @Test
    fun normalizesImageToPng() = runBlocking {
        val bitmap = Bitmap.createBitmap(64, 32, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(57, 136, 245))
        val bytes = ByteArrayOutputStream().also {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }.toByteArray()
        bitmap.recycle()
        val file = temporaryFolder.newFile("image.png")
        file.writeBytes(bytes)

        val result = processor.prepare(Uri.fromFile(file))

        assertTrue(result is AttachmentPreparation.Success)
        val attachment = (result as AttachmentPreparation.Success).attachment
        assertTrue(attachment is PreparedAttachment.Image)
        assertEquals("image/png", attachment.mimeType)
        assertTrue((attachment as PreparedAttachment.Image).bytes.isNotEmpty())
    }
}
