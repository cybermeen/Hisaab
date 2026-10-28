package com.example.hisaab.data.capture

import com.example.hisaab.data.categorize.MerchantCategorizer
import com.example.hisaab.data.db.HisaabDatabase
import com.example.hisaab.data.model.CaptureEventEntity
import com.example.hisaab.data.model.CaptureOutcome
import com.example.hisaab.data.model.Channel
import com.example.hisaab.data.model.Direction
import com.example.hisaab.data.model.ReviewReason
import com.example.hisaab.data.model.SourceEntity
import com.example.hisaab.data.model.SourceType
import com.example.hisaab.data.model.TransactionEntity
import com.example.hisaab.data.model.TxnStatus
import com.example.hisaab.data.repo.TransactionRepository
import java.security.MessageDigest
import java.util.UUID

enum class CaptureResult { SAVED, FLAGGED, IGNORED, UNREADABLE, REPLAY, SKIPPED }

/**
 * Turns one message from an allowed source into a transaction (FR1 to FR7, FR20). The text is parsed
 * and then dropped: only the structured result and an irreversible fingerprint are kept (NFR2).
 */
class CaptureProcessor(
    private val db: HisaabDatabase,
    private val repository: TransactionRepository,
    private val categorizer: MerchantCategorizer,
    private val isCapturePaused: () -> Boolean,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    /**
     * [fingerprintSeed] identifies the message so replaying it (catch-up, re-posted notification) adds nothing (NFR4).
     * [replayGuardBefore] is only set by the inbox catch-up: a record of the same source, amount and direction saved
     * before the catch-up started, within [REPLAY_WINDOW_MS], is the same message already captured live, even on a
     * phone whose SMS app did not keep the network timestamp the fingerprint relies on.
     */
    suspend fun process(
        source: SourceEntity,
        text: String,
        receivedAt: Long,
        fingerprintSeed: String,
        replayGuardBefore: Long? = null,
    ): CaptureResult {
        if (isCapturePaused() || source.paused || !source.enabled) return CaptureResult.SKIPPED

        val parsed = MessageParser.parse(text, source.id)
        when (parsed.kind) {
            // An OTP or promotion found again by catch-up was already logged when it arrived live; log it only once.
            MessageKind.OTP -> return if (loggedBefore(source, CaptureOutcome.IGNORED, receivedAt, replayGuardBefore)) CaptureResult.IGNORED
            else log(source, CaptureOutcome.IGNORED, "OTP, not stored", CaptureResult.IGNORED, messageAt = receivedAt)
            MessageKind.PROMOTIONAL -> return if (loggedBefore(source, CaptureOutcome.IGNORED, receivedAt, replayGuardBefore)) CaptureResult.IGNORED
            else log(source, CaptureOutcome.IGNORED, "promotional", CaptureResult.IGNORED, messageAt = receivedAt)
            MessageKind.UNREADABLE -> {
                val key = fingerprint(source.id, fingerprintSeed, text)
                if (isReplayOfUnreadable(key)) return CaptureResult.REPLAY
                // The in-memory list is lost when Android stops the app, so also look in the capture log.
                if (loggedBefore(source, CaptureOutcome.UNREADABLE, receivedAt, replayGuardBefore)) return CaptureResult.REPLAY
                rememberUnreadable(key)
                return log(source, CaptureOutcome.UNREADABLE, if (fingerprintSeed.startsWith("sim-")) "unreadable · test message" else "unreadable", CaptureResult.UNREADABLE, parsed, receivedAt)
            }
            MessageKind.TRANSACTION -> Unit
        }

        val amount = parsed.amountMinor ?: return CaptureResult.UNREADABLE
        val direction = parsed.direction ?: Direction.DEBIT
        if (replayGuardBefore != null && db.transactionDao().countSameMessageBefore(
                source.id, amount, direction.name, receivedAt - REPLAY_WINDOW_MS, receivedAt + REPLAY_WINDOW_MS, replayGuardBefore,
            ) > 0
        ) return CaptureResult.REPLAY
        val merchant = parsed.merchant ?: fallbackMerchant(source, direction)
        val category = parsed.merchant?.let { categorizer.categorize(it)?.category }

        val reason = when {
            parsed.ambiguousAmount || parsed.direction == null -> ReviewReason.AMOUNT_UNCLEAR
            parsed.isCashWithdrawal -> ReviewReason.CASH_WITHDRAWAL
            parsed.merchant == null -> ReviewReason.MERCHANT_MISSING
            category == null && !parsed.isTransferLike -> ReviewReason.CATEGORY_UNCLEAR
            parsed.confidence < MessageParser.CONFIDENT -> ReviewReason.AMOUNT_UNCLEAR
            else -> null
        }

        val now = clock()
        val txn = TransactionEntity(
            txnId = repository.newTxnId(),
            amountMinor = amount,
            direction = direction,
            occurredAt = receivedAt,
            merchant = merchant,
            category = category,
            sourceId = source.id,
            channel = if (source.type == SourceType.BANK) Channel.SMS else Channel.NOTIFICATION,
            status = if (reason == null) TxnStatus.CONFIRMED else TxnStatus.UNCLEAR,
            confidence = parsed.confidence,
            isTransfer = parsed.isTransferLike,
            reviewReason = reason,
            dedupeKey = fingerprint(source.id, fingerprintSeed, text),
            createdAt = now,
            updatedAt = now,
        )
        if (db.transactionDao().insert(txn) == -1L) return CaptureResult.REPLAY

        val linked = linkClashes(txn)
        val flagged = linked.status != TxnStatus.CONFIRMED
        val outcome = if (flagged) CaptureOutcome.FLAGGED else CaptureOutcome.PARSED
        return log(source, outcome, "", if (flagged) CaptureResult.FLAGGED else CaptureResult.SAVED)
    }

    /**
     * The same amount from two different sources within a couple of minutes is either one payment seen twice
     * or one move between the user's own accounts. Both records are held out of totals until the user decides (FR7).
     */
    private suspend fun linkClashes(saved: TransactionEntity): TransactionEntity {
        val dao = db.transactionDao()
        val candidates = dao.findClashCandidates(
            saved.txnId, saved.amountMinor, saved.sourceId, saved.occurredAt - CLASH_WINDOW_MS, saved.occurredAt + CLASH_WINDOW_MS,
        ).filterNot { it.isTransfer && saved.isTransfer }
        if (candidates.isEmpty()) return saved

        val groupId = candidates.firstNotNullOfOrNull { it.groupId } ?: UUID.randomUUID().toString()
        val now = clock()
        val updated = (candidates + saved).map {
            it.copy(status = TxnStatus.POSSIBLE_DUPLICATE, groupId = groupId, reviewReason = ReviewReason.POSSIBLE_DUPLICATE, updatedAt = now)
        }
        dao.updateAll(updated)
        return updated.last()
    }

    /** [partial] is what could still be understood from an unreadable message, kept so "Add manually" can start filled in. */
    private suspend fun log(
        source: SourceEntity,
        outcome: CaptureOutcome,
        detail: String,
        result: CaptureResult,
        partial: ParsedMessage? = null,
        messageAt: Long? = null,
    ): CaptureResult {
        val now = clock()
        db.captureEventDao().insert(
            CaptureEventEntity(
                occurredAt = now, sourceId = source.id, outcome = outcome, detail = detail,
                partialAmountMinor = partial?.amountMinor, partialMerchant = partial?.merchant, messageAt = messageAt,
            )
        )
        db.sourceDao().touch(source.id, now)
        return result
    }

    /** Catch-up only: the capture log already has this outcome for this source at about this time. */
    private suspend fun loggedBefore(source: SourceEntity, outcome: CaptureOutcome, receivedAt: Long, replayGuardBefore: Long?): Boolean =
        replayGuardBefore != null && db.captureEventDao().countEventsNear(
            source.id, outcome.name, receivedAt - REPLAY_WINDOW_MS, receivedAt + REPLAY_WINDOW_MS, replayGuardBefore,
        ) > 0

    // Unreadable messages leave no transaction to carry a fingerprint, so remember the recent ones in memory
    // to stop catch-up from raising the same "could not be read" prompt again.
    private val seenUnreadable = HashSet<String>()
    private fun isReplayOfUnreadable(key: String) = key in seenUnreadable
    private fun rememberUnreadable(key: String) { seenUnreadable += key }

    private fun fallbackMerchant(source: SourceEntity, direction: Direction): String = when {
        source.type == SourceType.BANK && direction == Direction.DEBIT -> "Bank debit"
        source.type == SourceType.BANK -> "Bank credit"
        direction == Direction.DEBIT -> "Wallet payment"
        else -> "Wallet credit"
    }

    private fun fingerprint(sourceId: String, seed: String, text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest("$sourceId|$seed|$text".toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val CLASH_WINDOW_MS = 120_000L
        const val REPLAY_WINDOW_MS = 120_000L
    }
}
