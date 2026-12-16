package bartku.promptly.mobile.feature.chat.markdown

/**
 * A deliberately small, dependency-free Markdown parser for chat messages.
 *
 * Supported blocks: paragraphs, ATX and setext headings, fenced code blocks
 * (closed and still streaming), block quotes, bullet and ordered lists,
 * GitHub-style tables and horizontal rules.
 *
 * Supported inline syntax: bold, italic, strikethrough, inline code, links and
 * hard line breaks. Raw HTML is treated as text; nothing is ever executed.
 */
object MarkdownParser {

    private val FENCE = Regex("^( {0,3})(`{3,}|~{3,})[ \\t]*(.*)$")
    private val FENCE_FILE_NAME = Regex(
        """(?i)\bfilename\s*=\s*(?:"([^"]+)"|'([^']+)'|([^\s"'`]+))""",
    )
    private val ATX_HEADING = Regex("^( {0,3})(#{1,6})[ \\t]+(.*)$")
    private val RULE = Regex("^( {0,3})((\\*[ \\t]*){3,}|(-[ \\t]*){3,}|(_[ \\t]*){3,})$")
    private val QUOTE = Regex("^ {0,3}> ?(.*)$")
    private val BULLET = Regex("^( {0,3})([-+*])(?:[ \\t]+(.*))?$")
    private val ORDERED = Regex("^( {0,3})(\\d{1,9})([.)])(?:[ \\t]+(.*))?$")
    private val SETEXT = Regex("^ {0,3}(=+|-+)[ \\t]*$")
    private val DELIMITER_CELL = Regex("^:?-{1,}:?$")
    private val IMAGE_LINE = Regex(
        """^ {0,3}!\[([^\]]*)\]\((image\s*:\s*\d+)(?:\s+"[^"]*")?\)[ \t]*$""",
        RegexOption.IGNORE_CASE,
    )

    fun parse(text: String): List<MarkdownBlock> {
        if (text.isEmpty()) return emptyList()
        val normalized = text.replace("\r\n", "\n").replace('\r', '\n')
        return parseBlocks(normalized.split('\n'))
    }

    private fun parseBlocks(lines: List<String>): List<MarkdownBlock> {
        val blocks = mutableListOf<MarkdownBlock>()
        var index = 0

        while (index < lines.size) {
            val line = lines[index]
            if (line.isBlank()) {
                index++
                continue
            }

            val image = IMAGE_LINE.matchEntire(line)
            if (image != null) {
                blocks += MarkdownBlock.Image(
                    description = image.groupValues[1].trim(),
                    url = image.groupValues[2].trim(),
                )
                index++
                continue
            }

            val fence = FENCE.matchEntire(line)
            if (fence != null) {
                val marker = fence.groupValues[2]
                val info = fence.groupValues[3]
                val language = normalizeLanguage(info)
                val fileName = fileName(info)
                val closingIndex = findClosingFenceIndex(
                    lines = lines,
                    start = index + 1,
                    opening = marker,
                    legacyFileBlock = fileName != null && marker.length == 3,
                )
                val codeEnd = closingIndex ?: lines.size
                blocks += MarkdownBlock.CodeBlock(
                    language = language,
                    code = lines.subList(index + 1, codeEnd).joinToString("\n"),
                    closed = closingIndex != null,
                    fileName = fileName,
                )
                index = closingIndex?.plus(1) ?: lines.size
                continue
            }

            val heading = ATX_HEADING.matchEntire(line)
            if (heading != null) {
                val level = heading.groupValues[2].length
                val content = heading.groupValues[3]
                    .replace(Regex("[ \\t]+#+[ \\t]*$"), "")
                    .trim()
                blocks += MarkdownBlock.Heading(level, parseInline(content))
                index++
                continue
            }

            if (RULE.matches(line)) {
                blocks += MarkdownBlock.Rule
                index++
                continue
            }

            val quote = QUOTE.matchEntire(line)
            if (quote != null) {
                val quoted = mutableListOf<String>()
                var cursor = index
                while (cursor < lines.size) {
                    val match = QUOTE.matchEntire(lines[cursor]) ?: break
                    quoted += match.groupValues[1]
                    cursor++
                }
                blocks += MarkdownBlock.Quote(parseBlocks(quoted))
                index = cursor
                continue
            }

            if (isTableStart(lines, index)) {
                val header = splitTableRow(lines[index]).map(::parseInline)
                val rows = mutableListOf<List<List<MarkdownInline>>>()
                var cursor = index + 2
                while (cursor < lines.size) {
                    val rowLine = lines[cursor]
                    if (rowLine.isBlank() || !hasUnescapedPipe(rowLine)) break
                    if (startsBlock(lines, cursor)) break
                    val cells = splitTableRow(rowLine)
                    rows += normalizeCells(cells, header.size).map(::parseInline)
                    cursor++
                }
                blocks += MarkdownBlock.Table(header, rows)
                index = cursor
                continue
            }

            val bullet = BULLET.matchEntire(line)
            if (bullet != null) {
                val parsed = parseList(lines, index, ordered = false)
                blocks += parsed.first
                index = parsed.second
                continue
            }

            val ordered = ORDERED.matchEntire(line)
            if (ordered != null) {
                val parsed = parseList(lines, index, ordered = true)
                blocks += parsed.first
                index = parsed.second
                continue
            }

            val paragraph = mutableListOf<String>()
            var headingLevel = 0
            while (index < lines.size) {
                val current = lines[index]
                if (current.isBlank()) break
                if (paragraph.isNotEmpty()) {
                    val setext = SETEXT.matchEntire(current)
                    if (setext != null) {
                        headingLevel = if (setext.groupValues[1].startsWith("=")) 1 else 2
                        index++
                        break
                    }
                    if (startsBlock(lines, index)) break
                }
                paragraph += current
                index++
            }
            if (paragraph.isNotEmpty()) {
                val content = parseInline(joinParagraph(paragraph))
                blocks += if (headingLevel > 0) {
                    MarkdownBlock.Heading(headingLevel, content)
                } else {
                    MarkdownBlock.Paragraph(content)
                }
            }
        }

        return blocks
    }

