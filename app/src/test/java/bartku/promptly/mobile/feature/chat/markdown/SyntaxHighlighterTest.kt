package bartku.promptly.mobile.feature.chat.markdown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyntaxHighlighterTest {

    private fun spans(code: String, language: String?) = SyntaxHighlighter.highlight(code, language)

    private fun textOf(code: String, span: HighlightSpan) = code.substring(span.start, span.end)

    private fun tokenTexts(code: String, language: String?, token: HighlightToken): List<String> =
        spans(code, language)
            .filter { it.token == token }
            .map { textOf(code, it) }

    @Test
    fun highlightsKotlinKeywordsStringsAndComments() {
        val code = "val name = \"Promptly\" // greeting"
        assertEquals(listOf("val"), tokenTexts(code, "kotlin", HighlightToken.KEYWORD))
        assertEquals(listOf("\"Promptly\""), tokenTexts(code, "kotlin", HighlightToken.STRING))
        assertEquals(listOf("// greeting"), tokenTexts(code, "kotlin", HighlightToken.COMMENT))
    }

    @Test
    fun highlightsAnnotations() {
        val code = "@Composable\nfun screen() {}"
        assertEquals(listOf("@Composable"), tokenTexts(code, "kotlin", HighlightToken.ANNOTATION))
    }

    @Test
    fun highlightsHtmlTagsAttributesAndValues() {
        val code = "<a href=\"https://example.com\">link</a>"
        assertEquals(listOf("a", "a"), tokenTexts(code, "html", HighlightToken.TAG))
        assertEquals(listOf("href"), tokenTexts(code, "html", HighlightToken.ATTRIBUTE))
        assertEquals(
            listOf("\"https://example.com\""),
            tokenTexts(code, "html", HighlightToken.STRING),
        )
    }

    @Test
    fun highlightsJsonKeysAndValuesDifferently() {
        val code = "{\"key\": \"value\", \"count\": 1, \"ok\": true}"
        assertEquals(listOf("\"key\"", "\"count\"", "\"ok\""), tokenTexts(code, "json", HighlightToken.KEY))
        assertEquals(listOf("\"value\""), tokenTexts(code, "json", HighlightToken.STRING))
        assertEquals(listOf("1"), tokenTexts(code, "json", HighlightToken.NUMBER))
        assertEquals(listOf("true"), tokenTexts(code, "json", HighlightToken.LITERAL))
    }

    @Test
    fun highlightsYamlKeysValuesAndComments() {
        val code = "name: \"Promptly\"\ncount: 2\n# note"
        assertEquals(listOf("name", "count"), tokenTexts(code, "yaml", HighlightToken.KEY))
        assertEquals(listOf("\"Promptly\""), tokenTexts(code, "yaml", HighlightToken.STRING))
        assertEquals(listOf("2"), tokenTexts(code, "yaml", HighlightToken.NUMBER))
        assertEquals(listOf("# note"), tokenTexts(code, "yaml", HighlightToken.COMMENT))
    }

    @Test
    fun highlightsCssPropertiesAndSelectors() {
        val code = ".card { color: red; margin: 4px; }"
        assertEquals(listOf("card"), tokenTexts(code, "css", HighlightToken.TAG))
        assertEquals(listOf("color", "margin"), tokenTexts(code, "css", HighlightToken.KEY))
        assertEquals(listOf("4"), tokenTexts(code, "css", HighlightToken.NUMBER))
    }

    @Test
    fun highlightsSqlKeywordsCaseInsensitively() {
        val code = "SELECT id FROM users WHERE active = true"
        assertTrue(tokenTexts(code, "sql", HighlightToken.KEYWORD).contains("SELECT"))
        assertTrue(tokenTexts(code, "sql", HighlightToken.KEYWORD).contains("FROM"))
        assertTrue(tokenTexts(code, "sql", HighlightToken.KEYWORD).contains("WHERE"))
        assertTrue(tokenTexts(code, "sql", HighlightToken.LITERAL).contains("true"))
    }

    @Test
    fun unknownLanguageStillHighlightsStringsWithoutCrashing() {
        val code = "custom \"value\" and 42"
        assertEquals(listOf("\"value\""), tokenTexts(code, "unknown-lang", HighlightToken.STRING))
        assertEquals(listOf("42"), tokenTexts(code, "unknown-lang", HighlightToken.NUMBER))
    }

    @Test
    fun unterminatedStringStopsAtLineEnd() {
        val code = "val value = \"unterminated\nnext line"
        val strings = spans(code, "kotlin").filter { it.token == HighlightToken.STRING }
        assertEquals(1, strings.size)
        assertEquals("\"unterminated", textOf(code, strings.single()))
    }

    @Test
    fun plainTextProducesNoSpans() {
        assertTrue(spans("just text", "txt").isEmpty())
        assertTrue(spans("", "kotlin").isEmpty())
    }

    @Test
    fun spansStayInsideTheCode() {
        val code = "class Demo(val x: Int = 1) { /* note */ }"
        spans(code, "kotlin").forEach { span ->
            assertTrue(span.start >= 0)
            assertTrue(span.end <= code.length)
            assertTrue(span.start < span.end)
        }
    }
}
