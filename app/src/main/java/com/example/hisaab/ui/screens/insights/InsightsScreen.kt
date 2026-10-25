package com.example.hisaab.ui.screens.insights

import androidx.compose.foundation.background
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.hisaab.HisaabApplication
import com.example.hisaab.data.db.CategoryTotal
import com.example.hisaab.data.insights.Insight
import com.example.hisaab.data.insights.InsightsEngine
import com.example.hisaab.data.insights.MonthFigures
import com.example.hisaab.data.model.BudgetEntity
import com.example.hisaab.data.model.Categories
import com.example.hisaab.data.model.Direction
import com.example.hisaab.data.model.TransactionEntity
import com.example.hisaab.data.model.TxnStatus
import com.example.hisaab.ui.appViewModel
import com.example.hisaab.ui.components.Card
import com.example.hisaab.ui.components.HisaabTopBar
import com.example.hisaab.ui.components.InfoBox
import com.example.hisaab.ui.components.ScreenColumn
import com.example.hisaab.ui.components.categoryStyle
import com.example.hisaab.ui.components.formatMoney
import com.example.hisaab.ui.theme.InkMuted
import com.example.hisaab.ui.theme.Teal
import com.example.hisaab.ui.theme.TealTint
import com.example.hisaab.ui.theme.TrackGrey
import com.example.hisaab.util.Months
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.util.Calendar

data class InsightsUiState(
    val loading: Boolean = true,
    val spentMinor: Long = 0,
    val budgetMinor: Long? = null,
    val categories: List<Pair<String, Long>> = emptyList(),
    val insights: List<Insight> = emptyList(),
)

class InsightsViewModel(app: HisaabApplication) : ViewModel() {
    private val now = System.currentTimeMillis()
    private val month = Months.containing(now)
    private val previousMonth = Months.containing(month.start - 1)
    private val dao = app.database.transactionDao()

    val uiState = combine(
        dao.observeSpent(month.start, month.end),
        dao.observeCategoryTotals(month.start, month.end),
        dao.observeCategoryTotals(previousMonth.start, previousMonth.end),
        dao.observeVisibleBetween(month.start, month.end),
        app.database.budgetDao().observeForMonth(month.key),
    ) { spent, totals, previousTotals, rows, budgets ->
        val budget = budgets.firstOrNull { it.category == BudgetEntity.OVERALL }?.amountMinor
        val byCategory = totals.toMap()
        val previousByCategory = previousTotals.toMap()
        val largest = rows.filter { it.counts() && it.direction == Direction.DEBIT }.maxByOrNull { it.amountMinor }
        val c = Calendar.getInstance().apply { timeInMillis = month.start }
        val current = MonthFigures(spent, byCategory, largest?.amountMinor ?: 0, largest?.merchant)
        val previous = previousByCategory.takeIf { it.isNotEmpty() }?.let { MonthFigures(it.values.sum(), it) }
        InsightsUiState(
            loading = false,
            spentMinor = spent,
            budgetMinor = budget,
            categories = byCategory.entries.filter { it.value > 0 }.sortedByDescending { it.value }.map { it.key to it.value },
            insights = InsightsEngine.build(current, previous, budget, Calendar.getInstance().get(Calendar.DAY_OF_MONTH), c.getActualMaximum(Calendar.DAY_OF_MONTH)),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InsightsUiState())

    private fun TransactionEntity.counts() = status == TxnStatus.CONFIRMED && !isTransfer
    private fun List<CategoryTotal>.toMap() = associate { (it.category ?: Categories.OTHER) to it.totalMinor }
}

/** S19: where the month's money went and a few plain-language observations. */
@Composable
fun InsightsScreen(onBudget: () -> Unit, vm: InsightsViewModel = appViewModel { _, app -> InsightsViewModel(app) }) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    ScreenColumn {
        HisaabTopBar("Insights", null)
        if (state.spentMinor <= 0 && state.categories.isEmpty() && !state.loading) {
            InfoBox("Insights appear once you have a few days of spending this month.")
            return@ScreenColumn
        }
        Card(border = true) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                    TextButton(onClick = onBudget, modifier = Modifier.heightIn(min = 48.dp)) { Text("Set a monthly budget", color = Teal) }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("Where your money went", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        val largest = state.categories.maxOfOrNull { it.second } ?: 1L
        state.categories.forEach { (name, amount) ->
            val style = categoryStyle(name)
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(style.icon, null, tint = style.color, modifier = Modifier.size(20.dp))
                Column(Modifier.weight(1f)) {
                    Row { Text(name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f)); Text(formatMoney(amount), style = MaterialTheme.typography.bodyMedium) }
                    Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(8.dp).clip(RoundedCornerShape(4.dp)).background(TrackGrey)) {
                        Box(Modifier.fillMaxWidth(amount.toFloat() / largest).height(8.dp).clip(RoundedCornerShape(4.dp)).background(style.color))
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
