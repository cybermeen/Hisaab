package com.example.hisaab.data.capture

import android.content.Context
import android.provider.Telephony
import com.example.hisaab.data.db.HisaabDatabase
import com.example.hisaab.data.model.SourceEntity
import com.example.hisaab.data.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The entry point for everything that arrives from outside: SMS, notifications, and the catch-up read
 * of the inbox. It only ever looks at senders and apps the user selected; everything else is dropped unread.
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
            enabled = db.sourceDao().getAll().filter { it.enabled }
            loaded = true
        }
    }

    /** Whether a notification from this app should be read at all. Checked before its text is touched. */
    suspend fun isWatchedPackage(packageName: String?): Boolean {
        ensureLoaded()
        return SourceCatalog.matchPackage(packageName, enabled) != null
    }

    /**
     * [receivedAt] is when the phone got the message (used as the transaction time). [sentAt] is the network's
     * timestamp for the message; the live receiver and the inbox both carry the same value for the same SMS, so it is
     * what identifies a message across the two paths. [replayGuardBefore] is set by catch-up only (see [CaptureProcessor]).
     */
    suspend fun onSms(address: String?, body: String, receivedAt: Long, sentAt: Long? = null, replayGuardBefore: Long? = null): CaptureResult {
        ensureLoaded()
        val source = SourceCatalog.matchSms(address, enabled) ?: return CaptureResult.SKIPPED
        return processor.process(source, body, receivedAt, fingerprintSeed = smsSeed(sentAt, receivedAt), replayGuardBefore = replayGuardBefore)
    }

    suspend fun onNotification(packageName: String?, text: String, postedAt: Long): CaptureResult {
        ensureLoaded()
        val source = SourceCatalog.matchPackage(packageName, enabled) ?: return CaptureResult.SKIPPED
        // A wallet may re-post the same notification; one-minute buckets stop that creating copies.
        return processor.process(source, text, postedAt, fingerprintSeed = (postedAt / 60_000).toString())
    }

    /** Feeds a message straight to a known source. Used by the debug simulator and tests. */
    suspend fun processFor(source: SourceEntity, text: String, receivedAt: Long, seed: String = receivedAt.toString()): CaptureResult =
        processor.process(source, text, receivedAt, seed)

    /**
     * Reads the inbox for messages that arrived while the app was not running, from selected senders only (NFR5).
     * Safe to run repeatedly: replayed messages are recognised and ignored. Returns how many records it added.
     */
    suspend fun catchUp(since: Long = settings.lastCatchUpAt.takeIf { it > 0 } ?: (System.currentTimeMillis() - DAY_MS)): Int = catchUpLock.withLock {
        if (!CaptureMonitor.smsGranted(context)) return@withLock 0
        ensureLoaded()
        val startedAt = System.currentTimeMillis()
        var added = 0
        val cursor = context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.DATE_SENT),
            "${Telephony.Sms.DATE} > ?",
            arrayOf(since.toString()),
            "${Telephony.Sms.DATE} ASC",
        ) ?: return@withLock 0
        cursor.use {
            while (it.moveToNext()) {
                val sent = it.getLong(3).takeIf { value -> value > 0 }
                val result = onSms(it.getString(0), it.getString(1) ?: "", it.getLong(2), sentAt = sent, replayGuardBefore = startedAt)
                if (result == CaptureResult.SAVED || result == CaptureResult.FLAGGED) added++
            }
        }
        settings.lastCatchUpAt = startedAt
        added
    }

    /** Two catch-ups at once (app opened while pull-to-refresh runs) would read the same messages twice. */
    private val catchUpLock = Mutex()

    companion object {
        private const val DAY_MS = 24 * 60 * 60 * 1000L

        /** Whole seconds, because some phones store the network timestamp with the milliseconds dropped. */
        fun smsSeed(sentAt: Long?, receivedAt: Long): String =
            if (sentAt != null && sentAt > 0) "sms-sent:${sentAt / 1000}" else "sms-recv:${receivedAt / 60_000}"
    }
}
