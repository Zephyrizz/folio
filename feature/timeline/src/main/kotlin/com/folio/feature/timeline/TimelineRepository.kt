package com.folio.feature.timeline

import com.folio.core.database.TimelineGroupDao
import com.folio.core.database.TimelineGroupEntity
import com.folio.core.network.HotSearchItem
import com.folio.core.network.MessageCategory
import com.folio.core.network.MessageNoticePage
import com.folio.core.network.NetworkResult
import com.folio.core.network.TimelineGroup
import com.folio.core.network.TimelineGroupType
import com.folio.core.network.TimelinePageResult
import com.folio.core.network.UnreadCountSummary
import com.folio.core.network.UserRelationPage
import com.folio.core.network.WeiboNetworkClient
import com.folio.core.network.WeiboStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class TimelineRepository(
    private val networkClient: WeiboNetworkClient,
    private val timelineGroupDao: TimelineGroupDao,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun loadCachedGroups(accountUid: String): List<TimelineGroup> = withContext(Dispatchers.IO) {
        val rows = timelineGroupDao.getForAccount(accountUid)
        if (rows.isEmpty()) {
            listOf(TimelineGroup.DEFAULT_ALL, TimelineGroup.DEFAULT_UNREAD)
        } else {
            rows.map { it.toDomain() }
                .filterNot { it.title.contains("订阅") }
        }
    }

    suspend fun loadCachedStatuses(accountUid: String, gid: String): List<WeiboStatus> =
        withContext(Dispatchers.IO) {
            val row = timelineGroupDao.getGroup(accountUid, gid) ?: return@withContext emptyList()
            if (row.cachedStatusesJson.isBlank()) return@withContext emptyList()
            runCatching {
                json.decodeFromString<List<WeiboStatus>>(row.cachedStatusesJson)
            }.getOrDefault(emptyList())
        }

    suspend fun refreshGroups(accountUid: String): NetworkResult<List<TimelineGroup>> =
        withContext(Dispatchers.IO) {
            when (val res = networkClient.fetchGroups()) {
                is NetworkResult.Success -> {
                    val existing = timelineGroupDao.getForAccount(accountUid)
                    val mergedEntities = TimelineGroupOrderLogic.mergeRemoteWithLocal(
                        remote = res.data,
                        local = existing,
                        accountUid = accountUid,
                    )
                    timelineGroupDao.syncForAccount(accountUid, mergedEntities)
                    NetworkResult.Success(mergedEntities.map { it.toDomain() }, res.rawJson)
                }
                is NetworkResult.Failure -> res
            }
        }

    suspend fun saveGroupOrderAndVisibility(
        accountUid: String,
        groups: List<TimelineGroup>,
    ) = withContext(Dispatchers.IO) {
        val existingByGid = timelineGroupDao.getForAccount(accountUid).associateBy { it.gid }
        val updated = groups.mapIndexed { idx, group ->
            val old = existingByGid[group.gid]
            val safeHidden = if (group.type == TimelineGroupType.ALL_FRIENDS) false else group.isHidden
            TimelineGroupEntity(
                accountUid = accountUid,
                gid = group.gid,
                title = group.title,
                groupType = group.type.name,
                sortOrder = idx,
                isHidden = safeHidden,
                isSystem = group.isSystem || group.type != TimelineGroupType.CUSTOM,
                cachedStatusesJson = old?.cachedStatusesJson.orEmpty(),
                cachedAt = old?.cachedAt ?: 0L,
            )
        }
        timelineGroupDao.upsertAll(updated)
    }

    suspend fun createFollowGroup(
        accountUid: String,
        name: String,
    ): NetworkResult<List<TimelineGroup>> = withContext(Dispatchers.IO) {
        when (val createRes = networkClient.createFollowGroup(name)) {
            is NetworkResult.Success -> {
                val refreshed = refreshGroups(accountUid)
                if (refreshed is NetworkResult.Success) {
                    val created = createRes.data
                    if (created != null && refreshed.data.none { it.gid == created.gid }) {
                        val existing = timelineGroupDao.getForAccount(accountUid)
                        val nextOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
                        timelineGroupDao.upsertAll(
                            listOf(
                                TimelineGroupEntity(
                                    accountUid = accountUid,
                                    gid = created.gid,
                                    title = created.title,
                                    groupType = created.type.name,
                                    sortOrder = nextOrder,
                                    isHidden = false,
                                    isSystem = false,
                                ),
                            ),
                        )
                    }
                    NetworkResult.Success(loadCachedGroups(accountUid))
                } else {
                    val created = createRes.data
                    if (created != null) {
                        val existing = timelineGroupDao.getForAccount(accountUid)
                        val nextOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
                        timelineGroupDao.upsertAll(
                            listOf(
                                TimelineGroupEntity(
                                    accountUid = accountUid,
                                    gid = created.gid,
                                    title = created.title,
                                    groupType = created.type.name,
                                    sortOrder = nextOrder,
                                    isHidden = false,
                                    isSystem = false,
                                ),
                            ),
                        )
                    }
                    NetworkResult.Success(loadCachedGroups(accountUid))
                }
            }
            is NetworkResult.Failure -> createRes
        }
    }

    suspend fun renameFollowGroup(
        accountUid: String,
        gid: String,
        newName: String,
    ): NetworkResult<List<TimelineGroup>> = withContext(Dispatchers.IO) {
        when (val res = networkClient.renameFollowGroup(gid, newName)) {
            is NetworkResult.Success -> {
                timelineGroupDao.updateTitle(accountUid, gid, newName.trim())
                NetworkResult.Success(loadCachedGroups(accountUid))
            }
            is NetworkResult.Failure -> res
        }
    }

    suspend fun deleteFollowGroup(
        accountUid: String,
        gid: String,
    ): NetworkResult<List<TimelineGroup>> = withContext(Dispatchers.IO) {
        when (val res = networkClient.deleteFollowGroup(gid)) {
            is NetworkResult.Success -> {
                timelineGroupDao.deleteGroup(accountUid, gid)
                NetworkResult.Success(loadCachedGroups(accountUid))
            }
            is NetworkResult.Failure -> res
        }
    }

    suspend fun fetchGroupMembers(
        gid: String,
        accountUid: String,
        page: Int = 1,
    ): NetworkResult<UserRelationPage> = networkClient.fetchGroupMembers(
        gid = gid,
        accountUid = accountUid,
        page = page,
    )

    suspend fun fetchMyFollowingPage(
        accountUid: String,
        page: Int = 1,
    ): NetworkResult<UserRelationPage> = networkClient.fetchUserRelations(
        uid = accountUid,
        followers = false,
        page = page,
    )

    suspend fun addMembersToGroup(gid: String, uids: List<String>): NetworkResult<Unit> =
        networkClient.addMembersToGroup(gid = gid, uids = uids)

    suspend fun removeMemberFromGroup(gid: String, uid: String): NetworkResult<Unit> =
        networkClient.removeMemberFromGroup(gid = gid, uid = uid)

    private fun TimelineGroupEntity.toDomain(): TimelineGroup {
        val type = runCatching { TimelineGroupType.valueOf(groupType) }
            .getOrDefault(TimelineGroupType.CUSTOM)
        return TimelineGroup(
            gid = gid,
            title = title,
            type = type,
            isHidden = if (type == TimelineGroupType.ALL_FRIENDS) false else isHidden,
            isSystem = isSystem || type != TimelineGroupType.CUSTOM,
            sortOrder = sortOrder,
        )
    }

    suspend fun fetchTimelinePage(
        accountUid: String?,
        group: TimelineGroup,
        maxId: String? = null,
    ): NetworkResult<TimelinePageResult> = withContext(Dispatchers.IO) {
        val result = networkClient.fetchFriendsTimeline(
            group = group,
            maxId = maxId,
            currentAccountUid = accountUid,
        )
        if (result is NetworkResult.Success && maxId == null && !accountUid.isNullOrBlank()) {
            val encoded = runCatching { json.encodeToString(result.data.statuses.take(40)) }.getOrNull()
            if (!encoded.isNullOrBlank()) {
                val existing = timelineGroupDao.getGroup(accountUid, group.gid)
                if (existing != null) {
                    timelineGroupDao.updateCache(
                        accountUid = accountUid,
                        gid = group.gid,
                        statusesJson = encoded,
                        cachedAt = System.currentTimeMillis(),
                    )
                } else {
                    timelineGroupDao.upsertAll(
                        listOf(
                            TimelineGroupEntity(
                                accountUid = accountUid,
                                gid = group.gid,
                                title = group.title,
                                groupType = group.type.name,
                                sortOrder = 0,
                                cachedStatusesJson = encoded,
                                cachedAt = System.currentTimeMillis(),
                            ),
                        ),
                    )
                }
            }
        }
        result
    }

    suspend fun fetchHotTimeline(maxId: String? = null): NetworkResult<TimelinePageResult> =
        networkClient.fetchHotTimeline(maxId = maxId)

    suspend fun fetchHotSearch(): NetworkResult<List<HotSearchItem>> =
        networkClient.fetchHotSearch()

    suspend fun fetchMessages(category: MessageCategory, page: Int = 1): NetworkResult<TimelinePageResult> =
        networkClient.fetchMessageStatuses(category = category, page = page)

    suspend fun fetchMessageNotices(
        category: MessageCategory,
        page: Int = 1,
        maxId: String? = null,
    ): NetworkResult<MessageNoticePage> =
        networkClient.fetchMessageNotices(category = category, page = page, maxId = maxId)

    suspend fun fetchUnreadCounts(): NetworkResult<UnreadCountSummary> =
        networkClient.fetchUnreadCounts()

    suspend fun clearMessageRemindCount(type: String): NetworkResult<Unit> =
        networkClient.clearMessageRemindCount(type)

    suspend fun searchStatuses(keyword: String, page: Int = 1): NetworkResult<TimelinePageResult> =
        networkClient.searchStatuses(keyword = keyword, page = page)

    suspend fun toggleLike(mid: String, targetLiked: Boolean): NetworkResult<Boolean> =
        networkClient.toggleLike(mid = mid, targetLiked = targetLiked)

    suspend fun toggleFavorite(mid: String, targetFavorited: Boolean): NetworkResult<Boolean> =
        networkClient.toggleFavorite(mid = mid, targetFavorited = targetFavorited)
}
