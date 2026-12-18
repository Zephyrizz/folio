package com.folio.core.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Table 1: `accounts` - Encrypted multi-account credentials (zero plaintext passwords).
 */
@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey
    val uid: String,
    @ColumnInfo(name = "screen_name")
    val screenName: String,
    @ColumnInfo(name = "avatar_url")
    val avatarUrl: String = "",
    val description: String = "",
    @ColumnInfo(name = "encrypted_credentials")
    val encryptedCredentials: String,
    @ColumnInfo(name = "is_active")
    val isActive: Boolean = false,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis(),
)

/**
 * Table 2: `timeline_groups` - Follow groups + offline first-screen snapshot per account.
 */
@Entity(
    tableName = "timeline_groups",
    primaryKeys = ["account_uid", "gid"],
)
data class TimelineGroupEntity(
    @ColumnInfo(name = "account_uid")
    val accountUid: String,
    val gid: String,
    val title: String,
    @ColumnInfo(name = "group_type")
    val groupType: String,
    @ColumnInfo(name = "sort_order")
    val sortOrder: Int = 0,
    @ColumnInfo(name = "is_hidden")
    val isHidden: Boolean = false,
    @ColumnInfo(name = "is_system")
    val isSystem: Boolean = false,
    @ColumnInfo(name = "cached_statuses_json")
    val cachedStatusesJson: String = "",
    @ColumnInfo(name = "cached_at")
    val cachedAt: Long = 0L,
)

/**
 * Table 3: `drafts` - Composer drafts, scheduled posts & failed retries (M3).
 */
@Entity(tableName = "drafts")
data class DraftEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "account_uid")
    val accountUid: String,
    val content: String,
    @ColumnInfo(name = "media_uris_json")
    val mediaUrisJson: String = "[]",
    val visibility: Int = 0,
    @ColumnInfo(name = "scheduled_at")
    val scheduledAt: Long? = null,
    val status: String = "DRAFT",
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "composer_type")
    val composerType: String = "ORIGINAL",
    @ColumnInfo(name = "target_mid")
    val targetMid: String? = null,
    @ColumnInfo(name = "target_comment_id")
    val targetCommentId: String? = null,
    @ColumnInfo(name = "target_author_name")
    val targetAuthorName: String? = null,
    @ColumnInfo(name = "target_snippet")
    val targetSnippet: String? = null,
    @ColumnInfo(name = "repost_comment_mode")
    val repostCommentMode: Int = 0,
    @ColumnInfo(name = "visibility_group_id")
    val visibilityGroupId: String? = null,
    @ColumnInfo(name = "visibility_group_title")
    val visibilityGroupTitle: String? = null,
    @ColumnInfo(name = "tail_text")
    val tailText: String = "",
    @ColumnInfo(name = "article_url")
    val articleUrl: String? = null,
    @ColumnInfo(name = "error_message")
    val errorMessage: String? = null,
    @ColumnInfo(name = "work_id")
    val workId: String? = null,
)

enum class BlacklistRuleType {
    KEYWORD,
    USER,
    SOURCE,
}

/**
 * Table 4: `blacklist_rules` - Local zero-network filter rules (keyword / user / source tail).
 */
@Entity(tableName = "blacklist_rules")
data class BlacklistRuleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "rule_type")
    val ruleType: String,
    val pattern: String,
    val label: String = "",
    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),
)

/**
 * Table 5: `status_history` - Viewed status reading history.
 */
@Entity(tableName = "status_history")
data class StatusHistoryEntity(
    @PrimaryKey
    val mid: String,
    @ColumnInfo(name = "author_name")
    val authorName: String,
    @ColumnInfo(name = "text_snippet")
    val textSnippet: String,
    @ColumnInfo(name = "viewed_at")
    val viewedAt: Long = System.currentTimeMillis(),
)

/**
 * Table 6: `user_history` - Frequently visited profile history.
 */
@Entity(tableName = "user_history")
data class UserHistoryEntity(
    @PrimaryKey
    val uid: String,
    @ColumnInfo(name = "screen_name")
    val screenName: String,
    @ColumnInfo(name = "avatar_url")
    val avatarUrl: String = "",
    @ColumnInfo(name = "visited_at")
    val visitedAt: Long = System.currentTimeMillis(),
)
