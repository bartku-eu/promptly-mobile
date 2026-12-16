package bartku.promptly.mobile.feature.chat.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import bartku.promptly.mobile.feature.chat.markdown.EmphasisStyle
import bartku.promptly.mobile.feature.chat.markdown.MarkdownBlock
import bartku.promptly.mobile.feature.chat.markdown.MarkdownInline
import bartku.promptly.mobile.feature.chat.markdown.MarkdownParser
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min

/**
 * Renders a Markdown document to a real PDF locally on the device using the
 * bundled DejaVu fonts (full Polish/Unicode coverage) and PDFBox.
 *
 * PDF generation never executes HTML/JavaScript and never accesses the
 * network. Conversation images referenced as `![caption](image:N)` are
 * embedded only when the N-th image is present in [images].
 */
object PdfDocumentRenderer {
    private const val PAGE_WIDTH = 595f
    private const val PAGE_HEIGHT = 842f
    private const val MARGIN = 42f
    private const val CONTENT_WIDTH = PAGE_WIDTH - 2f * MARGIN
    private const val MAX_IMAGE_HEIGHT = 380f
    private const val MAX_BITMAP_DIMENSION = 1600

    private val TEXT_COLOR = Rgb(26, 28, 30)
    private val MUTED_COLOR = Rgb(90, 96, 104)
    private val BORDER_COLOR = Rgb(213, 217, 222)
    private val TABLE_HEADER_BACKGROUND = Rgb(241, 243, 246)
    private val LINK_COLOR = Rgb(10, 91, 215)
    private val CODE_COLOR = Rgb(43, 48, 54)

    private val IMAGE_REFERENCE = Regex(
        """^image\s*:\s*(\d+)$""",
        RegexOption.IGNORE_CASE,
    )

    private data class Rgb(val r: Int, val g: Int, val b: Int)

    private data class StyledRun(
        val text: String,
        val font: PDFont,
        val size: Float,
        val color: Rgb,
    )

    private data class LineFragment(
        val text: String,
        val font: PDFont,
        val size: Float,
        val color: Rgb,
        val x: Float,
    )

    private data class WrappedLine(
        val fragments: List<LineFragment>,
        val width: Float,
        val maxSize: Float,
    )

    private data class TextToken(
        val text: String,
        val font: PDFont,
        val size: Float,
        val color: Rgb,
        val whitespace: Boolean,
        val newline: Boolean,
    )

    fun render(
        context: Context,
        markdown: String,
        images: Map<Int, ByteArray>,
    ): ByteArray {
        val document = PDDocument()
        try {
            val fonts = Fonts(
                regular = loadFont(document, context, "fonts/DejaVuSans.ttf"),
                bold = loadFont(document, context, "fonts/DejaVuSans-Bold.ttf"),
                mono = loadFont(document, context, "fonts/DejaVuSansMono.ttf"),
            )
            val state = RenderState(document, fonts, images)
            try {
                state.startPage()
                val blocks = MarkdownParser.parse(markdown)
                state.renderBlocks(blocks, MARGIN, CONTENT_WIDTH)
                state.finishPage()
            } finally {
                runCatching { state.finishPage() }
            }
            val output = ByteArrayOutputStream()
            document.save(output)
            return output.toByteArray()
        } finally {
            runCatching { document.close() }
        }
    }

    private fun loadFont(
        document: PDDocument,
        context: Context,
        assetPath: String,
    ): PDType0Font = context.assets.open(assetPath).use { stream ->
        PDType0Font.load(document, stream, true)
    }

    private data class Fonts(
        val regular: PDType0Font,
        val bold: PDType0Font,
        val mono: PDType0Font,
    )

