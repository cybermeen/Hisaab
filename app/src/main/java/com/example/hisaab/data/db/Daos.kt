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
import com.example.hisaab.data.model.SourceEntity
import com.example.hisaab.data.model.TransactionEntity
import kotlinx.coroutines.flow.Flow

data class CategoryTotal(val category: String?, val totalMinor: Long)

/** Items waiting for the user, kept out of totals (FR6, IR2). */
data class ExcludedTotal(val count: Int, val amountMinor: Long)

// A transaction counts towards spending only when it is confirmed and is not a transfer (FR6, FR20).
// Credits (refunds) are deducted from the total.
private const val COUNTED = "status = 'CONFIRMED' AND isTransfer = 0"
private const val SIGNED_AMOUNT = "CASE WHEN direction = 'DEBIT' THEN amountMinor ELSE -amountMinor END"
private const val NEEDS_REVIEW = "status IN ('UNCLEAR', 'POSSIBLE_DUPLICATE')"

@Dao
interface TransactionDao {
    /** Returns the new row id, or -1 if a record with the same dedupeKey already exists. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(transaction: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(transactions: List<TransactionEntity>)

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Query("SELECT * FROM transactions WHERE txnId = :txnId")
    suspend fun get(txnId: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE txnId = :txnId")
    fun observe(txnId: String): Flow<TransactionEntity?>

    @Query("SELECT COUNT(*) FROM transactions")
    suspend fun count(): Int

    @Query(
        "SELECT * FROM transactions WHERE occurredAt >= :start AND occurredAt < :end " +
            "AND status = 'CONFIRMED' ORDER BY occurredAt DESC LIMIT :limit"
    )
    fun observeRecentConfirmed(start: Long, end: Long, limit: Int): Flow<List<TransactionEntity>>

    @Query(
        "SELECT * FROM transactions WHERE occurredAt >= :start AND occurredAt < :end " +
            "AND status NOT IN ('DELETED', 'REJECTED') ORDER BY occurredAt DESC"
    )
    fun observeVisibleBetween(start: Long, end: Long): Flow<List<TransactionEntity>>

    @Query("SELECT COALESCE(SUM($SIGNED_AMOUNT), 0) FROM transactions WHERE $COUNTED AND occurredAt >= :start AND occurredAt < :end")
    fun observeSpent(start: Long, end: Long): Flow<Long>

    @Query(
        "SELECT category, SUM($SIGNED_AMOUNT) AS totalMinor FROM transactions " +
            "WHERE $COUNTED AND occurredAt >= :start AND occurredAt < :end " +
            "GROUP BY category ORDER BY totalMinor DESC"
    )
    fun observeCategoryTotals(start: Long, end: Long): Flow<List<CategoryTotal>>

    @Query(
        "SELECT COUNT(*) AS count, COALESCE(SUM(amountMinor), 0) AS amountMinor FROM transactions " +
            "WHERE $NEEDS_REVIEW AND occurredAt >= :start AND occurredAt < :end"
    )
    fun observeExcluded(start: Long, end: Long): Flow<ExcludedTotal>

    @Query("SELECT * FROM transactions WHERE $NEEDS_REVIEW ORDER BY occurredAt DESC")
    fun observeNeedingReview(): Flow<List<TransactionEntity>>

    /** How many records the month holds, whatever their status, ignoring deleted and rejected ones. */
    @Query(
        "SELECT COUNT(*) FROM transactions WHERE occurredAt >= :start AND occurredAt < :end " +
            "AND status NOT IN ('DELETED', 'REJECTED')"
    )
    fun observeVisibleCount(start: Long, end: Long): Flow<Int>

    /** When the capture engine last saved something; null if it never has. */
    @Query("SELECT MAX(createdAt) FROM transactions WHERE channel IN ('SMS', 'NOTIFICATION')")
    fun observeLastCaptureAt(): Flow<Long?>
}

@Dao
interface AuditLogDao {
    @Insert
    suspend fun insert(entry: AuditLogEntity)

    @Query("SELECT * FROM audit_log WHERE txnId = :txnId ORDER BY changedAt DESC, id DESC")
    fun observeForTransaction(txnId: String): Flow<List<AuditLogEntity>>
}

@Dao
interface CategoryRuleDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: CategoryRuleEntity)

    @Query("SELECT * FROM category_rules WHERE merchantKey = :merchantKey LIMIT 1")
    suspend fun findFor(merchantKey: String): CategoryRuleEntity?

    @Query("SELECT * FROM category_rules ORDER BY merchantKey")
    fun observeAll(): Flow<List<CategoryRuleEntity>>

    @Query("DELETE FROM category_rules WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface BudgetDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(budget: BudgetEntity)

    @Query("SELECT * FROM budgets WHERE month = :month")
    fun observeForMonth(month: String): Flow<List<BudgetEntity>>
}

@Dao
interface CaptureEventDao {
    @Insert
    suspend fun insert(event: CaptureEventEntity)

    @Query("SELECT * FROM capture_events ORDER BY occurredAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<CaptureEventEntity>>
}

@Dao
interface SourceDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(source: SourceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(sources: List<SourceEntity>)

    @Query("SELECT * FROM sources ORDER BY displayName")
    fun observeAll(): Flow<List<SourceEntity>>
}
