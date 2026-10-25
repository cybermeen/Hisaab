package com.example.hisaab.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.hisaab.data.model.AuditLogEntity
import com.example.hisaab.data.model.BudgetEntity
import com.example.hisaab.data.model.CaptureEventEntity
import com.example.hisaab.data.model.CategoryRuleEntity
import com.example.hisaab.data.model.Direction
import com.example.hisaab.data.model.SourceEntity
import com.example.hisaab.data.model.TransactionEntity
import kotlinx.coroutines.flow.Flow

data class CategoryTotal(val category: String?, val totalMinor: Long)

/** Items waiting for the user, kept out of totals (FR6, IR2). */
data class ExcludedTotal(val count: Int, val amountMinor: Long)

/** How much one source captured in a period. */
data class SourceCount(val sourceId: String, val count: Int, val lastAt: Long?)

// A transaction counts towards spending only when it is confirmed and is not a transfer (FR6, FR20).
// Credits (refunds) are deducted from the total.
private const val COUNTED = "status = 'CONFIRMED' AND isTransfer = 0"
private const val SIGNED_AMOUNT = "CASE WHEN direction = 'DEBIT' THEN amountMinor ELSE -amountMinor END"
private const val NEEDS_REVIEW = "status IN ('UNCLEAR', 'POSSIBLE_DUPLICATE')"
private const val VISIBLE = "status NOT IN ('DELETED', 'REJECTED', 'MERGED')"

@Dao
interface TransactionDao {
    /** Returns the new row id, or -1 if a record with the same dedupeKey already exists. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(transaction: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(transactions: List<TransactionEntity>)

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Update
    suspend fun updateAll(transactions: List<TransactionEntity>)

    @Query("DELETE FROM transactions WHERE txnId = :txnId")
    suspend fun delete(txnId: String)

    @Query("SELECT * FROM transactions WHERE txnId = :txnId")
    suspend fun get(txnId: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE txnId = :txnId")
    fun observe(txnId: String): Flow<TransactionEntity?>

    @Query("SELECT * FROM transactions ORDER BY occurredAt DESC")
    suspend fun getAll(): List<TransactionEntity>

    @Query("SELECT COUNT(*) FROM transactions")
    suspend fun count(): Int

    @Query(
        "SELECT * FROM transactions WHERE occurredAt >= :start AND occurredAt < :end " +
            "AND status = 'CONFIRMED' ORDER BY occurredAt DESC LIMIT :limit"
    )
    fun observeRecentConfirmed(start: Long, end: Long, limit: Int): Flow<List<TransactionEntity>>

    /** Everything the user can still see in a month, including items waiting for review. */
    @Query("SELECT * FROM transactions WHERE occurredAt >= :start AND occurredAt < :end AND $VISIBLE ORDER BY occurredAt DESC")
    fun observeVisibleBetween(start: Long, end: Long): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE occurredAt >= :start AND occurredAt < :end AND $VISIBLE ORDER BY occurredAt DESC")
    suspend fun visibleBetween(start: Long, end: Long): List<TransactionEntity>

    @Query("SELECT COALESCE(SUM($SIGNED_AMOUNT), 0) FROM transactions WHERE $COUNTED AND occurredAt >= :start AND occurredAt < :end")
    fun observeSpent(start: Long, end: Long): Flow<Long>

    @Query("SELECT COALESCE(SUM($SIGNED_AMOUNT), 0) FROM transactions WHERE $COUNTED AND occurredAt >= :start AND occurredAt < :end")
    suspend fun spent(start: Long, end: Long): Long

    @Query(
        "SELECT category, SUM($SIGNED_AMOUNT) AS totalMinor FROM transactions " +
            "WHERE $COUNTED AND occurredAt >= :start AND occurredAt < :end " +
            "GROUP BY category ORDER BY totalMinor DESC"
    )
    fun observeCategoryTotals(start: Long, end: Long): Flow<List<CategoryTotal>>

    @Query(
        "SELECT category, SUM($SIGNED_AMOUNT) AS totalMinor FROM transactions " +
            "WHERE $COUNTED AND occurredAt >= :start AND occurredAt < :end " +
            "GROUP BY category ORDER BY totalMinor DESC"
    )
    suspend fun categoryTotals(start: Long, end: Long): List<CategoryTotal>

    @Query(
        "SELECT COUNT(*) AS count, COALESCE(SUM(amountMinor), 0) AS amountMinor FROM transactions " +
            "WHERE $NEEDS_REVIEW AND occurredAt >= :start AND occurredAt < :end"
    )
    fun observeExcluded(start: Long, end: Long): Flow<ExcludedTotal>

    @Query("SELECT * FROM transactions WHERE $NEEDS_REVIEW ORDER BY occurredAt DESC")
    fun observeNeedingReview(): Flow<List<TransactionEntity>>

    /** How many records the month holds, whatever their status, ignoring deleted, rejected and merged ones. */
    @Query("SELECT COUNT(*) FROM transactions WHERE occurredAt >= :start AND occurredAt < :end AND $VISIBLE")
    fun observeVisibleCount(start: Long, end: Long): Flow<Int>

    /** When the capture engine last saved something; null if it never has. */
    @Query("SELECT MAX(createdAt) FROM transactions WHERE channel IN ('SMS', 'NOTIFICATION')")
    fun observeLastCaptureAt(): Flow<Long?>

