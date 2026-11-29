package com.example.hisaab.ui.screens.detail

import com.example.hisaab.ui.components.GlassMenuItem
import com.example.hisaab.ui.components.GlassMenu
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hisaab.data.model.AuditLogEntity
import com.example.hisaab.data.model.Categories
import com.example.hisaab.data.model.Channel
import com.example.hisaab.data.model.Direction
import com.example.hisaab.data.model.TxnStatus
import com.example.hisaab.ui.appViewModel
import com.example.hisaab.ui.components.Card
import com.example.hisaab.ui.components.DangerButton
import com.example.hisaab.ui.components.HisaabSwitch
import com.example.hisaab.ui.components.HisaabTextField
import com.example.hisaab.ui.components.HisaabTopBar
import com.example.hisaab.ui.components.IconTile
import com.example.hisaab.ui.components.ListRow
import com.example.hisaab.ui.components.PillKind
import com.example.hisaab.ui.components.PrimaryButton
import com.example.hisaab.ui.components.RoundButton
import com.example.hisaab.ui.components.RowDivider
import com.example.hisaab.ui.components.ScreenColumn
import com.example.hisaab.ui.components.SecondaryButton
import com.example.hisaab.ui.components.StatusLine
import com.example.hisaab.ui.components.categoryStyle
import com.example.hisaab.ui.components.detailDateTime
import com.example.hisaab.ui.components.formatMoney
import com.example.hisaab.ui.theme.InkMuted
import com.example.hisaab.ui.theme.Teal
import com.example.hisaab.util.Money

