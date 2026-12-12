package bartku.promptly.mobile.feature.chat.markdown

/**
 * Token kinds used by the code block highlighter. The renderer maps these to
 * theme colours, so highlighting follows Light and Dark themes automatically.
 */
enum class HighlightToken {
    KEYWORD,
    STRING,
    COMMENT,
    NUMBER,
    LITERAL,
    TAG,
    ATTRIBUTE,
    ANNOTATION,
    KEY,
}

data class HighlightSpan(
    val start: Int,
    val end: Int,
    val token: HighlightToken,
)

/**
 * Lightweight, dependency-free syntax highlighter.
 *
 * It is not a full language parser: it recognises comments, strings, numbers,
 * keywords and a few markup-specific constructs. Unknown languages render as
 * plain text, and malformed input never throws.
 */
object SyntaxHighlighter {

    private val KOTLIN_KEYWORDS = setOf(
        "package", "import", "class", "interface", "object", "fun", "val", "var",
        "if", "else", "when", "for", "while", "do", "return", "break", "continue",
        "try", "catch", "finally", "throw", "is", "as", "in", "out", "by",
        "override", "open", "abstract", "sealed", "data", "enum", "companion",
        "private", "public", "protected", "internal", "suspend", "inline",
        "reified", "const", "vararg", "typealias", "where", "this", "super",
        "init", "constructor", "get", "set", "lateinit", "operator", "infix",
        "tailrec", "crossinline", "noinline", "expect", "actual",
    )
    private val JAVA_KEYWORDS = setOf(
        "public", "private", "protected", "static", "final", "abstract", "class",
        "interface", "enum", "record", "extends", "implements", "package",
        "import", "void", "int", "long", "short", "byte", "float", "double",
        "boolean", "char", "new", "return", "if", "else", "for", "while", "do",
        "switch", "case", "default", "break", "continue", "try", "catch",
        "finally", "throw", "throws", "this", "super", "synchronized",
        "volatile", "transient", "native", "instanceof", "var", "yield",
    )
    private val CSHARP_KEYWORDS = JAVA_KEYWORDS + setOf(
        "namespace", "using", "struct", "readonly", "async", "await", "string",
        "bool", "decimal", "object", "dynamic", "get", "set", "init", "where",
        "partial", "internal", "sealed", "virtual", "override", "params", "ref",
        "out", "in", "is", "as", "lock", "foreach", "base", "checked",
    )
    private val JS_KEYWORDS = setOf(
        "const", "let", "var", "function", "return", "if", "else", "for",
        "while", "do", "switch", "case", "default", "break", "continue", "new",
        "class", "extends", "super", "this", "import", "export", "from",
        "default", "async", "await", "yield", "try", "catch", "finally",
        "throw", "typeof", "instanceof", "in", "of", "delete", "void",
        "interface", "type", "enum", "implements", "public", "private",
        "protected", "readonly", "as", "keyof", "namespace", "declare",
        "abstract", "static", "get", "set", "satisfies",
    )
    private val PYTHON_KEYWORDS = setOf(
        "def", "class", "return", "if", "elif", "else", "for", "while", "break",
        "continue", "import", "from", "as", "try", "except", "finally", "raise",
        "with", "lambda", "yield", "async", "await", "pass", "global",
        "nonlocal", "assert", "del", "in", "is", "not", "and", "or",
    )
    private val SHELL_KEYWORDS = setOf(
        "if", "then", "else", "elif", "fi", "for", "while", "do", "done",
        "case", "esac", "function", "in", "return", "exit", "export", "local",
        "readonly", "source", "echo", "cd", "set", "unset", "alias", "printf",
        "read", "shift", "test",
    )
    private val SQL_KEYWORDS = setOf(
        "select", "from", "where", "join", "inner", "left", "right", "full",
        "outer", "on", "group", "by", "order", "having", "limit", "offset",
        "insert", "into", "values", "update", "set", "delete", "create",
        "table", "alter", "drop", "index", "view", "as", "and", "or", "not",
        "null", "is", "in", "exists", "between", "like", "distinct", "union",
        "all", "case", "when", "then", "else", "end", "primary", "key",
        "foreign", "references", "default", "constraint", "unique", "check",
        "asc", "desc", "with", "returning",
    )
    private val C_KEYWORDS = setOf(
        "auto", "break", "case", "char", "const", "continue", "default", "do",
        "double", "else", "enum", "extern", "float", "for", "goto", "if",
        "inline", "int", "long", "register", "restrict", "return", "short",
        "signed", "sizeof", "static", "struct", "switch", "typedef", "union",
        "unsigned", "void", "volatile", "while", "class", "namespace", "using",
        "template", "typename", "public", "private", "protected", "virtual",
        "override", "new", "delete", "this", "nullptr", "true", "false",
        "constexpr", "auto", "bool", "try", "catch", "throw", "noexcept",
        "include", "define",
    )
    private val GO_KEYWORDS = setOf(
        "package", "import", "func", "var", "const", "type", "struct",
        "interface", "map", "chan", "go", "defer", "select", "case", "default",
        "if", "else", "for", "range", "switch", "break", "continue", "return",
        "goto", "fallthrough", "nil", "true", "false",
    )
    private val RUST_KEYWORDS = setOf(
        "fn", "let", "mut", "const", "static", "struct", "enum", "trait",
        "impl", "mod", "use", "pub", "crate", "super", "self", "Self", "if",
        "else", "match", "for", "while", "loop", "break", "continue", "return",
        "where", "as", "in", "ref", "move", "async", "await", "dyn", "unsafe",
        "extern", "type", "true", "false",
    )

