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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hisaab.data.model.Categories
import com.example.hisaab.data.model.ReviewReason
import com.example.hisaab.data.model.TransactionEntity
import com.example.hisaab.data.model.TxnStatus
import com.example.hisaab.ui.appViewModel
import com.example.hisaab.ui.components.Card
import com.example.hisaab.ui.components.CategoryPicker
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
    // Categories picked on the cards, kept here so that a swipe confirms the same choice as the button.
    val picks = remember { mutableStateMapOf<String, String>() }
    Column(Modifier.fillMaxSize()) {
        HisaabTopBar("Needs review", onBack)
        if (state.items.isEmpty() && !state.loading) {
            Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Icons.Outlined.Check, null, tint = GreenText, modifier = Modifier.size(36.dp))
                Text("Nothing to review", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 8.dp))
                Text("Everything is counted.", style = MaterialTheme.typography.bodyMedium, color = InkMuted)
            }
            return@Column
        }
        LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                InfoBox(
                    "${state.items.size} items, ${formatMoney(state.totalMinor)}, are not counted until reviewed.",
                )
            }
            // Grouped as the spec asks: things the parser was unsure about, then possible duplicates (S14).
            val (duplicates, unclear) = state.items.partition { it.status == TxnStatus.POSSIBLE_DUPLICATE }
            if (unclear.isNotEmpty()) {
                item(key = "h-unclear") { GroupHeader("To check", "${unclear.size} · swipe right to confirm") }
                items(unclear, key = { it.txnId }) { txn ->
                    SwipeToConfirm(txn, onConfirm = { vm.confirm(txn, picks[txn.txnId]) }) { ReviewCard(txn, state, vm, picks, onEdit, onCompare) }
                }
            }
            if (duplicates.isNotEmpty()) {
                item(key = "h-dup") { GroupHeader("Possible duplicates", "${duplicates.size} · compare before deciding") }
                items(duplicates, key = { it.txnId }) { txn -> ReviewCard(txn, state, vm, picks, onEdit, onCompare) }
            }
        }
    }
}

@Composable
private fun GroupHeader(title: String, caption: String) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Text(caption, style = MaterialTheme.typography.bodySmall, color = InkMuted)
    }
}

/**
 * Swipe right to confirm (4.2 manipulating; IR3 one action). Only offered when nothing is missing, so a swipe can never
 * count an item whose category is still unknown. The Undo toast takes it back (IR4).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeToConfirm(txn: TransactionEntity, onConfirm: () -> Unit, content: @Composable () -> Unit) {
    val canSwipe = txn.category != null
    val swipe = rememberSwipeToDismissBoxState()
    LaunchedEffect(swipe.currentValue) {
        if (swipe.currentValue == SwipeToDismissBoxValue.StartToEnd) onConfirm()
    }
    SwipeToDismissBox(
        state = swipe,
        enableDismissFromStartToEnd = canSwipe,
        enableDismissFromEndToStart = false,
        backgroundContent = {
            // Drawn only while the card is being dragged, so it never peeks out behind a resting card.
            if (swipe.dismissDirection == SwipeToDismissBoxValue.StartToEnd) Row(
                Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(GreenSoft).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Outlined.Check, null, tint = GreenText)
                Text("Confirm", color = GreenText, fontWeight = FontWeight.SemiBold)
            }
        },
    ) { content() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReviewCard(
    txn: TransactionEntity,
    state: ReviewUiState,
    vm: ReviewViewModel,
    picks: SnapshotStateMap<String, String>,
    onEdit: (String) -> Unit,
    onCompare: (String) -> Unit,
) {
    val isDuplicate = txn.status == TxnStatus.POSSIBLE_DUPLICATE
    val picked = picks[txn.txnId]
    val suggested = txn.reviewReason == ReviewReason.CATEGORY_GUESSED
    val needsCategory = txn.category == null && picked == null
    Card {
        TransactionRow(txn.toRowData(state.sources))
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(txn.reviewReason?.hint ?: "Check this before it is counted.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
            if (isDuplicate) {
                PrimaryButton("Compare", { onCompare(txn.groupId ?: txn.txnId) })
                DangerButton("Not mine", { vm.notMine(txn) }, soft = true)
            } else {
                if (txn.category == null || suggested) {
                    Text(if (suggested) "Category" else "Choose a category", style = MaterialTheme.typography.labelMedium, color = InkMuted)
                    CategoryPicker(picked ?: txn.category, { picks[txn.txnId] = it })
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
