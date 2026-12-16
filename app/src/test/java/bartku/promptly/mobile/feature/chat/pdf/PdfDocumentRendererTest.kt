package bartku.promptly.mobile.feature.chat.pdf

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class PdfDocumentRendererTest {
    private fun samplePng(): ByteArray {
        val bitmap = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(220, 90, 60))
        val output = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        bitmap.recycle()
        return output.toByteArray()
    }

    @Test
    fun rendersMarkdownWithPolishTextAndEmbeddedImage() {
        val markdown = """
            # Przepis na pierogi

            To jest **prosty** przepis z listą:

            - Zagnieć ciasto
            - Ugotuj pierogi

            ![Pierogi na talerzu](image:1)

            ## Sos

            Podawaj ze śmietaną.
        """.trimIndent()

        val pdf = PdfDocumentRenderer.render(
            ApplicationProvider.getApplicationContext(),
            markdown,
            mapOf(1 to samplePng()),
        )

        assertTrue(pdf.size > 1000)
        assertTrue(String(pdf, 0, 5) == "%PDF-")
        val document = PDDocument.load(pdf)
        try {
            val text = PDFTextStripper().getText(document)
            assertTrue(text.contains("Przepis na pierogi"))
            assertTrue(text.contains("pierogi"))
            assertTrue(text.contains("Sos"))
            val resources = document.getPage(0).resources
            assertTrue(resources.getXObjectNames().any { resources.isImageXObject(it) })
        } finally {
            document.close()
        }
    }

    @Test
    fun rendersMultiplePagesAndMissingImagePlaceholder() {
        val markdown = buildString {
            appendLine("# Długa instrukcja")
            repeat(120) { index ->
                appendLine()
                appendLine("Akapit numer $index z polskimi znakami: żółć, gęślą jaźń.")
            }
            appendLine()
            appendLine("![Brakujące zdjęcie](image:99)")
        }

        val pdf = PdfDocumentRenderer.render(
            ApplicationProvider.getApplicationContext(),
            markdown,
            emptyMap(),
        )

        val document = PDDocument.load(pdf)
        try {
            assertTrue(document.numberOfPages > 1)
            val text = PDFTextStripper().getText(document)
            assertTrue(text.contains("Image unavailable"))
            assertTrue(text.contains("Brakujące zdjęcie"))
        } finally {
            document.close()
        }
    }
}
