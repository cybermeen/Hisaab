package com.example.hisaab.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Money is always whole paisa (NFR6): Rs 1,250.50 is stored as 125050. */
@Entity(
    tableName = "transactions",
    indices = [
        Index("occurredAt"),
        Index("status"),
        Index("groupId"),
        // Replaying the same message must not create a second record (NFR4).
        // Manual entries leave this null, and SQLite allows many nulls in a unique index.
        Index(value = ["dedupeKey"], unique = true),
    ],
)
data class TransactionEntity(
    @PrimaryKey val txnId: String,
    val amountMinor: Long,
    val direction: Direction,
    val occurredAt: Long,
    val merchant: String,
    /** Null when the parser could not tell (shown as "Category missing"). */
    val category: String?,
    val sourceId: String,
    val channel: Channel,
    val status: TxnStatus,
    /** 0.0 to 1.0 for captured items; null for items the user entered. */
    val confidence: Float? = null,
    val isTransfer: Boolean = false,
    val note: String = "",
    /** Set while the record waits in the Review inbox. */
    val reviewReason: ReviewReason? = null,
    /** Links suspected duplicates / clashes together (FR7). */
    val groupId: String? = null,
    /** True once the user said two records are separate payments; clash detection skips them (7.2 case 5). */
    val clashSuppressed: Boolean = false,
    /** Set on a merged record: the record that survived (FR8). Never hard-deleted. */
    val mergedIntoTxnId: String? = null,
    val dedupeKey: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

/** One row per changed field, so every edit is recorded (FR11). */
@Entity(tableName = "audit_log", indices = [Index("txnId")])
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val txnId: String,
    val field: String,
    val oldValue: String?,
    val newValue: String?,
    val changedAt: Long,
)

/** "Always categorise KEENU as Food" (FR12). [merchantKey] is the normalised merchant prefix. */
@Entity(tableName = "category_rules", indices = [Index(value = ["merchantKey"], unique = true)])
data class CategoryRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val merchantKey: String,
    val category: String,
    val createdAt: Long,
)

/** [category] is [OVERALL] for the overall monthly budget. [month] looks like "2026-10". */
@Entity(tableName = "budgets", primaryKeys = ["month", "category"])
data class BudgetEntity(
    val month: String,
    val category: String,
    val amountMinor: Long,
) {
    companion object {
        const val OVERALL = "ALL"
    }
}

/**
 * Log of what the capture engine did (FR14). Raw message text is never stored here (NFR2),
 * only the outcome.
 */
@Entity(tableName = "capture_events", indices = [Index("occurredAt")])
data class CaptureEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val occurredAt: Long,
    val sourceId: String,
    val outcome: CaptureOutcome,
    val detail: String = "",
    /** For unreadable messages: true once the user has seen or dismissed the prompt. */
    val acknowledged: Boolean = false,
    /** For unreadable messages: the amount, merchant and time that could still be understood, if any. */
    val partialAmountMinor: Long? = null,
    val partialMerchant: String? = null,
    val messageAt: Long? = null,
)

/** A bank or wallet the user picked during onboarding (S2). */
@Entity(tableName = "sources")
data class SourceEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val type: SourceType,
    /** SMS sender id for banks, or app package name for wallets. Null for cash. */
    val identifier: String?,
    val enabled: Boolean = true,
    val paused: Boolean = false,
    val lastEventAt: Long? = null,
)
