package com.example.hisaab.ui.screens.entry

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hisaab.data.model.Categories
import com.example.hisaab.ui.appViewModel
import com.example.hisaab.ui.components.HisaabTextField
import com.example.hisaab.ui.components.HisaabTopBar
import com.example.hisaab.ui.components.PrimaryButton
import com.example.hisaab.ui.components.categoryStyle
import com.example.hisaab.ui.components.sourceLabel
import com.example.hisaab.ui.theme.FieldBorder
import com.example.hisaab.ui.theme.InkMuted
import com.example.hisaab.ui.theme.InkNavy
import com.example.hisaab.ui.theme.PanelBlue
import com.example.hisaab.ui.theme.RedText
import com.example.hisaab.ui.theme.Teal
import com.example.hisaab.ui.theme.TealTint
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryScreen(
    txnId: String?,
    category: String?,
    prefill: EntryViewModel.Prefill?,
    onDone: () -> Unit,
    vm: EntryViewModel = appViewModel { _, app -> EntryViewModel(app, txnId, category, prefill) },
) {
    val sources by vm.sources.collectAsStateWithLifecycle()
    var datePicker by remember { mutableStateOf(false) }
    var timePicker by remember { mutableStateOf(false) }
    var sourceOpen by remember { mutableStateOf(false) }

    LaunchedEffect(vm.saved) { if (vm.saved) onDone() }

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        HisaabTopBar(if (vm.isEditing) "Edit expense" else "Add cash expense", onDone)
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Amount
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(PanelBlue).padding(16.dp)) {
                Text("Amount", style = MaterialTheme.typography.labelMedium, color = InkMuted)
                Text(
                    "Rs " + (vm.amountText.ifEmpty { "0" }),
                    style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                    color = if (vm.amountText.isEmpty()) InkMuted else InkNavy,
                    modifier = Modifier.semantics { contentDescription = "Amount, ${vm.amountText.ifEmpty { "zero" }} rupees" },
                )
            }

            // Category grid: the main ones, then "More" for the rest
            Text("Category", style = MaterialTheme.typography.labelLarge, color = InkMuted)
            var moreOpen by remember(vm.category) { mutableStateOf(vm.category in Categories.more) }
            (Categories.main.map { it as String? } + listOf(null)).chunked(3).forEach { rowItems ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowItems.forEach { c ->
                        if (c == null) CategoryTile("More", Icons.Outlined.MoreHoriz, moreOpen, Modifier.weight(1f), "Show more categories") { moreOpen = !moreOpen }
                        else CategoryTile(c, categoryStyle(c).icon, vm.category == c, Modifier.weight(1f), "Choose $c") { vm.pickCategory(c) }
                    }
                    repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (moreOpen) {
                Categories.more.chunked(3).forEach { rowItems ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowItems.forEach { c -> CategoryTile(c, categoryStyle(c).icon, vm.category == c, Modifier.weight(1f), "Choose $c") { vm.pickCategory(c) } }
                        repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }

            // Date and time
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PickerChip(Icons.Outlined.CalendarToday, dateOf(vm.occurredAt), Modifier.weight(1f)) { datePicker = true }
                PickerChip(Icons.Outlined.Schedule, timeOf(vm.occurredAt), Modifier.widthIn(min = 96.dp)) { timePicker = true }
            }

            // Source
            Box {
                PickerChip(null, "Paid from: " + sourceLabel(sources.firstOrNull { it.id == vm.sourceId }), Modifier.fillMaxWidth(), trailingArrow = true) { sourceOpen = true }
                DropdownMenu(expanded = sourceOpen, onDismissRequest = { sourceOpen = false }) {
                    sources.forEach { s -> DropdownMenuItem(text = { Text(s.displayName) }, onClick = { sourceOpen = false; vm.pickSource(s.id) }) }
                }
            }

            HisaabTextField(vm.note, { vm.note = it }, "Note (optional)", Modifier.fillMaxWidth())
        }

        Spacer(Modifier.height(8.dp))
        vm.hint?.let {
            if (vm.showHint) Text(it, style = MaterialTheme.typography.bodySmall, color = RedText, modifier = Modifier.padding(bottom = 6.dp))
        }
        Keypad(vm::press)
        Spacer(Modifier.height(8.dp))
        PrimaryButton("Save", vm::save)
        Spacer(Modifier.height(12.dp))
    }

    if (datePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = vm.occurredAt)
        DatePickerDialog(
            onDismissRequest = { datePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { picked ->
                        val keep = Calendar.getInstance().apply { timeInMillis = vm.occurredAt }
                        val utc = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { timeInMillis = picked }
                        val result = Calendar.getInstance().apply {
                            set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH), keep.get(Calendar.HOUR_OF_DAY), keep.get(Calendar.MINUTE), 0)
                        }
                        vm.pickDate(minOf(result.timeInMillis, System.currentTimeMillis()))
                    }
                    datePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { datePicker = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }
    if (timePicker) {
        val c = Calendar.getInstance().apply { timeInMillis = vm.occurredAt }
        val state = rememberTimePickerState(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), is24Hour = true)
        AlertDialog(
            onDismissRequest = { timePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    c.set(Calendar.HOUR_OF_DAY, state.hour); c.set(Calendar.MINUTE, state.minute)
                    vm.pickDate(minOf(c.timeInMillis, System.currentTimeMillis()))
                    timePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { timePicker = false }) { Text("Cancel") } },
            text = { TimePicker(state = state) },
        )
    }
}

@Composable
private fun CategoryTile(name: String, icon: androidx.compose.ui.graphics.vector.ImageVector, selected: Boolean, modifier: Modifier, label: String, onClick: () -> Unit) {
    Column(
        modifier
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) TealTint else androidx.compose.ui.graphics.Color.White)
            .border(if (selected) 2.dp else 1.dp, if (selected) Teal else FieldBorder, RoundedCornerShape(12.dp))
            .clickable(role = Role.RadioButton, onClickLabel = label, onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = if (name == "More") InkNavy else categoryStyle(name).color, modifier = Modifier.size(22.dp))
        Text(name, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

private fun dateOf(t: Long): String = java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.getDefault()).format(java.util.Date(t))

private fun timeOf(t: Long): String = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(t))

@Composable
private fun PickerChip(icon: androidx.compose.ui.graphics.vector.ImageVector?, text: String, modifier: Modifier, trailingArrow: Boolean = false, onClick: () -> Unit) {
    Row(
        modifier.heightIn(min = 52.dp).clip(RoundedCornerShape(12.dp)).background(PanelBlue)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = InkMuted, modifier = Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
        if (trailingArrow) Icon(Icons.Filled.ArrowDropDown, null, tint = InkMuted)
    }
}

@Composable
private fun Keypad(onKey: (String) -> Unit) {
    val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf(".", "0", "<"))
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { key ->
                    Box(
                        Modifier.weight(1f).heightIn(min = 52.dp).clip(RoundedCornerShape(12.dp)).background(PanelBlue)
                            .clickable(role = Role.Button, onClickLabel = if (key == "<") "Delete last digit" else null) { onKey(key) }
                            .semantics { contentDescription = when (key) { "<" -> "Delete"; "." -> "Decimal point"; else -> key } },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (key == "<") Icon(Icons.AutoMirrored.Outlined.Backspace, null, tint = InkNavy)
                        else Text(key, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}
