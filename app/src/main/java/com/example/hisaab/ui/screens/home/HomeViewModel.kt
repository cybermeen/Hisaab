package com.example.hisaab.ui.screens.home

import com.example.hisaab.ui.components.CategoryBar
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hisaab.HisaabApplication
import com.example.hisaab.data.capture.CaptureStatus
import com.example.hisaab.data.capture.CaptureStatusInfo
import com.example.hisaab.data.db.CategoryTotal
import com.example.hisaab.data.insights.BudgetStatus
import com.example.hisaab.data.db.ExcludedTotal
import com.example.hisaab.data.model.BudgetEntity
import com.example.hisaab.data.model.Categories
import com.example.hisaab.data.model.CaptureEventEntity
import com.example.hisaab.data.model.SourceEntity
import com.example.hisaab.data.model.TransactionEntity
import com.example.hisaab.ui.components.TransactionRowData
import com.example.hisaab.ui.components.monthLabel
import com.example.hisaab.ui.components.toRowData
import com.example.hisaab.util.MonthRange
import com.example.hisaab.util.Months
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

/** One of the top categories on Home. [share] is its part of the month's spending, 0 to 1. */
data class CategoryRowData(val name: String, val amountMinor: Long, val share: Float, val nearLimit: Boolean, val overMinor: Long? = null)

/** An unreadable message and whatever could still be understood from it, for the manual form. */
data class UnreadableInfo(val sourceId: String, val sourceName: String, val amountMinor: Long?, val merchant: String?, val messageAt: Long?, val isTest: Boolean = false)

data class HomeUiState(
    val loading: Boolean = true,
    val month: MonthRange,
    val monthLabel: String = "",
    val isCurrentMonth: Boolean = true,
    val hasAnyTransactions: Boolean = false,
    val spentMinor: Long = 0,
    /** Null when no budget has been set for this month. */
    val budgetMinor: Long? = null,
    val dayOfMonth: Int = 1,
    val daysInMonth: Int = 30,
    val excluded: ExcludedTotal = ExcludedTotal(0, 0),
    val categories: List<CategoryRowData> = emptyList(),
    /** Every category with spending, for the "Where your money went" bars at the bottom. */
    val breakdown: List<CategoryBar> = emptyList(),
    val recent: List<TransactionRowData> = emptyList(),
    val captureStatus: CaptureStatus = CaptureStatus.NOT_SET_UP,
    val lastCaptureAt: Long? = null,
    /** A message that could not be read and has not been dismissed (7.2 case 2). */
    val unreadable: UnreadableInfo? = null,
    val recentCategories: List<String> = emptyList(),
)

