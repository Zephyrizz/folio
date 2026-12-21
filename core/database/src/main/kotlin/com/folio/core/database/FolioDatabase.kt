package com.folio.core.database

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts ORDER BY is_active DESC, updated_at DESC")
    fun observeAll(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE is_active = 1 LIMIT 1")
    fun observeActive(): Flow<AccountEntity?>

    @Query("SELECT * FROM accounts WHERE is_active = 1 LIMIT 1")
    suspend fun getActive(): AccountEntity?

    @Query("SELECT * FROM accounts WHERE uid = :uid LIMIT 1")
    suspend fun getByUid(uid: String): AccountEntity?

    @Query("SELECT * FROM accounts ORDER BY updated_at DESC")
    suspend fun getAll(): List<AccountEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(account: AccountEntity)

    @Query("UPDATE accounts SET is_active = 0")
    suspend fun clearAllActive()

    @Query("UPDATE accounts SET is_active = 1, updated_at = :now WHERE uid = :uid")
    suspend fun markActive(uid: String, now: Long = System.currentTimeMillis())

    @Transaction
    suspend fun setActiveAccount(uid: String) {
        clearAllActive()
        markActive(uid)
    }

    @Query("DELETE FROM accounts WHERE uid = :uid")
    suspend fun deleteByUid(uid: String)
}

@Dao
interface TimelineGroupDao {
    @Query("SELECT * FROM timeline_groups WHERE account_uid = :accountUid ORDER BY sort_order ASC")
    fun observeForAccount(accountUid: String): Flow<List<TimelineGroupEntity>>

    @Query("SELECT * FROM timeline_groups WHERE account_uid = :accountUid ORDER BY sort_order ASC")
    suspend fun getForAccount(accountUid: String): List<TimelineGroupEntity>

    @Query("SELECT * FROM timeline_groups WHERE account_uid = :accountUid AND gid = :gid LIMIT 1")
    suspend fun getGroup(accountUid: String, gid: String): TimelineGroupEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(groups: List<TimelineGroupEntity>)

    @Query("UPDATE timeline_groups SET cached_statuses_json = :statusesJson, cached_at = :cachedAt WHERE account_uid = :accountUid AND gid = :gid")
    suspend fun updateCache(accountUid: String, gid: String, statusesJson: String, cachedAt: Long)

    @Query("DELETE FROM timeline_groups WHERE account_uid = :accountUid")
    suspend fun deleteForAccount(accountUid: String)

    @Query("DELETE FROM timeline_groups WHERE account_uid = :accountUid AND gid = :gid")
    suspend fun deleteGroup(accountUid: String, gid: String)

    @Query("DELETE FROM timeline_groups WHERE account_uid = :accountUid AND gid NOT IN (:keepGids)")
    suspend fun deleteNotIn(accountUid: String, keepGids: List<String>)

    @Query("UPDATE timeline_groups SET title = :title WHERE account_uid = :accountUid AND gid = :gid")
    suspend fun updateTitle(accountUid: String, gid: String, title: String)

    @Query("UPDATE timeline_groups SET is_hidden = :isHidden WHERE account_uid = :accountUid AND gid = :gid")
    suspend fun updateHidden(accountUid: String, gid: String, isHidden: Boolean)

    @Query("UPDATE timeline_groups SET sort_order = :sortOrder WHERE account_uid = :accountUid AND gid = :gid")
    suspend fun updateSortOrder(accountUid: String, gid: String, sortOrder: Int)

    @Transaction
    suspend fun syncForAccount(accountUid: String, groups: List<TimelineGroupEntity>) {
        if (groups.isEmpty()) {
            deleteForAccount(accountUid)
            return
        }
        upsertAll(groups)
        deleteNotIn(accountUid, groups.map { it.gid })
    }
}

@Dao
interface DraftDao {
    @Query("SELECT COUNT(*) FROM drafts")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM drafts ORDER BY updated_at DESC")
    fun observeAll(): Flow<List<DraftEntity>>

    @Query("SELECT * FROM drafts")
    suspend fun getAll(): List<DraftEntity>