    fun highlight(code: String, language: String?): List<HighlightSpan> {
        if (code.isEmpty()) return emptyList()
        return when (family(language)) {
            Family.HTML, Family.XML -> highlightMarkup(code)
            Family.JSON -> highlightJson(code)
            Family.YAML -> highlightYaml(code)
            Family.CSS -> highlightCss(code)
            Family.MARKDOWN, Family.PLAIN -> emptyList()
            Family.KOTLIN -> highlightCode(code, Config.KOTLIN)
            Family.JAVA -> highlightCode(code, Config.JAVA)
            Family.CSHARP -> highlightCode(code, Config.CSHARP)
            Family.JAVASCRIPT -> highlightCode(code, Config.JAVASCRIPT)
            Family.TYPESCRIPT -> highlightCode(code, Config.TYPESCRIPT)
            Family.PYTHON -> highlightCode(code, Config.PYTHON)
            Family.SHELL -> highlightCode(code, Config.SHELL)
            Family.SQL -> highlightCode(code, Config.SQL)
            Family.C -> highlightCode(code, Config.C)
            Family.CPP -> highlightCode(code, Config.CPP)
            Family.GO -> highlightCode(code, Config.GO)
            Family.RUST -> highlightCode(code, Config.RUST)
            Family.GENERIC -> highlightCode(code, Config.GENERIC)
        }
    }

    private enum class Family {
        KOTLIN, JAVA, CSHARP, JAVASCRIPT, TYPESCRIPT, PYTHON, SHELL, SQL,
        C, CPP, GO, RUST, HTML, XML, CSS, JSON, YAML, MARKDOWN, PLAIN, GENERIC,
    }

