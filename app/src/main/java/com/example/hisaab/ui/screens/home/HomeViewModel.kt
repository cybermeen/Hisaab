package com.example.hisaab.ui.screens.home

import kotlinx.coroutines.flow.map
import com.example.hisaab.data.model.TxnStatus
import com.example.hisaab.data.model.Direction
import com.example.hisaab.ui.components.CategoryBar
import com.example.hisaab.data.categorize.RuleBasedCategorizer
import com.example.hisaab.data.model.Channel
import kotlin.math.abs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapLatest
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

/** A dismissible note on Home about something just added: a late arrival or a possible duplicate. */
data class HomeNotice(val id: String, val txnId: String, val text: String, val isDuplicate: Boolean)

data class HomeUiState(
    val loading: Boolean = true,
    val month: MonthRange,
    val monthLabel: String = "",
    val isCurrentMonth: Boolean = true,
    val hasAnyTransactions: Boolean = false,
    val spentMinor: Long = 0,
    /** Spending on each day of the month, the first day first. */
    val daily: List<Long> = emptyList(),
    /** Null when no budget has been set for this month. */
    val budgetMinor: Long? = null,
    val dayOfMonth: Int = 1,
    val daysInMonth: Int = 30,
    val excluded: ExcludedTotal = ExcludedTotal(0, 0),
    /** Confirmed transfers between the user's own accounts: not spending, but stated next to the total (IR2, FR20). */
    val transfers: ExcludedTotal = ExcludedTotal(0, 0),
    val categories: List<CategoryRowData> = emptyList(),
    /** Every category with spending, for the "Where your money went" bars at the bottom. */
    val breakdown: List<CategoryBar> = emptyList(),
    val recent: List<TransactionRowData> = emptyList(),
    val captureStatus: CaptureStatus = CaptureStatus.NOT_SET_UP,
    val lastCaptureAt: Long? = null,
    /** A message that could not be read and has not been dismissed (7.2 case 2). */
    val unreadable: UnreadableInfo? = null,
    val recentCategories: List<String> = emptyList(),
    /** When capture stopped working, if it has. */
    val captureIssueSince: Long? = null,
    val notice: HomeNotice? = null,
)