    @Query("SELECT * FROM drafts WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): DraftEntity?

    @Query("SELECT * FROM drafts WHERE status = :status ORDER BY updated_at DESC")
    suspend fun getByStatus(status: String): List<DraftEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(draft: DraftEntity): Long

    @Query("UPDATE drafts SET status = :status, error_message = :errorMessage, updated_at = :updatedAt WHERE id = :id")
    suspend fun updateStatus(
        id: Long,
        status: String,
        errorMessage: String? = null,
        updatedAt: Long = System.currentTimeMillis(),
    )

    @Query("UPDATE drafts SET scheduled_at = :scheduledAt, status = :status, work_id = :workId, updated_at = :updatedAt WHERE id = :id")
    suspend fun updateSchedule(
        id: Long,
        scheduledAt: Long?,
        status: String,
        workId: String?,
        updatedAt: Long = System.currentTimeMillis(),
    )

    @Query("DELETE FROM drafts WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM drafts")
    suspend fun clearAll()
}

@Dao
interface BlacklistDao {
    @Query("SELECT * FROM blacklist_rules ORDER BY created_at DESC")
    fun observeAll(): Flow<List<BlacklistRuleEntity>>

    @Query("SELECT * FROM blacklist_rules ORDER BY created_at DESC")
    suspend fun getAll(): List<BlacklistRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rule: BlacklistRuleEntity): Long

    @Query("DELETE FROM blacklist_rules WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM blacklist_rules")
    suspend fun clearAll()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rules: List<BlacklistRuleEntity>)

    @Transaction
    suspend fun replaceAll(rules: List<BlacklistRuleEntity>) {
        clearAll()
        if (rules.isNotEmpty()) {
            insertAll(rules)
        }
    }
}

@Dao
interface StatusHistoryDao {
    @Query("SELECT * FROM status_history ORDER BY viewed_at DESC LIMIT 200")
    fun observeRecent(): Flow<List<StatusHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: StatusHistoryEntity)

    @Query("DELETE FROM status_history")
    suspend fun clearAll()

    @Query("DELETE FROM status_history WHERE mid NOT IN (SELECT mid FROM status_history ORDER BY viewed_at DESC LIMIT :limit)")
    suspend fun trimToLatest(limit: Int = 200): Int
}

@Dao
interface UserHistoryDao {
    @Query("SELECT * FROM user_history ORDER BY visited_at DESC LIMIT 100")
    fun observeRecent(): Flow<List<UserHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: UserHistoryEntity)

    @Query("DELETE FROM user_history")
    suspend fun clearAll()

    @Query("DELETE FROM user_history WHERE uid NOT IN (SELECT uid FROM user_history ORDER BY visited_at DESC LIMIT :limit)")
    suspend fun trimToLatest(limit: Int = 100): Int
}

@Database(
    entities = [
        AccountEntity::class,
        TimelineGroupEntity::class,
        DraftEntity::class,
        BlacklistRuleEntity::class,
        StatusHistoryEntity::class,
        UserHistoryEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class FolioDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun timelineGroupDao(): TimelineGroupDao
    abstract fun draftDao(): DraftDao
    abstract fun blacklistDao(): BlacklistDao
    abstract fun statusHistoryDao(): StatusHistoryDao
    abstract fun userHistoryDao(): UserHistoryDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE drafts ADD COLUMN composer_type TEXT NOT NULL DEFAULT 'ORIGINAL'")
                db.execSQL("ALTER TABLE drafts ADD COLUMN target_mid TEXT")
                db.execSQL("ALTER TABLE drafts ADD COLUMN target_comment_id TEXT")
                db.execSQL("ALTER TABLE drafts ADD COLUMN target_author_name TEXT")
                db.execSQL("ALTER TABLE drafts ADD COLUMN target_snippet TEXT")
                db.execSQL("ALTER TABLE drafts ADD COLUMN repost_comment_mode INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE drafts ADD COLUMN visibility_group_id TEXT")
                db.execSQL("ALTER TABLE drafts ADD COLUMN visibility_group_title TEXT")
                db.execSQL("ALTER TABLE drafts ADD COLUMN tail_text TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE drafts ADD COLUMN article_url TEXT")
                db.execSQL("ALTER TABLE drafts ADD COLUMN error_message TEXT")
                db.execSQL("ALTER TABLE drafts ADD COLUMN work_id TEXT")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE timeline_groups ADD COLUMN is_hidden INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE timeline_groups ADD COLUMN is_system INTEGER NOT NULL DEFAULT 0")
            }
        }
    }
}