    private class RenderState(
        private val document: PDDocument,
        private val fonts: Fonts,
        private val images: Map<Int, ByteArray>,
    ) {
        private var pageNumber = 0
        private var stream: PDPageContentStream? = null
        private var y = PAGE_HEIGHT - MARGIN

        fun startPage() {
            finishPage()
            pageNumber++
            val page = PDPage(PDRectangle.A4)
            document.addPage(page)
            stream = PDPageContentStream(document, page)
            y = PAGE_HEIGHT - MARGIN
        }

        fun finishPage() {
            val currentStream = stream ?: return
            runCatching {
                val label = pageNumber.toString()
                val width = measure(fonts.regular, label, 8.5f)
                drawTextFragment(
                    currentStream,
                    LineFragment(
                        text = label,
                        font = fonts.regular,
                        size = 8.5f,
                        color = MUTED_COLOR,
                        x = (PAGE_WIDTH - width) / 2f,
                    ),
                    24f,
                )
            }
            runCatching { currentStream.close() }
            stream = null
        }

        fun renderBlocks(blocks: List<MarkdownBlock>, x: Float, width: Float) {
            blocks.forEach { block ->
                renderBlock(block, x, width)
            }
        }

        private fun renderBlock(block: MarkdownBlock, x: Float, width: Float) {
            when (block) {
                is MarkdownBlock.Paragraph -> {
                    renderRuns(
                        runs = inlineRuns(block.inlines, size = 11f, baseFont = fonts.regular),
                        x = x,
                        width = width,
                        spacingAfter = 7f,
                    )
                }

                is MarkdownBlock.Heading -> {
                    if (y < PAGE_HEIGHT - MARGIN - 4f) y -= 4f
                    val size = when (block.level) {
                        1 -> 21f
                        2 -> 16.5f
                        3 -> 14f
                        else -> 12.5f
                    }
                    renderRuns(
                        runs = inlineRuns(block.inlines, size = size, baseFont = fonts.bold),
                        x = x,
                        width = width,
                        spacingAfter = 6f,
                    )
                }

                is MarkdownBlock.Image -> renderImage(block, x, width)

                is MarkdownBlock.CodeBlock -> {
                    if (block.code.isNotBlank()) {
                        renderRuns(
                            runs = listOf(
                                StyledRun(
                                    text = block.code,
                                    font = fonts.mono,
                                    size = 8.5f,
                                    color = CODE_COLOR,
                                ),
                            ),
                            x = x + 6f,
                            width = (width - 12f).coerceAtLeast(1f),
                            spacingAfter = 8f,
                            lineHeightMultiplier = 1.2f,
                        )
                    }
                }

                is MarkdownBlock.Quote -> {
                    val startPage = pageNumber
                    val startY = y
                    renderBlocks(block.blocks, x + 14f, (width - 14f).coerceAtLeast(1f))
                    if (pageNumber == startPage) {
                        drawLine(x + 3f, startY - 2f, x + 3f, y - 2f, BORDER_COLOR, 2f)
                    }
                }

                is MarkdownBlock.BulletList -> {
                    renderList(block.items, ordered = false, start = 1, x = x, width = width)
                }

                is MarkdownBlock.OrderedList -> {
                    renderList(block.items, ordered = true, start = block.start, x = x, width = width)
                }

                is MarkdownBlock.Table -> {
                    renderTable(block, x, width)
                }

                MarkdownBlock.Rule -> {
                    ensureSpace(10f)
                    drawLine(x, y - 3f, x + width, y - 3f, BORDER_COLOR, 0.8f)
                    y -= 10f
                }
            }
        }

        private fun renderList(
            items: List<List<MarkdownBlock>>,
            ordered: Boolean,
            start: Int,
            x: Float,
            width: Float,
        ) {
            items.forEachIndexed { index, itemBlocks ->
                if (itemBlocks.isEmpty()) return@forEachIndexed
                val marker = if (ordered) "${start + index}." else "•"
                val indent = 18f
                ensureSpace(11f * 1.35f)
                drawTextFragment(
                    stream ?: return@forEachIndexed,
                    LineFragment(
                        text = marker,
                        font = fonts.regular,
                        size = 11f,
                        color = TEXT_COLOR,
                        x = x,
                    ),
                    lineBaseline(y, 11f),
                )
                itemBlocks.forEach { block ->
                    renderBlock(block, x + indent, (width - indent).coerceAtLeast(1f))
                }
                y -= 2f
            }
        }

        private fun renderTable(block: MarkdownBlock.Table, x: Float, width: Float) {
            val columns = block.header.size
            if (columns == 0) return
            val columnWidth = width / columns
            val cellSize = 9.5f
            val lineHeight = cellSize * 1.3f
            val cellPadding = 4f

            fun cellLines(inlines: List<MarkdownInline>, header: Boolean): List<WrappedLine> =
                wrapRuns(
                    runs = inlineRuns(
                        inlines = inlines,
                        size = cellSize,
                        baseFont = if (header) fonts.bold else fonts.regular,
                        baseColor = TEXT_COLOR,
                    ),
                    width = (columnWidth - cellPadding * 2f).coerceAtLeast(1f),
                )

            fun drawRow(cells: List<List<WrappedLine>>, header: Boolean) {
                val maxLines = cells.maxOfOrNull { it.size } ?: 1
                val rowHeight = maxLines * lineHeight + cellPadding * 2f
                ensureSpace(rowHeight)
                val rowTop = y
                val rowBottom = rowTop - rowHeight
                val currentStream = stream ?: return
                if (header) {
                    currentStream.setNonStrokingColor(
                        TABLE_HEADER_BACKGROUND.r / 255f,
                        TABLE_HEADER_BACKGROUND.g / 255f,
                        TABLE_HEADER_BACKGROUND.b / 255f,
                    )
                    currentStream.addRect(x, rowBottom, width, rowHeight)
                    currentStream.fill()
                }
                cells.forEachIndexed { column, lines ->
                    val cellX = x + column * columnWidth + cellPadding
                    lines.forEachIndexed { lineIndex, line ->
                        val top = rowTop - cellPadding - lineIndex * lineHeight
                        val baseline = lineBaseline(top, line.maxSize)
                        line.fragments.forEach { fragment ->
                            drawTextFragment(
                                currentStream,
                                fragment.copy(x = cellX + fragment.x),
                                baseline,
                            )
                        }
                    }
                }
                y = rowBottom
                drawLine(x, y, x + width, y, BORDER_COLOR, 0.8f)
            }

            drawRow(block.header.map { cellLines(it, header = true) }, header = true)
            block.rows.forEach { row ->
                val normalized = List(columns) { index -> row.getOrElse(index) { emptyList() } }
                drawRow(normalized.map { cellLines(it, header = false) }, header = false)
            }
            y -= 6f
        }

        private fun renderImage(block: MarkdownBlock.Image, x: Float, width: Float) {
            val referenceIndex = IMAGE_REFERENCE.matchEntire(block.url.trim())
                ?.groupValues
                ?.get(1)
                ?.toIntOrNull()
            val image = referenceIndex
                ?.let(images::get)
                ?.let(::toPdfImage)
            if (image == null) {
                val label = block.description.ifBlank { block.url }
                renderRuns(
                    runs = listOf(
                        StyledRun(
                            text = "[Image unavailable: $label]",
                            font = fonts.regular,
                            size = 9.5f,
                            color = MUTED_COLOR,
                        ),
                    ),
                    x = x + 8f,
                    width = (width - 8f).coerceAtLeast(1f),
                    spacingAfter = 8f,
                )
                return
            }
            val scale = min(
                width / image.width.toFloat(),
                MAX_IMAGE_HEIGHT / image.height.toFloat(),
            ).coerceAtMost(2f)
            val drawWidth = max(1f, image.width * scale)
            val drawHeight = max(1f, image.height * scale)
            val caption = block.description.trim()
            val captionLines = if (caption.isNotBlank()) {
                wrapRuns(
                    runs = listOf(
                        StyledRun(
                            text = caption,
                            font = fonts.regular,
                            size = 9f,
                            color = MUTED_COLOR,
                        ),
                    ),
                    width = width,
                )
            } else {
                emptyList()
            }
            val captionLineHeight = 9f * 1.3f
            val captionHeight = if (captionLines.isNotEmpty()) {
                4f + captionLines.size * captionLineHeight
            } else {
                0f
            }
            ensureSpace(drawHeight + captionHeight + 8f)
            val currentStream = stream ?: return
            val left = x + (width - drawWidth) / 2f
            runCatching {
                currentStream.drawImage(image, left, y - drawHeight, drawWidth, drawHeight)
            }.onFailure {
                val label = block.description.ifBlank { block.url }
                renderRuns(
                    runs = listOf(
                        StyledRun(
                            text = "[Image unavailable: $label]",
                            font = fonts.regular,
                            size = 9.5f,
                            color = MUTED_COLOR,
                        ),
                    ),
                    x = x + 8f,
                    width = (width - 8f).coerceAtLeast(1f),
                    spacingAfter = 8f,
                )
                return
            }
            y -= drawHeight
            captionLines.forEach { line ->
                ensureSpace(captionLineHeight)
                val baseline = lineBaseline(y, line.maxSize)
                val lineX = x + (width - line.width) / 2f
                val activeStream = stream ?: return@forEach
                line.fragments.forEach { fragment ->
                    drawTextFragment(activeStream, fragment.copy(x = lineX + fragment.x), baseline)
                }
                y -= captionLineHeight
            }
            if (captionLines.isNotEmpty()) y -= 4f
            y -= 8f
        }

        private fun renderRuns(
            runs: List<StyledRun>,
            x: Float,
            width: Float,
            spacingAfter: Float,
            lineHeightMultiplier: Float = 1.35f,
        ) {
            if (runs.isEmpty()) return
            val lines = wrapRuns(runs, width)
            lines.forEach { line ->
                val lineHeight = line.maxSize * lineHeightMultiplier
                ensureSpace(lineHeight)
                val activeStream = stream ?: return@forEach
                val baseline = lineBaseline(y, line.maxSize)
                line.fragments.forEach { fragment ->
                    drawTextFragment(activeStream, fragment.copy(x = x + fragment.x), baseline)
                }
                y -= lineHeight
            }
            y -= spacingAfter
        }

        private fun wrapRuns(runs: List<StyledRun>, width: Float): List<WrappedLine> {
            val tokens = tokenize(runs)
            if (tokens.isEmpty()) return emptyList()
            val lines = mutableListOf<WrappedLine>()
            var currentFragments = mutableListOf<LineFragment>()
            var currentX = 0f
            var maxSize = 0f

            fun flush() {
                if (currentFragments.isNotEmpty()) {
                    lines += WrappedLine(
                        fragments = currentFragments,
                        width = currentX,
                        maxSize = maxSize.coerceAtLeast(1f),
                    )
                }
                currentFragments = mutableListOf()
                currentX = 0f
                maxSize = 0f
            }

            tokens.forEach { token ->
                if (token.newline) {
                    if (currentFragments.isEmpty()) {
                        lines += WrappedLine(emptyList(), 0f, token.size)
                    } else {
                        flush()
                    }
                    return@forEach
                }
                if (token.whitespace) {
                    if (currentFragments.isNotEmpty()) {
                        val tokenWidth = measure(token.font, token.text, token.size)
                        currentFragments += LineFragment(
                            text = token.text,
                            font = token.font,
                            size = token.size,
                            color = token.color,
                            x = currentX,
                        )
                        currentX += tokenWidth
                        maxSize = max(maxSize, token.size)
                    }
                    return@forEach
                }
                val wordWidth = measure(token.font, token.text, token.size)
                if (currentX + wordWidth > width && currentFragments.isNotEmpty()) {
                    flush()
                }
                if (wordWidth <= width) {
                    currentFragments += LineFragment(
                        text = token.text,
                        font = token.font,
                        size = token.size,
                        color = token.color,
                        x = currentX,
                    )
                    currentX += wordWidth
                    maxSize = max(maxSize, token.size)
                } else {
                    var chunk = StringBuilder()
                    var chunkWidth = 0f
                    token.text.forEach { char ->
                        val candidate = chunk.toString() + char
                        val candidateWidth = measure(token.font, candidate, token.size)
                        if (candidateWidth > width && chunk.isNotEmpty()) {
                            currentFragments += LineFragment(
                                text = chunk.toString(),
                                font = token.font,
                                size = token.size,
                                color = token.color,
                                x = currentX,
                            )
                            currentX += chunkWidth
                            maxSize = max(maxSize, token.size)
                            flush()
                            chunk = StringBuilder().append(char)
                            chunkWidth = measure(token.font, chunk.toString(), token.size)
                        } else {
                            chunk = StringBuilder(candidate)
                            chunkWidth = candidateWidth
                        }
                    }
                    if (chunk.isNotEmpty()) {
                        currentFragments += LineFragment(
                            text = chunk.toString(),
                            font = token.font,
                            size = token.size,
                            color = token.color,
                            x = currentX,
                        )
                        currentX += chunkWidth
                        maxSize = max(maxSize, token.size)
                    }
                }
            }
            flush()
            return if (lines.isEmpty()) {
                listOf(WrappedLine(emptyList(), 0f, 11f))
            } else {
                lines
            }
        }

        private fun tokenize(runs: List<StyledRun>): List<TextToken> = buildList {
            runs.forEach { run ->
                var index = 0
                while (index < run.text.length) {
                    val char = run.text[index]
                    when {
                        char == '\n' -> {
                            add(
                                TextToken(
                                    text = "\n",
                                    font = run.font,
                                    size = run.size,
                                    color = run.color,
                                    whitespace = false,
                                    newline = true,
                                ),
                            )
                            index++
                        }

                        char.isWhitespace() -> {
                            val start = index
                            while (
                                index < run.text.length &&
                                run.text[index].isWhitespace() &&
                                run.text[index] != '\n'
                            ) {
                                index++
                            }
                            add(
                                TextToken(
                                    text = run.text.substring(start, index),
                                    font = run.font,
                                    size = run.size,
                                    color = run.color,
                                    whitespace = true,
                                    newline = false,
                                ),
                            )
                        }

                        else -> {
                            val start = index
                            while (
                                index < run.text.length &&
                                !run.text[index].isWhitespace()
                            ) {
                                index++
                            }
                            add(
                                TextToken(
                                    text = run.text.substring(start, index),
                                    font = run.font,
                                    size = run.size,
                                    color = run.color,
                                    whitespace = false,
                                    newline = false,
                                ),
                            )
                        }
                    }
                }
            }
        }

        private fun inlineRuns(
            inlines: List<MarkdownInline>,
            size: Float,
            baseFont: PDFont,
            baseColor: Rgb = TEXT_COLOR,
        ): List<StyledRun> {
            val runs = mutableListOf<StyledRun>()
            fun append(
                builder: StringBuilder,
                font: PDFont,
                color: Rgb,
            ) {
                if (builder.isNotEmpty()) {
                    runs += StyledRun(builder.toString(), font, size, color)
                    builder.clear()
                }
            }

            fun appendInlines(
                source: List<MarkdownInline>,
                font: PDFont,
                color: Rgb,
            ) {
                val builder = StringBuilder()
                source.forEach { inline ->
                    when (inline) {
                        is MarkdownInline.Text -> builder.append(inline.text)
                        is MarkdownInline.Code -> {
                            append(builder, font, color)
                            runs += StyledRun(inline.text, fonts.mono, size, CODE_COLOR)
                        }

                        is MarkdownInline.Emphasis -> {
                            append(builder, font, color)
                            val nextFont = when (inline.style) {
                                EmphasisStyle.BOLD -> fonts.bold
                                EmphasisStyle.ITALIC -> font
                                EmphasisStyle.STRIKETHROUGH -> font
                            }
                            appendInlines(inline.children, nextFont, color)
                        }

                        is MarkdownInline.Link -> {
                            append(builder, font, color)
                            appendInlines(inline.children, font, LINK_COLOR)
                        }

                        MarkdownInline.LineBreak -> builder.append('\n')
                    }
                }
                append(builder, font, color)
            }

            appendInlines(inlines, baseFont, baseColor)
            return runs
        }

        private fun ensureSpace(height: Float) {
            val bottomLimit = MARGIN + 12f
            if (y - height < bottomLimit) {
                startPage()
            }
        }

        private fun drawTextFragment(
            targetStream: PDPageContentStream,
            fragment: LineFragment,
            baseline: Float,
        ) {
            if (fragment.text.isEmpty()) return
            val text = safeText(fragment.font, fragment.text)
            if (text.isEmpty()) return
            runCatching {
                targetStream.beginText()
                targetStream.setFont(fragment.font, fragment.size)
                targetStream.setNonStrokingColor(
                    fragment.color.r / 255f,
                    fragment.color.g / 255f,
                    fragment.color.b / 255f,
                )
                targetStream.newLineAtOffset(fragment.x, baseline)
                targetStream.showText(text)
                targetStream.endText()
            }.onFailure {
                runCatching { targetStream.endText() }
            }
        }

        private fun drawLine(
            x1: Float,
            y1: Float,
            x2: Float,
            y2: Float,
            color: Rgb,
            width: Float,
        ) {
            val activeStream = stream ?: return
            runCatching {
                activeStream.setStrokingColor(
                    color.r / 255f,
                    color.g / 255f,
                    color.b / 255f,
                )
                activeStream.setLineWidth(width)
                activeStream.moveTo(x1, y1)
                activeStream.lineTo(x2, y2)
                activeStream.stroke()
            }
        }

        private fun lineBaseline(top: Float, size: Float): Float =
            top - size * 0.95f

        private fun toPdfImage(bytes: ByteArray): PDImageXObject? {
            val bitmap = decodeForPdf(bytes) ?: return null
            return try {
                val hasAlpha = bitmap.hasAlpha()
                val output = ByteArrayOutputStream()
                val format = if (hasAlpha) {
                    Bitmap.CompressFormat.PNG
                } else {
                    Bitmap.CompressFormat.JPEG
                }
                val quality = if (hasAlpha) 100 else 85
                if (!bitmap.compress(format, quality, output)) return null
                val extension = if (hasAlpha) "png" else "jpg"
                runCatching {
                    PDImageXObject.createFromByteArray(
                        document,
                        output.toByteArray(),
                        "image.$extension",
                    )
                }.getOrNull()
            } finally {
                bitmap.recycle()
            }
        }
    }

    private fun decodeForPdf(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (
            max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_BITMAP_DIMENSION
        ) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return runCatching {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        }.getOrNull()
    }

    private fun measure(font: PDFont, text: String, size: Float): Float =
        runCatching {
            font.getStringWidth(text) / 1000f * size
        }.getOrElse {
            text.length * size * 0.55f
        }

    private fun safeText(font: PDFont, text: String): String {
        if (text.isEmpty()) return text
        return runCatching {
            font.encode(text)
            text
        }.getOrElse {
            text.map { char ->
                if (runCatching { font.encode(char.toString()) }.isSuccess) char else '?'
            }.joinToString("")
        }
    }
}
