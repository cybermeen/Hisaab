package com.example.hisaab.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.hisaab.ui.theme.RedText
import com.example.hisaab.util.Money

/** Set, change or remove one category's budget for the month on screen, straight from its bar. [onSave] gets null to remove it. */
@Composable
fun CategoryBudgetDialog(bar: CategoryBar, onDismiss: () -> Unit, onSave: (Long?) -> Unit) {
    var text by remember { mutableStateOf(bar.budgetMinor?.let(Money::toInput) ?: "") }
    var error by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${bar.name} budget") },
        text = {
            Column {
                Text("Spent so far: ${formatMoney(bar.amountMinor)}", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                HisaabTextField(
                    value = text,
                    onValueChange = { text = it.filter { c -> c.isDigit() || c == '.' }; error = false },
                    placeholder = "e.g. 8000",
                    leading = null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (error) Text("Enter an amount above zero", style = MaterialTheme.typography.bodySmall, color = RedText, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val minor = Money.parseToMinor(text)
                if (minor == null || minor <= 0) error = true else onSave(minor)
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (bar.budgetMinor != null) TextButton(onClick = { onSave(null) }) { Text("Remove", color = RedText) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
