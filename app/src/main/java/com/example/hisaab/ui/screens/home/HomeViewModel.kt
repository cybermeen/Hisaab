package com.example.hisaab.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hisaab.HisaabApplication
import com.example.hisaab.data.capture.CaptureStatus
import com.example.hisaab.data.capture.CaptureStatusInfo
import com.example.hisaab.data.db.CategoryTotal
import com.example.hisaab.data.db.ExcludedTotal
import com.example.hisaab.data.model.BudgetEntity
import com.example.hisaab.data.model.Categories
import com.example.hisaab.data.model.CaptureEventEntity
import com.example.hisaab.data.model.SourceEntity
import com.example.hisaab.data.model.TransactionEntity
import com.example.hisaab.ui.components.TransactionRowData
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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class CategoryRowData(val name: String, val amountMinor: Long, val fraction: Float)

data class MonthOption(val range: MonthRange, val label: String)

data class HomeUiState(
    val loading: Boolean = true,
    val month: MonthRange,
    val monthLabel: String = "",
    val monthOptions: List<MonthOption> = emptyList(),
    val isCurrentMonth: Boolean = true,
    val hasAnyTransactions: Boolean = false,
    val spentMinor: Long = 0,
    /** Null when no budget has been set for this month. */
    val budgetMinor: Long? = null,
    val dayOfMonth: Int = 1,
    val daysInMonth: Int = 30,
    val excluded: ExcludedTotal = ExcludedTotal(0, 0),
    val categories: List<CategoryRowData> = emptyList(),
    val recent: List<TransactionRowData> = emptyList(),
    val captureStatus: CaptureStatus = CaptureStatus.NOT_SET_UP,
    val lastCaptureAt: Long? = null,
    /** Name of the source behind a message that could not be read and has not been dismissed (7.2 case 2). */
    val unreadableFrom: String? = null,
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
            monthLabel = monthLabel(month.start),
            monthOptions = monthOptions(now),
            isCurrentMonth = isCurrent,
            hasAnyTransactions = visibleCount > 0,
            spentMinor = spent,
            budgetMinor = budgets.firstOrNull { it.category == BudgetEntity.OVERALL }?.amountMinor,
            dayOfMonth = if (isCurrent) Calendar.getInstance().get(Calendar.DAY_OF_MONTH) else daysInMonth,
            daysInMonth = daysInMonth,
            excluded = excluded,
            categories = categoryRows(categoryTotals),
            recent = recent.map { it.toRowData(sourceById, now) },
            captureStatus = capture.status.overall,
            lastCaptureAt = capture.lastAt,
            unreadableFrom = capture.unread?.let { sourceById[it.sourceId]?.displayName ?: it.sourceId },
            recentCategories = capture.recentCategories.distinct().let { used ->
                (used + Categories.all).distinct().take(Categories.all.size)
            },
        )
    }

    /** At most five named categories by amount, then Other last (IR11). Missing categories count as Other. */
    private fun categoryRows(totals: List<CategoryTotal>): List<CategoryRowData> {
        val byName = totals
            .groupBy { it.category ?: Categories.OTHER }
            .mapValues { (_, rows) -> rows.sumOf { it.totalMinor } }
            .filterValues { it > 0 }
        val named = byName.filterKeys { it != Categories.OTHER }.entries.sortedByDescending { it.value }
        val top = named.take(MAX_NAMED_CATEGORIES)
        val other = (byName[Categories.OTHER] ?: 0) + named.drop(MAX_NAMED_CATEGORIES).sumOf { it.value }

        val rows = top.map { it.key to it.value } + if (other > 0) listOf(Categories.OTHER to other) else emptyList()
        val largest = rows.maxOfOrNull { it.second } ?: return emptyList()
        return rows.map { (name, amount) -> CategoryRowData(name, amount, amount.toFloat() / largest) }
    }

    private fun monthOptions(now: Long): List<MonthOption> {
        val calendar = Calendar.getInstance().apply { timeInMillis = now }
        return (0 until MONTH_OPTIONS).map {
            val range = Months.range(calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH))
            calendar.add(Calendar.MONTH, -1)
            MonthOption(range, monthLabel(range.start))
        }
    }

    private fun monthLabel(timeMillis: Long): String =
        SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date(timeMillis))

    companion object {
        private const val RECENT_LIMIT = 5
        private const val MAX_NAMED_CATEGORIES = 5
        private const val MONTH_OPTIONS = 12
        private const val DAY_MILLIS = 24 * 60 * 60 * 1000L
    }
}
