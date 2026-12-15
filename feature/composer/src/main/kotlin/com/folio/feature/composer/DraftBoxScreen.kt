package com.folio.feature.composer

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CancelScheduleSend
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Drafts
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.folio.core.database.AccountEntity
import com.folio.core.database.DraftDao
import com.folio.core.database.DraftEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DraftBoxScreen(
    draftsFlow: Flow<List<DraftEntity>>,
    accounts: List<AccountEntity>,
    draftDao: DraftDao,
    onEditDraft: (DraftEntity) -> Unit,
    onCreateNew: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val drafts by draftsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    var reschedulingDraft by remember { mutableStateOf<DraftEntity?>(null) }
    var confirmClearAll by remember { mutableStateOf(false) }

    val accountNames = remember(accounts) {
        accounts.associate { it.uid to it.screenName }
    }
    val timeFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }

    fun sendOrRetryNow(draft: DraftEntity) {
        scope.launch {
            val uuid = ComposerWorkScheduler.enqueueNow(context.applicationContext, draft.id)
            draftDao.updateSchedule(
                id = draft.id,
                scheduledAt = null,
                status = DraftStatus.UPLOADING.name,
                workId = uuid.toString(),
            )
            snackbarHostState.showSnackbar("已提交后台发送")
        }
    }

    fun cancelSchedule(draft: DraftEntity) {
        scope.launch {
            ComposerWorkScheduler.cancelDraftWork(context.applicationContext, draft.id)
            draftDao.updateSchedule(
                id = draft.id,
                scheduledAt = null,
                status = DraftStatus.DRAFT.name,
                workId = null,
            )
            snackbarHostState.showSnackbar("已取消定时，转为普通草稿")
        }
    }

    fun deleteDraft(draft: DraftEntity) {
        scope.launch {
            ComposerWorkScheduler.cancelDraftWork(context.applicationContext, draft.id)
            val media = ComposerLogic.parseMediaItems(draft.mediaUrisJson)
            draftDao.deleteById(draft.id)
            ComposerMediaStorage.cleanupDraftFiles(media)
            snackbarHostState.showSnackbar("已删除草稿")
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                },
                title = { Text("草稿箱与定时任务 (${drafts.size})") },
                actions = {
                    if (drafts.isNotEmpty()) {
                        IconButton(onClick = { confirmClearAll = true }) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = "清空全部草稿")
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onCreateNew,
                modifier = Modifier.navigationBarsPadding(),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "新建微博")
            }
        },
    ) { innerPadding ->
        if (drafts.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(24.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Drafts,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(48.dp),
                    )
                    Text("草稿箱为空", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "未发送的微博、定时微博与失败任务都会安全保存在这里",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(onClick = onCreateNew) {
                        Text("写一条微博")
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(drafts, key = { it.id }) { draft ->
                    val status = draft.toDraftStatus()
                    val composerType = draft.toComposerType()
                    val mediaItems = remember(draft.mediaUrisJson) {
                        ComposerLogic.parseMediaItems(draft.mediaUrisJson)
                    }
                    val accountLabel = accountNames[draft.accountUid] ?: "UID:${draft.accountUid}"

                    ElevatedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onEditDraft(draft) },
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    DraftStatusBadge(status = status)
                                    Text(
                                        text = "${composerType.label} · $accountLabel",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(
                                    onClick = { deleteDraft(draft) },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "删除草稿",
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }

                            Text(
                                text = draft.content.ifBlank {
                                    if (mediaItems.isNotEmpty()) "[纯图片/媒体微博 · ${mediaItems.size} 项]" else "[空草稿]"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )

                            val metaParts = buildList {
                                if (mediaItems.isNotEmpty()) add("媒体 ${mediaItems.size} 项")
                                if (draft.tailText.isNotBlank()) add("尾巴: ${draft.tailText}")
                                draft.scheduledAt?.let { add("定时: ${timeFmt.format(Date(it))}") }
                                add("更新于 ${timeFmt.format(Date(draft.updatedAt))}")
                            }
                            Text(
                                text = metaParts.joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            if (status == DraftStatus.FAILED && !draft.errorMessage.isNullOrBlank()) {
                                Text(
                                    text = "失败原因：${draft.errorMessage}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                when (status) {
                                    DraftStatus.FAILED -> {
                                        Button(
                                            onClick = { sendOrRetryNow(draft) },
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("一键重试")
                                        }
                                        OutlinedButton(
                                            onClick = { onEditDraft(draft) },
                                        ) {
                                            Text("编辑")
                                        }
                                    }
                                    DraftStatus.SCHEDULED -> {
                                        OutlinedButton(
                                            onClick = { reschedulingDraft = draft },
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("改期")
                                        }
                                        OutlinedButton(
                                            onClick = { cancelSchedule(draft) },
                                        ) {
                                            Icon(Icons.Rounded.CancelScheduleSend, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("取消")
                                        }
                                        Button(onClick = { sendOrRetryNow(draft) }) {
                                            Text("立即发")
                                        }
                                    }
                                    DraftStatus.DRAFT -> {
                                        OutlinedButton(
                                            onClick = { onEditDraft(draft) },
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text("继续编辑")
                                        }
                                        Button(onClick = { sendOrRetryNow(draft) }) {
                                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("发送")
                                        }
                                    }
                                    DraftStatus.UPLOADING -> {
                                        OutlinedButton(
                                            onClick = { sendOrRetryNow(draft) },
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text("重新触发上传")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    reschedulingDraft?.let { target ->
        ScheduleTimeDialog(
            currentScheduledAt = target.scheduledAt,
            onConfirm = { newTime ->
                reschedulingDraft = null
                scope.launch {
                    val uuid = ComposerWorkScheduler.enqueueScheduled(context.applicationContext, target.id, newTime)
                    draftDao.updateSchedule(target.id, newTime, DraftStatus.SCHEDULED.name, uuid.toString())
                    snackbarHostState.showSnackbar("已更新定时时间：${timeFmt.format(Date(newTime))}")
                }
            },
            onClearSchedule = {
                reschedulingDraft = null
                cancelSchedule(target)
            },
            onDismiss = { reschedulingDraft = null },
        )
    }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            title = { Text("清空全部草稿？") },
            text = { Text("这将取消所有待发定时任务并删除全部本地草稿及临时图片。") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmClearAll = false
                        scope.launch {
                            drafts.forEach { d ->
                                ComposerWorkScheduler.cancelDraftWork(context.applicationContext, d.id)
                                ComposerMediaStorage.cleanupDraftFiles(ComposerLogic.parseMediaItems(d.mediaUrisJson))
                            }
                            draftDao.clearAll()
                            snackbarHostState.showSnackbar("已清空草稿箱")
                        }
                    },
                ) {
                    Text("确认清空")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearAll = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun DraftStatusBadge(status: DraftStatus) {
    val (label, container, content) = when (status) {
        DraftStatus.DRAFT -> Triple(
            "草稿",
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
        )
        DraftStatus.SCHEDULED -> Triple(
            "定时发送中",
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
        )
        DraftStatus.UPLOADING -> Triple(
            "后台发送中",
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
        )
        DraftStatus.FAILED -> Triple(
            "发送失败",
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
        )
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = container,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = content,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}
