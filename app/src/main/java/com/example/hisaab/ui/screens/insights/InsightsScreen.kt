package com.example.hisaab.ui.screens.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.LightbulbCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.hisaab.HisaabApplication
import com.example.hisaab.data.db.CategoryTotal
import com.example.hisaab.data.insights.BudgetStatus
import com.example.hisaab.data.insights.Insight
import com.example.hisaab.data.insights.InsightsEngine
import com.example.hisaab.data.insights.MonthFigures
import com.example.hisaab.data.model.BudgetEntity
import com.example.hisaab.data.model.Categories
import com.example.hisaab.data.model.Direction
import com.example.hisaab.data.model.TxnStatus
import com.example.hisaab.ui.appViewModel
import com.example.hisaab.ui.components.Card
import com.example.hisaab.ui.components.HisaabTopBar
import com.example.hisaab.ui.components.InfoBox
import com.example.hisaab.ui.components.MonthPickerButton
import com.example.hisaab.ui.components.ScreenColumn
import com.example.hisaab.ui.components.categoryStyle
import com.example.hisaab.ui.components.formatMoney
import com.example.hisaab.ui.theme.Berry
import com.example.hisaab.ui.theme.InkMuted
import com.example.hisaab.ui.theme.Teal
import com.example.hisaab.ui.theme.TealTint
import com.example.hisaab.ui.theme.TrackGrey
import com.example.hisaab.util.MonthRange
import com.example.hisaab.util.Months
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import java.util.Calendar

/** One bar of "Where your money went". [nearLimit] turns it berry instead of teal. */
data class CategoryBar(val name: String, val amountMinor: Long, val nearLimit: Boolean)