    private fun parseList(
        lines: List<String>,
        start: Int,
        ordered: Boolean,
    ): Pair<MarkdownBlock, Int> {
        val items = mutableListOf<List<MarkdownBlock>>()
        var index = start
        var firstNumber = 1

        while (index < lines.size) {
            val match = if (ordered) {
                ORDERED.matchEntire(lines[index])
            } else {
                BULLET.matchEntire(lines[index])
            } ?: break

            if (ordered && items.isEmpty()) {
                firstNumber = match.groupValues[2].toIntOrNull() ?: 1
            }
            val content = match.groupValues.last()
            val itemLines = mutableListOf(content)
            index++

            while (index < lines.size) {
                val line = lines[index]
                if (line.isBlank()) {
                    var lookahead = index + 1
                    while (lookahead < lines.size && lines[lookahead].isBlank()) lookahead++
                    if (lookahead < lines.size && continuesList(lines[lookahead], ordered)) {
                        itemLines += ""
                        index++
                        continue
                    }
                    break
                }
                if (isListItem(line, ordered) && leadingIndent(line) == 0) break
                if (isIndented(line)) {
                    itemLines += stripIndent(line)
                    index++
                    continue
                }
                break
            }
            items += parseBlocks(itemLines)
        }

        val block = if (ordered) {
            MarkdownBlock.OrderedList(firstNumber, items)
        } else {
            MarkdownBlock.BulletList(items)
        }
        return block to index
    }

    private fun continuesList(line: String, ordered: Boolean): Boolean =
        isListItem(line, ordered) || isIndented(line)

    private fun isListItem(line: String, ordered: Boolean): Boolean =
        (if (ordered) ORDERED else BULLET).matches(line)

    private fun isIndented(line: String): Boolean =
        line.startsWith("  ") || line.startsWith("\t")

    private fun leadingIndent(line: String): Int {
        var count = 0
        for (char in line) {
            when (char) {
                ' ' -> count++
                '\t' -> count += 4
                else -> return count
            }
        }
        return count
    }

    private fun stripIndent(line: String): String = when {
        line.startsWith("\t") -> line.substring(1)
        line.startsWith("  ") -> line.substring(2)
        else -> line
    }

    private fun startsBlock(lines: List<String>, index: Int): Boolean {
        val line = lines[index]
        return FENCE.matches(line) ||
            IMAGE_LINE.matches(line) ||
            ATX_HEADING.matches(line) ||
            RULE.matches(line) ||
            QUOTE.matches(line) ||
            BULLET.matches(line) ||
            ORDERED.matches(line) ||
            isTableStart(lines, index)
    }

