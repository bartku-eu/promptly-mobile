package bartku.promptly.mobile.data.settings

/**
 * Stable identity for a favourite model row. The account is part of the key so
 * the same model offered by two accounts can be favourited independently.
 */
object FavoriteModels {
    private const val SEPARATOR = '\u001F'

    fun key(
        providerId: String,
        modelId: String,
        accountId: String?,
        isImage: Boolean = false,
    ): String =
        buildString {
            if (isImage) {
                append("image")
                append(SEPARATOR)
            }
            append(providerId)
            append(SEPARATOR)
            append(modelId)
            append(SEPARATOR)
            append(accountId.orEmpty())
        }

    /**
     * Stable sort: favourited entries first, original order preserved inside
     * each group.
     */
    fun <T> orderByFavorite(
        items: List<T>,
        favorites: Set<String>,
        key: (T) -> String,
    ): List<T> = items.sortedBy { if (key(it) in favorites) 0 else 1 }
}
