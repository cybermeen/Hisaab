package com.example.hisaab.ui.screens.settings

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hisaab.HisaabApplication
import com.example.hisaab.data.capture.CaptureStatusInfo
import com.example.hisaab.data.capture.OwnAccounts
import com.example.hisaab.data.export.CsvExporter
import com.example.hisaab.data.model.SourceType
import com.example.hisaab.data.seed.DemoData
import com.example.hisaab.data.seed.DevTools
import com.example.hisaab.util.Months
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsViewModel(private val app: HisaabApplication) : ViewModel() {
    private val stateIn = SharingStarted.WhileSubscribed(5_000)

    val showPaisa = app.settings.showPaisa
    val appLockEnabled = app.settings.appLockEnabled
    val permissions = app.captureMonitor.permissions
    val status = app.captureMonitor.status.stateIn(viewModelScope, stateIn, CaptureStatusInfo())
    val sources = app.database.sourceDao().observeAll().stateIn(viewModelScope, stateIn, emptyList())
    val lastCaptureAt = app.database.transactionDao().observeLastCaptureAt().stateIn(viewModelScope, stateIn, null)
    val budgets = app.database.budgetDao().observeForMonth(Months.containing(System.currentTimeMillis()).key)
        .stateIn(viewModelScope, stateIn, emptyList())

    val aiReader = app.settings.aiReader
    val aiReaderAvailable get() = app.aiReaderAvailable
    val readPastMessages = app.settings.readPastMessages

    fun setAiReader(on: Boolean) = app.settings.setAiReader(on && app.aiReaderAvailable)

    fun setReadPastMessages(on: Boolean) {
        app.settings.setReadPastMessages(on)
        if (!on) {
            app.undo.show("Only new messages are read from now. Records already added stay.")
            return
        }
        app.applicationScope.launch {
            runCatching { app.captureEngine.backfillOnce() }.getOrNull()?.let { added ->
                app.undo.show("Read $added older transaction${if (added == 1) "" else "s"}.")
            }
        }
    }

    val isDebugBuild get() = app.isDebugBuild
    val capturePaused = app.settings.capturePaused
    val versionName: String
        get() = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull().orEmpty()

    fun refreshPermissions() = app.captureMonitor.refresh()

    fun setShowPaisa(show: Boolean) = app.settings.setShowPaisa(show)

    /** Settings > Your name: the user's name as their bank writes it, other spellings after commas. */
    val ownerNames = app.settings.ownerNames
    fun setOwnerNames(raw: String) {
        app.settings.setOwnerNames(raw)
        viewModelScope.launch(Dispatchers.IO) {
            val marked = app.repository.markOwnTransfers(OwnAccounts.parse(raw))
            if (marked > 0) app.undo.show("$marked past transfer${if (marked == 1) "" else "s"} marked as between your own accounts.")
        }
    }
    fun setAppLock(enabled: Boolean) = app.settings.setAppLockEnabled(enabled)

    fun setCapturePaused(paused: Boolean) = app.settings.setCapturePaused(paused)

    /** Deletes every transaction, source, rule and setting, then the app starts from the welcome screen again. */
    fun deleteEverything(done: () -> Unit) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                app.database.clearAllTables()
                app.settings.resetAll()
            }
            app.undo.dismiss()
            app.rulePrompts.dismiss()
            done()
        }
    }

    fun export(resolver: ContentResolver, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val all = app.database.transactionDao().getAll()
            val written = runCatching {
                resolver.openOutputStream(uri)?.use { CsvExporter.write(all, it) } != null
            }.getOrDefault(false)
            app.undo.show(if (written) "${all.size} transactions exported" else "Couldn't save the file. Try another location.")
        }
    }

    fun loadDemo() {
        viewModelScope.launch(Dispatchers.IO) {
            val empty = app.database.transactionDao().count() == 0
            if (empty) DemoData.seedIfEmpty(app.database)
            app.undo.show(if (empty) "Demo data loaded" else "Demo data loads only into an empty ledger")
        }
    }

    fun addForecastSamples() {
        viewModelScope.launch(Dispatchers.IO) {
            DevTools.addForecastSamples(app)
            app.undo.show("Forecast samples added. See Insights.")
        }
    }

    fun addTestSources() {
        viewModelScope.launch(Dispatchers.IO) {
            DevTools.addTestSources(app)
            app.undo.show("Test wallet added. See Notes for the adb command.")
        }
    }

    fun simulate() {
        viewModelScope.launch(Dispatchers.IO) {
            DevTools.simulateMessages(app)
            app.undo.show("Sample messages processed")
        }
    }
}
