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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Edit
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hisaab.data.model.Categories
import com.example.hisaab.ui.appViewModel
import com.example.hisaab.ui.components.CategoryPicker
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
    val recent by vm.recentCategories.collectAsStateWithLifecycle()
    var datePicker by remember { mutableStateOf(false) }
    var timePicker by remember { mutableStateOf(false) }
    var sourceOpen by remember { mutableStateOf(false) }

    LaunchedEffect(vm.saved) { if (vm.saved) onDone() }

    Column(Modifier.fillMaxWidth().imePadding()) {
        HisaabTopBar(if (vm.editingCaptured) "Edit transaction" else if (vm.isEditing) "Edit expense" else "Add cash expense", onDone)
        Spacer(Modifier.height(10.dp))
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
        // Amount
        // Tapping the amount opens the phone's own number keypad.
        val amountFocus = remember { FocusRequester() }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(PanelBlue)
                .clickable(role = Role.Button, onClickLabel = "Type the amount") { amountFocus.requestFocus() }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Amount", style = MaterialTheme.typography.labelMedium, color = InkMuted)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Rs ", style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold), color = InkNavy)
                    BasicTextField(
                        value = vm.amountText,
                        onValueChange = vm::setAmount,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        textStyle = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold, color = InkNavy),
                        cursorBrush = SolidColor(Teal),
                        modifier = Modifier.weight(1f).focusRequester(amountFocus).semantics { contentDescription = "Amount in rupees" },
                        decorationBox = { inner ->
                            Box { if (vm.amountText.isEmpty()) Text("0", style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold), color = InkMuted); inner() }
                        },
                    )
                }
                Text("Tap to type the amount", style = MaterialTheme.typography.labelMedium, color = Teal)
            }
            Icon(Icons.Outlined.Edit, contentDescription = null, tint = Teal)
        }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Category grid: the main ones, then "More" for the rest
            Text("Category", style = MaterialTheme.typography.labelLarge, color = InkMuted)
            CategoryPicker(vm.category, vm::pickCategory, recent = recent)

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

            HisaabTextField(
                vm.merchant, { vm.merchant = it }, if (vm.editingCaptured) "Merchant" else "Paid to (optional)",
                Modifier.fillMaxWidth().semantics { contentDescription = "Merchant or person paid" },
            )
            HisaabTextField(
                vm.note, { vm.note = it }, "Note (optional)",
                Modifier.fillMaxWidth().semantics { contentDescription = "Note about this expense" },
            )
            vm.hint?.let {
                if (vm.showHint) Text(it, style = MaterialTheme.typography.bodySmall, color = RedText)
            }
        }

        Spacer(Modifier.height(8.dp))
        PrimaryButton("Save", vm::save)
        Spacer(Modifier.height(12.dp))
        }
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
        // The phone's own time picker, so it looks and works like the one in the rest of Android.
        val context = LocalContext.current
        DisposableEffect(Unit) {
            val c = Calendar.getInstance().apply { timeInMillis = vm.occurredAt }
            val dialog = android.app.TimePickerDialog(
                context,
                { _, hour, minute ->
                    c.set(Calendar.HOUR_OF_DAY, hour); c.set(Calendar.MINUTE, minute)
                    vm.pickDate(minOf(c.timeInMillis, System.currentTimeMillis()))
                },
                c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), android.text.format.DateFormat.is24HourFormat(context),
            )
            dialog.setOnDismissListener { timePicker = false }
            dialog.show()
            onDispose { dialog.setOnDismissListener(null); dialog.dismiss() }
        }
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
