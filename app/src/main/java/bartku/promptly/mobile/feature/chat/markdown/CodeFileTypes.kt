package bartku.promptly.mobile.feature.chat.markdown

data class CodeFileType(
    val extension: String,
    val mimeType: String,
)

/**
 * Maps a fenced code block language hint to a safe file extension and MIME type
 * used by the Storage Access Framework download action.
 */
object CodeFileTypes {

    private val FALLBACK = CodeFileType(extension = "txt", mimeType = "text/plain")

    fun forLanguage(language: String?): CodeFileType {
        return when (normalize(language)) {
            "html", "htm" -> CodeFileType("html", "text/html")
            "css" -> CodeFileType("css", "text/css")
            "js", "javascript", "jsx", "mjs", "node" ->
                CodeFileType("js", "text/javascript")
            "ts", "typescript", "tsx" -> CodeFileType("ts", "text/typescript")
            "json", "json5", "jsonc" -> CodeFileType("json", "application/json")
            "yaml", "yml" -> CodeFileType("yaml", "application/yaml")
            "xml", "xaml", "svg" -> CodeFileType("xml", "application/xml")
            "md", "markdown", "mdx" -> CodeFileType("md", "text/markdown")
            "txt", "text", "plain", "plaintext", "log", "csv" ->
                CodeFileType("txt", "text/plain")
            "sql", "postgresql", "mysql", "sqlite" -> CodeFileType("sql", "text/plain")
            "sh", "bash", "zsh", "shell", "console", "shellscript" ->
                CodeFileType("sh", "text/x-shellscript")
            "py", "python", "python3" -> CodeFileType("py", "text/x-python")
            "kt", "kotlin", "kts" -> CodeFileType("kt", "text/plain")
            "java" -> CodeFileType("java", "text/plain")
            "cs", "csharp", "c#" -> CodeFileType("cs", "text/plain")
            "c" -> CodeFileType("c", "text/plain")
            "cpp", "c++", "cc", "cxx" -> CodeFileType("cpp", "text/plain")
            "go", "golang" -> CodeFileType("go", "text/plain")
            "rs", "rust" -> CodeFileType("rs", "text/plain")
            "rb", "ruby" -> CodeFileType("rb", "text/plain")
            "php" -> CodeFileType("php", "text/plain")
            "swift" -> CodeFileType("swift", "text/plain")
            "dart" -> CodeFileType("dart", "text/plain")
            "lua" -> CodeFileType("lua", "text/plain")
            "toml", "ini" -> CodeFileType("toml", "text/plain")
            "dockerfile", "docker" -> CodeFileType("dockerfile", "text/plain")
            else -> FALLBACK
        }
    }

    fun suggestedFileName(language: String?): String =
        "promptly-snippet.${forLanguage(language).extension}"

    private fun normalize(language: String?): String {
        return language
            ?.trim()
            ?.lowercase()
            ?.removePrefix(".")
            ?.substringBefore(' ')
            ?.substringBefore('\t')
            ?.filter { it.isLetterOrDigit() || it in "+#-_" }
            ?: ""
    }
}
