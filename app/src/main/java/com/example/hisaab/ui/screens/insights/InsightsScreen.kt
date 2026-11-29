package com.example.hisaab.ui.screens.insights

import com.example.hisaab.ui.theme.InnerPanel
import com.example.hisaab.ui.components.TransactionRowData
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hisaab.data.insights.Insight
import com.example.hisaab.data.insights.PeriodKind
import com.example.hisaab.data.insights.Upcoming
import com.example.hisaab.data.insights.UpcomingStatus
import com.example.hisaab.ui.appViewModel
import com.example.hisaab.ui.components.Card
import com.example.hisaab.ui.components.CompareBar
import com.example.hisaab.ui.components.FilterPill
import com.example.hisaab.ui.components.HisaabTopBar
import com.example.hisaab.ui.components.IconTile
import com.example.hisaab.ui.components.ListRow
import com.example.hisaab.ui.components.MonthPickerDialog
import com.example.hisaab.ui.components.ProgressLine
import com.example.hisaab.ui.components.RoundButton
import com.example.hisaab.ui.components.RowDivider
import com.example.hisaab.ui.components.ScreenColumn
import com.example.hisaab.ui.components.SectionHeader
import com.example.hisaab.ui.components.Segmented
import com.example.hisaab.ui.components.SettingsButton
import com.example.hisaab.ui.components.SpendChart
import com.example.hisaab.ui.components.TransactionRow
import com.example.hisaab.ui.components.categoryStyle
import com.example.hisaab.ui.components.formatMoney
import com.example.hisaab.ui.components.monthLabelShort
import com.example.hisaab.ui.theme.Amber
import com.example.hisaab.ui.theme.InkMuted
import com.example.hisaab.ui.theme.Teal
import com.example.hisaab.util.Months

