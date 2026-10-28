package com.example.hisaab.ui.screens.review

import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.hisaab.HisaabApplication
import com.example.hisaab.data.model.SourceEntity
import com.example.hisaab.data.model.TransactionEntity
import com.example.hisaab.data.repo.UndoToken
import com.example.hisaab.ui.appViewModel
import com.example.hisaab.ui.components.Card
import com.example.hisaab.ui.components.DangerButton
import com.example.hisaab.ui.components.HisaabTopBar
import com.example.hisaab.ui.components.InfoBox
import com.example.hisaab.ui.components.PrimaryButton
import com.example.hisaab.ui.components.ScreenColumn
import com.example.hisaab.ui.components.SecondaryButton
import com.example.hisaab.ui.components.TransactionRow
import com.example.hisaab.ui.components.toRowData
import com.example.hisaab.ui.theme.InkMuted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ClashViewModel(private val app: HisaabApplication, groupId: String) : ViewModel() {
    val state = combine(
        app.database.transactionDao().observeGroup(groupId),
        app.database.sourceDao().observeAll(),
    ) { group, sources -> group to sources.associateBy { it.id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList<TransactionEntity>() to emptyMap<String, SourceEntity>())

    private fun act(message: String, block: suspend () -> UndoToken) {
        viewModelScope.launch(Dispatchers.IO) { app.undo.show(message, block()) }
    }

    /**
     * "It is one transfer / payment": one record survives, the other stays linked and out of the totals (FR8).
     * For a move between the user's own accounts the debit side survives and is marked as a transfer.
     */
    fun merge(group: List<TransactionEntity>) {
        val transfer = group.map { it.direction }.distinct().size > 1
        val survivor = group.firstOrNull { it.direction == com.example.hisaab.data.model.Direction.DEBIT } ?: group.first()
        act(if (transfer) "Merged into one transfer. Not counted as spending." else "Merged into one payment") { app.repository.merge(group, survivor) }
    }
    fun keepBoth(group: List<TransactionEntity>) = act("Both payments are counted") { app.repository.keepBoth(group) }
    fun notMine(group: List<TransactionEntity>) = act("Removed. Nothing here will be counted.") { app.repository.rejectAll(group) }
}

/** S15: two records that look like the same payment, side by side (FR7, FR8). */
@Composable
fun ClashScreen(groupId: String, onBack: () -> Unit, vm: ClashViewModel = appViewModel { _, app -> ClashViewModel(app, groupId) }) {
    val (group, sources) = vm.state.collectAsStateWithLifecycle().value
    // Once resolved the group is empty; leave the screen.
    var seen by remember { mutableStateOf(false) }
    LaunchedEffect(group.isEmpty()) {
        if (group.isNotEmpty()) seen = true else if (seen) onBack()
    }

    ScreenColumn(topBar = { HisaabTopBar("Possible duplicate", onBack) }) {
        if (group.isEmpty()) {
            Text("Nothing to compare here.", color = InkMuted)
            return@ScreenColumn
        }
        val isTransfer = group.map { it.direction }.distinct().size > 1
        InfoBox(whyLinked(group, sources) + " Neither is counted until you decide.")
        Spacer(Modifier.height(12.dp))
        group.forEach { txn ->
            Card(border = true, modifier = Modifier.padding(bottom = 10.dp)) {
                TransactionRow(txn.toRowData(sources))
                // The facts needed to decide, side by side for every candidate (S15).
                Text(
                    "${if (txn.direction == com.example.hisaab.data.model.Direction.DEBIT) "Money out" else "Money in"} · " +
                        "${exactTime(txn.occurredAt)} · ${txn.txnId}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                    color = InkMuted,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                )
            }
        }
        Text(
            "Merging keeps one record and links the other to it. Nothing is deleted.",
            style = MaterialTheme.typography.bodySmall, color = InkMuted, modifier = Modifier.padding(vertical = 8.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton(if (isTransfer) "It's one transfer: merge" else "It's one payment: merge", { vm.merge(group) })
            SecondaryButton("Two separate payments", { vm.keepBoth(group) })
            DangerButton("Neither is mine", { vm.notMine(group) }, soft = true)
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** "Same amount, Rs 5,000, from HBL and NayaPay, 11 seconds apart." States why the records were linked (S15). */
private fun whyLinked(group: List<TransactionEntity>, sources: Map<String, SourceEntity>): String {
    val names = group.map { sources[it.sourceId]?.displayName ?: it.sourceId }.distinct()
    val seconds = ((group.maxOf { it.occurredAt } - group.minOf { it.occurredAt }) / 1000).coerceAtLeast(0)
    val gap = if (seconds < 120) "$seconds seconds apart" else "${seconds / 60} minutes apart"
    return "Linked because the same amount, ${com.example.hisaab.util.Money.format(group.first().amountMinor)}, arrived from " +
        "${names.joinToString(" and ")}, $gap."
}

private fun exactTime(millis: Long): String =
    java.text.SimpleDateFormat("d MMM, HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date(millis))
