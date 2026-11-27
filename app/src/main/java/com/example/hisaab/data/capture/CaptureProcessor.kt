package com.example.hisaab.data.capture

import com.example.hisaab.data.categorize.Categorization
import com.example.hisaab.data.insights.Forecasts
import com.example.hisaab.util.Months
import com.example.hisaab.data.categorize.CategorySource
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
 * Turns one message from a bank or wallet into a transaction (FR1 to FR7, FR20). The text is parsed
 * and then dropped: only the structured result and an irreversible fingerprint are kept (NFR2).
 */
class CaptureProcessor(
    private val db: HisaabDatabase,
    private val repository: TransactionRepository,
    private val categorizer: MerchantCategorizer,
    private val isCapturePaused: () -> Boolean,
    private val clock: () -> Long = System::currentTimeMillis,
    /** The LLM reader, when a Groq key is set. Null or a failed call falls back to [MessageParser]. */
    private val smartParser: SmartParser? = null,
    /** The user's own names; a transfer to or from them is a move between their own accounts. */
    private val ownerNames: () -> List<String> = { emptyList() },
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
        /** The one-time history read: on-phone parser only, and earlier months keep clear records only. */
        backfill: Boolean = false,
        /** The message must not leave the phone (it arrived before capture was allowed). */
        onPhoneOnly: Boolean = false,
    ): CaptureResult {
        if (isCapturePaused() || source.paused || !source.enabled) return CaptureResult.SKIPPED
        // An older month's message that would need the user's attention is left out: it would never count anyway, and
        // months of old items would bury this month's Review inbox and capture log.
        val oldHistory = backfill && receivedAt < Months.containing(clock()).start

        val smart = if (backfill || onPhoneOnly) null else smartParser?.parse(text, source)
        val parsed = OwnAccounts.apply(smart ?: MessageParser.parse(text, source.id), ownerNames())
        // Which reader answered, never the message itself.
        android.util.Log.d(TAG, "${source.id}: ${if (smart != null) "groq" else "on-phone parser"} -> ${parsed.kind}")
        if (oldHistory && parsed.kind != MessageKind.TRANSACTION) return CaptureResult.SKIPPED
        when (parsed.kind) {
            // An OTP or promotion found again by catch-up was already logged when it arrived live; log it only once.
            MessageKind.OTP -> return if (loggedBefore(source, CaptureOutcome.IGNORED, receivedAt, replayGuardBefore)) CaptureResult.IGNORED
            else log(source, CaptureOutcome.IGNORED, "OTP, not stored", CaptureResult.IGNORED, messageAt = receivedAt)
            MessageKind.PROMOTIONAL -> return if (loggedBefore(source, CaptureOutcome.IGNORED, receivedAt, replayGuardBefore)) CaptureResult.IGNORED
            else log(source, CaptureOutcome.IGNORED, "promotional", CaptureResult.IGNORED, messageAt = receivedAt)
            MessageKind.NOT_A_PAYMENT -> return if (loggedBefore(source, CaptureOutcome.IGNORED, receivedAt, replayGuardBefore)) CaptureResult.IGNORED
            else log(source, CaptureOutcome.IGNORED, "not a payment", CaptureResult.IGNORED, messageAt = receivedAt)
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
        val merchant = parsed.merchant ?: if (parsed.isCashWithdrawal && direction == Direction.DEBIT) Forecasts.CASH_WITHDRAWAL else fallbackMerchant(source, direction)
        val known = parsed.merchant?.let { categorizer.categorize(it) }
        val category = chooseCategory(parsed, known)
        nameAutoSource(source, parsed.institution)
        // For history, a clear payment whose only gap is the category still counts (income has no spending category,
        // and an unknown shop can be categorised later); anything less certain is left out.
        val reason = reviewReason(parsed, category, guessed = smart != null && isGuess(parsed, known, direction))
            .takeUnless { oldHistory && it == ReviewReason.CATEGORY_UNCLEAR }
        if (oldHistory && reason != null) return CaptureResult.SKIPPED

        android.util.Log.d(TAG, "${source.id}: ${direction.name.lowercase()} category=$category own=${parsed.isTransferLike} review=${reason ?: "none"} confidence=${parsed.confidence}")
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

    /** A sender found automatically is shown by its short code until the reader names its bank ("8288" -> "HBL"). */
    private suspend fun nameAutoSource(source: SourceEntity, institution: String?) {
        if (institution.isNullOrBlank() || !source.id.startsWith(SourceCatalog.SMS_PREFIX) || source.displayName != source.identifier) return
        // Only a number needs a name. A sender such as "HBL" already has one, and a message that merely mentions a
        // wallet ("sent to ALI NAYAPAY") must not rename the bank that sent it.
        val sender = source.identifier.orEmpty()
        val isShortCode = sender.isNotEmpty() && sender.all { it.isDigit() }
        val namesAWallet = SourceCatalog.all.any { it.type == SourceType.WALLET && institution.contains(it.name, ignoreCase = true) }
        if (!isShortCode || namesAWallet) return
        db.sourceDao().rename(source.id, institution.take(40))
    }

    private fun fallbackMerchant(source: SourceEntity, direction: Direction): String = when {
        source.type == SourceType.BANK && direction == Direction.DEBIT -> Forecasts.UNNAMED_DEBIT
        source.type == SourceType.BANK -> "Bank credit"
        direction == Direction.DEBIT -> "Wallet payment"
        else -> "Wallet credit"
    }

    private fun fingerprint(sourceId: String, seed: String, text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest("$sourceId|$seed|$text".toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val TAG = "HisaabCapture"

        /** The user's own rules and known merchants beat the LLM's suggestion; the LLM beats a bare keyword match. */
        fun chooseCategory(parsed: ParsedMessage, known: Categorization?): String? = when {
            known != null && known.source != CategorySource.KEYWORD -> known.category
            parsed.category != null -> parsed.category
            else -> known?.category
        }

        /**
         * Whether the category is only the AI reader's suggestion: no rule or known place backs it, and any everyday
         * keyword disagrees. Only spending is checked, because money received has no spending category.
         */
        fun isGuess(parsed: ParsedMessage, known: Categorization?, direction: Direction): Boolean =
            direction == Direction.DEBIT && !parsed.isTransferLike && parsed.category != null &&
                (known == null || (known.source == CategorySource.KEYWORD && known.category != parsed.category))

        /** Why a read transaction must wait in Review, or null when it is clear enough to count straight away. */
        fun reviewReason(parsed: ParsedMessage, category: String?, guessed: Boolean = false): ReviewReason? = when {
            parsed.ambiguousAmount || parsed.direction == null -> ReviewReason.AMOUNT_UNCLEAR
            parsed.isCashWithdrawal -> ReviewReason.CASH_WITHDRAWAL
            parsed.merchant == null -> ReviewReason.MERCHANT_MISSING
            category == null && !parsed.isTransferLike -> ReviewReason.CATEGORY_UNCLEAR
            parsed.confidence < MessageParser.CONFIDENT -> ReviewReason.AMOUNT_UNCLEAR
            guessed -> ReviewReason.CATEGORY_GUESSED
            else -> null
        }
        const val CLASH_WINDOW_MS = 120_000L
        const val REPLAY_WINDOW_MS = 120_000L
    }
}