/** Spending over time: choose how far back, tap a bar or a category to see the payments behind it. */
@Composable
fun InsightsScreen(
    onSettings: () -> Unit,
    onTransactionClick: (String) -> Unit,
    vm: InsightsViewModel = appViewModel { _, app -> InsightsViewModel(app) },
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val choice = state.choice

    ScreenColumn(topBar = { HisaabTopBar("Insights", null, trailing = { SettingsButton(onSettings) }) }) {
        Segmented(PeriodKind.entries.map { it.label }, choice.kind.ordinal, { vm.pickKind(PeriodKind.entries[it]) })
        val period = state.period ?: return@ScreenColumn
        Spacer(Modifier.height(12.dp))

        if (choice.kind == PeriodKind.CUSTOM) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                CustomMonth("From", choice.customFrom, vm::setCustomFrom)
                CustomMonth("To", choice.customTo, vm::setCustomTo)
            }
            Spacer(Modifier.height(12.dp))
        }

        Card {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 14.dp)) {
                val steps = choice.kind == PeriodKind.MONTH || choice.kind == PeriodKind.HALF_YEAR || choice.kind == PeriodKind.YEAR
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (steps) RoundButton(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "Earlier", { vm.step(-1) })
                    val bar = choice.bar?.let { period.buckets.getOrNull(it) }
                    Column(
                        Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(bar?.name ?: period.title, style = MaterialTheme.typography.labelLarge, color = InkMuted, textAlign = TextAlign.Center)
                        Text(formatMoney(state.totalMinor), style = MaterialTheme.typography.headlineMedium.copy(fontSize = 30.sp, lineHeight = 36.sp))
                    }
                    if (steps) {
                        if (state.canGoForward) RoundButton(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "Later", { vm.step(1) })
                        else Spacer(Modifier.size(48.dp))
                    }
                }
                Spacer(Modifier.height(10.dp))
                SpendChart(period.buckets, choice.bar, vm::pickBar)
                Spacer(Modifier.height(6.dp))
                Text(
                    if (choice.bar == null) "Tap a bar to see its payments" else "Tap the bar again to see everything",
                    style = MaterialTheme.typography.bodySmall, color = InkMuted,
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                )
            }
        }

        val barName = choice.bar?.let { period.buckets.getOrNull(it)?.name }
        // A tapped bar's payments come straight after the chart. A tapped category's open inside its own row.
        if (barName != null && choice.category == null && state.payments.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            SectionHeader("Payments · $barName")
            Card { Payments(state.payments, onTransactionClick) }
        }

        if (state.categories.isEmpty()) {
            Spacer(Modifier.height(14.dp))
            Text("No spending in this time.", style = MaterialTheme.typography.bodyMedium, color = InkMuted, modifier = Modifier.padding(start = 4.dp))
        } else {
            Spacer(Modifier.height(10.dp))
            SectionHeader("Categories")
            Card {
                // The same room above the first row and below the last as the category card on Home.
                Spacer(Modifier.height(8.dp))
                state.categories.forEachIndexed { i, slice ->
                    if (i > 0) RowDivider()
                    val open = choice.category == slice.name
                    Column {
                        ListRow(
                            categoryStyle(slice.name).icon,
                            slice.name,
                            subtitle = "${formatMoney(slice.amountMinor)} · ${slice.percent}%",
                            onClick = { vm.pickCategory(slice.name) },
                            trailing = { Icon(if (open) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown, if (open) "Shown" else "Show payments", tint = InkMuted) },
                        )
                        ProgressLine(slice.percent / 100f, Teal, Modifier.padding(start = 68.dp, end = 16.dp, bottom = 10.dp), 5.dp)
                        if (open) {
                            Column(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp).clip(RoundedCornerShape(20.dp)).background(InnerPanel)) {
                                Payments(state.payments, onTransactionClick, showCategory = false)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }

        // Observations are about the current month, so they sit with the current month.
        val currentMonth = choice.kind == PeriodKind.MONTH && Months.containing(period.start).key == Months.containing(System.currentTimeMillis()).key
        if (currentMonth && choice.bar == null && choice.category == null) {
            if (state.insights.isNotEmpty()) {
                var all by rememberSaveable { mutableStateOf(false) }
                Spacer(Modifier.height(10.dp))
                SectionHeader("Worth knowing", if (state.insights.size > SHOWN_TIPS) (if (all) "Fewer" else "All ${state.insights.size}") else null) { all = !all }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    (if (all) state.insights else state.insights.take(SHOWN_TIPS)).forEach { InsightCard(it) }
                }
            }
            if (state.upcoming.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                SectionHeader("Coming up")
                Card {
                    state.upcoming.forEachIndexed { i, u ->
                        if (i > 0) RowDivider()
                        UpcomingRow(u)
                    }
                }
            }
        }
    }
}

private const val MAX_PAYMENTS = 30
private const val SHOWN_TIPS = 2

/** The payments behind a bar or a category, newest first. */
@Composable
private fun Payments(rows: List<TransactionRowData>, onClick: (String) -> Unit, showCategory: Boolean = true) {
    rows.take(MAX_PAYMENTS).forEachIndexed { i, row ->
        if (i > 0) RowDivider()
        TransactionRow(row, onClick = { onClick(row.txnId) }, showCategory = showCategory)
    }
    if (rows.size > MAX_PAYMENTS) {
        Text("${rows.size - MAX_PAYMENTS} more in Activity", style = MaterialTheme.typography.bodySmall, color = InkMuted, modifier = Modifier.padding(16.dp))
    }
}

@Composable
private fun CustomMonth(label: String, time: Long, onPick: (Long) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val month = Months.containing(time)
    FilterPill("$label ${monthLabelShort(month)}", { open = true })
    if (open) MonthPickerDialog(month, onDismiss = { open = false }, onPick = { open = false; onPick(it.start) })
}

/** One expected bill or income: who, when, and about how much. */
@Composable
private fun UpcomingRow(u: Upcoming) {
    val date = java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault()).format(java.util.Date(u.expectedAt))
    ListRow(
        if (u.income) Icons.Outlined.Check else Icons.Outlined.Event,
        u.name,
        modifier = Modifier.semantics(mergeDescendants = true) {},
        subtitle = (if (u.income) "Income" else u.category ?: "Payment") + " · " +
            (if (u.status == UpcomingStatus.DUE_SOON) "due around $date" else "around $date") +
            (u.previousMinor?.let { " · was ${formatMoney(it)}" } ?: ""),
        subtitleColor = if (u.status == UpcomingStatus.DUE_SOON) Amber else InkMuted,
        trailing = {
            Text((if (u.income) "+" else "") + (if (u.variable) "~" else "") + formatMoney(u.amountMinor), style = MaterialTheme.typography.titleMedium)
        },
    )
}

/** One observation: a short headline, and the details when it is tapped. */
@Composable
private fun InsightCard(insight: Insight) {
    var open by rememberSaveable(insight.headline) { mutableStateOf(false) }
    Card(onClick = { open = !open }, onClickLabel = if (open) "Hide details" else "Show details") {
        Row(
            Modifier.heightIn(min = 64.dp).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // A warning icon for something to act on, a light bulb for everything else.
            if (insight.warning) IconTile(Icons.Outlined.WarningAmber, tint = Amber)
            else IconTile(Icons.Outlined.Lightbulb)
            Text(insight.headline, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Icon(if (open) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown, null, tint = InkMuted)
        }
        if (open) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(insight.detail, style = MaterialTheme.typography.bodyMedium)
                insight.compare?.let { CompareBar(it) }
                insight.monthsSeen?.let { n ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.Info, null, tint = InkMuted, modifier = Modifier.size(16.dp))
                        Text("Seen $n months in a row", style = MaterialTheme.typography.labelMedium, color = InkMuted)
                    }
                }
            }
        }
    }
}
