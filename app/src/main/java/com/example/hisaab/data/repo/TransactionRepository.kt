package com.example.hisaab.data.repo

import com.example.hisaab.data.categorize.RuleBasedCategorizer
import com.example.hisaab.data.db.HisaabDatabase
import com.example.hisaab.data.model.AuditLogEntity
import com.example.hisaab.data.model.CategoryRuleEntity
import com.example.hisaab.data.model.Channel
import com.example.hisaab.data.model.Direction
import com.example.hisaab.data.model.ReviewReason
import com.example.hisaab.data.capture.OwnAccounts
import com.example.hisaab.data.model.TransactionEntity
import com.example.hisaab.data.model.TxnStatus
import java.util.UUID

/** Everything needed to take one user action back (IR4). */
data class UndoToken(
    val snapshots: List<TransactionEntity> = emptyList(),
    val auditIds: List<Long> = emptyList(),
    /** A record the action created; undoing removes it. */
    val createdTxnId: String? = null,
    val ruleId: Long? = null,
    /** Puts back something outside the transaction table, such as a budget or a rule. */
    val restore: (suspend () -> Unit)? = null,
)

/** One expense to add: what was spent, on what, and when. The category may still be unknown. */
data class NewExpense(
    val amountMinor: Long, val category: String?, val note: String, val occurredAt: Long, val merchant: String? = null,
    /** Where it was paid from, when it differs from the rest of the batch. */
    val sourceId: String? = null,
)

