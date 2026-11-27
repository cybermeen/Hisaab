package com.example.hisaab.ui.screens.onboarding

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hisaab.HisaabApplication
import com.example.hisaab.data.capture.SourceCatalog
import com.example.hisaab.data.model.SourceEntity
import com.example.hisaab.data.model.SourceType
import com.example.hisaab.data.model.TransactionEntity
import com.example.hisaab.data.model.TxnStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface SyncState {
    data object Idle : SyncState
    data object Running : SyncState
    data class Done(
        val total: Int,
        /** Source id to number of records found. */
        val perSource: Map<String, Int>,
        val clear: List<TransactionEntity>,
        val needReview: List<TransactionEntity>,
        val sources: Map<String, SourceEntity>,
    ) : SyncState
}

class OnboardingViewModel(private val app: HisaabApplication) : ViewModel() {
    private val _sync = MutableStateFlow<SyncState>(SyncState.Idle)
    val sync: StateFlow<SyncState> = _sync.asStateFlow()

    val permissions = app.captureMonitor.permissions

    /** The banks and wallets Hisaab reads. There is no picker: all are read, plus any bank sender found later. */
    val banks = SourceCatalog.all.filter { it.type == SourceType.BANK }
    val wallets = SourceCatalog.all.filter { it.type == SourceType.WALLET }

    init { reload() }

    /** Starting (or starting over after "Delete all data") saves the built-in sources again. */
    fun reload() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { app.database.sourceDao().insertMissing(SourceCatalog.defaults()) }
            _sync.value = SyncState.Idle
        }
    }

    fun refreshPermissions() = app.captureMonitor.refresh()

    /** Reads the inbox for the last 24 hours and summarises what it found (S6). */
    fun runFirstSync() {
        if (_sync.value !is SyncState.Idle) return
        _sync.value = SyncState.Running
        viewModelScope.launch(Dispatchers.IO) {
            val startedAt = System.currentTimeMillis()
            app.captureEngine.catchUp(since = startedAt - 24 * 60 * 60 * 1000L)
            val captured = app.database.transactionDao().capturedSince(startedAt - 24 * 60 * 60 * 1000L)
            val (clear, review) = captured.partition { it.status == TxnStatus.CONFIRMED }
            _sync.value = SyncState.Done(
                total = captured.size,
                perSource = captured.groupingBy { it.sourceId }.eachCount(),
                clear = clear,
                needReview = review,
                sources = app.database.sourceDao().getAll().associateBy { it.id },
            )
            // Then read up to six months of older alerts in the background, so Insights has history from day one.
            app.applicationScope.launch {
                runCatching { app.captureEngine.backfillOnce() }.getOrNull()?.let { added ->
                    if (added > 0) app.undo.show("Read $added older transaction${if (added == 1) "" else "s"} for Insights.")
                }
            }
        }
    }

    fun finish() = app.settings.setOnboardingComplete(true)

    /** Phone-specific steps for letting Android keep capture alive in the background (S5). */
    fun deviceSteps(): DeviceSteps = deviceStepsFor(Build.MANUFACTURER.orEmpty())
}

data class DeviceSteps(val title: String, val steps: List<String>, val detected: Boolean)

/** Menu names differ by maker and Android version, so these are examples, as the screen says. */
fun deviceStepsFor(manufacturer: String): DeviceSteps = when (manufacturer.lowercase()) {
    "samsung" -> DeviceSteps(
        "Samsung · One UI",
        listOf("Open Settings, then Battery", "Choose Background usage limits", "Open Never auto sleeping apps", "Tap + and add Hisaab"),
        true,
    )
    "xiaomi", "redmi", "poco" -> DeviceSteps(
        "Xiaomi · MIUI / HyperOS",
        listOf("Open Settings, then Apps, then Manage apps", "Open Hisaab, then Autostart: turn on", "Open Battery saver, choose No restrictions"),
        true,
    )
    "oppo", "realme", "oneplus" -> DeviceSteps(
        "${manufacturer.replaceFirstChar { it.uppercase() }} · ColorOS",
        listOf("Open Settings, then Battery", "Open App battery management, then Hisaab", "Turn on Allow background activity"),
        true,
    )
    "vivo", "iqoo" -> DeviceSteps(
        "Vivo · Funtouch OS",
        listOf("Open Settings, then Battery", "Open Background power consumption", "Find Hisaab and choose Allow"),
        true,
    )
    "huawei", "honor" -> DeviceSteps(
        "${manufacturer.replaceFirstChar { it.uppercase() }} · EMUI / MagicOS",
        listOf("Open Settings, then Apps, then App launch", "Find Hisaab and turn off Manage automatically", "Turn on all three: Auto-launch, Secondary launch, Run in background"),
        true,
    )
    else -> DeviceSteps(
        "Your phone",
        listOf("Open Settings, then Apps, then Hisaab", "Open Battery", "Choose Unrestricted or Don't optimise"),
        false,
    )
}
