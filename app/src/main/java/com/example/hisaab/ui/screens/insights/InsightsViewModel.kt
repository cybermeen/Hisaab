package com.example.hisaab.ui.screens.insights

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hisaab.HisaabApplication
import com.example.hisaab.data.capture.SourceCatalog
import com.example.hisaab.data.insights.BudgetStatus
import com.example.hisaab.data.insights.ForecastFigures
import com.example.hisaab.data.insights.Forecasts
import com.example.hisaab.data.insights.Insight
import com.example.hisaab.data.insights.InsightsEngine
import com.example.hisaab.data.insights.MonthFigures
import com.example.hisaab.data.insights.PatternDetector
import com.example.hisaab.data.insights.Payment
import com.example.hisaab.data.insights.PeriodKind
import com.example.hisaab.data.insights.SpendPeriod
import com.example.hisaab.data.insights.SpendingPeriods
import com.example.hisaab.data.insights.Upcoming
import com.example.hisaab.data.insights.UpcomingStatus
import com.example.hisaab.data.model.BudgetEntity
import com.example.hisaab.data.model.Categories
import com.example.hisaab.data.model.Direction
import com.example.hisaab.data.model.ReviewReason
import com.example.hisaab.data.model.TransactionEntity
import com.example.hisaab.data.model.TxnStatus
import com.example.hisaab.ui.components.TransactionRowData
import com.example.hisaab.ui.components.toRowData
import com.example.hisaab.util.Months
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/** What the user is looking at: how far back, which period, and the bar and category tapped. */
data class ChartChoice(
    val kind: PeriodKind = PeriodKind.MONTH,
    val anchor: Long = System.currentTimeMillis(),
    val customFrom: Long = SpendingPeriods.step(PeriodKind.HALF_YEAR, System.currentTimeMillis(), -1),
    val customTo: Long = System.currentTimeMillis(),
    val bar: Int? = null,
    val category: String? = null,
)

/** One category's share of what is on show. */
data class CategorySlice(val name: String, val amountMinor: Long, val percent: Int)

data class InsightsUiState(
    val loading: Boolean = true,
    val choice: ChartChoice = ChartChoice(),
    val period: SpendPeriod? = null,
    val canGoForward: Boolean = false,
    /** The total of the chosen bar, or of the whole period. */
    val totalMinor: Long = 0,
    val categories: List<CategorySlice> = emptyList(),
    /** The payments behind the chosen bar or category; empty until one is tapped. */
    val payments: List<TransactionRowData> = emptyList(),
    /** Plain-language observations and expected bills. About this month only. */
    val insights: List<Insight> = emptyList(),
    val upcoming: List<Upcoming> = emptyList(),
)

class InsightsViewModel(app: HisaabApplication) : ViewModel() {
    private val choice = MutableStateFlow(ChartChoice())