private data class Totals(val spent: Long, val categoryTotals: List<CategoryTotal>, val excluded: ExcludedTotal, val transfers: ExcludedTotal)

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

    init {
        // A budget is set once and kept: a new month starts with last month's budgets until the user changes them.
        viewModelScope.launch(Dispatchers.IO) { runCatching { carryBudgetsForward(Months.containing(System.currentTimeMillis())) } }
    }

    private suspend fun carryBudgetsForward(month: MonthRange) {
        val dao = app.database.budgetDao()
        if (dao.countForMonth(month.key) > 0) return
        val latest = dao.latestMonthBefore(month.key) ?: return
        dao.upsertAll(dao.getForMonth(latest).map { it.copy(month = month.key) })
    }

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

    fun dismissNotice(notice: HomeNotice) = app.settings.dismissNotice(notice.id)

    /** "Remove this one": rejects the new entry, with Undo. */
    fun removeDuplicate(notice: HomeNotice) {
        viewModelScope.launch(Dispatchers.IO) {
            val txn = app.database.transactionDao().get(notice.txnId) ?: return@launch
            val token = app.repository.reject(txn)
            app.settings.dismissNotice(notice.id)
            app.undo.show("Removed ${com.example.hisaab.util.Money.format(txn.amountMinor)} to ${txn.merchant}", token)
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
            tx.observeTransfers(month.start, month.end),
        ) { spent, categoryTotals, excluded, transfers -> Totals(spent, categoryTotals, excluded, transfers) }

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

        val daily = tx.observeVisibleBetween(month.start, month.end).map { dailyTotals(month, it) }

        combine(totals, lists, capture, notices(), daily) { t, (recent, budgets, count), bits, notice, days ->
            buildState(month, t.spent, t.categoryTotals, t.excluded, recent, budgets, count, bits).copy(
                daily = days,
                transfers = t.transfers,
                captureIssueSince = bits.status.issueSince.takeIf { bits.status.overall == CaptureStatus.DISCONNECTED },
                notice = notice,
            )
        }
    }

    /**
     * The newest thing added in the last day that deserves a second look. Computed from the records themselves, so nothing extra is stored.
     * A captured message dated in an earlier month than today lands in that earlier month. A hand-entered expense with the same amount
     * as another within a week may be the same payment entered twice; a week is short enough to avoid monthly bills repeating.
     */
    private fun notices(): Flow<HomeNotice?> = combine(
        app.database.transactionDao().observeAddedSince(System.currentTimeMillis() - DAY_MILLIS),
        app.settings.dismissedNotices,
    ) { added, dismissed -> added to dismissed }.mapLatest { (added, dismissed) ->
        val dao = app.database.transactionDao()
        val thisMonth = Months.containing(System.currentTimeMillis()).key
        added.firstNotNullOfOrNull { t ->
            val id = "${if (t.channel == Channel.MANUAL) "dup" else "late"}:${t.txnId}"
            if (id in dismissed) return@firstNotNullOfOrNull null
            if (t.channel == Channel.MANUAL) {
                val similar = dao.findSameAmount(t.txnId, t.amountMinor, t.occurredAt - DUPLICATE_WINDOW_MILLIS, t.occurredAt + DUPLICATE_WINDOW_MILLIS)
                    .filter { RuleBasedCategorizer.normalize(it.merchant) == RuleBasedCategorizer.normalize(t.merchant) || abs(it.occurredAt - t.occurredAt) <= DAY_MILLIS }
                    .minByOrNull { abs(it.occurredAt - t.occurredAt) } ?: return@firstNotNullOfOrNull null
                HomeNotice(id, t.txnId, "${com.example.hisaab.util.Money.format(t.amountMinor)} to ${t.merchant} may duplicate ${similar.merchant} from ${dayLabel(similar.occurredAt)}.", true)
            } else {
                val month = Months.containing(t.occurredAt)
                if (month.key >= thisMonth) null
                else HomeNotice(id, t.txnId, "Added to ${monthLabel(month)}: ${com.example.hisaab.util.Money.format(t.amountMinor)} to ${t.merchant}.", false)
            }
        }
    }

    private fun dailyTotals(month: MonthRange, payments: List<TransactionEntity>): List<Long> {
        val calendar = Calendar.getInstance().apply { timeInMillis = month.start }
        val totals = LongArray(calendar.getActualMaximum(Calendar.DAY_OF_MONTH))
        payments.filter { it.status == TxnStatus.CONFIRMED && !it.isTransfer && it.direction == Direction.DEBIT }.forEach {
            calendar.timeInMillis = it.occurredAt
            totals[calendar.get(Calendar.DAY_OF_MONTH) - 1] += it.amountMinor
        }
        return totals.toList()
    }

    private fun dayLabel(millis: Long) = java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault()).format(java.util.Date(millis))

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
            breakdown = breakdown(categoryTotals, budgets),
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

    private fun breakdown(totals: List<CategoryTotal>, budgets: List<BudgetEntity>): List<CategoryBar> =
        capCategories(totals).map { (name, amount, grouped) ->
            // A grouped "Other" row mixes several categories, so it has no single budget to show or edit.
            val own = if (grouped) null else budgets.firstOrNull { it.category == name }?.amountMinor
            // Only the category's own budget counts here: the monthly budget has its own line on the spending card.
            val over = BudgetStatus.overBy(amount, own, 0, null)
            CategoryBar(name, amount, over == null && BudgetStatus.isNearLimit(amount, own, 0, null), own, over, grouped)
        }

    /** At most five categories plus Other (IR11); everything else is on Insights. Missing categories count as Other. */
    private fun topCategories(totals: List<CategoryTotal>, spent: Long, budgets: List<BudgetEntity>): List<CategoryRowData> {
        return capCategories(totals).map { (name, amount, grouped) ->
            val own = if (grouped) null else budgets.firstOrNull { it.category == name }?.amountMinor
            val over = BudgetStatus.overBy(amount, own, 0, null)
            CategoryRowData(name, amount, if (spent > 0) amount.toFloat() / spent else 0f, over == null && BudgetStatus.isNearLimit(amount, own, 0, null), over)
        }
    }

    companion object {
        private const val RECENT_LIMIT = 5

        /** The five biggest categories, then one "Other" row (IR11). See [CategoryCap]. */
        private fun capCategories(totals: List<CategoryTotal>) =
            com.example.hisaab.data.insights.CategoryCap.cap(totals.map { it.category to it.totalMinor })
        private const val DAY_MILLIS = 24 * 60 * 60 * 1000L
        private const val DUPLICATE_WINDOW_MILLIS = 7 * DAY_MILLIS
    }
}
