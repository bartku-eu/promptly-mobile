package bartku.promptly.mobile.feature.chat.markdown

/**
 * Block-level model produced by [MarkdownParser].
 *
 * The model is intentionally small: it covers the CommonMark subset the chat
 * renders and keeps the raw text of fenced code blocks so they can be copied or
 * downloaded unchanged.
 */
sealed interface MarkdownBlock {
    data class Paragraph(val inlines: List<MarkdownInline>) : MarkdownBlock

    data class Heading(val level: Int, val inlines: List<MarkdownInline>) : MarkdownBlock

    data class CodeBlock(
        val language: String?,
        val code: String,
        val closed: Boolean = true,
        val fileName: String? = null,
    ) : MarkdownBlock

    data class Quote(val blocks: List<MarkdownBlock>) : MarkdownBlock

    data class BulletList(val items: List<List<MarkdownBlock>>) : MarkdownBlock

    data class OrderedList(
        val start: Int,
        val items: List<List<MarkdownBlock>>,
    ) : MarkdownBlock

    data class Table(
        val header: List<List<MarkdownInline>>,
        val rows: List<List<List<MarkdownInline>>>,
    ) : MarkdownBlock

    data class Image(
        val description: String,
        val url: String,
    ) : MarkdownBlock

    data object Rule : MarkdownBlock
}

sealed interface MarkdownInline {
    data class Text(val text: String) : MarkdownInline

    data class Code(val text: String) : MarkdownInline

    data class Emphasis(
        val style: EmphasisStyle,
        val children: List<MarkdownInline>,
    ) : MarkdownInline

    data class Link(
        val children: List<MarkdownInline>,
        val url: String,
    ) : MarkdownInline

    data object LineBreak : MarkdownInline
}

enum class EmphasisStyle {
    BOLD,
    ITALIC,
    STRIKETHROUGH,
}