    private fun isTableStart(lines: List<String>, index: Int): Boolean {
        if (index + 1 >= lines.size) return false
        val header = lines[index]
        val delimiter = lines[index + 1]
        if (!hasUnescapedPipe(header) || !hasUnescapedPipe(delimiter)) return false
        val cells = splitTableRow(delimiter)
        return cells.isNotEmpty() && cells.all { DELIMITER_CELL.matches(it.trim()) }
    }

    private fun hasUnescapedPipe(line: String): Boolean {
        var index = 0
        while (index < line.length) {
            if (line[index] == '\\') {
                index += 2
                continue
            }
            if (line[index] == '|') return true
            index++
        }
        return false
    }

    private fun splitTableRow(line: String): List<String> {
        var content = line.trim()
        if (content.startsWith("|")) content = content.substring(1)
        if (content.endsWith("|") && !content.endsWith("\\|")) content = content.dropLast(1)

        val cells = mutableListOf<String>()
        val current = StringBuilder()
        var index = 0
        while (index < content.length) {
            val char = content[index]
            if (char == '\\' && index + 1 < content.length && content[index + 1] == '|') {
                current.append('|')
                index += 2
                continue
            }
            if (char == '|') {
                cells += current.toString().trim()
                current.clear()
                index++
                continue
            }
            current.append(char)
            index++
        }
        cells += current.toString().trim()
        return cells
    }

    private fun normalizeCells(cells: List<String>, size: Int): List<String> {
        if (cells.size == size) return cells
        if (cells.size > size) return cells.take(size)
        return cells + List(size - cells.size) { "" }
    }

    /**
     * A three-backtick file block may contain an ordinary Markdown code block.
     * Models often close the outer file block with the same marker, so use the
     * last matching closing fence before the next file block instead of the
     * first one. Fences with four or more backticks already nest correctly.
     */
    private fun findClosingFenceIndex(
        lines: List<String>,
        start: Int,
        opening: String,
        legacyFileBlock: Boolean,
    ): Int? {
        if (!legacyFileBlock) {
            var cursor = start
            while (cursor < lines.size) {
                if (isClosingFence(lines[cursor], opening)) return cursor
                cursor++
            }
            return null
        }

        var lastClosing: Int? = null
        var cursor = start
        while (cursor < lines.size) {
            val fence = FENCE.matchEntire(lines[cursor])
            if (fence != null) {
                val info = fence.groupValues[3]
                if (cursor > start && fileName(info) != null) break
                if (isClosingFence(lines[cursor], opening)) {
                    lastClosing = cursor
                }
            }
            cursor++
        }
        return lastClosing
    }

    private fun isClosingFence(line: String, opening: String): Boolean {
        val fence = FENCE.matchEntire(line) ?: return false
        val marker = fence.groupValues[2]
        return marker.first() == opening.first() &&
            marker.length >= opening.length &&
            fence.groupValues[3].isBlank()
    }

    private fun fileName(info: String): String? {
        FENCE_FILE_NAME.find(info)?.let { match ->
            return match.groupValues.drop(1).firstOrNull { it.isNotBlank() }?.trim()
        }
        return info
            .trim()
            .split(Regex("\\s+"))
            .firstOrNull { token ->
                token.contains('.') &&
                    !token.contains('=') &&
                    !token.startsWith('{') &&
                    !token.startsWith('[')
            }
            ?.trim('\'', '"', '`', ',', ';')
            ?.takeIf { it.isNotBlank() }
    }

    private fun normalizeLanguage(info: String?): String? {
        val token = info
            ?.trim()
            ?.substringBefore(' ')
            ?.substringBefore('\t')
            ?.trim()
            ?.trim('.', '{', '}')
            ?.lowercase()
            ?: return null
        val cleaned = token.filter { it.isLetterOrDigit() || it in "+#-_" }
        return cleaned.ifEmpty { null }
    }

    private fun joinParagraph(lines: List<String>): String {
        val builder = StringBuilder()
        lines.forEachIndexed { index, raw ->
            var line = raw.trimStart()
            val hardBreak = line.endsWith("  ") || line.endsWith("\\")
            if (line.endsWith("\\")) line = line.dropLast(1)
            builder.append(line.trimEnd())
            if (index < lines.lastIndex) {
                builder.append(if (hardBreak) '\n' else ' ')
            }
        }
        return builder.toString()
    }