/** Every change a user can make to transactions. Each one is recorded in the edit history (FR11). */
class TransactionRepository(
    private val db: HisaabDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val tx get() = db.transactionDao()
    private val audit get() = db.auditLogDao()

    suspend fun newTxnId(): String {
        while (true) {
            val id = "txn_" + UUID.randomUUID().toString().substring(0, 6)
            if (tx.get(id) == null) return id
        }
    }

    suspend fun addManual(
        amountMinor: Long,
        category: String?,
        note: String,
        occurredAt: Long,
        sourceId: String,
        merchant: String? = null,
    ): Pair<TransactionEntity, UndoToken> {
        val now = clock()
        val txn = TransactionEntity(
            txnId = newTxnId(),
            amountMinor = amountMinor,
            direction = Direction.DEBIT,
            occurredAt = occurredAt,
            merchant = merchant?.takeIf { it.isNotBlank() } ?: note.ifBlank { category ?: "Cash expense" },
            category = category,
            sourceId = sourceId,
            channel = Channel.MANUAL,
            // No category yet (a spoken expense the app could not place): it waits in Review, not counted, until chosen.
            status = if (category == null) TxnStatus.UNCLEAR else TxnStatus.CONFIRMED,
            reviewReason = if (category == null) ReviewReason.CATEGORY_UNCLEAR else null,
            note = note,
            createdAt = now,
            updatedAt = now,
        )
        tx.insert(txn)
        return txn to UndoToken(createdTxnId = txn.txnId)
    }

    /** Saves several spoken expenses at once; one Undo removes all of them. */
    suspend fun addManualBatch(entries: List<NewExpense>, sourceId: String): UndoToken {
        val ids = entries.map { addManual(it.amountMinor, it.category, it.note, it.occurredAt, it.sourceId ?: sourceId, it.merchant).first.txnId }
        return UndoToken(restore = { ids.forEach { tx.delete(it) } })
    }

    /** Saves [edited] over [original] and records one history line per changed field. */
    suspend fun applyEdit(original: TransactionEntity, edited: TransactionEntity): UndoToken {
        val now = clock()
        val ids = mutableListOf<Long>()
        suspend fun log(field: String, old: String?, new: String?) {
            if (old != new) ids += audit.insert(AuditLogEntity(txnId = original.txnId, field = field, oldValue = old, newValue = new, changedAt = now))
        }
        log("amount", original.amountMinor.toString(), edited.amountMinor.toString())
        log("merchant", original.merchant, edited.merchant)
        log("category", original.category, edited.category)
        log("note", original.note.ifBlank { null }, edited.note.ifBlank { null })
        log("date", original.occurredAt.toString(), edited.occurredAt.toString())
        log("source", original.sourceId, edited.sourceId)
        log("transfer", original.isTransfer.toString(), edited.isTransfer.toString())
        log("status", original.status.name, edited.status.name)
        tx.update(edited.copy(updatedAt = now))
        return UndoToken(snapshots = listOf(original), auditIds = ids)
    }

    /**
     * After the user saves their name: past payments to or from it become moves between their own accounts (with an
     * edit-history line each). Ones waiting in Review only because of their category or payee are confirmed; cash
     * withdrawals are left alone. Returns how many changed.
     */
    suspend fun markOwnTransfers(owners: List<String>): Int {
        if (owners.isEmpty()) return 0
        val unclearOnlyForPayee = setOf(ReviewReason.CATEGORY_UNCLEAR, ReviewReason.CATEGORY_GUESSED, ReviewReason.MERCHANT_MISSING)
        val matches = tx.getAll().filter {
            (it.status == TxnStatus.CONFIRMED || it.status == TxnStatus.UNCLEAR) && !it.isTransfer &&
                it.reviewReason != ReviewReason.CASH_WITHDRAWAL && OwnAccounts.isOwner(it.merchant, owners)
        }
        matches.forEach {
            val clear = it.status == TxnStatus.UNCLEAR && it.reviewReason in unclearOnlyForPayee
            applyEdit(it, it.copy(
                isTransfer = true, merchant = OwnAccounts.LABEL,
                status = if (clear) TxnStatus.CONFIRMED else it.status, reviewReason = if (clear) null else it.reviewReason,
            ))
        }
        return matches.size
    }

    suspend fun setCategory(txn: TransactionEntity, category: String): UndoToken =
        applyEdit(txn, txn.copy(category = category))

    suspend fun setTransfer(txn: TransactionEntity, isTransfer: Boolean): UndoToken =
        applyEdit(txn, txn.copy(isTransfer = isTransfer))

    suspend fun setNote(txn: TransactionEntity, note: String): UndoToken =
        applyEdit(txn, txn.copy(note = note))

    suspend fun confirm(txn: TransactionEntity): UndoToken =
        applyEdit(txn, txn.copy(status = TxnStatus.CONFIRMED, reviewReason = null))

    /** Deleting an entry the user made: a soft delete, so the edit history stays and Undo can bring it back (IR4). */
    suspend fun delete(txn: TransactionEntity): UndoToken =
        applyEdit(txn, txn.copy(status = TxnStatus.DELETED, reviewReason = null))

    /** "Not mine": kept in the database but out of every total. */
    suspend fun reject(txn: TransactionEntity): UndoToken =
        applyEdit(txn, txn.copy(status = TxnStatus.REJECTED, reviewReason = null))

    /** "It's one transfer; merge". The survivor keeps the amount; the other record is retained, linked (FR8). */
    suspend fun merge(group: List<TransactionEntity>, survivor: TransactionEntity): UndoToken {
        val now = clock()
        val oppositeDirections = group.map { it.direction }.distinct().size > 1
        val ids = mutableListOf<Long>()
        val updated = group.map {
            if (it.txnId == survivor.txnId) {
                it.copy(status = TxnStatus.CONFIRMED, reviewReason = null, isTransfer = oppositeDirections || it.isTransfer, updatedAt = now)
            } else {
                ids += audit.insert(AuditLogEntity(txnId = it.txnId, field = "merged", oldValue = null, newValue = survivor.txnId, changedAt = now))
                it.copy(status = TxnStatus.MERGED, reviewReason = null, mergedIntoTxnId = survivor.txnId, updatedAt = now)
            }
        }
        tx.updateAll(updated)
        return UndoToken(snapshots = group, auditIds = ids)
    }

    /** "Two separate payments": both are counted and never flagged against each other again. */
    suspend fun keepBoth(group: List<TransactionEntity>): UndoToken {
        val now = clock()
        tx.updateAll(group.map { it.copy(status = TxnStatus.CONFIRMED, reviewReason = null, groupId = null, clashSuppressed = true, updatedAt = now) })
        return UndoToken(snapshots = group)
    }

    suspend fun rejectAll(group: List<TransactionEntity>): UndoToken {
        val now = clock()
        tx.updateAll(group.map { it.copy(status = TxnStatus.REJECTED, reviewReason = null, updatedAt = now) })
        return UndoToken(snapshots = group)
    }

    suspend fun undo(token: UndoToken) {
        token.createdTxnId?.let { tx.delete(it) }
        if (token.snapshots.isNotEmpty()) tx.updateAll(token.snapshots)
        if (token.auditIds.isNotEmpty()) audit.delete(token.auditIds)
        token.ruleId?.let { db.categoryRuleDao().delete(it) }
        token.restore?.invoke()
    }

    /** The rule key for a merchant: the name before any "*" or "#" reference, e.g. KEENU*4471 -> "keenu". */
    fun ruleKey(merchant: String): String =
        RuleBasedCategorizer.normalize(merchant.substringBefore('*').substringBefore('#'))

    /** "Always categorise KEENU* as Food" (FR12, S16). */
    suspend fun saveRule(merchant: String, category: String): UndoToken {
        val id = db.categoryRuleDao().upsert(CategoryRuleEntity(merchantKey = ruleKey(merchant), category = category, createdAt = clock()))
        return UndoToken(ruleId = id)
    }

    /** The saved rule for a normalised merchant key: an exact match or the merchant starts with the rule's name. */
    suspend fun findRuleCategory(key: String): String? =
        db.categoryRuleDao().getAll().firstOrNull { key == it.merchantKey || key.startsWith(it.merchantKey + " ") }?.category
}
