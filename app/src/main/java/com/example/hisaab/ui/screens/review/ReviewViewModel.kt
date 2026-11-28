package com.example.hisaab.ui.screens.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hisaab.HisaabApplication
import com.example.hisaab.data.model.ReviewReason
import com.example.hisaab.data.model.SourceEntity
import com.example.hisaab.data.model.TransactionEntity
import com.example.hisaab.data.model.TxnStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ReviewUiState(
    val loading: Boolean = true,
    val sources: Map<String, SourceEntity> = emptyMap(),
    val items: List<TransactionEntity> = emptyList(),
) {
    val totalMinor get() = items.sumOf { it.amountMinor }
}

/** S14: items that are kept out of the totals until the user decides (FR6). */
class ReviewViewModel(private val app: HisaabApplication) : ViewModel() {
    val uiState: StateFlow<ReviewUiState> = combine(
        app.database.transactionDao().observeNeedingReview(),
        app.database.sourceDao().observeAll(),
    ) { items, sources -> ReviewUiState(false, sources.associateBy { it.id }, items) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReviewUiState())

    /** Confirms [txn]; a [category] picked on the card (missing, or replacing a suggestion) is applied in the same step. */
    fun confirm(txn: TransactionEntity, category: String? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val canChange = txn.category == null || txn.reviewReason == ReviewReason.CATEGORY_GUESSED
            val withCategory = if (category != null && canChange) txn.copy(category = category) else txn
            val token = app.repository.applyEdit(txn, withCategory.copy(status = TxnStatus.CONFIRMED, reviewReason = null))
            app.undo.show("Added to your spending", token)
            // A category the user chose, or accepted from the AI reader, can be remembered for next time.
            val chosen = withCategory.category
            val decided = chosen != txn.category || txn.reviewReason == ReviewReason.CATEGORY_GUESSED
            val namesPayee = txn.reviewReason != ReviewReason.MERCHANT_MISSING && txn.reviewReason != ReviewReason.CASH_WITHDRAWAL
            if (chosen != null && decided && namesPayee) app.rulePrompts.offer(txn.channel, txn.merchant, chosen)
        }
    }

    fun notMine(txn: TransactionEntity) {
        viewModelScope.launch(Dispatchers.IO) { app.undo.show("Removed. It will not be counted.", app.repository.reject(txn)) }
    }
}
