package bartku.promptly.mobile.data.account

import bartku.promptly.mobile.core.domain.Account
import bartku.promptly.mobile.core.domain.AccountIdentity
import bartku.promptly.mobile.core.domain.AccountStatus
import bartku.promptly.mobile.core.domain.AuthMethod
import bartku.promptly.mobile.core.domain.ProviderCredentials
import bartku.promptly.mobile.core.domain.ProviderFailure
import bartku.promptly.mobile.core.domain.ProviderErrorMapper
import bartku.promptly.mobile.core.domain.ProviderRegistry
import bartku.promptly.mobile.core.domain.ProviderResult
import bartku.promptly.mobile.data.db.AccountDao
import bartku.promptly.mobile.data.db.AccountEntity
import bartku.promptly.mobile.data.security.SecretStore
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class AccountRepository(
    private val accountDao: AccountDao,
    private val secretStore: SecretStore,
    private val registry: ProviderRegistry,
    private val clock: () -> Long = System::currentTimeMillis,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
) {
    fun observeAccounts(): Flow<List<Account>> = accountDao.observeAll().map { accounts ->
        accounts.map { it.toDomain() }
    }

    suspend fun addAccount(
        providerId: String,
        label: String,
        authMethod: AuthMethod,
        credentials: ProviderCredentials,
    ): ProviderResult<Account> {
        val adapter = registry.find(providerId)
            ?: return ProviderResult.Failure(
                ProviderFailure.Unknown("Unknown provider"),
            )
        if (authMethod !in adapter.descriptor.authMethods) {
            return ProviderResult.Failure(ProviderFailure.UnsupportedAuthMethod)
        }
        if (credentials !is ProviderCredentials.ApiKey || credentials.key.isBlank()) {
            return ProviderResult.Failure(ProviderFailure.AuthInvalid)
        }

        when (val validation = adapter.validate(credentials)) {
            is ProviderResult.Failure -> return validation
            is ProviderResult.Success -> Unit
        }

        val accountId = idGenerator()
        val entity = AccountEntity(
            id = accountId,
            providerId = providerId,
            label = label.ifBlank { adapter.descriptor.displayName },
            authMethod = authMethod.name,
            status = AccountStatus.CONNECTED.name,
            createdAt = clock(),
            lastValidatedAt = clock(),
        )
        return try {
            secretStore.put(secretAlias(accountId), credentials.key.trim())
            accountDao.upsert(entity)
            ProviderResult.Success(entity.toDomain())
        } catch (error: Exception) {
            runCatching { secretStore.delete(secretAlias(accountId)) }
            ProviderResult.Failure(
                ProviderFailure.Unknown(ProviderErrorMapper.sanitize(error.message)),
            )
        }
    }

    suspend fun validateAccount(accountId: String): ProviderResult<Account> {
        val entity = accountDao.find(accountId)
            ?: return ProviderResult.Failure(ProviderFailure.Unknown("Unknown account"))
        val credentials = credentialsFor(accountId)
            ?: run {
                markStatus(entity, AccountStatus.INVALID)
                return ProviderResult.Failure(ProviderFailure.AuthInvalid)
            }
        val adapter = registry.find(entity.providerId)
            ?: return ProviderResult.Failure(ProviderFailure.Unknown("Unknown provider"))

        return when (val validation = adapter.validate(credentials)) {
            is ProviderResult.Success -> {
                val updated = entity.copy(
                    status = AccountStatus.CONNECTED.name,
                    lastValidatedAt = clock(),
                )
                accountDao.upsert(updated)
                ProviderResult.Success(updated.toDomain())
            }
            is ProviderResult.Failure -> {
                val status = when (validation.failure) {
                    ProviderFailure.AuthInvalid -> AccountStatus.INVALID
                    ProviderFailure.AuthExpired -> AccountStatus.EXPIRED
                    else -> AccountStatus.UNVERIFIED
                }
                markStatus(entity, status)
                validation
            }
        }
    }

    suspend fun disconnect(accountId: String) {
        secretStore.delete(secretAlias(accountId))
        accountDao.delete(accountId)
    }

    suspend fun credentialsFor(accountId: String): ProviderCredentials? {
        val entity = accountDao.find(accountId) ?: return null
        val authMethod = runCatching {
            AuthMethod.valueOf(entity.authMethod)
        }.getOrNull() ?: return null
        if (authMethod != AuthMethod.API_KEY) return null
        val secret = secretStore.get(secretAlias(accountId)) ?: return null
        return ProviderCredentials.ApiKey(secret)
    }

    private suspend fun markStatus(entity: AccountEntity, status: AccountStatus) {
        accountDao.upsert(
            entity.copy(
                status = status.name,
                lastValidatedAt = clock(),
            ),
        )
    }

    private fun secretAlias(accountId: String): String = "account:$accountId"

    private fun AccountEntity.toDomain(): Account {
        val providerName = registry.descriptor(providerId)?.displayName ?: providerId
        return Account(
            id = id,
            providerId = providerId,
            providerName = providerName,
            label = label,
            authMethod = runCatching { AuthMethod.valueOf(authMethod) }
                .getOrDefault(AuthMethod.API_KEY),
            status = runCatching { AccountStatus.valueOf(status) }
                .getOrDefault(AccountStatus.UNVERIFIED),
            createdAt = createdAt,
            lastValidatedAt = lastValidatedAt,
        )
    }
}
