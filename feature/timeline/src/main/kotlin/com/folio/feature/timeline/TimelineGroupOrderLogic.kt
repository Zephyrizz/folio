package com.folio.feature.timeline

import com.folio.core.database.TimelineGroupEntity
import com.folio.core.network.TimelineGroup
import com.folio.core.network.TimelineGroupType

/**
 * Pure domain helpers for merging remote Weibo follow groups with local sort order / hidden flags,
 * reordering, and resolving the active group with safe fallbacks.
 */
object TimelineGroupOrderLogic {

    fun mergeRemoteWithLocal(
        remote: List<TimelineGroup>,
        local: List<TimelineGroupEntity>,
        accountUid: String,
    ): List<TimelineGroupEntity> {
        val localByGid = local.associateBy { it.gid }
        val maxExistingOrder = local.maxOfOrNull { it.sortOrder } ?: -1
        var nextNewOrder = maxExistingOrder + 1

        val merged = remote.map { group ->
            val old = localByGid[group.gid]
            val isHidden = if (group.type == TimelineGroupType.ALL_FRIENDS) {
                false
            } else {
                old?.isHidden ?: group.isHidden
            }
            val sortOrder = old?.sortOrder ?: (nextNewOrder++)
            TimelineGroupEntity(
                accountUid = accountUid,
                gid = group.gid,
                title = group.title,
                groupType = group.type.name,
                sortOrder = sortOrder,
                isHidden = isHidden,
                isSystem = group.isSystem || group.type != TimelineGroupType.CUSTOM,
                cachedStatusesJson = old?.cachedStatusesJson.orEmpty(),
                cachedAt = old?.cachedAt ?: 0L,
            )
        }

        return merged
            .sortedBy { it.sortOrder }
            .mapIndexed { index, entity -> entity.copy(sortOrder = index) }
    }

    fun resolveActiveGroup(
        groups: List<TimelineGroup>,
        preferredGid: String?,
    ): TimelineGroup {
        val cleanPreferred = preferredGid?.trim().orEmpty()
        if (cleanPreferred.isNotEmpty()) {
            groups.firstOrNull { !it.isHidden && it.gid == cleanPreferred }?.let { return it }
        }
        groups.firstOrNull { it.type == TimelineGroupType.ALL_FRIENDS }?.let { return it }
        groups.firstOrNull { !it.isHidden }?.let { return it }
        return TimelineGroup.DEFAULT_ALL
    }

    fun moveGroup(
        groups: List<TimelineGroup>,
        gid: String,
        delta: Int,
    ): List<TimelineGroup> {
        val idx = groups.indexOfFirst { it.gid == gid }
        val targetIdx = idx + delta
        if (idx < 0 || targetIdx !in groups.indices || delta == 0) return groups
        val mutable = groups.toMutableList()
        val moved = mutable.removeAt(idx)
        mutable.add(targetIdx, moved)
        return mutable.mapIndexed { index, group -> group.copy(sortOrder = index) }
    }

    fun toggleHidden(
        groups: List<TimelineGroup>,
        gid: String,
    ): List<TimelineGroup> {
        return groups.map { group ->
            if (group.gid == gid && group.canHide) {
                group.copy(isHidden = !group.isHidden)
            } else {
                group
            }
        }
    }
}
