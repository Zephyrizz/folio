package com.folio.core.network

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class RiskChallengeOutcome {
    RESOLVED,
    CANCELLED,
}

data class RiskChallengeRequest(
    val id: Long,
    val code: String,
    val message: String,
    val challengeUrl: String,
)

/**
 * Suspends coroutines on Weibo risk/captcha challenges (`-1005`/`20031`/`20062`/`50113038189`/visitor)
 * with zero CPU spin and deduplicates concurrent requests onto a single active [CompletableDeferred].
 */
class RiskControlCoordinator {
    private val lock = Any()
    private var nextId = 1L
    private var activeDeferred: CompletableDeferred<RiskChallengeOutcome>? = null

    private val _pendingChallenge = MutableStateFlow<RiskChallengeRequest?>(null)
    val pendingChallenge: StateFlow<RiskChallengeRequest?> = _pendingChallenge.asStateFlow()

    suspend fun awaitResolution(
        code: String,
        message: String,
        challengeUrl: String = DEFAULT_RISK_CHALLENGE_URL,
    ): RiskChallengeOutcome {
        val deferred = synchronized(lock) {
            val existing = activeDeferred
            if (existing != null && !existing.isCompleted) {
                existing
            } else {
                val created = CompletableDeferred<RiskChallengeOutcome>()
                activeDeferred = created
                _pendingChallenge.value = RiskChallengeRequest(
                    id = nextId++,
                    code = code,
                    message = message,
                    challengeUrl = challengeUrl,
                )
                created
            }
        }
        return deferred.await()
    }

    fun resolve(outcome: RiskChallengeOutcome) {
        val toComplete = synchronized(lock) {
            val d = activeDeferred
            activeDeferred = null
            _pendingChallenge.value = null
            d
        }
        toComplete?.complete(outcome)
    }

    companion object {
        const val DEFAULT_RISK_CHALLENGE_URL = "https://m.weibo.cn/"
    }
}

data class SessionExpiredEvent(
    val id: Long,
    val uid: String?,
    val message: String,
)

/**
 * Deduplicates concurrent `ok=-100` / expired-token notifications so only one re-login dialog is shown.
 */
class SessionExpiredCoordinator {
    private val lock = Any()
    private var nextId = 1L

    private val _expiredEvent = MutableStateFlow<SessionExpiredEvent?>(null)
    val expiredEvent: StateFlow<SessionExpiredEvent?> = _expiredEvent.asStateFlow()

    fun notifyExpired(uid: String?, message: String) {
        synchronized(lock) {
            if (_expiredEvent.value == null) {
                _expiredEvent.value = SessionExpiredEvent(
                    id = nextId++,
                    uid = uid,
                    message = message,
                )
            }
        }
    }

    fun dismiss() {
        synchronized(lock) {
            _expiredEvent.value = null
        }
    }
}
