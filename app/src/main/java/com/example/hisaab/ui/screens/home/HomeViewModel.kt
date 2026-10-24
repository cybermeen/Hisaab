package com.example.hisaab.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.hisaab.HisaabApplication
import com.example.hisaab.data.db.CategoryTotal
import com.example.hisaab.data.db.ExcludedTotal
import com.example.hisaab.data.model.BudgetEntity
import com.example.hisaab.data.model.Categories
import com.example.hisaab.data.model.SourceEntity
import com.example.hisaab.data.model.SourceType
import com.example.hisaab.data.model.TransactionEntity
import com.example.hisaab.ui.components.TransactionRowData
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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** What the capture engine is doing. Only the first two are produced until capture exists (step 5). */
enum class CaptureStatus { ACTIVE, NOT_SET_UP, PAUSED, DISCONNECTED }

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
    val lastCaptureText: String? = null,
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
        ) { sources, lastCaptureAt -> sources to lastCaptureAt }

        combine(totals, lists, capture) { (spent, categoryTotals, excluded), (recent, budgets, count), (sources, lastAt) ->
            buildState(month, spent, categoryTotals, excluded, recent, budgets, count, sources, lastAt)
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
        sources: List<SourceEntity>,
        lastCaptureAt: Long?,
    ): HomeUiState {
        val now = System.currentTimeMillis()
        val current = Months.containing(now)
        val isCurrent = month.key == current.key
        val calendar = Calendar.getInstance().apply { timeInMillis = month.start }
        val daysInMonth = calendar.getActualMaximum(Calendar.DAY_OF_MONTH)
        val sourceById = sources.associateBy { it.id }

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
            recent = recent.map { it.toRow(sourceById[it.sourceId], now) },
            // Real capture arrives in step 5. Debug builds show the demo state so the Figma can be checked.
            captureStatus = if (app.isDebugBuild) CaptureStatus.ACTIVE else CaptureStatus.NOT_SET_UP,
            lastCaptureText = lastCaptureAt?.let { relativeTime(it, now) },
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

    private fun TransactionEntity.toRow(source: SourceEntity?, now: Long): TransactionRowData {
        val sourceLabel = when (source?.type) {
            SourceType.BANK -> "Bank SMS"
            SourceType.CASH -> "Cash"
            else -> source?.displayName ?: "Unknown source"
        }
        return TransactionRowData(
            txnId = txnId,
            merchant = merchant,
            amountMinor = amountMinor,
            direction = direction,
            subtitle = "${timeText(occurredAt, now)} · $sourceLabel",
            category = category,
        )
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

    /** "15:20" for today, "24 Oct · 15:20" otherwise. */
    private fun timeText(timeMillis: Long, now: Long): String {
        val sameDay = Calendar.getInstance().apply { timeInMillis = timeMillis }.get(Calendar.DAY_OF_YEAR) ==
            Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.DAY_OF_YEAR) &&
            now - timeMillis < DAY_MILLIS
        val clock = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timeMillis))
        return if (sameDay) clock else "${SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(timeMillis))} · $clock"
    }

    private fun relativeTime(timeMillis: Long, now: Long): String {
        val minutes = (now - timeMillis) / 60_000
        return when {
            minutes < 1 -> "just now"
            minutes < 60 -> "$minutes min ago"
            minutes < 24 * 60 -> "${minutes / 60} h ago"
            else -> SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(timeMillis))
        }
    }

    companion object {
        private const val RECENT_LIMIT = 5
        private const val MAX_NAMED_CATEGORIES = 5
        private const val MONTH_OPTIONS = 12
        private const val DAY_MILLIS = 24 * 60 * 60 * 1000L

        val Factory = viewModelFactory {
            initializer { HomeViewModel(this[APPLICATION_KEY] as HisaabApplication) }
        }
    }
}
