package com.example.hisaab.data.capture

import android.content.Context
import android.provider.Telephony
import com.example.hisaab.data.db.HisaabDatabase
import com.example.hisaab.data.model.SourceEntity
import com.example.hisaab.data.model.SourceType
import com.example.hisaab.data.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The entry point for everything that arrives from outside: SMS, notifications, and the catch-up read
 * of the inbox. Bank-style SMS senders are found automatically (people's phone numbers are never read), and
 * notifications are read only from the built-in wallet apps. The user can switch any of them off. A sender that is
 * not built in becomes a source the first time it sends a message that looks like money.
 *
 * Unless the user asked for past messages to be read, nothing that arrived before they allowed capture is read.
 */
class CaptureEngine(
    private val context: Context,
    private val db: HisaabDatabase,
    private val processor: CaptureProcessor,
    private val settings: AppSettings,
    scope: CoroutineScope,
) {
    @Volatile
    private var enabled: List<SourceEntity> = emptyList()

    @Volatile
    private var loaded = false

    init {
        // Keeps the list current when the user changes sources.
        scope.launch {
            db.sourceDao().observeAll().collect { sources ->
                enabled = sources.filter { it.enabled }
                loaded = true
            }
        }
    }

    /** The first message after the process starts can arrive before the list above has loaded. */
    private suspend fun ensureLoaded() {
        if (!loaded) {
            db.sourceDao().insertMissing(SourceCatalog.defaults())
            enabled = db.sourceDao().getAll().filter { it.enabled }
            loaded = true
        }
    }

    /** Saves [entity] if new and returns the stored copy (which keeps its pause state). */
    private suspend fun remember(entity: SourceEntity): SourceEntity {
        db.sourceDao().insertMissing(listOf(entity))
        return db.sourceDao().get(entity.id) ?: entity
    }

    /**
     * The source for an SMS sender: a saved one, a built-in bank, or a new automatic one. Null when the message
     * is not read at all: it is from a person's phone number, or from an unknown sender and does not look like money.
     */
    private suspend fun smsSource(address: String?, body: String): SourceEntity? {
        SourceCatalog.matchSms(address, enabled)?.let { return it }
        val sender = address?.trim().orEmpty()
        if (sender.isEmpty() || SourceCatalog.isPersonalNumber(sender)) return null
        SourceCatalog.bankForSender(sender)?.let { return remember(it.toEntity()) }
        // A sender saved earlier and switched off since: hand it back so the processor skips it.
        db.sourceDao().get(SourceCatalog.autoSmsSource(sender).id)?.let { return it }
        if (!settings.readNewSenders.value || !MessageParser.looksLikeMoney(body)) return null
        // Follow the Settings "Bank SMS" switch: if every bank is paused, a new sender starts paused too.
        val banks = enabled.filter { it.type == SourceType.BANK }
        return remember(SourceCatalog.autoSmsSource(sender, paused = banks.isNotEmpty() && banks.all { it.paused }))
    }

    private suspend fun walletSource(packageName: String?): SourceEntity? =
        SourceCatalog.matchPackage(packageName, enabled)
            ?: packageName?.let(SourceCatalog::walletForPackage)?.let { remember(it.toEntity()) }

    /** Whether a notification from this app should be read at all. Checked before its text is touched. */
    suspend fun isWatchedPackage(packageName: String?): Boolean {
        ensureLoaded()
        return walletSource(packageName)?.enabled == true
    }

    /**
     * [receivedAt] is when the phone got the message (used as the transaction time). [sentAt] is the network's
     * timestamp for the message; the live receiver and the inbox both carry the same value for the same SMS, so it is
     * what identifies a message across the two paths. [replayGuardBefore] is set by catch-up only (see [CaptureProcessor]).
     */
    suspend fun onSms(
        address: String?, body: String, receivedAt: Long, sentAt: Long? = null, replayGuardBefore: Long? = null, backfill: Boolean = false,
    ): CaptureResult {
        ensureLoaded()
        val source = smsSource(address, body) ?: return CaptureResult.SKIPPED
        // Only catch-up can bring in an older message; one from before capture was allowed never goes to the AI reader.
        val older = replayGuardBefore != null && receivedAt < settings.captureFrom()
        return processor.process(
            source, body, receivedAt, fingerprintSeed = smsSeed(sentAt, receivedAt), replayGuardBefore = replayGuardBefore,
            backfill = backfill, onPhoneOnly = older,
        )
    }

    /**
     * Only when the user asked for past messages, and once: reads the last [BACKFILL_DAYS] of bank SMS so Insights has history to work from (monthly bills,
     * expected income, unusual payments) instead of starting empty. Uses the on-phone parser only, so it costs none of
     * the Groq daily budget, and keeps only clear records from earlier months (see [CaptureProcessor.process]).
     * Returns how many records it added, or null when it has already run or SMS access is not granted.
     */
    suspend fun backfillOnce(): Int? {
        if (!settings.readPastMessages.value || settings.backfillDone || !CaptureMonitor.smsGranted(context)) return null
        val added = catchUp(since = System.currentTimeMillis() - BACKFILL_DAYS * DAY_MS, backfill = true)
        settings.backfillDone = true
        return added
    }

    suspend fun onNotification(packageName: String?, text: String, postedAt: Long): CaptureResult {
        ensureLoaded()
        val source = walletSource(packageName) ?: return CaptureResult.SKIPPED
        // An alert that was already showing before capture was allowed is a past message too.
        if (!settings.readPastMessages.value && postedAt < settings.captureFrom() - CLOCK_SLACK_MS) return CaptureResult.SKIPPED
        // A wallet may re-post the same notification; one-minute buckets stop that creating copies.
        return processor.process(source, text, postedAt, fingerprintSeed = (postedAt / 60_000).toString())
    }

    /** Feeds a message straight to a known source. Used by the debug simulator and tests. */
    suspend fun processFor(source: SourceEntity, text: String, receivedAt: Long, seed: String = receivedAt.toString()): CaptureResult =
        processor.process(source, text, receivedAt, seed)

    /**
     * Reads the inbox for messages that arrived while the app was not running, from bank senders only (NFR5).
     * Safe to run repeatedly: replayed messages are recognised and ignored. Returns how many records it added.
     */
    suspend fun catchUp(
        since: Long = settings.lastCatchUpAt.takeIf { it > 0 } ?: (System.currentTimeMillis() - DAY_MS),
        backfill: Boolean = false,
    ): Int = catchUpLock.withLock {
        if (!CaptureMonitor.smsGranted(context)) return@withLock 0
        ensureLoaded()
        val startedAt = System.currentTimeMillis()
        val from = if (settings.readPastMessages.value) since else maxOf(since, settings.captureFrom())
        var added = 0
        val cursor = context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.DATE_SENT),
            "${Telephony.Sms.DATE} > ?",
            arrayOf(from.toString()),
            "${Telephony.Sms.DATE} ASC",
        ) ?: return@withLock 0
        cursor.use {
            while (it.moveToNext()) {
                val sent = it.getLong(3).takeIf { value -> value > 0 }
                val result = onSms(it.getString(0), it.getString(1) ?: "", it.getLong(2), sentAt = sent, replayGuardBefore = startedAt, backfill = backfill)
                if (result == CaptureResult.SAVED || result == CaptureResult.FLAGGED) added++
            }
        }
        if (!backfill) settings.lastCatchUpAt = startedAt
        added
    }

    /** Two catch-ups at once (app opened while pull-to-refresh runs) would read the same messages twice. */
    private val catchUpLock = Mutex()

    companion object {
        private const val DAY_MS = 24 * 60 * 60 * 1000L

        /** A notification posted this close to the moment capture was allowed counts as new. */
        private const val CLOCK_SLACK_MS = 60_000L

        /** How far back the one-time backfill reads: enough for three or more monthly cycles. */
        const val BACKFILL_DAYS = 183L

        /** Whole seconds, because some phones store the network timestamp with the milliseconds dropped. */
        fun smsSeed(sentAt: Long?, receivedAt: Long): String =
            if (sentAt != null && sentAt > 0) "sms-sent:${sentAt / 1000}" else "sms-recv:${receivedAt / 60_000}"
    }
}