/** One payment in full: the card with its edit button, the fields below, and what can be done with it. */
@Composable
fun DetailScreen(
    txnId: String,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onOpenMerged: (String) -> Unit,
    onSourceClick: () -> Unit,
    vm: DetailViewModel = appViewModel { _, app -> DetailViewModel(app, txnId) },
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val txn = state.txn
    if (txn == null) {
        ScreenColumn(topBar = { HisaabTopBar("Payment", onBack) }) {
            if (!state.loading) Text("This payment no longer exists.", color = InkMuted)
        }
        return
    }
    var note by remember(txn.txnId) { mutableStateOf(txn.note) }
    LaunchedEffect(txn.note) { note = txn.note }
    var categoryOpen by remember { mutableStateOf(false) }
    var more by rememberSaveable { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    // Every field of every record can be corrected, captured ones included (FR11). Merged and deleted records are history only.
    val editable = txn.status != TxnStatus.MERGED && txn.status != TxnStatus.DELETED
    val captured = txn.channel == Channel.SMS || txn.channel == Channel.NOTIFICATION

    ScreenColumn(topBar = { HisaabTopBar("Payment", onBack) }) {
        Card {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(categoryStyle(txn.category).icon, size = 48.dp)
                    Spacer(Modifier.weight(1f))
                    if (editable) RoundButton(Icons.Outlined.Edit, "Edit", { onEdit(txn.txnId) }, tint = Teal, size = 52.dp)
                }
                val amount = formatMoney(txn.amountMinor)
                Text(
                    if (txn.direction == Direction.CREDIT) "+$amount" else amount,
                    style = MaterialTheme.typography.headlineMedium.copy(fontSize = 36.sp, lineHeight = 42.sp),
                    modifier = Modifier.semantics { heading() },
                )
                Text(txn.merchant, style = MaterialTheme.typography.titleLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (txn.status) {
                        TxnStatus.UNCLEAR -> StatusLine(txn.reviewReason?.label ?: "To check", PillKind.Warning)
                        TxnStatus.POSSIBLE_DUPLICATE -> StatusLine("Possible duplicate", PillKind.Warning)
                        TxnStatus.REJECTED -> StatusLine("Not mine", PillKind.Neutral)
                        TxnStatus.MERGED -> StatusLine("Merged", PillKind.Neutral)
                        TxnStatus.DELETED -> StatusLine("Deleted", PillKind.Neutral)
                        else -> StatusLine("Counted", PillKind.Good)
                    }
                    if (txn.isTransfer) StatusLine("Own accounts", PillKind.Neutral)
                }
                if (txn.status == TxnStatus.UNCLEAR || txn.status == TxnStatus.POSSIBLE_DUPLICATE) {
                    Text("Not counted in your total yet.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        Card {
            Box {
                ListRow(
                    categoryStyle(txn.category).icon, txn.category ?: "No category", subtitle = "Category",
                    onClick = { categoryOpen = true },
                    trailing = { Icon(Icons.Outlined.KeyboardArrowDown, null, tint = InkMuted) },
                )
                GlassMenu(categoryOpen, { categoryOpen = false }) {
                    Categories.all.forEach { c ->
                        GlassMenuItem(c, { categoryOpen = false; vm.changeCategory(c) }, categoryStyle(c).icon, selected = c == txn.category)
                    }
                }
            }
            RowDivider()
            ListRow(Icons.Outlined.CalendarToday, detailDateTime(txn.occurredAt), subtitle = "Date and time", trailing = {})
            RowDivider()
            ListRow(
                when (txn.channel) {
                    Channel.SMS -> Icons.Outlined.Sms
                    Channel.NOTIFICATION -> Icons.Outlined.Notifications
                    else -> Icons.Outlined.Payments
                },
                sourceLine(txn.channel, state.source?.displayName),
                subtitle = if (captured) "Source · see what is read" else "Source",
                onClick = if (captured) onSourceClick else null,
                trailing = if (captured) null else {
                    {}
                },
            )
            RowDivider()
            ListRow(Icons.Outlined.SwapHoriz, "My own accounts", subtitle = "Not counted as spending", trailing = {
                HisaabSwitch(txn.isTransfer, vm::setTransfer, "Mark as between my own accounts")
            })
        }
        Spacer(Modifier.height(14.dp))

        HisaabTextField(note, { note = it }, "Add a note", Modifier.fillMaxWidth(), filled = false)
        if (note != txn.note) {
            SecondaryButton("Save note", { vm.saveNote(note.trim()) }, Modifier.padding(top = 10.dp))
        }

        state.mergedFrom?.let { other ->
            Spacer(Modifier.height(14.dp))
            Card {
                ListRow(Icons.Outlined.Link, "Merged with another", subtitle = "${formatMoney(other.amountMinor)} · ${other.merchant}", onClick = { onOpenMerged(other.txnId) })
            }
        }

        Spacer(Modifier.height(18.dp))
        if (txn.status == TxnStatus.UNCLEAR) {
            PrimaryButton("Confirm", vm::confirm)
            Spacer(Modifier.height(10.dp))
        }
        val manual = txn.channel == Channel.MANUAL || txn.channel == Channel.VOICE
        if (txn.status != TxnStatus.REJECTED && txn.status != TxnStatus.DELETED && txn.status != TxnStatus.MERGED) {
            // Captured records are "Not mine" (kept, out of totals); the user's own entries can be deleted. Both have Undo (IR4).
            if (manual) DangerButton("Delete", { vm.delete(); onBack() })
            else DangerButton("Not mine", vm::notMine)
        }

        Spacer(Modifier.height(14.dp))
        Card {
            ListRow(
                Icons.Outlined.History, "History and details",
                onClick = { more = !more },
                trailing = { Icon(if (more) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown, if (more) "Shown" else "Hidden", tint = InkMuted) },
            )
            if (more) {
                Column(Modifier.padding(start = 16.dp, end = 4.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (state.history.isEmpty()) Text("No changes yet.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                    state.history.forEach { Text(historyLine(it), style = MaterialTheme.typography.bodySmall, color = InkMuted) }
                    txn.confidence?.let { confidence ->
                        // How sure the reader was about the message (FR5), in words as well as a number.
                        val words = if (confidence >= com.example.hisaab.data.capture.MessageParser.CONFIDENT) "High" else "Low, so you were asked"
                        Text("Read confidence: $words (${(confidence * 100).toInt()}%)", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                    }
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("ID ${txn.txnId}", style = MaterialTheme.typography.labelMedium, color = InkMuted, modifier = Modifier.weight(1f))
                        IconButton(onClick = { clipboard.setText(AnnotatedString(txn.txnId)) }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy payment ID", tint = InkMuted)
                        }
                    }
                }
            }
        }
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
private fun sourceLine(channel: Channel, sourceName: String?): String {
    val via = when (channel) {
        Channel.SMS -> "bank SMS"
        Channel.NOTIFICATION -> "wallet notification"
        Channel.VOICE -> "spoken by you"
        Channel.MANUAL -> "entered by you"
    }
    return listOfNotNull(sourceName, via).joinToString(" · ")
}

private fun statusWords(s: String?) = when (s) {
    "CONFIRMED" -> "counted"
    "UNCLEAR" -> "to check"
    "POSSIBLE_DUPLICATE" -> "possible duplicate"
    "REJECTED" -> "not mine"
    "DELETED" -> "deleted"
    else -> s?.lowercase() ?: "none"
}
