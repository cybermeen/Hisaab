package com.example.hisaab.ui.screens.review

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hisaab.data.model.Categories
import com.example.hisaab.data.model.TransactionEntity
import com.example.hisaab.data.model.TxnStatus
import com.example.hisaab.ui.appViewModel
import com.example.hisaab.ui.components.Card
import com.example.hisaab.ui.components.DangerButton
import com.example.hisaab.ui.components.HisaabTopBar
import com.example.hisaab.ui.components.InfoBox
import com.example.hisaab.ui.components.PrimaryButton
import com.example.hisaab.ui.components.SecondaryButton
import com.example.hisaab.ui.components.TransactionRow
import com.example.hisaab.ui.components.categoryStyle
import com.example.hisaab.ui.components.formatMoney
import com.example.hisaab.ui.components.toRowData
import com.example.hisaab.ui.theme.GreenSoft
import com.example.hisaab.ui.theme.GreenText
import com.example.hisaab.ui.theme.InkMuted
import com.example.hisaab.ui.theme.Teal
import com.example.hisaab.ui.theme.TealTint

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onCompare: (String) -> Unit,
    vm: ReviewViewModel = appViewModel { _, app -> ReviewViewModel(app) },
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        HisaabTopBar("Needs review", onBack)
        if (state.items.isEmpty() && !state.loading) {
            Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Icons.Outlined.Check, null, tint = GreenText, modifier = Modifier.size(36.dp))
                Text("All caught up", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 8.dp))
                Text("Nothing is waiting for your decision.", style = MaterialTheme.typography.bodyMedium, color = InkMuted)
            }
            return@Column
        }
        LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                InfoBox(
                    "${state.items.size} items (${formatMoney(state.totalMinor)}) are not counted in your total until you decide. Swipe right to confirm.",
                )
            }
            items(state.items, key = { it.txnId }) { txn ->
                ReviewCard(txn, state, vm, onEdit, onCompare)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReviewCard(txn: TransactionEntity, state: ReviewUiState, vm: ReviewViewModel, onEdit: (String) -> Unit, onCompare: (String) -> Unit) {
    val isDuplicate = txn.status == TxnStatus.POSSIBLE_DUPLICATE
    var picked by remember(txn.txnId) { mutableStateOf<String?>(null) }
    val needsCategory = txn.category == null && picked == null
    val dismiss = rememberSwipeToDismissBoxState(confirmValueChange = { value ->
        // Swiping confirms only when nothing is missing; otherwise the card stays and asks for the category.
        if (value == SwipeToDismissBoxValue.StartToEnd && !isDuplicate && !needsCategory) {
            vm.confirm(txn, picked)
        }
        false
    })
    SwipeToDismissBox(
        state = dismiss,
        enableDismissFromEndToStart = false,
        enableDismissFromStartToEnd = !isDuplicate,
        backgroundContent = {
            Row(Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(GreenSoft).padding(start = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Check, null, tint = GreenText)
                Text("  Confirm", color = GreenText, fontWeight = FontWeight.SemiBold)
            }
        },
    ) {
        Card(border = true) {
            TransactionRow(txn.toRowData(state.sources))
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(txn.reviewReason?.hint ?: "Check this before it is counted.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                if (isDuplicate) {
                    PrimaryButton("Compare", { onCompare(txn.groupId ?: txn.txnId) })
                    DangerButton("Not mine", { vm.notMine(txn) }, soft = true)
                } else {
                    if (txn.category == null) {
                        Text("Choose a category", style = MaterialTheme.typography.labelMedium, color = InkMuted)
                        var more by remember(txn.txnId) { mutableStateOf(false) }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            Categories.main.take(3).forEach { c -> CategoryChip(c, picked == c, Modifier.weight(1f)) { picked = c } }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            Categories.main.drop(3).forEach { c -> CategoryChip(c, picked == c, Modifier.weight(1f)) { picked = c } }
                            CategoryChip(if (more) "Less" else "More", picked in Categories.more, Modifier.weight(1f)) { more = !more }
                            Spacer(Modifier.weight(1f))
                        }
                        if (more) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                Categories.more.take(2).forEach { c -> CategoryChip(c, picked == c, Modifier.weight(1f)) { picked = c } }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                Categories.more.drop(2).forEach { c -> CategoryChip(c, picked == c, Modifier.weight(1f)) { picked = c } }
                            }
                        }
                    }
                    PrimaryButton("Confirm", { vm.confirm(txn, picked) }, enabled = !needsCategory)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton("Edit", { onEdit(txn.txnId) }, Modifier.weight(1f))
                        DangerButton("Not mine", { vm.notMine(txn) }, Modifier.weight(1f), soft = true)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryChip(name: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(name, maxLines = 1, style = MaterialTheme.typography.labelMedium) },
        leadingIcon = { Icon(categoryStyle(name).icon, null, modifier = Modifier.size(14.dp)) },
        modifier = modifier.heightIn(min = 48.dp),
        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = TealTint, selectedLabelColor = Teal),
    )
}
