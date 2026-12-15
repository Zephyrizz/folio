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
            rows.map { row ->
                val type = runCatching { TimelineGroupType.valueOf(row.groupType) }
                    .getOrDefault(TimelineGroupType.CUSTOM)
                TimelineGroup(gid = row.gid, title = row.title, type = type)
            }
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
            val res = networkClient.fetchGroups()
            if (res is NetworkResult.Success) {
                val existing = timelineGroupDao.getForAccount(accountUid).associateBy { it.gid }
                val entities = res.data.mapIndexed { idx, group ->
                    val old = existing[group.gid]
                    TimelineGroupEntity(
                        accountUid = accountUid,
                        gid = group.gid,
                        title = group.title,
                        groupType = group.type.name,
                        sortOrder = idx,
                        cachedStatusesJson = old?.cachedStatusesJson.orEmpty(),
                        cachedAt = old?.cachedAt ?: 0L,
                    )
                }
                timelineGroupDao.upsertAll(entities)
            }
            res
        }

    suspend fun fetchTimelinePage(
        accountUid: String?,
        group: TimelineGroup,
        maxId: String? = null,
    ): NetworkResult<TimelinePageResult> = withContext(Dispatchers.IO) {
        val result = networkClient.fetchFriendsTimeline(group = group, maxId = maxId)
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

    suspend fun fetchMessageNotices(category: MessageCategory, page: Int = 1): NetworkResult<MessageNoticePage> =
        networkClient.fetchMessageNotices(category = category, page = page)

    suspend fun fetchUnreadCounts(): NetworkResult<UnreadCountSummary> =
        networkClient.fetchUnreadCounts()

    suspend fun searchStatuses(keyword: String, page: Int = 1): NetworkResult<TimelinePageResult> =
        networkClient.searchStatuses(keyword = keyword, page = page)

    suspend fun toggleLike(mid: String, targetLiked: Boolean): NetworkResult<Boolean> =
        networkClient.toggleLike(mid = mid, targetLiked = targetLiked)

    suspend fun toggleFavorite(mid: String, targetFavorited: Boolean): NetworkResult<Boolean> =
        networkClient.toggleFavorite(mid = mid, targetFavorited = targetFavorited)
}
