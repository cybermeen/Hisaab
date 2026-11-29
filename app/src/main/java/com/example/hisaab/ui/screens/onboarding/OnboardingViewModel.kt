package com.example.hisaab.ui.screens.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hisaab.HisaabApplication
import com.example.hisaab.data.capture.SourceCatalog
import com.example.hisaab.data.model.SourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class OnboardingViewModel(private val app: HisaabApplication) : ViewModel() {
    val permissions = app.captureMonitor.permissions

    /** Every bank and wallet, with whether it is switched on. All start on; set-up and Settings can switch any off. */
    val sources = app.database.sourceDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val readPastMessages = app.settings.readPastMessages
    val aiReader = app.settings.aiReader
    val aiReaderAvailable get() = app.aiReaderAvailable

    init { reload() }

    /** Saves the built-in sources, also after "Delete all data". */
    fun reload() {
        viewModelScope.launch(Dispatchers.IO) { app.database.sourceDao().insertMissing(SourceCatalog.defaults()) }
    }

    fun setReadPastMessages(on: Boolean) = app.settings.setReadPastMessages(on)
    fun setAiReader(on: Boolean) = app.settings.setAiReader(on)

    fun refreshPermissions() {
        app.captureMonitor.refresh()
        // "New messages only" counts from the moment something is first allowed.
        permissions.value.let { if (it.smsGranted || it.notificationAccessGranted) app.settings.captureFrom() }
    }

    /** "Cash only": nothing is read, and set-up is finished. Settings can switch things on later. */
    fun useCashOnly(done: () -> Unit) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val dao = app.database.sourceDao()
                dao.insertMissing(SourceCatalog.defaults())
                dao.getAll().filter { it.type != SourceType.CASH }.forEach { dao.setEnabled(it.id, false) }
            }
            app.settings.setReadNewSenders(false)
            app.settings.setReadPastMessages(false)
            app.settings.setAiReader(false)
            app.settings.setOnboardingComplete(true)
            done()
        }
    }

    /** Finishes set-up straight away and reads the messages in the background, so there is no waiting screen. */
    fun start(done: () -> Unit) {
        app.settings.setOnboardingComplete(true)
        app.applicationScope.launch(Dispatchers.IO) {
            val since = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
            runCatching {
                app.captureEngine.catchUp(since = since)
                val found = app.database.transactionDao().capturedSince(since).size
                // Older alerts too, if asked for, so Insights has history.
                val older = app.captureEngine.backfillOnce() ?: 0
                val total = found + older
                if (total > 0) app.undo.show("Found $total payment${if (total == 1) "" else "s"}")
            }
        }
        done()
    }
}
