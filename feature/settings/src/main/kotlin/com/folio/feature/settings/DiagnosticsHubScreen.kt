package com.folio.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.folio.core.ui.FolioDesign
import com.folio.core.ui.FolioGroupedCard
import com.folio.core.ui.FolioGroupedRow
import com.folio.core.ui.rememberFolioHaptics
import kotlinx.coroutines.launch

@Composable
fun DiagnosticsHubScreen(
    videoLogEventCount: Int,
    onBack: () -> Unit,
    onOpenM05Probe: () -> Unit,
    onShareVideoAudioLog: suspend () -> Result<Unit>,
    onCopyVideoAudioLog: suspend () -> Result<Int>,
) {
    val tokens = FolioDesign.tokens
    val haptics = rememberFolioHaptics()
    val scope = rememberCoroutineScope()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    var showExportDialog by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.canvas),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(54.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "返回",
                    tint = tokens.inkPrimary,
                )
            }
            Text(
                text = "诊断工具",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = tokens.inkPrimary,
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = navBarBottom + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "diag_entries") {
                FolioGroupedCard {
                    FolioGroupedRow(
                        title = "M0.5 协议探路接口",
                        subtitle = "探测新版微博接口结构与字段返回",
                        leadingIcon = Icons.Rounded.BugReport,
                        onClick = {
                            haptics.tick()
                            onOpenM05Probe()
                        },
                    )
                    FolioGroupedRow(
                        title = "导出视频播放诊断日志",
                        subtitle = if (videoLogEventCount > 0) {
                            "已记录 $videoLogEventCount 条播放事件 · 自动脱敏，含音频与进程日志"
                        } else {
                            "先播放一次无声视频再导出，可抓取音频焦点、解码器与进程日志"
                        },
                        leadingIcon = Icons.Rounded.GraphicEq,
                        showDivider = false,
                        onClick = {
                            if (!exporting) {
                                haptics.tick()
                                showExportDialog = true
                            }
                        },
                    )
                }
            }

            item(key = "diag_hint") {
                Text(
                    text = statusMessage ?: "诊断日志会自动隐藏 Cookie、登录态与签名参数，仅保留机型、音频环境与播放器事件，方便排查无声或异常问题。",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.inkSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }

    if (showExportDialog) {
        val accentTextColor = if (tokens.accent.luminance() > 0.52f) Color(0xFF08080A) else Color.White
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            containerColor = tokens.canvas,
            title = { Text("导出视频播放诊断日志", color = tokens.inkPrimary) },
            text = {
                Text(
                    text = buildString {
                        append("将生成包含机型信息、音量/输出设备、ExoPlayer 音轨与解码器事件及本进程相关日志的纯文本报告")
                        if (videoLogEventCount > 0) {
                            append("（当前已采集 $videoLogEventCount 条播放事件）")
                        }
                        append("。\n\nCookie、账号凭据与签名参数会自动脱敏。")
                    },
                    color = tokens.inkSecondary,
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.accent),
                    onClick = {
                        showExportDialog = false
                        exporting = true
                        scope.launch {
                            val res = onShareVideoAudioLog()
                            exporting = false
                            statusMessage = res.fold(
                                onSuccess = { "已打开系统分享，可将 .txt 日志文件发给开发者排查。" },
                                onFailure = { "导出失败：${it.message ?: "未知错误"}" },
                            )
                        }
                    },
                ) {
                    Text("分享日志文件 (.txt)", color = accentTextColor)
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            showExportDialog = false
                            exporting = true
                            scope.launch {
                                val res = onCopyVideoAudioLog()
                                exporting = false
                                statusMessage = res.fold(
                                    onSuccess = { count -> "已复制诊断日志（$count 字符）到剪贴板。" },
                                    onFailure = { "复制失败：${it.message ?: "未知错误"}" },
                                )
                            }
                        },
                    ) {
                        Text("复制文本")
                    }
                    TextButton(onClick = { showExportDialog = false }) {
                        Text("取消")
                    }
                }
            },
        )
    }
}