    private data class Config(
        val lineComments: List<String>,
        val blockComments: List<Pair<String, String>>,
        val keywords: Set<String>,
        val literals: Set<String>,
        val tripleQuotes: Boolean = false,
        val annotations: Boolean = false,
        val caseInsensitiveKeywords: Boolean = false,
    ) {
        companion object {
            private val COMMON_LITERALS = setOf(
                "true", "false", "null", "nil", "None", "True", "False",
                "undefined", "NaN", "Infinity", "self", "this", "super",
            )

            val KOTLIN = Config(
                lineComments = listOf("//"),
                blockComments = listOf("/*" to "*/"),
                keywords = KOTLIN_KEYWORDS,
                literals = COMMON_LITERALS,
                annotations = true,
            )
            val JAVA = Config(
                lineComments = listOf("//"),
                blockComments = listOf("/*" to "*/"),
                keywords = JAVA_KEYWORDS,
                literals = COMMON_LITERALS,
                annotations = true,
            )
            val CSHARP = Config(
                lineComments = listOf("//"),
                blockComments = listOf("/*" to "*/"),
                keywords = CSHARP_KEYWORDS,
                literals = COMMON_LITERALS,
                annotations = true,
            )
            val JAVASCRIPT = Config(
                lineComments = listOf("//"),
                blockComments = listOf("/*" to "*/"),
                keywords = JS_KEYWORDS,
                literals = COMMON_LITERALS,
            )
            val TYPESCRIPT = JAVASCRIPT
            val PYTHON = Config(
                lineComments = listOf("#"),
                blockComments = emptyList(),
                keywords = PYTHON_KEYWORDS,
                literals = COMMON_LITERALS,
                tripleQuotes = true,
            )
            val SHELL = Config(
                lineComments = listOf("#"),
                blockComments = emptyList(),
                keywords = SHELL_KEYWORDS,
                literals = COMMON_LITERALS,
            )
            val SQL = Config(
                lineComments = listOf("--"),
                blockComments = listOf("/*" to "*/"),
                keywords = SQL_KEYWORDS,
                literals = COMMON_LITERALS,
                caseInsensitiveKeywords = true,
            )
            val C = Config(
                lineComments = listOf("//"),
                blockComments = listOf("/*" to "*/"),
                keywords = C_KEYWORDS,
                literals = COMMON_LITERALS,
            )
            val CPP = C
            val GO = Config(
                lineComments = listOf("//"),
                blockComments = listOf("/*" to "*/"),
                keywords = GO_KEYWORDS,
                literals = COMMON_LITERALS,
            )
            val RUST = Config(
                lineComments = listOf("//"),
                blockComments = listOf("/*" to "*/"),
                keywords = RUST_KEYWORDS,
                literals = COMMON_LITERALS,
                annotations = true,
            )
            val GENERIC = Config(
                lineComments = listOf("//", "#"),
                blockComments = listOf("/*" to "*/"),
                keywords = emptySet(),
                literals = COMMON_LITERALS,
            )
        }
    }

    private fun family(language: String?): Family {
        val key = language
            ?.trim()
            ?.lowercase()
            ?.removePrefix(".")
            ?.substringBefore(' ')
            ?.filter { it.isLetterOrDigit() || it in "+#-_" }
            ?: return Family.PLAIN
        return when (key) {
            "kotlin", "kt", "kts" -> Family.KOTLIN
            "java" -> Family.JAVA
            "csharp", "cs", "c#" -> Family.CSHARP
            "javascript", "js", "jsx", "mjs", "node" -> Family.JAVASCRIPT
            "typescript", "ts", "tsx" -> Family.TYPESCRIPT
            "python", "py", "python3" -> Family.PYTHON
            "sh", "bash", "zsh", "shell", "console", "shellscript" -> Family.SHELL
            "sql", "postgresql", "mysql", "sqlite" -> Family.SQL
            "c", "h" -> Family.C
            "cpp", "c++", "cc", "cxx", "hpp" -> Family.CPP
            "go", "golang" -> Family.GO
            "rust", "rs" -> Family.RUST
            "html", "htm" -> Family.HTML
            "xml", "svg", "xaml", "plist" -> Family.XML
            "css", "scss", "sass", "less" -> Family.CSS
            "json", "json5", "jsonc" -> Family.JSON
            "yaml", "yml" -> Family.YAML
            "markdown", "md", "mdx" -> Family.MARKDOWN
            "text", "txt", "plain", "plaintext", "log", "csv" -> Family.PLAIN
            else -> Family.GENERIC
        }
    }

