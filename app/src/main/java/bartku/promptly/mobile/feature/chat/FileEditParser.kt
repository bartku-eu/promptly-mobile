package bartku.promptly.mobile.feature.chat

object FileEditParser {
    private val sentinel = Regex(
        "<<<PROMPTLY_FILE[^>]*>>>\\s*(.*?)\\s*<<<END_PROMPTLY_FILE>>>",
        setOf(RegexOption.DOT_MATCHES_ALL),
    )
    private val fenced = Regex(
        "^```[^\\n]*\\n(.*)\\n```\\s*$",
        setOf(RegexOption.DOT_MATCHES_ALL),
    )

    fun extract(response: String): String? {
        sentinel.find(response)?.groupValues?.get(1)?.let { return it.trim() }
        return fenced.find(response.trim())?.groupValues?.get(1)?.trim()
    }
}