    val uiState = combine(
        choice,
        app.database.transactionDao().observeVisibleBetween(0L, Long.MAX_VALUE),
        app.database.sourceDao().observeAll(),
        app.database.budgetDao().observeForMonth(Months.containing(System.currentTimeMillis()).key),
    ) { chosen, all, sources, budgets ->
        val now = System.currentTimeMillis()
        // Spending is money out that is counted: confirmed, and not between the user's own accounts (FR6, FR20).
        val spending = all.filter { it.status == TxnStatus.CONFIRMED && !it.isTransfer && it.direction == Direction.DEBIT }
        val empty = SpendingPeriods.period(chosen.kind, chosen.anchor, now, spending.minOfOrNull { it.occurredAt }, chosen.customFrom, chosen.customTo)
        val period = SpendingPeriods.fill(empty, spending.map { it.toPayment() })
        val bar = chosen.bar?.let { period.buckets.getOrNull(it) }
        val shown = spending.filter { it.occurredAt >= (bar?.start ?: period.start) && it.occurredAt < (bar?.end ?: period.end) }
        val total = shown.sumOf { it.amountMinor }
        val categories = shown.groupBy { it.category ?: Categories.OTHER }
            .map { (name, rows) -> name to rows.sumOf { it.amountMinor } }
            .sortedByDescending { it.second }
            .map { (name, amount) -> CategorySlice(name, amount, if (total > 0) (amount * 100 / total).toInt() else 0) }
        val sourceById = sources.associateBy { it.id }
        val payments = if (bar == null && chosen.category == null) emptyList()
        else shown.filter { chosen.category == null || (it.category ?: Categories.OTHER) == chosen.category }
            .sortedByDescending { it.occurredAt }
            .map { it.toRowData(sourceById, now) }
        val (insights, upcoming) = thisMonth(all, budgets, now)
        InsightsUiState(
            loading = false,
            choice = chosen,
            period = period,
            canGoForward = SpendingPeriods.canStepForward(period, now),
            totalMinor = total,
            categories = categories,
            payments = payments,
            insights = insights,
            upcoming = upcoming,
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InsightsUiState())

    fun pickKind(kind: PeriodKind) = choice.update { it.copy(kind = kind, bar = null, category = null) }
    fun step(direction: Int) = choice.update { it.copy(anchor = SpendingPeriods.step(it.kind, it.anchor, direction), bar = null, category = null) }
    fun pickBar(index: Int?) = choice.update { it.copy(bar = index, category = null) }
    fun pickCategory(name: String) = choice.update { it.copy(category = if (it.category == name) null else name) }
    fun setCustomFrom(time: Long) = choice.update { it.copy(customFrom = time, bar = null, category = null) }
    fun setCustomTo(time: Long) = choice.update { it.copy(customTo = time, bar = null, category = null) }

    private fun TransactionEntity.toPayment() = Payment(merchant, category, amountMinor, occurredAt)

    /** This month's observations and expected bills, all worked out on the phone with plain rules (Forecasts). */
    private fun thisMonth(all: List<TransactionEntity>, budgets: List<BudgetEntity>, now: Long): Pair<List<Insight>, List<Upcoming>> {
        val month = Months.containing(now)
        val previous = Months.containing(month.start - 1)
        val history = all.filter { it.occurredAt >= month.start - HISTORY_MS && it.occurredAt < month.end }
        val rows = history.filter { it.occurredAt >= month.start }
        val counted = history.filter { it.status == TxnStatus.CONFIRMED && !it.isTransfer && it.direction == Direction.DEBIT }
        val monthCounted = counted.filter { it.occurredAt >= month.start }
        if (rows.isEmpty()) return emptyList<Insight>() to emptyList()
        fun totals(list: List<TransactionEntity>) = list.groupBy { it.category ?: Categories.OTHER }.mapValues { (_, r) -> r.sumOf { it.amountMinor } }
        val spent = monthCounted.sumOf { it.amountMinor }
        val byCategory = totals(monthCounted)
        val previousByCategory = totals(counted.filter { it.occurredAt >= previous.start && it.occurredAt < previous.end })
        val overall = budgets.firstOrNull { it.category == BudgetEntity.OVERALL }?.amountMinor
        val largest = monthCounted.maxByOrNull { it.amountMinor }
        val today = Calendar.getInstance().apply { timeInMillis = now }
        val dayOfMonth = today.get(Calendar.DAY_OF_MONTH)
        val daysInMonth = today.getActualMaximum(Calendar.DAY_OF_MONTH)
        val payments = counted.map { it.toPayment() }
        val monthDebits = payments.filter { it.at >= month.start }
        val credits = history.filter { it.status == TxnStatus.CONFIRMED && !it.isTransfer && it.direction == Direction.CREDIT }.map { it.toPayment() }
        val bills = Forecasts.upcoming(payments, now, income = false)
        val income = Forecasts.upcoming(credits, now, income = true)
        val billsDue = bills.filter { it.expectedAt < month.end }.sumOf { it.amountMinor }
        // Charges and cash count whether or not they have been cleared from Review yet.
        val visibleDebits = rows.filter { (it.status == TxnStatus.CONFIRMED || it.status == TxnStatus.UNCLEAR) && it.direction == Direction.DEBIT }
        val forecast = ForecastFigures(
            safePerDayMinor = overall?.let { Forecasts.safePerDay(it, spent, billsDue, dayOfMonth, daysInMonth) },
            breachDay = overall?.let { Forecasts.breachDay(spent, it, dayOfMonth, daysInMonth) },
            categoryBreaches = Forecasts.categoryBreaches(
                byCategory, budgets.filter { it.category != BudgetEntity.OVERALL }.associate { it.category to it.amountMinor }, dayOfMonth, daysInMonth,
            ),
            billsDueMinor = billsDue,
            late = (bills + income).filter { it.status == UpcomingStatus.LATE },
            priceChanges = bills.filter { it.previousMinor != null },
            unusual = Forecasts.unusual(monthDebits, payments),
            cashFlow = Forecasts.cashFlow(credits.filter { it.at >= month.start }, monthDebits),
            fees = Forecasts.fees(visibleDebits.filter { !it.isTransfer }.map { it.toPayment() }),
            cash = Forecasts.cashUse(
                visibleDebits.filter { it.merchant == Forecasts.CASH_WITHDRAWAL || it.reviewReason == ReviewReason.CASH_WITHDRAWAL }.map { it.toPayment() },
                rows.filter { it.status == TxnStatus.CONFIRMED && it.direction == Direction.DEBIT && it.sourceId == SourceCatalog.CASH_ID }.map { it.toPayment() },
            ),
        )
        val insights = InsightsEngine.build(
            MonthFigures(spent, byCategory, largest?.amountMinor ?: 0, largest?.merchant),
            previousByCategory.takeIf { it.isNotEmpty() }?.let { MonthFigures(it.values.sum(), it) },
            overall,
            dayOfMonth,
            daysInMonth,
            PatternDetector.recurring(payments, month.start),
            PatternDetector.weeklySpikes(payments, now),
            forecast,
        )
        return insights to (bills + income).filter { it.status != UpcomingStatus.LATE }.sortedBy { it.expectedAt }
    }

    private companion object {
        const val HISTORY_MS = 100L * 24 * 60 * 60 * 1000
    }
}
