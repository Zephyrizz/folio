package com.folio.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

enum class PageLoadState {
    LOADING,
    CONTENT,
    EMPTY,
    NO_NETWORK,
    SERVICE_ERROR,
}

/**
 * Unified 5-state container styled with the 4-tier gallery empty/error state spec.
 */
@Composable
fun FolioStateContainer(
    state: PageLoadState,
    errorMessage: String? = null,
    emptyMessage: String = "暂无内容",
    requiresLogin: Boolean = false,
    onRetry: () -> Unit,
    onLoginClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    when (state) {
        PageLoadState.CONTENT -> Box(modifier = modifier.fillMaxSize()) {
            content()
        }

        PageLoadState.LOADING -> {
            var showIndicator by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                delay(300L)
                showIndicator = true
            }
            Box(
                modifier = modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                if (showIndicator) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(26.dp),
                            strokeWidth = 2.5.dp,
                            color = FolioDesign.tokens.inkPrimary,
                        )
                        Text(
                            text = "正在加载…",
                            style = MaterialTheme.typography.bodySmall,
                            color = FolioDesign.tokens.inkSecondary,
                        )
                    }
                }
            }
        }

        PageLoadState.EMPTY -> StateMessageView(
            icon = Icons.Rounded.Inbox,
            title = emptyMessage,
            subtitle = if (requiresLogin) "登录后可浏览关注分组与个人动态" else "下拉刷新或点击下方重试",
            primaryLabel = if (requiresLogin && onLoginClick != null) "登录微博账号" else "重新加载",
            primaryAccent = requiresLogin && onLoginClick != null,
            onPrimaryClick = if (requiresLogin && onLoginClick != null) onLoginClick else onRetry,
            secondaryLabel = if (requiresLogin && onLoginClick != null) "重新加载" else null,
            onSecondaryClick = if (requiresLogin && onLoginClick != null) onRetry else null,
            modifier = modifier,
        )

        PageLoadState.NO_NETWORK -> StateMessageView(
            icon = Icons.Rounded.CloudOff,
            title = "网络连接不可用",
            subtitle = errorMessage ?: "当前处于离线或飞行模式，请检查网络设置后重试",
            primaryLabel = "重新加载",
            onPrimaryClick = onRetry,
            modifier = modifier,
        )

        PageLoadState.SERVICE_ERROR -> StateMessageView(
            icon = if (requiresLogin) Icons.Rounded.LockOpen else Icons.Rounded.ErrorOutline,
            title = if (requiresLogin) "需要登录授权" else "加载出错",
            subtitle = errorMessage ?: "服务端暂时不可用，请稍后重试",
            primaryLabel = if (requiresLogin && onLoginClick != null) "去登录" else "重新加载",
            primaryAccent = requiresLogin && onLoginClick != null,
            onPrimaryClick = if (requiresLogin && onLoginClick != null) onLoginClick else onRetry,
            secondaryLabel = if (requiresLogin && onLoginClick != null) "重试" else null,
            onSecondaryClick = if (requiresLogin && onLoginClick != null) onRetry else null,
            modifier = modifier,
        )
    }
}

@Composable
private fun StateMessageView(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    primaryLabel: String,
    onPrimaryClick: () -> Unit,
    primaryAccent: Boolean = false,
    secondaryLabel: String? = null,
    onSecondaryClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val tokens = FolioDesign.tokens
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = tokens.gutter, vertical = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(tokens.surface)
                    .border(0.75.dp, tokens.hairline, RoundedCornerShape(15.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tokens.inkSecondary,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = tokens.inkPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.inkSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 260.dp),
            )
            Spacer(modifier = Modifier.height(10.dp))
            FolioTactilePillButton(
                text = primaryLabel,
                onClick = onPrimaryClick,
                accent = primaryAccent,
                height = 38.dp,
            )
            if (secondaryLabel != null && onSecondaryClick != null) {
                TextButton(onClick = onSecondaryClick) {
                    Text(
                        text = secondaryLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.inkSecondary,
                    )
                }
            }
        }
    }
}