    private fun highlightCode(code: String, config: Config): List<HighlightSpan> {
        val spans = mutableListOf<HighlightSpan>()
        var index = 0

        while (index < code.length) {
            val lineComment = config.lineComments.firstOrNull { code.startsWith(it, index) }
            if (lineComment != null) {
                val end = code.indexOf('\n', index).let { if (it < 0) code.length else it }
                spans += HighlightSpan(index, end, HighlightToken.COMMENT)
                index = end
                continue
            }

            val blockComment = config.blockComments.firstOrNull { code.startsWith(it.first, index) }
            if (blockComment != null) {
                val close = code.indexOf(blockComment.second, index + blockComment.first.length)
                val end = if (close < 0) code.length else close + blockComment.second.length
                spans += HighlightSpan(index, end, HighlightToken.COMMENT)
                index = end
                continue
            }

            val char = code[index]
            if (char == '"' || char == '\'' || char == '`') {
                val triple = config.tripleQuotes && code.startsWith("$char$char$char", index)
                val end = scanString(code, index, char, triple)
                spans += HighlightSpan(index, end, HighlightToken.STRING)
                index = end
                continue
            }

            if (char.isDigit() && (index == 0 || !isIdentifierPart(code[index - 1]))) {
                val end = scanNumber(code, index)
                spans += HighlightSpan(index, end, HighlightToken.NUMBER)
                index = end
                continue
            }

            if (isIdentifierStart(char)) {
                val end = scanIdentifier(code, index)
                val word = code.substring(index, end)
                val keyword = if (config.caseInsensitiveKeywords) word.lowercase() else word
                when {
                    keyword in config.keywords -> spans += HighlightSpan(
                        index,
                        end,
                        HighlightToken.KEYWORD,
                    )

                    word in config.literals -> spans += HighlightSpan(
                        index,
                        end,
                        HighlightToken.LITERAL,
                    )
                }
                index = end
                continue
            }

            if (char == '@' && config.annotations && index + 1 < code.length &&
                isIdentifierStart(code[index + 1])
            ) {
                val end = scanIdentifier(code, index + 1)
                spans += HighlightSpan(index, end, HighlightToken.ANNOTATION)
                index = end
                continue
            }

            index++
        }

        return spans
    }

    private fun highlightMarkup(code: String): List<HighlightSpan> {
        val spans = mutableListOf<HighlightSpan>()
        var index = 0

        while (index < code.length) {
            if (code.startsWith("<!--", index)) {
                val close = code.indexOf("-->", index + 4)
                val end = if (close < 0) code.length else close + 3
                spans += HighlightSpan(index, end, HighlightToken.COMMENT)
                index = end
                continue
            }

            if (code[index] == '<') {
                val tagEnd = code.indexOf('>', index).let { if (it < 0) code.length else it }
                var cursor = index + 1
                if (cursor < tagEnd && (code[cursor] == '/' || code[cursor] == '!' || code[cursor] == '?')) {
                    cursor++
                }
                val nameStart = cursor
                while (cursor < tagEnd && isMarkupNamePart(code[cursor])) cursor++
                if (cursor > nameStart) {
                    spans += HighlightSpan(nameStart, cursor, HighlightToken.TAG)
                }

                while (cursor < tagEnd) {
                    val char = code[cursor]
                    if (char == '"' || char == '\'') {
                        val close = code.indexOf(char, cursor + 1)
                        val end = if (close < 0 || close > tagEnd) tagEnd else close + 1
                        spans += HighlightSpan(cursor, end, HighlightToken.STRING)
                        cursor = end
                        continue
                    }
                    if (isIdentifierStart(char)) {
                        val start = cursor
                        while (cursor < tagEnd && isIdentifierPart(code[cursor])) cursor++
                        var lookahead = cursor
                        while (lookahead < tagEnd && code[lookahead].isWhitespace()) lookahead++
                        if (lookahead < tagEnd && code[lookahead] == '=') {
                            spans += HighlightSpan(start, cursor, HighlightToken.ATTRIBUTE)
                        }
                        continue
                    }
                    cursor++
                }

                index = tagEnd + 1
                continue
            }

            if (code[index] == '&') {
                val semicolon = code.indexOf(';', index)
                if (semicolon in (index + 1)..(index + 10)) {
                    spans += HighlightSpan(index, semicolon + 1, HighlightToken.LITERAL)
                    index = semicolon + 1
                    continue
                }
            }

            index++
        }

        return spans
    }

