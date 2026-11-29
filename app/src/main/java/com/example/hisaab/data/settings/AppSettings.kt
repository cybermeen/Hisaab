package com.example.hisaab.data.settings

import android.content.Context
import com.example.hisaab.util.Money
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Light or dark. Not every phone offers a dark setting of its own, so it can also be picked here. */
enum class Look(val label: String) {
    PHONE("System default"), LIGHT("Light"), DARK("Dark");

    fun isDark(phoneIsDark: Boolean) = this == DARK || (this == PHONE && phoneIsDark)
}

/** Small user preferences. Display and switches only: nothing here changes how money is stored. */
class AppSettings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("hisaab_settings", Context.MODE_PRIVATE)

    private val _showPaisa = MutableStateFlow(prefs.getBoolean(KEY_SHOW_PAISA, true)).also { Money.displayPaisa = it.value }

    /** On by default, so "Rs 1,250.00" and "Rs 1,250.50" always look alike. Off shows whole rupees only. */
    val showPaisa: StateFlow<Boolean> = _showPaisa.asStateFlow()

    fun setShowPaisa(show: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_PAISA, show).apply()
        Money.displayPaisa = show
        _showPaisa.value = show
    }

    private val _look = MutableStateFlow(Look.entries.firstOrNull { it.name == prefs.getString(KEY_LOOK, null) } ?: Look.PHONE)
    val look: StateFlow<Look> = _look.asStateFlow()

    fun setLook(look: Look) {
        prefs.edit().putString(KEY_LOOK, look.name).apply()
        _look.value = look
    }

    private val _onboardingComplete = MutableStateFlow(prefs.getBoolean(KEY_ONBOARDING, false))
    val onboardingComplete: StateFlow<Boolean> = _onboardingComplete.asStateFlow()

    fun setOnboardingComplete(done: Boolean) {
        prefs.edit().putBoolean(KEY_ONBOARDING, done).apply()
        _onboardingComplete.value = done
    }

    private val _capturePaused = MutableStateFlow(prefs.getBoolean(KEY_PAUSED, false))

    /** The Settings "Pause capture" switch (FR17). While on, no message is read. */
    val capturePaused: StateFlow<Boolean> = _capturePaused.asStateFlow()

    fun setCapturePaused(paused: Boolean) {
        prefs.edit().putBoolean(KEY_PAUSED, paused).apply()
        _capturePaused.value = paused
    }

    private val _appLock = MutableStateFlow(prefs.getBoolean(KEY_APP_LOCK, false))
    val appLockEnabled: StateFlow<Boolean> = _appLock.asStateFlow()

    fun setAppLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_APP_LOCK, enabled).apply()
        _appLock.value = enabled
    }

    /** When the inbox was last read for messages that arrived while the app was not running (NFR5). */
    var lastCatchUpAt: Long
        get() = prefs.getLong(KEY_CATCH_UP, 0L)
        set(value) = prefs.edit().putLong(KEY_CATCH_UP, value).apply()

    /** True once the one-time read of older SMS history has run (see CaptureEngine.backfillOnce). */
    var backfillDone: Boolean
        get() = prefs.getBoolean(KEY_BACKFILL, false)
        set(value) = prefs.edit().putBoolean(KEY_BACKFILL, value).apply()

    private val _aiReader = MutableStateFlow(prefs.getBoolean(KEY_AI_READER, false))

    /** Whether bank and wallet alerts may be sent to the online AI reader. Off until the user turns it on. */
    val aiReader: StateFlow<Boolean> = _aiReader.asStateFlow()

    fun setAiReader(on: Boolean) {
        prefs.edit().putBoolean(KEY_AI_READER, on).apply()
        _aiReader.value = on
    }

    private val _readPastMessages = MutableStateFlow(prefs.getBoolean(KEY_READ_PAST, false))

    /** Whether messages that arrived before the user allowed capture may be read. Off: only new ones. */
    val readPastMessages: StateFlow<Boolean> = _readPastMessages.asStateFlow()

    fun setReadPastMessages(on: Boolean) {
        val editor = prefs.edit().putBoolean(KEY_READ_PAST, on)
        // Turning it off starts the "new messages only" period now; turning it on lets the history read run again.
        if (!on && _readPastMessages.value) editor.putLong(KEY_CAPTURE_FROM, System.currentTimeMillis())
        if (on) editor.putBoolean(KEY_BACKFILL, false)
        editor.apply()
        _readPastMessages.value = on
    }

    /** When "new messages only" starts counting. Set the first time it is asked for. */
    fun captureFrom(): Long {
        val saved = prefs.getLong(KEY_CAPTURE_FROM, 0L)
        if (saved > 0) return saved
        // An install that was already catching up keeps reading from where it was.
        val start = lastCatchUpAt.takeIf { it > 0 } ?: System.currentTimeMillis()
        prefs.edit().putLong(KEY_CAPTURE_FROM, start).apply()
        return start
    }

    private val _readNewSenders = MutableStateFlow(prefs.getBoolean(KEY_NEW_SENDERS, true))

    /** Whether a bank SMS sender seen for the first time is read. */
    val readNewSenders: StateFlow<Boolean> = _readNewSenders.asStateFlow()

    fun setReadNewSenders(on: Boolean) {
        prefs.edit().putBoolean(KEY_NEW_SENDERS, on).apply()
        _readNewSenders.value = on
    }

    /** When capture first stopped working (a permission was taken away); 0 while it is working. */
    var captureIssueSince: Long
        get() = prefs.getLong(KEY_ISSUE_SINCE, 0L)
        set(value) = prefs.edit().putLong(KEY_ISSUE_SINCE, value).apply()

    private val _ownerNames = MutableStateFlow(prefs.getString(KEY_OWNER_NAMES, "").orEmpty())

    /**
     * The user's own name as their bank writes it (other spellings after commas). Transfers to or from it are moves
     * between their own accounts, and it is masked before a message is sent to the online reader.
     */
    val ownerNames: StateFlow<String> = _ownerNames.asStateFlow()

    fun setOwnerNames(raw: String) {
        val clean = raw.trim()
        prefs.edit().putString(KEY_OWNER_NAMES, clean).apply()
        _ownerNames.value = clean
    }

    private val _dismissedNotices = MutableStateFlow(prefs.getStringSet(KEY_DISMISSED, emptySet()).orEmpty().toSet())

    /** Home notices (late arrivals, possible duplicates) the user has already dismissed or answered. */
    val dismissedNotices: StateFlow<Set<String>> = _dismissedNotices.asStateFlow()

    fun dismissNotice(id: String) {
        val updated = (_dismissedNotices.value + id).toList().takeLast(200).toSet()
        prefs.edit().putStringSet(KEY_DISMISSED, updated).apply()
        _dismissedNotices.value = updated
    }

    private val _tourSeen = MutableStateFlow(prefs.getBoolean(KEY_TOUR, false))

    /** Whether the first-time tips on Home have been shown or skipped. Settings can show them again. */
    val tourSeen: StateFlow<Boolean> = _tourSeen.asStateFlow()

    fun setTourSeen(seen: Boolean) {
        prefs.edit().putBoolean(KEY_TOUR, seen).apply()
        _tourSeen.value = seen
    }

    /** Wipes every preference. Used by "Delete all data". */
    fun resetAll() {
        prefs.edit().clear().apply()
        _showPaisa.value = true
        _onboardingComplete.value = false
        _capturePaused.value = false
        _appLock.value = false
        _dismissedNotices.value = emptySet()
        _ownerNames.value = ""
        _aiReader.value = false
        _readPastMessages.value = false
        _readNewSenders.value = true
        _tourSeen.value = false
        _look.value = Look.PHONE
    }

    private companion object {
        const val KEY_SHOW_PAISA = "show_paisa"
        const val KEY_ONBOARDING = "onboarding_complete"
        const val KEY_PAUSED = "capture_paused"
        const val KEY_APP_LOCK = "app_lock"
        const val KEY_CATCH_UP = "last_catch_up"
        const val KEY_ISSUE_SINCE = "capture_issue_since"
        const val KEY_DISMISSED = "dismissed_notices"
        const val KEY_OWNER_NAMES = "owner_names"
        const val KEY_BACKFILL = "backfill_done"
        const val KEY_AI_READER = "ai_reader"
        const val KEY_READ_PAST = "read_past_messages"
        const val KEY_CAPTURE_FROM = "capture_from"
        const val KEY_NEW_SENDERS = "read_new_senders"
        const val KEY_TOUR = "tour_seen"
        const val KEY_LOOK = "look"
    }
}
