package com.example.hisaab.ui.screens.transactions

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.platform.LocalDensity
import com.example.hisaab.ui.components.categoryStyle
import com.example.hisaab.ui.components.GlassMenuItem
import com.example.hisaab.ui.components.GlassMenu
import com.example.hisaab.ui.theme.Teal
import com.example.hisaab.data.model.SourceType
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hisaab.data.model.Categories
import com.example.hisaab.ui.appViewModel
import com.example.hisaab.ui.components.Card
import com.example.hisaab.ui.components.FilterPill
import com.example.hisaab.ui.components.GlassScreen
import com.example.hisaab.ui.components.HisaabTextField
import com.example.hisaab.ui.components.HisaabTopBar
import com.example.hisaab.ui.components.IconTile
import com.example.hisaab.ui.components.LocalBottomInset
import com.example.hisaab.ui.components.MonthPickerButton
import com.example.hisaab.ui.components.RowDivider
import com.example.hisaab.ui.components.ScreenPadding
import com.example.hisaab.ui.components.SecondaryButton
import com.example.hisaab.ui.components.SettingsButton
import com.example.hisaab.ui.components.SmallButton
import com.example.hisaab.ui.components.ToCheckCard
import com.example.hisaab.ui.components.TransactionRow
import com.example.hisaab.ui.components.formatMoney
import com.example.hisaab.ui.theme.InkMuted