    private fun highlightJson(code: String): List<HighlightSpan> {
        val spans = mutableListOf<HighlightSpan>()
        var index = 0

        while (index < code.length) {
            val char = code[index]
            if (char == '"') {
                val end = scanString(code, index, '"', triple = false)
                var lookahead = end
                while (lookahead < code.length && code[lookahead].isWhitespace()) lookahead++
                val token = if (lookahead < code.length && code[lookahead] == ':') {
                    HighlightToken.KEY
                } else {
                    HighlightToken.STRING
                }
                spans += HighlightSpan(index, end, token)
                index = end
                continue
            }
            if (char.isDigit() || (char == '-' && index + 1 < code.length && code[index + 1].isDigit())) {
                val end = scanNumber(code, index)
                spans += HighlightSpan(index, end, HighlightToken.NUMBER)
                index = end
                continue
            }
            if (isIdentifierStart(char)) {
                val end = scanIdentifier(code, index)
                val word = code.substring(index, end)
                if (word == "true" || word == "false" || word == "null") {
                    spans += HighlightSpan(index, end, HighlightToken.LITERAL)
                }
                index = end
                continue
            }
            index++
        }

        return spans
    }

    private fun highlightYaml(code: String): List<HighlightSpan> {
        val spans = mutableListOf<HighlightSpan>()
        var lineStart = 0

        while (lineStart <= code.length) {
            val newline = code.indexOf('\n', lineStart)
            val lineEnd = if (newline < 0) code.length else newline
            val line = code.substring(lineStart, lineEnd)
            val commentIndex = findYamlComment(line)
            val contentEnd = if (commentIndex >= 0) commentIndex else line.length

            val colon = findYamlColon(line, contentEnd)
            if (colon >= 0) {
                var keyStart = 0
                while (keyStart < colon && (line[keyStart].isWhitespace() || line[keyStart] == '-')) {
                    keyStart++
                }
                var keyEnd = colon
                while (keyEnd > keyStart && line[keyEnd - 1].isWhitespace()) keyEnd--
                if (keyEnd > keyStart) {
                    spans += HighlightSpan(
                        lineStart + keyStart,
                        lineStart + keyEnd,
                        HighlightToken.KEY,
                    )
                }
            }

            var index = 0
            while (index < contentEnd) {
                val char = line[index]
                if (char == '"' || char == '\'') {
                    val close = line.indexOf(char, index + 1)
                    val end = if (close < 0 || close >= contentEnd) contentEnd else close + 1
                    spans += HighlightSpan(lineStart + index, lineStart + end, HighlightToken.STRING)
                    index = end
                    continue
                }
                if (char.isDigit() && (index == 0 || !isIdentifierPart(line[index - 1]))) {
                    val end = scanNumber(line, index)
                    spans += HighlightSpan(lineStart + index, lineStart + end, HighlightToken.NUMBER)
                    index = end
                    continue
                }
                if (isIdentifierStart(char)) {
                    val end = scanIdentifier(line, index)
                    val word = line.substring(index, end)
                    if (word in setOf("true", "false", "null", "yes", "no", "on", "off", "~")) {
                        spans += HighlightSpan(
                            lineStart + index,
                            lineStart + end,
                            HighlightToken.LITERAL,
                        )
                    }
                    index = end
                    continue
                }
                index++
            }

            if (commentIndex >= 0) {
                spans += HighlightSpan(lineStart + commentIndex, lineEnd, HighlightToken.COMMENT)
            }

            if (newline < 0) break
            lineStart = newline + 1
        }

        return spans
    }

