package com.example.hisaab.ui.screens.transactions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hisaab.HisaabApplication
import com.example.hisaab.data.model.Direction
import com.example.hisaab.data.model.SourceEntity
import com.example.hisaab.data.model.TransactionEntity
import com.example.hisaab.data.model.TxnStatus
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class StatusFilter(val label: String) {
    ALL("All"), SPENDING("Spending"), INCOME("Money in"), TRANSFERS("Own accounts"), REVIEW("To check")
}

data class Filters(
    val query: String = "",
    val status: StatusFilter = StatusFilter.ALL,
    val month: MonthRange = Months.containing(System.currentTimeMillis()),
    val sourceId: String? = null,
    val category: String? = null,
) {
}

data class DayGroup(val label: String, val subtotalMinor: Long, val rows: List<TransactionRowData>)

data class TransactionsUiState(
    val loading: Boolean = true,
    val filters: Filters = Filters(),
    val sources: List<SourceEntity> = emptyList(),
    val monthLabel: String = "",
    /** Counted spending for the month (confirmed, not a transfer), credits deducted. */
    val countedMinor: Long = 0,
    /** The line above the list: the month's spending, or the total of the filtered payments when a filter is on. */
    val totalLabel: String = "Spent this month",
    val totalMinor: Long = 0,
    val needsReviewCount: Int = 0,
    /** What those items add up to; stated next to the counted total (IR2). */
    val needsReviewMinor: Long = 0,
    val groups: List<DayGroup> = emptyList(),
    /** True when the month holds records but none match the current filters. */
    val noMatches: Boolean = false,
    val monthIsEmpty: Boolean = true,
)

@OptIn(ExperimentalCoroutinesApi::class)
class TransactionsViewModel(private val app: HisaabApplication) : ViewModel() {
    private val filters = MutableStateFlow(Filters())
    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing

    val uiState: StateFlow<TransactionsUiState> = filters
        .flatMapLatest { f ->
            combine(
                app.database.transactionDao().observeVisibleBetween(f.month.start, f.month.end),
                app.database.sourceDao().observeAll(),
            ) { rows, sources -> build(f, rows, sources) }
        }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TransactionsUiState())

    fun setQuery(q: String) = filters.update { it.copy(query = q) }
    fun setStatus(s: StatusFilter) = filters.update { it.copy(status = s) }
    fun setMonth(m: MonthRange) = filters.update { it.copy(month = m) }
    fun setSource(id: String?) = filters.update { it.copy(sourceId = id) }
    fun setCategory(c: String?) = filters.update { it.copy(category = c) }
    fun clearFilters() = filters.update { Filters(month = it.month) }

    /** Pull to refresh: read any bank messages that arrived while Hisaab was not listening. */
    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            _refreshing.value = true
            val added = runCatching { app.captureEngine.catchUp() }
            _refreshing.value = false
            // S9: pull to refresh reports what it found, including when nothing was new or reading failed.
            app.undo.show(
                added.fold(
                    onSuccess = { n -> if (n == 0) "Up to date · no new bank messages" else "$n new payment${if (n == 1) "" else "s"} added" },
                    onFailure = { "Couldn't check your messages. Try again from Settings." },
                ),
            )
        }
    }

    private fun build(f: Filters, rows: List<TransactionEntity>, sources: List<SourceEntity>): TransactionsUiState {
        val now = System.currentTimeMillis()
        val byId = sources.associateBy { it.id }
        val counted = rows.filter { it.status == TxnStatus.CONFIRMED && !it.isTransfer }
        val matching = rows.filter { matches(f, it, byId) }
        val groups = matching.groupBy { dayStart(it.occurredAt) }.map { (day, items) ->
            DayGroup(
                label = dayLabel(day, now),
                subtotalMinor = items.filter { it.status == TxnStatus.CONFIRMED && !it.isTransfer }.sumOf(::signed),
                // The day heading gives the date, so the rows give only the time.
                rows = items.map { it.toRowData(byId, now, dated = false) },
            )
        }
        val (totalLabel, totalMinor) = total(f, rows, matching)
        return TransactionsUiState(
            totalLabel = totalLabel,
            totalMinor = totalMinor,
            loading = false,
            filters = f,
            sources = sources,
            monthLabel = monthLabel(f.month),
            countedMinor = counted.sumOf(::signed),
            needsReviewCount = rows.count { it.status == TxnStatus.UNCLEAR || it.status == TxnStatus.POSSIBLE_DUPLICATE },
            needsReviewMinor = rows.filter { it.status == TxnStatus.UNCLEAR || it.status == TxnStatus.POSSIBLE_DUPLICATE }.sumOf { it.amountMinor },
            groups = groups,
            noMatches = rows.isNotEmpty() && matching.isEmpty(),
            monthIsEmpty = rows.isEmpty(),
        )
    }

    private fun total(f: Filters, all: List<TransactionEntity>, shown: List<TransactionEntity>): Pair<String, Long> {
        val confirmed = shown.filter { it.status == TxnStatus.CONFIRMED }
        return when {
            f.status == StatusFilter.INCOME -> "Money in, filtered" to confirmed.sumOf { it.amountMinor }
            f.status == StatusFilter.TRANSFERS -> "Moved, filtered" to confirmed.filter { it.direction == Direction.DEBIT }.sumOf { it.amountMinor }
            f.status == StatusFilter.REVIEW -> "Not counted yet" to shown.sumOf { it.amountMinor }
            f.status == StatusFilter.ALL && f.sourceId == null && f.category == null && f.query.isBlank() ->
                "Spent this month" to all.filter { it.status == TxnStatus.CONFIRMED && !it.isTransfer }.sumOf(::signed)
            else -> "Spent, filtered" to confirmed.filter { !it.isTransfer }.sumOf(::signed)
        }
    }

    private fun signed(t: TransactionEntity) = if (t.direction == Direction.DEBIT) t.amountMinor else 0L

    private fun matches(f: Filters, t: TransactionEntity, sources: Map<String, SourceEntity>): Boolean {
        val statusOk = when (f.status) {
            StatusFilter.ALL -> true
            StatusFilter.SPENDING -> t.direction == Direction.DEBIT && !t.isTransfer && t.status == TxnStatus.CONFIRMED
            StatusFilter.INCOME -> t.direction == Direction.CREDIT && !t.isTransfer
            StatusFilter.TRANSFERS -> t.isTransfer
            StatusFilter.REVIEW -> t.status == TxnStatus.UNCLEAR || t.status == TxnStatus.POSSIBLE_DUPLICATE
        }
        if (!statusOk) return false
        if (f.sourceId != null && t.sourceId != f.sourceId) return false
        if (f.category != null && t.category != f.category) return false
        val q = f.query.trim()
        if (q.isEmpty()) return true
        return t.merchant.contains(q, ignoreCase = true) ||
            t.note.contains(q, ignoreCase = true) ||
            (t.category ?: "").contains(q, ignoreCase = true) ||
            (sources[t.sourceId]?.displayName ?: "").contains(q, ignoreCase = true)
    }

    private fun dayStart(time: Long): Long = Calendar.getInstance().apply {
        timeInMillis = time
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun dayLabel(day: Long, now: Long): String {
        val today = dayStart(now)
        val dayMs = 24 * 60 * 60 * 1000L
        return when {
            day == today -> "Today"
            day == today - dayMs -> "Yesterday"
            else -> SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(Date(day))
        }
    }
}