    fun parseInline(text: String): List<MarkdownInline> {
        if (text.isEmpty()) return emptyList()
        val result = mutableListOf<MarkdownInline>()
        val buffer = StringBuilder()

        fun flush() {
            if (buffer.isNotEmpty()) {
                result += MarkdownInline.Text(buffer.toString())
                buffer.clear()
            }
        }

        var index = 0
        while (index < text.length) {
            val char = text[index]
            when {
                char == '\\' && index + 1 < text.length && isEscapable(text[index + 1]) -> {
                    buffer.append(text[index + 1])
                    index += 2
                }

                char == '`' -> {
                    val run = runLength(text, index, '`')
                    val close = findBacktickClose(text, index + run, run)
                    if (close >= 0) {
                        flush()
                        var code = text.substring(index + run, close).replace('\n', ' ')
                        if (
                            code.length >= 2 &&
                            code.first() == ' ' &&
                            code.last() == ' ' &&
                            code.any { it != ' ' }
                        ) {
                            code = code.substring(1, code.length - 1)
                        }
                        result += MarkdownInline.Code(code)
                        index = close + run
                    } else {
                        buffer.append(text, index, index + run)
                        index += run
                    }
                }

                char == '*' || char == '_' -> {
                    val run = runLength(text, index, char)
                    val intraword = char == '_' &&
                        index > 0 &&
                        index + 1 < text.length &&
                        text[index - 1].isLetterOrDigit() &&
                        text[index + 1].isLetterOrDigit()
                    if (intraword) {
                        buffer.append(char)
                        index++
                        continue
                    }
                    if (run >= 2) {
                        val close = findDoubleMarker(text, index + 2, char)
                        if (close >= 0) {
                            flush()
                            result += MarkdownInline.Emphasis(
                                EmphasisStyle.BOLD,
                                parseInline(text.substring(index + 2, close)),
                            )
                            index = close + 2
                        } else {
                            buffer.append(text, index, index + 2)
                            index += 2
                        }
                    } else {
                        val close = findSingleMarker(text, index + 1, char)
                        if (close >= 0) {
                            flush()
                            result += MarkdownInline.Emphasis(
                                EmphasisStyle.ITALIC,
                                parseInline(text.substring(index + 1, close)),
                            )
                            index = close + 1
                        } else {
                            buffer.append(char)
                            index++
                        }
                    }
                }

                char == '~' && index + 1 < text.length && text[index + 1] == '~' -> {
                    val close = text.indexOf("~~", index + 2)
                    if (close >= 0) {
                        flush()
                        result += MarkdownInline.Emphasis(
                            EmphasisStyle.STRIKETHROUGH,
                            parseInline(text.substring(index + 2, close)),
                        )
                        index = close + 2
                    } else {
                        buffer.append("~~")
                        index += 2
                    }
                }

                char == '!' && index + 1 < text.length && text[index + 1] == '[' -> {
                    val link = parseLink(text, index + 1)
                    if (link != null) {
                        flush()
                        result += MarkdownInline.Text(plainText(parseInline(link.label)))
                        index = link.end
                    } else {
                        buffer.append(char)
                        index++
                    }
                }

                char == '[' -> {
                    val link = parseLink(text, index)
                    if (link != null) {
                        flush()
                        val label = parseInline(link.label)
                        result += if (isSafeUrl(link.url)) {
                            MarkdownInline.Link(label, link.url)
                        } else {
                            MarkdownInline.Text(plainText(label))
                        }
                        index = link.end
                    } else {
                        buffer.append(char)
                        index++
                    }
                }

                char == '<' -> {
                    val close = text.indexOf('>', index + 1)
                    if (close > index + 1) {
                        val content = text.substring(index + 1, close).trim()
                        when {
                            content.startsWith("http://") || content.startsWith("https://") -> {
                                flush()
                                result += MarkdownInline.Link(
                                    listOf(MarkdownInline.Text(content)),
                                    content,
                                )
                                index = close + 1
                            }

                            content.contains('@') && content.none { it.isWhitespace() } -> {
                                flush()
                                result += MarkdownInline.Link(
                                    listOf(MarkdownInline.Text(content)),
                                    "mailto:$content",
                                )
                                index = close + 1
                            }

                            else -> {
                                buffer.append(char)
                                index++
                            }
                        }
                    } else {
                        buffer.append(char)
                        index++
                    }
                }

                char == '\n' -> {
                    flush()
                    result += MarkdownInline.LineBreak
                    index++
                }

                else -> {
                    buffer.append(char)
                    index++
                }
            }
        }
        flush()
        return mergeText(result)
    }