    private fun highlightCss(code: String): List<HighlightSpan> {
        val spans = mutableListOf<HighlightSpan>()
        var index = 0
        var depth = 0

        while (index < code.length) {
            if (code.startsWith("/*", index)) {
                val close = code.indexOf("*/", index + 2)
                val end = if (close < 0) code.length else close + 2
                spans += HighlightSpan(index, end, HighlightToken.COMMENT)
                index = end
                continue
            }

            val char = code[index]
            if (char == '"' || char == '\'') {
                val end = scanString(code, index, char, triple = false)
                spans += HighlightSpan(index, end, HighlightToken.STRING)
                index = end
                continue
            }

            if (char == '{') {
                depth++
                index++
                continue
            }
            if (char == '}') {
                depth = (depth - 1).coerceAtLeast(0)
                index++
                continue
            }

            if (char == '@' && index + 1 < code.length && isIdentifierStart(code[index + 1])) {
                val end = scanIdentifier(code, index + 1)
                spans += HighlightSpan(index, end, HighlightToken.KEYWORD)
                index = end
                continue
            }

            if (char.isDigit()) {
                val end = scanNumber(code, index)
                spans += HighlightSpan(index, end, HighlightToken.NUMBER)
                index = end
                continue
            }

            if (isIdentifierStart(char)) {
                val end = scanIdentifier(code, index)
                var lookahead = end
                while (lookahead < code.length && code[lookahead].isWhitespace()) lookahead++
                val token = when {
                    lookahead < code.length && code[lookahead] == ':' && depth > 0 -> {
                        HighlightToken.KEY
                    }

                    lookahead < code.length && code[lookahead] == '{' -> HighlightToken.TAG
                    else -> null
                }
                if (token != null) {
                    spans += HighlightSpan(index, end, token)
                }
                index = end
                continue
            }

            index++
        }

        return spans
    }

    private fun scanString(code: String, start: Int, quote: Char, triple: Boolean): Int {
        var index = start + if (triple) 3 else 1
        while (index < code.length) {
            val char = code[index]
            if (char == '\\') {
                index += 2
                continue
            }
            if (triple) {
                if (code.startsWith("$quote$quote$quote", index)) return index + 3
            } else {
                if (char == quote) return index + 1
                if (char == '\n' && quote != '`') return index
            }
            index++
        }
        return code.length
    }

    private fun scanNumber(code: String, start: Int): Int {
        var index = start
        if (index < code.length && (code[index] == '-' || code[index] == '+')) index++
        if (index + 1 < code.length && code[index] == '0' && (code[index + 1] == 'x' || code[index + 1] == 'X')) {
            index += 2
            while (index < code.length && (code[index].isLetterOrDigit() || code[index] == '_')) index++
            return index
        }
        var seenDot = false
        while (index < code.length) {
            val char = code[index]
            if (char.isDigit() || char == '_') {
                index++
            } else if (char == '.' && !seenDot) {
                seenDot = true
                index++
            } else {
                break
            }
        }
        return index
    }

    private fun scanIdentifier(code: String, start: Int): Int {
        var index = start
        while (index < code.length && isIdentifierPart(code[index])) index++
        return index
    }

    private fun isIdentifierStart(char: Char): Boolean = char.isLetter() || char == '_' || char == '$'

    private fun isIdentifierPart(char: Char): Boolean = char.isLetterOrDigit() || char == '_' || char == '$'

    private fun isMarkupNamePart(char: Char): Boolean =
        char.isLetterOrDigit() || char == '-' || char == ':' || char == '_' || char == '.'

    private fun findYamlComment(line: String): Int {
        var index = 0
        var quote: Char? = null
        while (index < line.length) {
            val char = line[index]
            if (quote != null) {
                if (char == '\\') {
                    index += 2
                    continue
                }
                if (char == quote) quote = null
            } else {
                when (char) {
                    '"', '\'' -> quote = char
                    '#' -> if (index == 0 || line[index - 1].isWhitespace()) return index
                }
            }
            index++
        }
        return -1
    }

    private fun findYamlColon(line: String, end: Int): Int {
        var index = 0
        var quote: Char? = null
        while (index < end) {
            val char = line[index]
            if (quote != null) {
                if (char == '\\') {
                    index += 2
                    continue
                }
                if (char == quote) quote = null
            } else {
                when (char) {
                    '"', '\'' -> quote = char
                    ':' -> {
                        val next = line.getOrNull(index + 1)
                        if (next == null || next.isWhitespace()) return index
                    }
                }
            }
            index++
        }
        return -1
    }
}
