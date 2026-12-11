package bartku.promptly.mobile.data.security

class FakeSecretStore : SecretStore {
    val values = mutableMapOf<String, String>()

    override suspend fun put(alias: String, secret: String) {
        values[alias] = secret
    }

    override suspend fun get(alias: String): String? = values[alias]

    override suspend fun delete(alias: String) {
        values.remove(alias)
    }

    override suspend fun clearAll() {
        values.clear()
    }
}