    @Query(
        "SELECT sourceId, COUNT(*) AS count, MAX(createdAt) AS lastAt FROM transactions " +
            "WHERE occurredAt >= :start AND occurredAt < :end AND $VISIBLE GROUP BY sourceId"
    )
    fun observeSourceCounts(start: Long, end: Long): Flow<List<SourceCount>>

    @Query("SELECT * FROM transactions WHERE groupId = :groupId AND status = 'POSSIBLE_DUPLICATE' ORDER BY occurredAt")
    suspend fun getGroup(groupId: String): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE groupId = :groupId AND status = 'POSSIBLE_DUPLICATE' ORDER BY occurredAt")
    fun observeGroup(groupId: String): Flow<List<TransactionEntity>>

    /** Records of the same amount from a different source close in time: possible duplicates or transfer pairs. */
    @Query(
        "SELECT * FROM transactions WHERE amountMinor = :amountMinor AND sourceId != :sourceId " +
            "AND occurredAt BETWEEN :from AND :to AND clashSuppressed = 0 " +
            "AND status IN ('CONFIRMED', 'UNCLEAR', 'POSSIBLE_DUPLICATE') AND txnId != :txnId"
    )
    suspend fun findClashCandidates(txnId: String, amountMinor: Long, sourceId: String, from: Long, to: Long): List<TransactionEntity>

    /** Everything the capture engine saved since [since], newest message first. Used by the first-sync summary. */
    @Query("SELECT * FROM transactions WHERE createdAt >= :since AND channel IN ('SMS', 'NOTIFICATION') ORDER BY occurredAt DESC")
    suspend fun capturedSince(since: Long): List<TransactionEntity>

    /** The record that was merged into this one, if any (FR8). */
    @Query("SELECT * FROM transactions WHERE mergedIntoTxnId = :txnId LIMIT 1")
    fun observeMergedInto(txnId: String): Flow<TransactionEntity?>

    @Query("SELECT category FROM transactions WHERE category IS NOT NULL ORDER BY occurredAt DESC LIMIT 40")
    fun observeRecentCategories(): Flow<List<String>>

    @Query("SELECT * FROM transactions WHERE direction = :direction AND status = 'CONFIRMED' AND occurredAt >= :since ORDER BY occurredAt")
    suspend fun confirmedSince(direction: Direction, since: Long): List<TransactionEntity>
}

@Dao
interface AuditLogDao {
    @Insert
    suspend fun insert(entry: AuditLogEntity): Long

    @Query("DELETE FROM audit_log WHERE id IN (:ids)")
    suspend fun delete(ids: List<Long>)

    @Query("SELECT * FROM audit_log WHERE txnId = :txnId ORDER BY changedAt DESC, id DESC")
    fun observeForTransaction(txnId: String): Flow<List<AuditLogEntity>>
}

@Dao
interface CategoryRuleDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: CategoryRuleEntity): Long

    @Query("SELECT * FROM category_rules WHERE merchantKey = :merchantKey LIMIT 1")
    suspend fun findFor(merchantKey: String): CategoryRuleEntity?

    @Query("SELECT * FROM category_rules ORDER BY LENGTH(merchantKey) DESC")
    suspend fun getAll(): List<CategoryRuleEntity>

    @Query("SELECT * FROM category_rules ORDER BY merchantKey")
    fun observeAll(): Flow<List<CategoryRuleEntity>>

    @Query("DELETE FROM category_rules WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface BudgetDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(budget: BudgetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(budgets: List<BudgetEntity>)

    @Query("DELETE FROM budgets WHERE month = :month AND category = :category")
    suspend fun delete(month: String, category: String)

    @Query("SELECT * FROM budgets WHERE month = :month")
    fun observeForMonth(month: String): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets WHERE month = :month")
    suspend fun forMonth(month: String): List<BudgetEntity>
}

@Dao
interface CaptureEventDao {
    @Insert
    suspend fun insert(event: CaptureEventEntity)

    @Query("SELECT * FROM capture_events ORDER BY occurredAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<CaptureEventEntity>>

    /** The newest unreadable message the user has not seen yet. */
    @Query(
        "SELECT * FROM capture_events WHERE outcome = 'UNREADABLE' AND acknowledged = 0 AND occurredAt > :since " +
            "ORDER BY occurredAt DESC LIMIT 1"
    )
    fun observeUnreadPrompt(since: Long): Flow<CaptureEventEntity?>

    @Query("UPDATE capture_events SET acknowledged = 1 WHERE outcome = 'UNREADABLE'")
    suspend fun acknowledgeUnreadable()
}

@Dao
interface SourceDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(source: SourceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(sources: List<SourceEntity>)

    @Query("SELECT * FROM sources ORDER BY displayName")
    fun observeAll(): Flow<List<SourceEntity>>

    @Query("SELECT * FROM sources")
    suspend fun getAll(): List<SourceEntity>

    @Query("UPDATE sources SET lastEventAt = :at WHERE id = :id")
    suspend fun touch(id: String, at: Long)

    @Query("UPDATE sources SET paused = :paused WHERE id = :id")
    suspend fun setPaused(id: String, paused: Boolean)

    @Query("DELETE FROM sources")
    suspend fun deleteAll()
}
