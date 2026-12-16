package bartku.promptly.mobile.feature.chat.markdown

import org.junit.Assert.assertEquals
import org.junit.Test

class CodeFileTypesTest {

    @Test
    fun mapsCommonLanguagesToExtensionsAndMimeTypes() {
        assertEquals(CodeFileType("html", "text/html"), CodeFileTypes.forLanguage("html"))
        assertEquals(CodeFileType("css", "text/css"), CodeFileTypes.forLanguage("css"))
        assertEquals(CodeFileType("js", "text/javascript"), CodeFileTypes.forLanguage("javascript"))
        assertEquals(CodeFileType("json", "application/json"), CodeFileTypes.forLanguage("json"))
        assertEquals(CodeFileType("yaml", "application/yaml"), CodeFileTypes.forLanguage("yml"))
        assertEquals(CodeFileType("cs", "text/plain"), CodeFileTypes.forLanguage("c#"))
        assertEquals(CodeFileType("kt", "text/plain"), CodeFileTypes.forLanguage("Kotlin"))
        assertEquals(CodeFileType("py", "text/x-python"), CodeFileTypes.forLanguage("python"))
        assertEquals(CodeFileType("sh", "text/x-shellscript"), CodeFileTypes.forLanguage("bash"))
        assertEquals(CodeFileType("xml", "application/xml"), CodeFileTypes.forLanguage("xml"))
        assertEquals(CodeFileType("md", "text/markdown"), CodeFileTypes.forLanguage("markdown"))
        assertEquals(CodeFileType("sql", "text/plain"), CodeFileTypes.forLanguage("sql"))
        assertEquals(CodeFileType("pdf", "application/pdf"), CodeFileTypes.forLanguage("pdf"))
    }

    @Test
    fun aliasesAndDecorationsAreNormalized() {
        assertEquals("js", CodeFileTypes.forLanguage("js").extension)
        assertEquals("js", CodeFileTypes.forLanguage(".JS").extension)
        assertEquals("cpp", CodeFileTypes.forLanguage("c++").extension)
        assertEquals("html", CodeFileTypes.forLanguage("{html}").extension)
    }

    @Test
    fun unknownOrMissingLanguageFallsBackToText() {
        assertEquals(CodeFileType("txt", "text/plain"), CodeFileTypes.forLanguage(null))
        assertEquals(CodeFileType("txt", "text/plain"), CodeFileTypes.forLanguage(""))
        assertEquals(CodeFileType("txt", "text/plain"), CodeFileTypes.forLanguage("brainfuck"))
    }

    @Test
    fun mapsFileNameExtensionToMimeType() {
        assertEquals(CodeFileType("md", "text/markdown"), CodeFileTypes.forFileName("Notes.md"))
        assertEquals(CodeFileType("kt", "text/plain"), CodeFileTypes.forFileName("Main.kt"))
        assertEquals(CodeFileType("txt", "text/plain"), CodeFileTypes.forFileName("README"))
    }

    @Test
    fun sanitizesUnsafeFileNames() {
        assertEquals("passwd.md", CodeFileTypes.sanitizeFileName("../../etc/passwd.md", "md"))
        assertEquals("evil.md", CodeFileTypes.sanitizeFileName("..\\evil.md", "md"))
        assertEquals("a_b.md", CodeFileTypes.sanitizeFileName("a:b.md", "md"))
        assertEquals("promptly-snippet.md", CodeFileTypes.sanitizeFileName("...", "md"))
        assertEquals("promptly-snippet.md", CodeFileTypes.sanitizeFileName(null, "md"))
        assertEquals("report.pdf", CodeFileTypes.sanitizeFileName("report.pdf", "pdf"))
        assertEquals(CodeFileType("pdf", "application/pdf"), CodeFileTypes.forFileName("report.pdf"))
    }

    @Test
    fun suggestedFileNameIsSafeAndDeterministic() {
        assertEquals("promptly-snippet.html", CodeFileTypes.suggestedFileName("html"))
        assertEquals("promptly-snippet.txt", CodeFileTypes.suggestedFileName("../../evil"))
        assertEquals("promptly-snippet.txt", CodeFileTypes.suggestedFileName(null))
    }
}
