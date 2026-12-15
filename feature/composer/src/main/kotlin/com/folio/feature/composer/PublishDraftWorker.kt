package com.folio.feature.composer

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.folio.core.network.NetworkResult
import com.folio.core.network.WeiboNetworkClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Background WorkManager worker that uploads images (up to 18) or video (chunked dispatch)
 * with progress notifications, publishes via an isolated account session, and cleans up
 * private draft media files immediately upon success.
 */
class PublishDraftWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val draftId = inputData.getLong(KEY_DRAFT_ID, -1L)
        if (draftId <= 0L) return@withContext Result.failure()

        val draftDao = ComposerRuntimeBridge.draftDao ?: return@withContext Result.failure()
        val accountRepository = ComposerRuntimeBridge.accountRepository ?: return@withContext Result.failure()
        val baseNetworkClient = ComposerRuntimeBridge.networkClient ?: return@withContext Result.failure()
        val connectivityMonitor = ComposerRuntimeBridge.connectivityMonitor

        val draft = draftDao.getById(draftId) ?: return@withContext Result.success()
        val composerType = draft.toComposerType()

        suspend fun failWith(message: String): Result {
            draftDao.updateStatus(draftId, DraftStatus.FAILED.name, message)
            PublishNotificationHelper.notifyFailure(applicationContext, draftId, message)
            ComposerEventBus.emit(ComposerGlobalEvent.PublishFailed(draftId, message))
            return Result.failure()
        }

        fun updateProgressNotification(
            title: String,
            contentText: String,
            progress: Int,
            max: Int,
            indeterminate: Boolean,
        ) {
            val notif = PublishNotificationHelper.buildProgressNotification(
                context = applicationContext,
                draftId = draftId,
                title = title,
                contentText = contentText,
                progress = progress,
                max = max,
                indeterminate = indeterminate,
            )
            PublishNotificationHelper.notifyProgress(
                context = applicationContext,
                draftId = draftId,
                title = title,
                contentText = contentText,
                progress = progress,
                max = max,
                indeterminate = indeterminate,
            )
            runCatching {
                setForegroundAsync(PublishNotificationHelper.buildForegroundInfo(applicationContext, draftId, notif))
            }
        }

        if (connectivityMonitor != null && !connectivityMonitor.isCurrentlyOnline()) {
            return@withContext failWith("当前无网络连接，请检查网络或关闭飞行模式后一键重试")
        }

        val credentials = accountRepository.loadCredentialsForAccount(draft.accountUid)
            ?: return@withContext failWith("发博账号（UID:${draft.accountUid}）凭据已失效或被移除，请重新登录后重试")

        draftDao.updateStatus(draftId, DraftStatus.UPLOADING.name, null)

        val initialNotif = PublishNotificationHelper.buildProgressNotification(
            context = applicationContext,
            draftId = draftId,
            title = "正在发送${composerType.label}",
            contentText = "准备发布内容...",
            progress = 0,
            max = 100,
            indeterminate = true,
        )
        runCatching {
            setForeground(PublishNotificationHelper.buildForegroundInfo(applicationContext, draftId, initialNotif))
        }.onFailure {
            PublishNotificationHelper.notifyProgress(
                context = applicationContext,
                draftId = draftId,
                title = "正在发送${composerType.label}",
                contentText = "准备发布内容...",
                progress = 0,
                max = 100,
                indeterminate = true,
            )
        }

        val mediaItems = ComposerLogic.parseMediaItems(draft.mediaUrisJson).toMutableList()
        val videoIndices = mediaItems.indices.filter { mediaItems[it].type == ComposerMediaType.VIDEO }
        val hasImages = mediaItems.any { it.type != ComposerMediaType.VIDEO }

        if (videoIndices.size > 1) {
            return@withContext failWith("单条微博暂支持上传 1 个视频，请保留 1 个视频后重试")
        }
        if (videoIndices.isNotEmpty() && hasImages) {
            return@withContext failWith("微博网页通道不支持图片与视频同时发布，请编辑草稿移除其中一类后重试")
        }
        if (videoIndices.isNotEmpty() && composerType != ComposerType.ORIGINAL) {
            return@withContext failWith("仅发原创微博支持上传视频，请移除视频或切换为图文")
        }

        val isolatedClient: WeiboNetworkClient = baseNetworkClient.newIsolatedClient(credentials)

        // 1. Upload video if present (with chunked progress + checkpoint)
        var uploadedVideoId: String? = null
        var videoCoverPid: String? = null
        var videoTitle = "视频"

        if (videoIndices.size == 1) {
            val vIdx = videoIndices.first()
            val vItem = mediaItems[vIdx]
            val videoFile = File(vItem.localPath)
            videoTitle = videoFile.nameWithoutExtension.ifBlank { "视频" }

            if (!vItem.uploadedMediaId.isNullOrBlank()) {
                uploadedVideoId = vItem.uploadedMediaId
            } else {
                updateProgressNotification(
                    title = "正在上传视频",
                    contentText = "正在初始化视频上传通道...",
                    progress = 0,
                    max = 100,
                    indeterminate = true,
                )
                val uploadRes = isolatedClient.uploadVideoFile(
                    file = videoFile,
                    fileName = videoFile.name.ifBlank { "video.mp4" },
                    onProgress = { uploadedChunks, totalChunks ->
                        updateProgressNotification(
                            title = "正在上传视频",
                            contentText = "正在上传视频分片 ($uploadedChunks/$totalChunks)",
                            progress = uploadedChunks,
                            max = totalChunks.coerceAtLeast(1),
                            indeterminate = false,
                        )
                    },
                    allowRiskRetry = false,
                    notifyOnExpired = false,
                )
                when (uploadRes) {
                    is NetworkResult.Success -> {
                        uploadedVideoId = uploadRes.data.mediaId
                        mediaItems[vIdx] = vItem.copy(uploadedMediaId = uploadedVideoId)
                        draftDao.upsert(
                            draft.copy(
                                mediaUrisJson = ComposerLogic.serializeMediaItems(mediaItems),
                                status = DraftStatus.UPLOADING.name,
                                updatedAt = System.currentTimeMillis(),
                            ),
                        )
                    }
                    is NetworkResult.Failure -> {
                        return@withContext failWith("视频上传失败：${uploadRes.error.message}")
                    }
                }
            }

            if (!vItem.uploadedPicId.isNullOrBlank()) {
                videoCoverPid = vItem.uploadedPicId
            } else {
                val coverPair = ComposerMediaStorage.extractVideoCoverBytes(vItem.localPath)
                if (coverPair != null) {
                    val coverRes = isolatedClient.uploadImageBytes(
                        bytes = coverPair.first,
                        fileName = "video_cover.jpg",
                        mimeType = coverPair.second,
                        allowRiskRetry = false,
                        notifyOnExpired = false,
                    )
                    if (coverRes is NetworkResult.Success && coverRes.data.isNotBlank()) {
                        videoCoverPid = coverRes.data
                        mediaItems[vIdx] = mediaItems[vIdx].copy(uploadedPicId = videoCoverPid)
                        draftDao.upsert(
                            draft.copy(
                                mediaUrisJson = ComposerLogic.serializeMediaItems(mediaItems),
                                status = DraftStatus.UPLOADING.name,
                                updatedAt = System.currentTimeMillis(),
                            ),
                        )
                    }
                }
            }
        }

        // 2. Upload image/GIF/LivePhoto items
        val imageIndices = mediaItems.indices.filter { mediaItems[it].type != ComposerMediaType.VIDEO }
        val totalImages = imageIndices.size

        for ((order, index) in imageIndices.withIndex()) {
            val item = mediaItems[index]
            if (!item.uploadedPicId.isNullOrBlank()) {
                continue
            }

            updateProgressNotification(
                title = "正在发送${composerType.label}",
                contentText = "正在上传图片 (${order + 1}/$totalImages)",
                progress = order,
                max = totalImages.coerceAtLeast(1),
                indeterminate = false,
            )

            val prepared = ComposerMediaStorage.prepareUploadImageBytes(item.localPath, item.mimeType)
                ?: return@withContext failWith("第 ${index + 1} 张媒体文件读取失败，可能已被清理")

            val (bytes, uploadMime) = prepared
            val ext = if (uploadMime == "image/gif") "gif" else "jpg"
            val uploadRes = isolatedClient.uploadImageBytes(
                bytes = bytes,
                fileName = "folio_${index + 1}.$ext",
                mimeType = uploadMime,
                allowRiskRetry = false,
                notifyOnExpired = false,
            )

            when (uploadRes) {
                is NetworkResult.Success -> {
                    mediaItems[index] = item.copy(uploadedPicId = uploadRes.data)
                    draftDao.upsert(
                        draft.copy(
                            mediaUrisJson = ComposerLogic.serializeMediaItems(mediaItems),
                            status = DraftStatus.UPLOADING.name,
                            updatedAt = System.currentTimeMillis(),
                        ),
                    )
                }
                is NetworkResult.Failure -> {
                    return@withContext failWith("第 ${index + 1} 张图片上传失败：${uploadRes.error.message}")
                }
            }
        }

        val finalContent = ComposerLogic.buildFinalContent(
            content = draft.content,
            tailText = draft.tailText,
            articleUrl = draft.articleUrl,
            composerType = composerType,
        )
        val picIds = imageIndices.mapNotNull { idx ->
            mediaItems[idx].uploadedPicId?.takeIf { id -> id.isNotBlank() }
        }

        if (finalContent.isBlank() && picIds.isEmpty() && uploadedVideoId.isNullOrBlank()) {
            return@withContext failWith("发送内容与媒体均为空")
        }

        PublishNotificationHelper.notifyProgress(
            context = applicationContext,
            draftId = draftId,
            title = "正在提交${composerType.label}",
            contentText = when {
                !uploadedVideoId.isNullOrBlank() -> "视频已上传完成，正在发布微博..."
                picIds.isNotEmpty() -> "已上传 ${picIds.size} 张图片，正在发布..."
                else -> "正在提交文字内容..."
            },
            progress = 1,
            max = 1,
            indeterminate = true,
        )

        val publishRes: NetworkResult<Any> = when {
            !uploadedVideoId.isNullOrBlank() -> isolatedClient.publishVideoStatus(
                content = finalContent,
                visible = draft.visibility,
                listId = draft.visibilityGroupId,
                mediaId = uploadedVideoId,
                title = videoTitle,
                coverPid = videoCoverPid,
                picIds = picIds,
                allowRiskRetry = false,
                notifyOnExpired = false,
            )
            composerType == ComposerType.ORIGINAL -> isolatedClient.publishStatus(
                content = finalContent,
                visible = draft.visibility,
                listId = draft.visibilityGroupId,
                picIds = picIds,
                allowRiskRetry = false,
                notifyOnExpired = false,
            )
            composerType == ComposerType.REPOST -> {
                val mid = draft.targetMid ?: return@withContext failWith("缺少要转发的微博 ID")
                isolatedClient.publishRepost(
                    mid = mid,
                    content = finalContent,
                    commentMode = draft.repostCommentMode,
                    picId = picIds.firstOrNull(),
                    allowRiskRetry = false,
                    notifyOnExpired = false,
                )
            }
            composerType == ComposerType.COMMENT -> {
                val mid = draft.targetMid ?: return@withContext failWith("缺少要评论的微博 ID")
                isolatedClient.publishComment(
                    mid = mid,
                    content = finalContent,
                    picId = picIds.firstOrNull(),
                    alsoRepost = draft.repostCommentMode > 0,
                    allowRiskRetry = false,
                    notifyOnExpired = false,
                )
            }
            else -> {
                val mid = draft.targetMid ?: return@withContext failWith("缺少目标微博 ID")
                val cid = draft.targetCommentId ?: return@withContext failWith("缺少要回复的评论 ID")
                isolatedClient.publishReply(
                    mid = mid,
                    commentId = cid,
                    content = finalContent,
                    picId = picIds.firstOrNull(),
                    alsoRepost = draft.repostCommentMode > 0,
                    allowRiskRetry = false,
                    notifyOnExpired = false,
                )
            }
        }

        return@withContext when (publishRes) {
            is NetworkResult.Success -> {
                draftDao.deleteById(draftId)
                ComposerMediaStorage.cleanupDraftFiles(mediaItems)
                val successTitle = "${composerType.label}成功"
                val snippet = finalContent.ifBlank {
                    if (!uploadedVideoId.isNullOrBlank()) "已发布视频微博" else "已发送 ${picIds.size} 张图片"
                }
                PublishNotificationHelper.notifySuccess(applicationContext, draftId, successTitle, snippet)
                ComposerEventBus.emit(
                    ComposerGlobalEvent.PublishSucceeded(
                        draftId = draftId,
                        composerType = composerType,
                        message = successTitle,
                    ),
                )
                Result.success()
            }
            is NetworkResult.Failure -> {
                failWith(publishRes.error.message)
            }
        }
    }

    companion object {
        const val KEY_DRAFT_ID = "draft_id"
    }
}
