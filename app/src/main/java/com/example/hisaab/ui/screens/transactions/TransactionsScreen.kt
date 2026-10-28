package com.example.hisaab.ui.screens.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hisaab.data.model.Categories
import com.example.hisaab.ui.appViewModel
import com.example.hisaab.ui.components.ActionBanner
import com.example.hisaab.ui.components.FilterPill
import com.example.hisaab.ui.components.MonthPickerDialog
import com.example.hisaab.ui.components.monthLabelShort
import com.example.hisaab.ui.components.Card
import com.example.hisaab.ui.components.HisaabTextField
import com.example.hisaab.ui.components.HisaabTopBar
import com.example.hisaab.ui.components.MonthPickerButton
import com.example.hisaab.ui.components.TransactionRow
import com.example.hisaab.ui.components.formatMoney
import com.example.hisaab.ui.theme.InkMuted
import com.example.hisaab.ui.theme.Teal
import com.example.hisaab.ui.theme.TealTint

/** S9: every transaction of a month, filterable, with day subtotals. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsScreen(
    onTransactionClick: (String) -> Unit,
    onReviewClick: () -> Unit,
    onAddClick: () -> Unit,
    vm: TransactionsViewModel = appViewModel { _, app -> TransactionsViewModel(app) },
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    val f = state.filters

    var query by rememberSaveable { mutableStateOf(f.query) }

    Column(Modifier.fillMaxSize()) {
        HisaabTopBar("Transactions", null)
        Spacer(Modifier.height(12.dp))
        Column(Modifier.padding(horizontal = 16.dp)) {
            // Typing lives here, not in the view model: the filtered list arrives a moment later and would
            // otherwise reset the cursor to the start after each letter.
            HisaabTextField(
                value = query,
                onValueChange = { query = it; vm.setQuery(it) },
                placeholder = "Search transactions",
                leading = Icons.Outlined.Search,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        var monthOpen by remember { mutableStateOf(false) }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterPill(monthLabelShort(f.month), { monthOpen = true }, Modifier.weight(1.1f))
            FilterDropdown(
                label = f.sourceId?.let { id -> state.sources.firstOrNull { it.id == id }?.displayName } ?: "Source",
                options = listOf("All sources") + state.sources.map { it.displayName },
                modifier = Modifier.weight(1f),
            ) { vm.setSource(if (it == 0) null else state.sources[it - 1].id) }
            FilterDropdown(f.category ?: "Category", listOf("All categories") + Categories.all, Modifier.weight(1f)) {
                vm.setCategory(if (it == 0) null else Categories.all[it - 1])
            }
        }
        if (monthOpen) MonthPickerDialog(f.month, onDismiss = { monthOpen = false }, onPick = { monthOpen = false; vm.setMonth(it) })
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(StatusFilter.entries.toList()) { s ->
                val label = if (s == StatusFilter.REVIEW && state.needsReviewCount > 0) "${s.label} (${state.needsReviewCount})" else s.label
                FilterChip(
                    selected = f.status == s,
                    onClick = { vm.setStatus(s) },
                    label = { Text(label) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = TealTint, selectedLabelColor = Teal),
                )
            }
        }
        Spacer(Modifier.height(4.dp))

        PullToRefreshBox(isRefreshing = refreshing, onRefresh = vm::refresh, modifier = Modifier.weight(1f)) {
            LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), modifier = Modifier.fillMaxSize()) {
                item {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Counted this month", style = MaterialTheme.typography.bodyMedium, color = InkMuted, modifier = Modifier.weight(1f))
                        Text(formatMoney(state.countedMinor), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    }
                    if (state.needsReviewCount > 0) {
                        Spacer(Modifier.height(4.dp))
                        ActionBanner("${state.needsReviewCount} to review · ${formatMoney(state.needsReviewMinor)} not counted", onReviewClick)
                    }
                    Spacer(Modifier.height(4.dp))
                }
                when {
                    state.monthIsEmpty && !state.loading -> item {
                        Empty("No transactions in ${state.monthLabel}", "Captured payments and cash you add will appear here.", "Add a cash expense", onAddClick)
                    }
                    state.noMatches -> item {
                        Empty("Nothing matches", "Try a different word or clear the filters.", "Clear filters") { query = ""; vm.clearFilters() }
                    }
                    else -> state.groups.forEach { group ->
                        item(key = "h" + group.label) {
                            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(group.label, style = MaterialTheme.typography.labelLarge, color = InkMuted, modifier = Modifier.weight(1f))
                                Text(formatMoney(group.subtotalMinor), style = MaterialTheme.typography.labelLarge, color = InkMuted)
                            }
                        }
                        items(group.rows, key = { it.txnId }) { row -> TransactionRow(row, onClick = { onTransactionClick(row.txnId) }) }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterDropdown(label: String, options: List<String>, modifier: Modifier, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(modifier) {
        FilterPill(label, { open = true }, Modifier.fillMaxWidth())
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEachIndexed { i, o -> DropdownMenuItem(text = { Text(o) }, onClick = { open = false; onPick(i) }) }
        }
    }
}

@Composable
private fun Empty(title: String, body: String, action: String, onAction: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(body, style = MaterialTheme.typography.bodySmall, color = InkMuted, modifier = Modifier.padding(vertical = 8.dp))
        TextButton(onClick = onAction, modifier = Modifier.heightIn(min = 48.dp)) { Text(action, color = Teal) }
    }
}