private data class CaptureBits(
    val sources: List<SourceEntity>,
    val lastAt: Long?,
    val status: CaptureStatusInfo,
    val unread: CaptureEventEntity?,
    val recentCategories: List<String>,
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(private val app: HisaabApplication) : ViewModel() {
    private val selectedMonth = MutableStateFlow(Months.containing(System.currentTimeMillis()))

    val uiState: StateFlow<HomeUiState> = selectedMonth
        .flatMapLatest { month -> stateFor(month) }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState(month = selectedMonth.value))

    fun selectMonth(month: MonthRange) {
        selectedMonth.value = month
    }

    /** Sets, changes or (with null) removes one category's budget for the month on screen. */
    fun setCategoryBudget(category: String, minor: Long?) {
        val month = selectedMonth.value
        viewModelScope.launch(Dispatchers.IO) {
            val dao = app.database.budgetDao()
            val old = dao.get(month.key, category)?.amountMinor
            if (minor == null) dao.delete(month.key, category) else dao.upsert(BudgetEntity(month.key, category, minor))
            val restore = suspend { if (old != null) dao.upsert(BudgetEntity(month.key, category, old)) else dao.delete(month.key, category) }
            app.undo.show(
                if (minor == null) "$category budget removed" else "$category budget set to ${com.example.hisaab.util.Money.format(minor)}",
                com.example.hisaab.data.repo.UndoToken(restore = restore),
            )
        }
    }

    fun dismissUnreadable() {
        viewModelScope.launch(Dispatchers.IO) { app.database.captureEventDao().acknowledgeUnreadable() }
    }

    private fun stateFor(month: MonthRange) = run {
        val db = app.database
        val tx = db.transactionDao()

        val totals = combine(
            tx.observeSpent(month.start, month.end),
            tx.observeCategoryTotals(month.start, month.end),
            tx.observeExcluded(month.start, month.end),
        ) { spent, categoryTotals, excluded -> Triple(spent, categoryTotals, excluded) }

        val lists = combine(
            tx.observeRecentConfirmed(month.start, month.end, RECENT_LIMIT),
            db.budgetDao().observeForMonth(month.key),
            tx.observeVisibleCount(month.start, month.end),
        ) { recent, budgets, count -> Triple(recent, budgets, count) }

        val capture = combine(
            db.sourceDao().observeAll(),
            tx.observeLastCaptureAt(),
            app.captureMonitor.status,
            db.captureEventDao().observeUnreadPrompt(System.currentTimeMillis() - DAY_MILLIS),
            tx.observeRecentCategories(),
        ) { sources, lastAt, status, unread, categories -> CaptureBits(sources, lastAt, status, unread, categories) }

        combine(totals, lists, capture) { (spent, categoryTotals, excluded), (recent, budgets, count), bits ->
            buildState(month, spent, categoryTotals, excluded, recent, budgets, count, bits)
        }
    }

    private fun buildState(
        month: MonthRange,
        spent: Long,
        categoryTotals: List<CategoryTotal>,
        excluded: ExcludedTotal,
        recent: List<TransactionEntity>,
        budgets: List<BudgetEntity>,
        visibleCount: Int,
        capture: CaptureBits,
    ): HomeUiState {
        val now = System.currentTimeMillis()
        val isCurrent = month.key == Months.containing(now).key
        val calendar = Calendar.getInstance().apply { timeInMillis = month.start }
        val daysInMonth = calendar.getActualMaximum(Calendar.DAY_OF_MONTH)
        val sourceById = capture.sources.associateBy { it.id }

        return HomeUiState(
            loading = false,
            month = month,
            monthLabel = monthLabel(month),
            isCurrentMonth = isCurrent,
            hasAnyTransactions = visibleCount > 0,
            spentMinor = spent,
            budgetMinor = budgets.firstOrNull { it.category == BudgetEntity.OVERALL }?.amountMinor,
            dayOfMonth = if (isCurrent) Calendar.getInstance().get(Calendar.DAY_OF_MONTH) else daysInMonth,
            daysInMonth = daysInMonth,
            excluded = excluded,
            categories = topCategories(categoryTotals, spent, budgets),
            breakdown = breakdown(categoryTotals, spent, budgets),
            recent = recent.map { it.toRowData(sourceById, now) },
            captureStatus = capture.status.overall,
            lastCaptureAt = capture.lastAt,
            unreadable = capture.unread?.let {
                UnreadableInfo(it.sourceId, sourceById[it.sourceId]?.displayName ?: it.sourceId, it.partialAmountMinor, it.partialMerchant, it.messageAt, "test message" in it.detail)
            },
            recentCategories = capture.recentCategories.distinct().let { used ->
                (used + Categories.all).distinct().take(Categories.all.size)
            },
        )
    }

    private fun breakdown(totals: List<CategoryTotal>, spent: Long, budgets: List<BudgetEntity>): List<CategoryBar> {
        val overall = budgets.firstOrNull { it.category == BudgetEntity.OVERALL }?.amountMinor
        return totals.groupBy { it.category ?: Categories.OTHER }
            .mapValues { (_, rows) -> rows.sumOf { it.totalMinor } }
            .filterValues { it > 0 }
            .entries.sortedByDescending { it.value }
            .map { (name, amount) ->
                val own = budgets.firstOrNull { it.category == name }?.amountMinor
                val over = BudgetStatus.overBy(amount, own, spent, overall)
                CategoryBar(name, amount, BudgetStatus.isNearLimit(amount, own, spent, overall) && over == null, own, over)
            }
    }

    /** The three biggest categories; the rest are on Insights. Missing categories count as Other. */
    private fun topCategories(totals: List<CategoryTotal>, spent: Long, budgets: List<BudgetEntity>): List<CategoryRowData> {
        val overall = budgets.firstOrNull { it.category == BudgetEntity.OVERALL }?.amountMinor
        val byName = totals
            .groupBy { it.category ?: Categories.OTHER }
            .mapValues { (_, rows) -> rows.sumOf { it.totalMinor } }
            .filterValues { it > 0 }
        return byName.entries.sortedByDescending { it.value }.take(TOP_CATEGORIES).map { (name, amount) ->
            val own = budgets.firstOrNull { it.category == name }?.amountMinor
            val over = BudgetStatus.overBy(amount, own, spent, overall)
            CategoryRowData(name, amount, if (spent > 0) amount.toFloat() / spent else 0f, BudgetStatus.isNearLimit(amount, own, spent, overall) && over == null, over)
        }
    }

    companion object {
        private const val RECENT_LIMIT = 5
        private const val TOP_CATEGORIES = 3
        private const val DAY_MILLIS = 24 * 60 * 60 * 1000L
    }
}
