package com.example.hisaab.ui.screens.entry

import com.example.hisaab.ui.components.hugeText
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hisaab.ui.appViewModel
import com.example.hisaab.ui.components.CategoryPicker
import com.example.hisaab.ui.components.DayDialog
import com.example.hisaab.ui.components.HisaabTextField
import com.example.hisaab.ui.components.HisaabTopBar
import com.example.hisaab.ui.components.PrimaryButton
import com.example.hisaab.ui.components.ScreenPadding
import com.example.hisaab.ui.components.TimeWheelDialog
import com.example.hisaab.ui.components.clockText
import com.example.hisaab.ui.components.raised
import com.example.hisaab.ui.components.sourceLabel
import com.example.hisaab.ui.components.withTime
import com.example.hisaab.ui.theme.InkMuted
import com.example.hisaab.ui.theme.RedText
import com.example.hisaab.ui.theme.Teal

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
        HisaabTopBar(if (vm.editingCaptured) "Edit payment" else if (vm.isEditing) "Edit expense" else "Add cash expense", onDone)
        Column(Modifier.weight(1f).padding(horizontal = ScreenPadding)) {
            // Tapping the amount opens the phone's own number keypad.
            val amountFocus = remember { FocusRequester() }
            Row(
                Modifier.fillMaxWidth().raised()
                    .clickable(role = Role.Button, onClickLabel = "Type the amount") { amountFocus.requestFocus() }
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Amount", style = MaterialTheme.typography.labelLarge, color = InkMuted)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Rs ", style = MaterialTheme.typography.displayLarge)
                        BasicTextField(
                            value = vm.amountText,
                            onValueChange = vm::setAmount,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            textStyle = MaterialTheme.typography.displayLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(Teal),
                            modifier = Modifier.weight(1f).focusRequester(amountFocus).semantics { contentDescription = "Amount in rupees" },
                            decorationBox = { inner ->
                                Box { if (vm.amountText.isEmpty()) Text("0", style = MaterialTheme.typography.displayLarge, color = InkMuted); inner() }
                            },
                        )
                    }
                }
                Icon(Icons.Outlined.Edit, contentDescription = null, tint = Teal)
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 14.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Category grid: the main ones, then "More" for the rest
                CategoryPicker(vm.category, vm::pickCategory, recent = recent)

                // Date and time
                if (hugeText()) {
                    PickerChip(Icons.Outlined.CalendarToday, dateOf(vm.occurredAt), "Change date", Modifier.fillMaxWidth()) { datePicker = true }
                    PickerChip(Icons.Outlined.Schedule, clockText(vm.occurredAt), "Change time", Modifier.fillMaxWidth()) { timePicker = true }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PickerChip(Icons.Outlined.CalendarToday, dateOf(vm.occurredAt), "Change date", Modifier.weight(1f)) { datePicker = true }
                        PickerChip(Icons.Outlined.Schedule, clockText(vm.occurredAt), "Change time", Modifier.widthIn(min = 128.dp)) { timePicker = true }
                    }
                }

                // Source
                Box {
                    PickerChip(null, "Paid from: " + sourceLabel(sources.firstOrNull { it.id == vm.sourceId }), "Change where it was paid from", Modifier.fillMaxWidth(), trailingArrow = true) { sourceOpen = true }
                    GlassMenu(sourceOpen, { sourceOpen = false }) {
                        sources.forEach { s -> GlassMenuItem(s.displayName, { sourceOpen = false; vm.pickSource(s.id) }, selected = s.id == vm.sourceId) }
                    }
                }

                HisaabTextField(
                    vm.merchant, { vm.merchant = it }, if (vm.editingCaptured) "Paid to" else "Paid to (optional)",
                    Modifier.fillMaxWidth().semantics { contentDescription = "Merchant or person paid" }, filled = false,
                )
                HisaabTextField(
                    vm.note, { vm.note = it }, "Note (optional)",
                    Modifier.fillMaxWidth().semantics { contentDescription = "Note about this expense" }, filled = false,
                )
                vm.hint?.let {
                    if (vm.showHint) Text(it, style = MaterialTheme.typography.bodyMedium, color = RedText)
                }
            }

            Spacer(Modifier.height(8.dp))
            PrimaryButton("Save", vm::save)
            Spacer(Modifier.height(12.dp))
        }
    }

    if (datePicker) DayDialog(vm.occurredAt, onDismiss = { datePicker = false }) { vm.pickDate(it); datePicker = false }
    if (timePicker) TimeWheelDialog(vm.occurredAt, onDismiss = { timePicker = false }) { hour, minute ->
        vm.pickDate(withTime(vm.occurredAt, hour, minute))
        timePicker = false
    }
}

private fun dateOf(t: Long): String = java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.getDefault()).format(java.util.Date(t))

@Composable
private fun PickerChip(icon: ImageVector?, text: String, action: String, modifier: Modifier, trailingArrow: Boolean = false, onClick: () -> Unit) {
    Row(
        modifier.heightIn(min = 54.dp).raised(RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClickLabel = action, onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = InkMuted, modifier = Modifier.size(20.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
        if (trailingArrow) Icon(Icons.Outlined.KeyboardArrowDown, null, tint = InkMuted)
    }
}