data class InsightsUiState(
    val loading: Boolean = true,
    val month: MonthRange = Months.containing(System.currentTimeMillis()),
    val spentMinor: Long = 0,
    val budgetMinor: Long? = null,
    val categories: List<CategoryBar> = emptyList(),
    val insights: List<Insight> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class InsightsViewModel(app: HisaabApplication) : ViewModel() {
    private val selected = MutableStateFlow(Months.containing(System.currentTimeMillis()))
    private val dao = app.database.transactionDao()

    val uiState = selected.flatMapLatest { month ->
        val previous = Months.containing(month.start - 1)
        combine(
            dao.observeSpent(month.start, month.end),
            dao.observeCategoryTotals(month.start, month.end),
            dao.observeCategoryTotals(previous.start, previous.end),
            dao.observeVisibleBetween(month.start, month.end),
            app.database.budgetDao().observeForMonth(month.key),
        ) { spent, totals, previousTotals, rows, budgets ->
            val overall = budgets.firstOrNull { it.category == BudgetEntity.OVERALL }?.amountMinor
            val byCategory = totals.toMap()
            val previousByCategory = previousTotals.toMap()
            val largest = rows.filter { it.status == TxnStatus.CONFIRMED && !it.isTransfer && it.direction == Direction.DEBIT }.maxByOrNull { it.amountMinor }
            val daysInMonth = Calendar.getInstance().apply { timeInMillis = month.start }.getActualMaximum(Calendar.DAY_OF_MONTH)
            val isCurrent = month.key == Months.containing(System.currentTimeMillis()).key
            val current = MonthFigures(spent, byCategory, largest?.amountMinor ?: 0, largest?.merchant)
            InsightsUiState(
                loading = false,
                month = month,
                spentMinor = spent,
                budgetMinor = overall,
                categories = byCategory.entries.filter { it.value > 0 }.sortedByDescending { it.value }.map { (name, amount) ->
                    CategoryBar(name, amount, BudgetStatus.isNearLimit(amount, budgets.firstOrNull { it.category == name }?.amountMinor, spent, overall))
                },
                insights = InsightsEngine.build(
                    current,
                    previousByCategory.takeIf { it.isNotEmpty() }?.let { MonthFigures(it.values.sum(), it) },
                    overall,
                    if (isCurrent) Calendar.getInstance().get(Calendar.DAY_OF_MONTH) else daysInMonth,
                    daysInMonth,
                ),
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InsightsUiState())

    fun selectMonth(month: MonthRange) { selected.value = month }

    private fun List<CategoryTotal>.toMap() = associate { (it.category ?: Categories.OTHER) to it.totalMinor }
}

/** S19: where the month's money went and a few plain-language observations. [onBudget] gets the month's key. */
@Composable
fun InsightsScreen(onBudget: (monthKey: String) -> Unit, vm: InsightsViewModel = appViewModel { _, app -> InsightsViewModel(app) }) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    ScreenColumn {
        HisaabTopBar("Insights", null, trailing = { MonthPickerButton(state.month, vm::selectMonth) })
        SpentCard(state, onClick = { onBudget(state.month.key) })
        if (state.categories.isEmpty() && !state.loading) {
            Spacer(Modifier.height(12.dp))
            InfoBox("Nothing counted in this month yet. Insights appear once there is some spending.")
            return@ScreenColumn
        }
        Spacer(Modifier.height(16.dp))
        Text("Where your money went", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        val largest = state.categories.maxOfOrNull { it.amountMinor } ?: 1L
        state.categories.forEach { bar ->
            val style = categoryStyle(bar.name)
            val color = if (bar.nearLimit) Berry else Teal
            val amount = formatMoney(bar.amountMinor)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .semantics(mergeDescendants = true) { if (bar.nearLimit) contentDescription = "${bar.name}, $amount, close to the budget limit" },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(style.icon, null, tint = color, modifier = Modifier.size(20.dp))
                Column(Modifier.weight(1f)) {
                    Row {
                        Text(name(bar), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text(amount, style = MaterialTheme.typography.bodyMedium)
                    }
                    Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(8.dp).clip(RoundedCornerShape(4.dp)).background(TrackGrey)) {
                        Box(Modifier.fillMaxWidth(bar.amountMinor.toFloat() / largest).height(8.dp).clip(RoundedCornerShape(4.dp)).background(color))
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("Things worth knowing", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        if (state.insights.isEmpty()) {
            InfoBox("Nothing stands out yet. We only speak up when there is something clear to say.")
        } else {
            state.insights.forEach { InsightCard(it); Spacer(Modifier.height(10.dp)) }
        }
        Spacer(Modifier.height(16.dp))
    }
}

private fun name(bar: CategoryBar) = if (bar.nearLimit) "${bar.name} · close to limit" else bar.name

/** Tapping the card edits the month's budget, the same screen Settings opens. */
@Composable
private fun SpentCard(state: InsightsUiState, onClick: () -> Unit) {
    Card(border = true, modifier = Modifier.clickable(role = Role.Button, onClickLabel = "Edit budget", onClick = onClick)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("SPENT THIS MONTH", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                Text(formatMoney(state.spentMinor), style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold))
                val budget = state.budgetMinor
                if (budget != null) {
                    val left = budget - state.spentMinor
                    Text(
                        if (left >= 0) "${formatMoney(left)} left of ${formatMoney(budget)}" else "${formatMoney(-left)} over ${formatMoney(budget)}",
                        style = MaterialTheme.typography.bodyMedium, color = InkMuted,
                    )
                } else {
                    Text("No budget set", style = MaterialTheme.typography.bodyMedium, color = InkMuted)
                }
                Text(if (budget != null) "Tap to edit budget" else "Tap to set a budget", style = MaterialTheme.typography.labelMedium, color = Teal)
            }
            Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = InkMuted)
        }
    }
}

@Composable
private fun InsightCard(insight: Insight) {
    var showWhy by remember(insight.id) { mutableStateOf(false) }
    Card(border = true) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.LightbulbCircle, null, tint = Teal, modifier = Modifier.size(20.dp))
                Text(insight.headline, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
            Text(insight.detail, style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { showWhy = !showWhy }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (showWhy) "Hide" else "Why am I seeing this?", color = Teal)
            }
            if (showWhy) {
                Text(
                    insight.why,
                    style = MaterialTheme.typography.bodySmall, color = InkMuted,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(TealTint).padding(12.dp),
                )
            }
        }
    }
}
