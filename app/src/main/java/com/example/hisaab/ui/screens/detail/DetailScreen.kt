package com.example.hisaab.ui.screens.detail

import androidx.compose.material.icons.outlined.ChevronRight
import com.example.hisaab.ui.components.HeroCard
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hisaab.data.model.AuditLogEntity
import com.example.hisaab.data.model.Categories
import com.example.hisaab.data.model.Direction
import com.example.hisaab.data.model.TxnStatus
import com.example.hisaab.ui.appViewModel
import com.example.hisaab.ui.components.Card
import com.example.hisaab.ui.components.DangerButton
import com.example.hisaab.ui.components.HisaabSwitch
import com.example.hisaab.ui.components.HisaabTextField
import com.example.hisaab.ui.components.HisaabTopBar
import com.example.hisaab.ui.components.PillKind
import com.example.hisaab.ui.components.PrimaryButton
import com.example.hisaab.ui.components.ScreenColumn
import com.example.hisaab.ui.components.SecondaryButton
import com.example.hisaab.ui.components.StatusPill
import com.example.hisaab.ui.components.categoryStyle
import com.example.hisaab.ui.components.detailDateTime
import com.example.hisaab.ui.components.formatMoney
import com.example.hisaab.ui.components.sourceLabel
import com.example.hisaab.ui.theme.InkMuted
import com.example.hisaab.ui.theme.PanelBlue
import com.example.hisaab.ui.theme.Teal
import com.example.hisaab.util.Money
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** S10 and S16: one transaction in full, with every field the user may correct. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(
    txnId: String,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onOpenMerged: (String) -> Unit,
    vm: DetailViewModel = appViewModel { _, app -> DetailViewModel(app, txnId) },
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val txn = state.txn
    if (txn == null) {
        ScreenColumn(topBar = { HisaabTopBar("Transaction", onBack) }) {
            if (!state.loading) Text("This transaction no longer exists.", color = InkMuted)
        }
        return
    }
    var note by remember(txn.txnId) { mutableStateOf(txn.note) }
    LaunchedEffect(txn.note) { note = txn.note }
    var categoryOpen by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val style = categoryStyle(txn.category)

    ScreenColumn(topBar = {
        // Every field of every record can be corrected, captured ones included (FR11). Merged and deleted records are history only.
        val editable = txn.status != TxnStatus.MERGED && txn.status != TxnStatus.DELETED
        HisaabTopBar("Transaction", onBack, trailing = if (editable) {
            { TextButton(onClick = { onEdit(txn.txnId) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Edit", color = androidx.compose.ui.graphics.Color.White) } }
        } else null)
    }) {
        Spacer(Modifier.height(12.dp))
        HeroCard(padding = 20.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val amount = formatMoney(txn.amountMinor)
                Text(
                    if (txn.direction == Direction.CREDIT) "+$amount" else amount,
                    style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                    color = androidx.compose.ui.graphics.Color.White,
                )
                Text(txn.merchant, style = MaterialTheme.typography.titleMedium, color = androidx.compose.ui.graphics.Color.White)
                Text(detailDateTime(txn.occurredAt), style = MaterialTheme.typography.bodyMedium, color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.9f))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (txn.status) {
                        TxnStatus.UNCLEAR -> StatusPill(txn.reviewReason?.label ?: "Needs review", PillKind.Warning)
                        TxnStatus.POSSIBLE_DUPLICATE -> StatusPill("Possible duplicate", PillKind.Danger)
                        TxnStatus.REJECTED -> StatusPill("Not mine", PillKind.Neutral)
                        TxnStatus.MERGED -> StatusPill("Merged", PillKind.Neutral)
                        TxnStatus.DELETED -> StatusPill("Deleted", PillKind.Neutral)
                        else -> StatusPill("Counted", PillKind.Good)
                    }
                    if (txn.isTransfer) StatusPill("Own accounts", PillKind.Neutral)
                }
                if (txn.status == TxnStatus.UNCLEAR || txn.status == TxnStatus.POSSIBLE_DUPLICATE) {
                    Text("Not counted in your total yet.", style = MaterialTheme.typography.bodySmall, color = androidx.compose.ui.graphics.Color.White)
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        Card(border = true) {
            FieldRow("Date", detailDateTime(txn.occurredAt))
            HorizontalDivider(color = PanelBlue)
            FieldRow("Source", sourceLine(txn.channel, state.source?.displayName))
            HorizontalDivider(color = PanelBlue)
            txn.confidence?.let { confidence ->
                // How sure the parser was when it read the message (FR5). Shown in words as well as a number.
                val percent = (confidence * 100).toInt()
                val words = if (confidence >= com.example.hisaab.data.capture.MessageParser.CONFIDENT) "High" else "Low, so it was checked by you"
                FieldRow("Read confidence", "$words · $percent%")
                HorizontalDivider(color = PanelBlue)
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClickLabel = "Change category") { categoryOpen = true }.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Category", style = MaterialTheme.typography.bodyMedium, color = InkMuted, modifier = Modifier.weight(1f))
                Icon(style.icon, null, tint = style.color, modifier = Modifier.size(18.dp))
                Text("  " + (txn.category ?: "Category missing"), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Icon(Icons.Filled.ArrowDropDown, null, tint = InkMuted)
                DropdownMenu(expanded = categoryOpen, onDismissRequest = { categoryOpen = false }) {
                    Categories.all.forEach { c ->
                        DropdownMenuItem(
                            text = { Text(c) },
                            leadingIcon = { Icon(categoryStyle(c).icon, null, tint = categoryStyle(c).color) },
                            onClick = { categoryOpen = false; vm.changeCategory(c) },
                        )
                    }
                }
            }
            HorizontalDivider(color = PanelBlue)
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Between my own accounts", style = MaterialTheme.typography.bodyMedium)
                val tooltip = rememberTooltipState(isPersistent = true)
                // Stays until tapped away, and closes by itself after 5 seconds.
                LaunchedEffect(tooltip.isVisible) { if (tooltip.isVisible) { delay(5_000); tooltip.dismiss() } }
                val scope = rememberCoroutineScope()
                TooltipBox(
                    positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                    tooltip = { PlainTooltip { Text("Money moved between your own accounts. Not counted as spending. A bank transfer to someone else is counted.") } },
                    state = tooltip,
                    modifier = Modifier.weight(1f),
                ) {
                    IconButton(onClick = { scope.launch { tooltip.show() } }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.Info, contentDescription = "What does between my own accounts mean?", tint = InkMuted, modifier = Modifier.size(20.dp))
                    }
                }
                HisaabSwitch(txn.isTransfer, vm::setTransfer, "Mark as between my own accounts")
            }
        }
        Spacer(Modifier.height(12.dp))

        Text("Note", style = MaterialTheme.typography.labelLarge, color = InkMuted)
        Spacer(Modifier.height(6.dp))
        HisaabTextField(note, { note = it }, "Add a note", Modifier.fillMaxWidth())
        if (note != txn.note) {
            SecondaryButton("Save note", { vm.saveNote(note.trim()) }, Modifier.padding(top = 8.dp))
        }

        state.mergedFrom?.let { other ->
            Spacer(Modifier.height(12.dp))
            Card(border = true) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button) { onOpenMerged(other.txnId) }.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Merged with another record", style = MaterialTheme.typography.bodyMedium)
                        Text("${formatMoney(other.amountMinor)} from ${other.merchant}. Tap to view.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                    }
                    Icon(Icons.Outlined.ChevronRight, null, tint = InkMuted)
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Text("Edit history", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        if (state.history.isEmpty()) {
            Text("No changes yet.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
        } else {
            state.history.forEach { Text(historyLine(it), style = MaterialTheme.typography.bodySmall, color = InkMuted, modifier = Modifier.padding(vertical = 3.dp)) }
        }

        Spacer(Modifier.height(16.dp))
        if (txn.status == TxnStatus.UNCLEAR) {
            PrimaryButton("Confirm", vm::confirm)
            Spacer(Modifier.height(8.dp))
        }
        val manual = txn.channel.name == "MANUAL" || txn.channel.name == "VOICE"
        if (txn.status != TxnStatus.REJECTED && txn.status != TxnStatus.DELETED && txn.status != TxnStatus.MERGED) {
            // Captured records are "Not mine" (kept, out of totals); the user's own entries can be deleted. Both have Undo (IR4).
            if (manual) DangerButton("Delete", { vm.delete(); onBack() }, soft = true)
            else DangerButton("Not mine", vm::notMine, soft = true)
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "ID ${txn.txnId}",
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                color = InkMuted,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { clipboard.setText(AnnotatedString(txn.txnId)) }, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy transaction ID", tint = InkMuted)
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    state.rulePrompt?.let { ask ->
        ModalBottomSheet(onDismissRequest = vm::dismissPrompt, containerColor = MaterialTheme.colorScheme.background) {
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Always categorise ${ask.merchantLabel} as ${ask.category}?", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Normal))
                Text(
                    "Future payments from this merchant become ${ask.category}. Past ones do not change.",
                    style = MaterialTheme.typography.bodySmall, color = InkMuted,
                )
                PrimaryButton("Yes, always", { vm.answerRule(true) })
                SecondaryButton("Just this once", { vm.answerRule(false) })
            }
        }
    }
}

@Composable
private fun FieldRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = InkMuted, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

private fun historyLine(e: AuditLogEntity): String {
    val time = detailDateTime(e.changedAt)
    fun money(v: String?) = v?.toLongOrNull()?.let { Money.format(it) } ?: "none"
    return when (e.field) {
        "amount" -> "$time: amount ${money(e.oldValue)} to ${money(e.newValue)}"
        "date" -> "$time: date changed"
        "transfer" -> "$time: ${if (e.newValue == "true") "marked as between own accounts" else "counted as spending"}"
        "status" -> "$time: ${statusWords(e.oldValue)} to ${statusWords(e.newValue)}"
        "merged" -> "$time: merged into ${e.newValue}"
        else -> "$time: ${e.field} ${e.oldValue ?: "empty"} to ${e.newValue ?: "empty"}"
    }
}

/** Names the channel the record came through, e.g. "HBL · bank SMS" or "SadaPay · wallet notification". */
private fun sourceLine(channel: com.example.hisaab.data.model.Channel, sourceName: String?): String {
    val via = when (channel) {
        com.example.hisaab.data.model.Channel.SMS -> "bank SMS"
        com.example.hisaab.data.model.Channel.NOTIFICATION -> "wallet notification"
        com.example.hisaab.data.model.Channel.VOICE -> "spoken by you"
        com.example.hisaab.data.model.Channel.MANUAL -> "entered by you"
    }
    return listOfNotNull(sourceName, via).joinToString(" · ")
}

private fun statusWords(s: String?) = when (s) {
    "CONFIRMED" -> "counted"
    "UNCLEAR" -> "needs review"
    "POSSIBLE_DUPLICATE" -> "possible duplicate"
    "REJECTED" -> "not mine"
    "DELETED" -> "deleted"
    else -> s?.lowercase() ?: "none"
}
