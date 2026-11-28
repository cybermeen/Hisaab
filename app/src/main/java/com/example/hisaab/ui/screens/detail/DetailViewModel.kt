package com.example.hisaab.ui.screens.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hisaab.HisaabApplication
import com.example.hisaab.data.model.AuditLogEntity
import com.example.hisaab.data.model.SourceEntity
import com.example.hisaab.data.model.TransactionEntity
import com.example.hisaab.data.repo.UndoToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DetailUiState(
    val loading: Boolean = true,
    val txn: TransactionEntity? = null,
    val source: SourceEntity? = null,
    val history: List<AuditLogEntity> = emptyList(),
    val mergedFrom: TransactionEntity? = null,
)

class DetailViewModel(private val app: HisaabApplication, private val txnId: String) : ViewModel() {
    private val dao get() = app.database.transactionDao()
    private val repo get() = app.repository

    val uiState: StateFlow<DetailUiState> = combine(
        dao.observe(txnId),
        app.database.sourceDao().observeAll(),
        app.database.auditLogDao().observeForTransaction(txnId),
        dao.observeMergedInto(txnId),
    ) { txn, sources, history, merged ->
        DetailUiState(false, txn, sources.firstOrNull { it.id == txn?.sourceId }, history, merged)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetailUiState())

    private fun run(message: String, block: suspend (TransactionEntity) -> UndoToken?) {
        val current = uiState.value.txn ?: return
        viewModelScope.launch(Dispatchers.IO) { app.undo.show(message, block(current)) }
    }

    fun changeCategory(category: String) {
        val current = uiState.value.txn ?: return
        if (category == current.category) return
        viewModelScope.launch(Dispatchers.IO) {
            app.undo.show("Category changed to $category", repo.setCategory(current, category))
            app.rulePrompts.offer(current.channel, current.merchant, category)
        }
    }

    fun setTransfer(on: Boolean) = run(if (on) "Marked as a transfer. It no longer counts as spending." else "Counted as spending again") { repo.setTransfer(it, on) }
    fun saveNote(note: String) {
        if (note != uiState.value.txn?.note) run("Note saved") { repo.setNote(it, note) }
    }
    fun confirm() = run("Added to your spending") { repo.confirm(it) }
    fun notMine() = run("Removed. It will not be counted.") { repo.reject(it) }
    /** The screen closes straight after, which clears this ViewModel, so the work runs in the app's scope instead. */
    fun delete() {
        val current = uiState.value.txn ?: return
        app.applicationScope.launch {
            app.undo.show("Deleted ${com.example.hisaab.util.Money.format(current.amountMinor)} · ${current.merchant}", repo.delete(current))
        }
    }
}

