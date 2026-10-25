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

    /** "It is one payment": the first record survives, the other stays linked and out of the totals (FR8). */
    fun merge(group: List<TransactionEntity>) = act("Merged into one payment") { app.repository.merge(group, group.first()) }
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
        InfoBox("These look like the same payment seen twice. Neither is counted until you decide.")
        Spacer(Modifier.height(12.dp))
        group.forEach { txn ->
            Card(border = true, modifier = Modifier.padding(bottom = 10.dp)) { TransactionRow(txn.toRowData(sources)) }
        }
        Text(
            "Combining keeps one record and links the other, so nothing is lost.",
            style = MaterialTheme.typography.bodySmall, color = InkMuted, modifier = Modifier.padding(vertical = 8.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton("It's one payment: merge", { vm.merge(group) })
            SecondaryButton("Two separate payments", { vm.keepBoth(group) })
            DangerButton("Not mine", { vm.notMine(group) }, soft = true)
        }
        Spacer(Modifier.height(24.dp))
    }
}
