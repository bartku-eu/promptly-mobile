package bartku.promptly.mobile.feature.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FileEditParserTest {

    @Test
    fun extractsSentinelFile() {
        val response = """
            Here is the file:
            <<<PROMPTLY_FILE name="Project.md">>>
            # Project

            Hello
            <<<END_PROMPTLY_FILE>>>
        """.trimIndent()

        assertEquals("# Project\n\nHello", FileEditParser.extract(response))
    }

    @Test
    fun extractsFencedFallback() {
        val response = "```markdown\n# Project\n```"
        assertEquals("# Project", FileEditParser.extract(response))
    }

    @Test
    fun rejectsMissingFile() {
        assertNull(FileEditParser.extract("I changed the file but did not include it."))
    }
}