/** Activity: search first, then the month's payments, one card per day. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsScreen(
    onSettings: () -> Unit,
    onTransactionClick: (String) -> Unit,
    onReviewClick: () -> Unit,
    onAddClick: () -> Unit,
    vm: TransactionsViewModel = appViewModel { _, app -> TransactionsViewModel(app) },
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    val f = state.filters

    var query by rememberSaveable { mutableStateOf(f.query) }
    fun clear() {
        query = ""
        vm.setQuery("")
        vm.clearFilters()
    }

    GlassScreen(topBar = {
      Column {
        HisaabTopBar("Activity", null, trailing = { SettingsButton(onSettings) })
        // Typing lives here, not in the view model: the filtered list arrives a moment later and would
        // otherwise reset the cursor to the start after each letter.
        HisaabTextField(
            value = query,
            onValueChange = { query = it; vm.setQuery(it) },
            placeholder = "Search payments",
            leading = Icons.Outlined.Search,
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (query.isNotEmpty()) IconButton(onClick = { query = ""; vm.setQuery("") }) { Icon(Icons.Outlined.Close, "Clear search") }
                    TypeFilter(f.status, vm::setStatus)
                }
            },
            filled = false,
            modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenPadding),
        )
        // With larger text the three filters no longer share the width: each takes what it needs and the row scrolls.
        val fits = LocalDensity.current.fontScale < 1.15f
        val sideways = rememberScrollState()
        Row(
            Modifier.fillMaxWidth().then(if (fits) Modifier else Modifier.horizontalScroll(sideways)).padding(horizontal = ScreenPadding, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MonthPickerButton(f.month, vm::setMonth, if (fits) Modifier.weight(1.15f) else Modifier, cut = fits)
            FilterDropdown(
                label = f.sourceId?.let { id -> state.sources.firstOrNull { it.id == id }?.displayName } ?: "Source",
                active = f.sourceId != null,
                options = listOf("All sources") + state.sources.map { it.displayName },
                icons = listOf(Icons.Outlined.Layers) + state.sources.map { sourceIcon(it.type) },
                selected = state.sources.indexOfFirst { it.id == f.sourceId } + 1,
                modifier = if (fits) Modifier.weight(1f) else Modifier,
                stretch = fits,
            ) { vm.setSource(if (it == 0) null else state.sources[it - 1].id) }
            FilterDropdown(
                label = f.category ?: "Category",
                active = f.category != null,
                options = listOf("All categories") + Categories.all,
                icons = listOf(Icons.Outlined.Layers) + Categories.all.map { categoryStyle(it).icon },
                selected = Categories.all.indexOf(f.category) + 1,
                modifier = if (fits) Modifier.weight(1.15f) else Modifier,
                stretch = fits,
            ) { vm.setCategory(if (it == 0) null else Categories.all[it - 1]) }
        }
        val narrowed = f.sourceId != null || f.category != null || f.status != StatusFilter.ALL
        if (narrowed) {
            Row(Modifier.fillMaxWidth().padding(start = ScreenPadding + 4.dp, end = ScreenPadding, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (f.status == StatusFilter.ALL) "Filtered" else "Showing: ${f.status.label}",
                    style = MaterialTheme.typography.labelLarge, color = InkMuted, modifier = Modifier.weight(1f),
                )
                SmallButton("Clear", ::clear, primary = false)
            }
        }
      }
    }) { top ->
        val pull = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = refreshing, onRefresh = vm::refresh, state = pull, modifier = Modifier.fillMaxSize(),
            indicator = { PullToRefreshDefaults.Indicator(pull, refreshing, Modifier.align(Alignment.TopCenter).padding(top = top)) },
        ) {
            LazyColumn(
                contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, top = top, bottom = 24.dp + LocalBottomInset.current),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (state.needsReviewCount > 0) item(key = "check") {
                    ToCheckCard(state.needsReviewCount, state.needsReviewMinor, onReviewClick, Modifier.padding(top = 2.dp))
                }
                if (!state.monthIsEmpty && !state.noMatches) item(key = "total") {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(state.totalLabel, style = MaterialTheme.typography.bodyMedium, color = InkMuted, modifier = Modifier.weight(1f))
                        Text(formatMoney(state.totalMinor), style = MaterialTheme.typography.titleMedium)
                    }
                }
                when {
                    state.monthIsEmpty && !state.loading -> item {
                        Empty(Icons.AutoMirrored.Outlined.ReceiptLong, "No payments in ${state.monthLabel}", "Add cash expense", onAddClick)
                    }
                    state.noMatches -> item { Empty(Icons.Outlined.SearchOff, "Nothing matches", "Clear filters", ::clear) }
                    else -> items(state.groups, key = { it.label }) { group ->
                        Column {
                            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(group.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).semantics { heading() })
                                Text(formatMoney(group.subtotalMinor), style = MaterialTheme.typography.labelLarge, color = InkMuted)
                            }
                            Card {
                                group.rows.forEachIndexed { i, row ->
                                    if (i > 0) RowDivider()
                                    TransactionRow(row, onClick = { onTransactionClick(row.txnId) })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterDropdown(
    label: String,
    active: Boolean,
    options: List<String>,
    icons: List<ImageVector>,
    selected: Int,
    modifier: Modifier = Modifier,
    stretch: Boolean = true,
    onPick: (Int) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        FilterPill(label, { open = true }, if (stretch) Modifier.fillMaxWidth() else Modifier, active = active, cut = stretch)
        GlassMenu(open, { open = false }) {
            options.forEachIndexed { i, option ->
                GlassMenuItem(option, { open = false; onPick(i) }, icons[i], selected = i == selected)
            }
        }
    }
}

/** Which kind of payment to list: all, spending, money in, own accounts or the ones to check. */
@Composable
private fun TypeFilter(status: StatusFilter, onPick: (StatusFilter) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Outlined.Tune, "Filter by type", tint = if (status == StatusFilter.ALL) InkMuted else Teal)
        }
        GlassMenu(open, { open = false }) {
            StatusFilter.entries.forEach { option ->
                GlassMenuItem(if (option == StatusFilter.ALL) "All types" else option.label, { open = false; onPick(option) }, selected = option == status)
            }
        }
    }
}

private fun sourceIcon(type: SourceType) = when (type) {
    SourceType.BANK -> Icons.Outlined.AccountBalance
    SourceType.CASH -> Icons.Outlined.Payments
    else -> Icons.Outlined.AccountBalanceWallet
}

@Composable
private fun Empty(icon: ImageVector, title: String, action: String, onAction: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 40.dp, start = 24.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        IconTile(icon, size = 80.dp, background = MaterialTheme.colorScheme.surface)
        Text(title, style = MaterialTheme.typography.titleMedium)
        SecondaryButton(action, onAction)
    }
}