    private fun plainText(inlines: List<MarkdownInline>): String = buildString {
        inlines.forEach { inline ->
            when (inline) {
                is MarkdownInline.Text -> append(inline.text)
                is MarkdownInline.Code -> append(inline.text)
                is MarkdownInline.Emphasis -> append(plainText(inline.children))
                is MarkdownInline.Link -> append(plainText(inline.children))
                MarkdownInline.LineBreak -> append(' ')
            }
        }
    }

    private fun mergeText(inlines: List<MarkdownInline>): List<MarkdownInline> {
        val merged = mutableListOf<MarkdownInline>()
        inlines.forEach { inline ->
            val previous = merged.lastOrNull()
            if (inline is MarkdownInline.Text && previous is MarkdownInline.Text) {
                merged[merged.lastIndex] = MarkdownInline.Text(previous.text + inline.text)
            } else {
                merged += inline
            }
        }
        return merged
    }

    private fun runLength(text: String, start: Int, char: Char): Int {
        var index = start
        while (index < text.length && text[index] == char) index++
        return index - start
    }

    private fun findBacktickClose(text: String, start: Int, run: Int): Int {
        var index = start
        while (index < text.length) {
            if (text[index] == '`') {
                val length = runLength(text, index, '`')
                if (length == run) return index
                index += length
            } else {
                index++
            }
        }
        return -1
    }

    private fun findSingleMarker(text: String, start: Int, marker: Char): Int {
        var index = start
        while (index < text.length) {
            if (text[index] == marker) {
                val previousSame = index > 0 && text[index - 1] == marker
                val nextSame = index + 1 < text.length && text[index + 1] == marker
                val intraword = marker == '_' &&
                    index > 0 &&
                    index + 1 < text.length &&
                    text[index - 1].isLetterOrDigit() &&
                    text[index + 1].isLetterOrDigit()
                if (!previousSame && !nextSame && !intraword) return index
                while (index < text.length && text[index] == marker) index++
            } else {
                index++
            }
        }
        return -1
    }

    private fun findDoubleMarker(text: String, start: Int, marker: Char): Int {
        var index = start
        while (index + 1 < text.length) {
            if (text[index] == marker && text[index + 1] == marker) {
                val intraword = marker == '_' &&
                    index > 0 &&
                    index + 2 < text.length &&
                    text[index - 1].isLetterOrDigit() &&
                    text[index + 2].isLetterOrDigit()
                if (!intraword) return index
                index += 2
            } else {
                index++
            }
        }
        return -1
    }

    private data class ParsedLink(val label: String, val url: String, val end: Int)

    private fun parseLink(text: String, openBracket: Int): ParsedLink? {
        if (text.getOrNull(openBracket) != '[') return null
        val closeBracket = findClosing(text, openBracket + 1, '[', ']') ?: return null
        if (text.getOrNull(closeBracket + 1) != '(') return null
        val closeParen = findClosing(text, closeBracket + 2, '(', ')') ?: return null
        val destination = text.substring(closeBracket + 2, closeParen).trim()
        if (destination.isEmpty()) return null
        val url = destination
            .substringBefore(' ')
            .substringBefore('\t')
            .removeSurrounding("<", ">")
            .trim()
        if (url.isEmpty()) return null
        return ParsedLink(
            label = text.substring(openBracket + 1, closeBracket),
            url = url,
            end = closeParen + 1,
        )
    }

    private fun findClosing(text: String, start: Int, open: Char, close: Char): Int {
        var depth = 1
        var index = start
        while (index < text.length) {
            when (text[index]) {
                '\\' -> {
                    index += 2
                    continue
                }

                open -> depth++
                close -> {
                    depth--
                    if (depth == 0) return index
                }
            }
            index++
        }
        return -1
    }

    private fun isSafeUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.startsWith("http://") ||
            lower.startsWith("https://") ||
            lower.startsWith("mailto:")
    }

    private fun isEscapable(char: Char): Boolean =
        char in "\\`*_{}[]()#+-.!|>~"
}
