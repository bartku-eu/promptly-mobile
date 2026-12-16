package bartku.promptly.mobile.application.attachment

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class ImageInputNormalizerTest {
    private fun png(width: Int, height: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(40, 120, 220))
        val output = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        bitmap.recycle()
        return output.toByteArray()
    }

    @Test
    fun smallImageIsReturnedUnchanged() {
        val bytes = png(256, 256)

        val normalized = ImageInputNormalizer.normalize(bytes, "image/png")

        assertSame(bytes, normalized.bytes)
        assertEquals("image/png", normalized.mimeType)
    }

    @Test
    fun oversizedImageIsDownscaledForModelContext() {
        val bytes = png(3000, 1500)

        val normalized = ImageInputNormalizer.normalize(bytes, "image/png")

        val bitmap = BitmapFactory.decodeByteArray(
            normalized.bytes,
            0,
            normalized.bytes.size,
        )
        assertEquals(2048, bitmap.width)
        assertEquals(1024, bitmap.height)
        assertTrue(normalized.bytes.isNotEmpty())
        bitmap.recycle()
    }
}
