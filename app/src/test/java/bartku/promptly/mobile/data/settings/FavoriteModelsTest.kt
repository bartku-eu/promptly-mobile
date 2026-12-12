package bartku.promptly.mobile.data.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class FavoriteModelsTest {

    @Test
    fun keyIncludesProviderModelAndAccount() {
        val work = FavoriteModels.key("openai", "gpt-test", "account-work")
        val personal = FavoriteModels.key("openai", "gpt-test", "account-personal")
        val noAccount = FavoriteModels.key("openai", "gpt-test", null)

        assertNotEquals(work, personal)
        assertNotEquals(work, noAccount)
        assertNotEquals(personal, noAccount)
    }

    @Test
    fun chatAndImageRowsHaveDifferentKeys() {
        val chat = FavoriteModels.key("gemini", "gemini-nano-banana-3", "account")
        val image = FavoriteModels.key("gemini", "gemini-nano-banana-3", "account", isImage = true)
        assertNotEquals(chat, image)
    }

    @Test
    fun keyIsStable() {
        assertEquals(
            FavoriteModels.key("provider", "model", "account"),
            FavoriteModels.key("provider", "model", "account"),
        )
    }

    @Test
    fun favoritesAreFirstAndOriginalOrderIsStable() {
        val items = listOf("a", "b", "c", "d")
        val ordered = FavoriteModels.orderByFavorite(
            items = items,
            favorites = setOf("c", "a"),
            key = { it },
        )

        assertEquals(listOf("a", "c", "b", "d"), ordered)
    }

    @Test
    fun noFavoritesKeepsOrder() {
        val items = listOf("a", "b", "c")
        assertEquals(
            items,
            FavoriteModels.orderByFavorite(items, emptySet(), key = { it }),
        )
    }

    @Test
    fun unknownFavoriteKeysDoNotChangeOrder() {
        val items = listOf("a", "b", "c")
        assertEquals(
            items,
            FavoriteModels.orderByFavorite(items, setOf("missing"), key = { it }),
        )
    }
}
