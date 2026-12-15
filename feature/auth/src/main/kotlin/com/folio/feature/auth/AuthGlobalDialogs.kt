package com.folio.feature.auth

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.folio.core.network.RiskChallengeOutcome
import com.folio.core.network.RiskControlCoordinator
import com.folio.core.network.SessionExpiredCoordinator
import kotlinx.coroutines.launch

/**
 * Global deduplicated dialogs for `ok=-100` session expiry and coroutine-suspended risk challenges.
 */
@Composable
fun AuthGlobalDialogs(
    riskCoordinator: RiskControlCoordinator,
    sessionExpiredCoordinator: SessionExpiredCoordinator,
    accountRepository: AccountRepository,
    onRequestReLogin: () -> Unit,
) {
    val expiredEvent by sessionExpiredCoordinator.expiredEvent.collectAsStateWithLifecycle()
    val pendingChallenge by riskCoordinator.pendingChallenge.collectAsStateWithLifecycle()
    var showChallengeWeb by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    expiredEvent?.let { event ->
        AlertDialog(
            onDismissRequest = sessionExpiredCoordinator::dismiss,
            title = { Text("登录态已失效") },
            text = {
                Text(
                    buildString {
                        append(event.message)
                        event.uid?.takeIf { it.isNotBlank() }?.let {
                            append("\n账号 UID：$it")
                        }
                    },
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        sessionExpiredCoordinator.dismiss()
                        onRequestReLogin()
                    },
                ) {
                    Text("重新登录")
                }
            },
            dismissButton = {
                TextButton(onClick = sessionExpiredCoordinator::dismiss) {
                    Text("稍后再说")
                }
            },
        )
    }

    val challenge = pendingChallenge
    if (challenge != null && !showChallengeWeb) {
        AlertDialog(
            onDismissRequest = {
                riskCoordinator.resolve(RiskChallengeOutcome.CANCELLED)
            },
            title = { Text("需要安全验证") },
            text = {
                Text("${challenge.message}（错误码 ${challenge.code}）。后台请求已零功耗挂起，完成验证后将自动继续。")
            },
            confirmButton = {
                Button(onClick = { showChallengeWeb = true }) {
                    Text("前往验证")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { riskCoordinator.resolve(RiskChallengeOutcome.CANCELLED) },
                ) {
                    Text("取消")
                }
            },
        )
    }

    if (challenge != null && showChallengeWeb) {
        WeiboWebLoginScreen(
            mode = WebLoginMode.RISK_CHALLENGE,
            initialUrl = challenge.challengeUrl,
            onSubmitCookies = { mCookie, comCookie ->
                scope.launch {
                    accountRepository.refreshRiskCookies(mCookie, comCookie)
                    showChallengeWeb = false
                    riskCoordinator.resolve(RiskChallengeOutcome.RESOLVED)
                }
            },
            onClose = {
                showChallengeWeb = false
                riskCoordinator.resolve(RiskChallengeOutcome.CANCELLED)
            },
        )
    }
}
