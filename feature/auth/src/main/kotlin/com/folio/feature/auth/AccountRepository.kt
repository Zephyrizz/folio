package com.folio.feature.auth

import com.folio.core.database.AccountDao
import com.folio.core.database.AccountEntity
import com.folio.core.database.CredentialCipher
import com.folio.core.database.TimelineGroupDao
import com.folio.core.network.NetworkResult
import com.folio.core.network.StoredAccountCredentials
import com.folio.core.network.WeiboNetworkClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

sealed class AuthSaveResult {
    data class Success(val account: AccountEntity) : AuthSaveResult()
    data class Failure(val message: String) : AuthSaveResult()
}

/**
 * Coordinates hardware-encrypted multi-account persistence (Room + Keystore/Tink)
 * with the live [WeiboNetworkClient.sessionStore].
 */
class AccountRepository(
    private val accountDao: AccountDao,
    private val timelineGroupDao: TimelineGroupDao,
    private val cipher: CredentialCipher,
    private val networkClient: WeiboNetworkClient,
) {
    private val json = Json { ignoreUnknownKeys = true }

    val accounts: Flow<List<AccountEntity>> = accountDao.observeAll()
    val activeAccount: Flow<AccountEntity?> = accountDao.observeActive()

    suspend fun restoreActiveSessionOnStartup(): AccountEntity? = withContext(Dispatchers.IO) {
        val active = accountDao.getActive() ?: accountDao.getAll().firstOrNull()?.also {
            accountDao.setActiveAccount(it.uid)
        } ?: return@withContext null

        runCatching {
            val decrypted = cipher.decrypt(active.encryptedCredentials)
            val credentials = json.decodeFromString<StoredAccountCredentials>(decrypted)
            networkClient.sessionStore.restoreCredentials(credentials)
            active
        }.onFailure {
            networkClient.sessionStore.clear()
        }.getOrNull()
    }

    suspend fun saveLoggedInAccount(
        mWeiboCookie: String?,
        weiboComCookie: String?,
    ): AuthSaveResult = withContext(Dispatchers.IO) {
        val store = networkClient.sessionStore
        store.clear()
        store.importCookieHeader("https://m.weibo.cn", mWeiboCookie)
        store.importCookieHeader("https://weibo.com", weiboComCookie)

        if (!store.hasAnySubCookie()) {
            return@withContext AuthSaveResult.Failure("未检测到有效登录 Cookie（请先在网页内完成登录）")
        }

        val configResult = networkClient.fetchSessionConfig()
        val snap = when (configResult) {
            is NetworkResult.Success -> configResult.data
            is NetworkResult.Failure -> {
                return@withContext AuthSaveResult.Failure("登录态校验失败：${configResult.error.message}")
            }
        }

        val uid = snap.uid?.takeIf { it.isNotBlank() }
        if (!snap.loggedIn || uid == null) {
            return@withContext AuthSaveResult.Failure("微博尚未返回登录用户 UID，请确认已登录后再试")
        }

        val profileResult = networkClient.fetchUserProfile(uid)
        val profile = (profileResult as? NetworkResult.Success)?.data
        val credentials = store.exportCredentials()
            ?: return@withContext AuthSaveResult.Failure("凭据提取失败，请重新点击完成登录")

        val encrypted = runCatching {
            cipher.encrypt(json.encodeToString(credentials))
        }.getOrElse { e ->
            return@withContext AuthSaveResult.Failure("硬件加密存盘失败：${e.message}")
        }

        val entity = AccountEntity(
            uid = uid,
            screenName = profile?.screenName ?: "微博用户 $uid",
            avatarUrl = profile?.avatarUrl.orEmpty(),
            description = profile?.description.orEmpty(),
            encryptedCredentials = encrypted,
            isActive = true,
            updatedAt = System.currentTimeMillis(),
        )
        accountDao.clearAllActive()
        accountDao.upsert(entity)
        networkClient.sessionExpiredCoordinator.dismiss()
        AuthSaveResult.Success(entity)
    }

    suspend fun refreshRiskCookies(
        mWeiboCookie: String?,
        weiboComCookie: String?,
    ) = withContext(Dispatchers.IO) {
        val store = networkClient.sessionStore
        store.importCookieHeader("https://m.weibo.cn", mWeiboCookie)
        store.importCookieHeader("https://weibo.com", weiboComCookie)
        val active = accountDao.getActive() ?: return@withContext
        val credentials = store.exportCredentials() ?: return@withContext
        runCatching {
            val encrypted = cipher.encrypt(json.encodeToString(credentials))
            accountDao.upsert(
                active.copy(
                    encryptedCredentials = encrypted,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    suspend fun switchAccount(uid: String): Result<AccountEntity> = withContext(Dispatchers.IO) {
        val target = accountDao.getByUid(uid)
            ?: return@withContext Result.failure(IllegalStateException("账号 $uid 不存在"))

        return@withContext runCatching {
            val decrypted = cipher.decrypt(target.encryptedCredentials)
            val credentials = json.decodeFromString<StoredAccountCredentials>(decrypted)
            accountDao.setActiveAccount(uid)
            networkClient.sessionStore.restoreCredentials(credentials)
            networkClient.sessionExpiredCoordinator.dismiss()
            target.copy(isActive = true)
        }
    }

    suspend fun loadCredentialsForAccount(uid: String?): StoredAccountCredentials? = withContext(Dispatchers.IO) {
        val target = if (!uid.isNullOrBlank()) {
            accountDao.getByUid(uid)
        } else {
            accountDao.getActive() ?: accountDao.getAll().firstOrNull()
        } ?: return@withContext null

        runCatching {
            val decrypted = cipher.decrypt(target.encryptedCredentials)
            json.decodeFromString<StoredAccountCredentials>(decrypted)
        }.getOrNull()
    }

    suspend fun removeAccount(uid: String) = withContext(Dispatchers.IO) {
        val wasActive = accountDao.getActive()?.uid == uid
        accountDao.deleteByUid(uid)
        timelineGroupDao.deleteForAccount(uid)
        if (wasActive) {
            val next = accountDao.getAll().firstOrNull()
            if (next != null) {
                switchAccount(next.uid)
            } else {
                networkClient.sessionStore.clear()
            }
        }
    }
}
