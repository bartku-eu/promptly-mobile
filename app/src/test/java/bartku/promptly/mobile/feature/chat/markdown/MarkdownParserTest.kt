package bartku.promptly.mobile.feature.chat.markdown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {

    private fun singleParagraph(text: String): MarkdownBlock.Paragraph {
        val blocks = MarkdownParser.parse(text)
        assertEquals(1, blocks.size)
        return blocks.first() as MarkdownBlock.Paragraph
    }

    private fun flatten(inlines: List<MarkdownInline>): String = buildString {
        inlines.forEach { inline ->
            when (inline) {
                is MarkdownInline.Text -> append(inline.text)
                is MarkdownInline.Code -> append(inline.text)
                is MarkdownInline.Emphasis -> append(flatten(inline.children))
                is MarkdownInline.Link -> append(flatten(inline.children))
                MarkdownInline.LineBreak -> append('\n')
            }
        }
    }

    @Test
    fun emptyInputProducesNoBlocks() {
        assertTrue(MarkdownParser.parse("").isEmpty())
        assertTrue(MarkdownParser.parse("\n\n").isEmpty())
    }

    @Test
    fun parsesInlineStyles() {
        val paragraph = singleParagraph("Hello **bold** and *italic* and ~~gone~~ and `code`.")
        assertEquals("Hello bold and italic and gone and code.", flatten(paragraph.inlines))
        assertTrue(paragraph.inlines.any { it is MarkdownInline.Emphasis && it.style == EmphasisStyle.BOLD })
        assertTrue(paragraph.inlines.any { it is MarkdownInline.Emphasis && it.style == EmphasisStyle.ITALIC })
        assertTrue(paragraph.inlines.any { it is MarkdownInline.Emphasis && it.style == EmphasisStyle.STRIKETHROUGH })
        assertTrue(paragraph.inlines.any { it is MarkdownInline.Code && it.text == "code" })
    }

    @Test
    fun parsesAtxHeadingsAndTrailingHashes() {
        val blocks = MarkdownParser.parse("# Title\n\n## Sub ##\n\n# C#")
        assertEquals(3, blocks.size)
        val first = blocks[0] as MarkdownBlock.Heading
        assertEquals(1, first.level)
        assertEquals("Title", flatten(first.inlines))
        val second = blocks[1] as MarkdownBlock.Heading
        assertEquals(2, second.level)
        assertEquals("Sub", flatten(second.inlines))
        val third = blocks[2] as MarkdownBlock.Heading
        assertEquals("C#", flatten(third.inlines))
    }

    @Test
    fun parsesSetextHeadings() {
        val blocks = MarkdownParser.parse("Title\n=====\n\nSection\n---")
        assertEquals(2, blocks.size)
        assertEquals(1, (blocks[0] as MarkdownBlock.Heading).level)
        assertEquals(2, (blocks[1] as MarkdownBlock.Heading).level)
    }

    @Test
    fun parsesClosedFenceWithLanguageAndExactCode() {
        val blocks = MarkdownParser.parse("```kotlin\nval x = 1\n\nprintln(x)\n```")
        assertEquals(1, blocks.size)
        val code = blocks.first() as MarkdownBlock.CodeBlock
        assertEquals("kotlin", code.language)
        assertEquals("val x = 1\n\nprintln(x)", code.code)
        assertTrue(code.closed)
    }

    @Test
    fun parsesUnclosedFenceAsStreamingCode() {
        val blocks = MarkdownParser.parse("```html\n<div>hello")
        val code = blocks.first() as MarkdownBlock.CodeBlock
        assertEquals("html", code.language)
        assertEquals("<div>hello", code.code)
        assertTrue(!code.closed)
    }

    @Test
    fun parsesFileNameFromFenceInfo() {
        val code = MarkdownParser.parse(
            "```markdown filename=\"Promptly Project.md\"\n# Project\n```",
        ).first() as MarkdownBlock.CodeBlock
        assertEquals("markdown", code.language)
        assertEquals("Promptly Project.md", code.fileName)
    }

    @Test
    fun keepsNestedCodeInsideLegacyFileBlock() {
        val text = """
            ```markdown filename="html.md"
            # HTML example
            ```html
            <h1>Hello</h1>
            ```
            ## Podsumowanie
            HTML is the foundation of the web.
            ```
        """.trimIndent()
        val blocks = MarkdownParser.parse(text)
        val block = blocks.single() as MarkdownBlock.CodeBlock
        assertEquals("html.md", block.fileName)
        assertTrue(block.closed)
        assertTrue(block.code.contains("```html"))
        assertTrue(block.code.contains("## Podsumowanie"))
    }

    @Test
    fun parsesStandaloneImageBlock() {
        val blocks = MarkdownParser.parse(
            "Opis pizzy:\n\n![Pizza z mozzarellą](image:2)\n\nSkładniki",
        )
        assertEquals(3, blocks.size)
        val image = blocks[1] as MarkdownBlock.Image
        assertEquals("Pizza z mozzarellą", image.description)
        assertEquals("image:2", image.url)
    }

    @Test
    fun parsesBareFileNameInFenceInfo() {
        val code = MarkdownParser.parse(
            "```kotlin Main.kt\nfun main() = Unit\n```",
        ).first() as MarkdownBlock.CodeBlock
        assertEquals("kotlin", code.language)
        assertEquals("Main.kt", code.fileName)
    }

    @Test
    fun parsesFenceWithoutLanguage() {
        val code = MarkdownParser.parse("```\nplain\n```").first() as MarkdownBlock.CodeBlock
        assertEquals(null, code.language)
        assertEquals("plain", code.code)
    }

    @Test
    fun parsesBulletListWithNestedList() {
        val blocks = MarkdownParser.parse("- one\n- two\n  - nested\n- three")
        assertEquals(1, blocks.size)
        val list = blocks.first() as MarkdownBlock.BulletList
        assertEquals(3, list.items.size)
        assertEquals("one", flatten((list.items[0].first() as MarkdownBlock.Paragraph).inlines))
        val second = list.items[1]
        assertEquals(2, second.size)
        assertEquals("two", flatten((second[0] as MarkdownBlock.Paragraph).inlines))
        val nested = second[1] as MarkdownBlock.BulletList
        assertEquals("nested", flatten((nested.items[0].first() as MarkdownBlock.Paragraph).inlines))
    }

    @Test
    fun parsesOrderedListWithStartValue() {
        val blocks = MarkdownParser.parse("3. three\n4. four")
        val list = blocks.first() as MarkdownBlock.OrderedList
        assertEquals(3, list.start)
        assertEquals(2, list.items.size)
        assertEquals("four", flatten((list.items[1].first() as MarkdownBlock.Paragraph).inlines))
    }

    @Test
    fun parsesBlockQuote() {
        val blocks = MarkdownParser.parse("> quoted **text**\n> second line")
        val quote = blocks.first() as MarkdownBlock.Quote
        assertEquals(1, quote.blocks.size)
        assertEquals(
            "quoted text second line",
            flatten((quote.blocks.first() as MarkdownBlock.Paragraph).inlines),
        )
    }

    @Test
    fun parsesTableWithAlignmentAndEscapedPipes() {
        val blocks = MarkdownParser.parse(
            "| Name | Value |\n| :--- | ---: |\n| a \\| b | 1 |\n| c | 2 |",
        )
        val table = blocks.first() as MarkdownBlock.Table
        assertEquals(2, table.header.size)
        assertEquals("Name", flatten(table.header[0]))
        assertEquals(2, table.rows.size)
        assertEquals("a | b", flatten(table.rows[0][0]))
        assertEquals("2", flatten(table.rows[1][1]))
    }

    @Test
    fun parsesHorizontalRule() {
        val blocks = MarkdownParser.parse("before\n\n---\n\nafter")
        assertEquals(3, blocks.size)
        assertTrue(blocks[1] is MarkdownBlock.Rule)
    }

    @Test
    fun parsesLinksAndRejectsUnsafeSchemes() {
        val safe = singleParagraph("See [OpenAI](https://openai.com) now.")
        val link = safe.inlines.filterIsInstance<MarkdownInline.Link>().single()
        assertEquals("https://openai.com", link.url)
        assertEquals("OpenAI", flatten(link.children))

        val unsafe = singleParagraph("Click [here](javascript:alert(1)) now.")
        assertTrue(unsafe.inlines.none { it is MarkdownInline.Link })
        assertEquals("Click here now.", flatten(unsafe.inlines))
    }

    @Test
    fun parsesAutolink() {
        val paragraph = singleParagraph("Visit <https://example.com> today.")
        val link = paragraph.inlines.filterIsInstance<MarkdownInline.Link>().single()
        assertEquals("https://example.com", link.url)
    }

    @Test
    fun preservesHardBreaksAndCollapsesSoftBreaks() {
        val hard = singleParagraph("line one  \nline two")
        assertTrue(hard.inlines.any { it is MarkdownInline.LineBreak })
        assertEquals("line one\nline two", flatten(hard.inlines))

        val soft = singleParagraph("line one\nline two")
        assertTrue(soft.inlines.none { it is MarkdownInline.LineBreak })
        assertEquals("line one line two", flatten(soft.inlines))
    }

    @Test
    fun streamingInlineMarkerStaysLiteral() {
        val paragraph = singleParagraph("Hello **wor")
        assertEquals("Hello **wor", flatten(paragraph.inlines))
        assertTrue(paragraph.inlines.none { it is MarkdownInline.Emphasis })
    }

    @Test
    fun escapedMarkersStayLiteral() {
        val paragraph = singleParagraph("\\*not italic\\*")
        assertEquals("*not italic*", flatten(paragraph.inlines))
        assertTrue(paragraph.inlines.none { it is MarkdownInline.Emphasis })
    }

    @Test
    fun inlineCodeKeepsBackticksInside() {
        val paragraph = singleParagraph("``a ` b``")
        val code = paragraph.inlines.filterIsInstance<MarkdownInline.Code>().single()
        assertEquals("a ` b", code.text)
    }

    @Test
    fun imageAltTextIsRenderedWithoutRemoteContent() {
        val paragraph = singleParagraph("![diagram](https://example.com/a.png)")
        assertEquals("diagram", flatten(paragraph.inlines))
    }

    @Test
    fun underscoreInsideWordIsNotItalic() {
        val paragraph = singleParagraph("snake_case_name")
        assertEquals("snake_case_name", flatten(paragraph.inlines))
        assertTrue(paragraph.inlines.none { it is MarkdownInline.Emphasis })
    }

    @Test
    fun rawHtmlIsKeptAsText() {
        val paragraph = singleParagraph("before <b>after</b>")
        assertEquals("before <b>after</b>", flatten(paragraph.inlines))
    }
}
