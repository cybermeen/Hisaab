package com.example.hisaab.ui.screens.budget

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.hisaab.HisaabApplication
import com.example.hisaab.data.model.BudgetEntity
import com.example.hisaab.ui.appViewModel
import com.example.hisaab.ui.components.DangerButton
import com.example.hisaab.ui.components.HisaabTextField
import com.example.hisaab.ui.components.HisaabTopBar
import com.example.hisaab.ui.components.InfoBox
import com.example.hisaab.ui.components.PrimaryButton
import com.example.hisaab.ui.components.ScreenColumn
import com.example.hisaab.ui.theme.InkMuted
import com.example.hisaab.ui.theme.RedText
import com.example.hisaab.ui.components.monthLabel
import com.example.hisaab.util.MonthRange
import com.example.hisaab.util.Money
import com.example.hisaab.util.Months
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class BudgetViewModel(private val app: HisaabApplication, monthKey: String?) : ViewModel() {
    val month = monthKey?.let(::parseMonth) ?: Months.containing(System.currentTimeMillis())
    val current = app.database.budgetDao().observeForMonth(month.key)
        .map { rows -> rows.firstOrNull { it.category == BudgetEntity.OVERALL }?.amountMinor }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun save(minor: Long, onDone: () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            app.database.budgetDao().upsert(BudgetEntity(month.key, BudgetEntity.OVERALL, minor))
            app.undo.show("Budget set to ${Money.format(minor)}")
            launch(Dispatchers.Main) { onDone() }
        }
    }

    fun remove(onDone: () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            app.database.budgetDao().delete(month.key, BudgetEntity.OVERALL)
            app.undo.show("Budget removed")
            launch(Dispatchers.Main) { onDone() }
        }
    }
}

/** "2026-10" -> that month, or null if the text is not a month key. */
private fun parseMonth(key: String): MonthRange? {
    val (year, month) = key.split('-').takeIf { it.size == 2 }?.map { it.toIntOrNull() ?: return null } ?: return null
    return if (month in 1..12) Months.range(year, month - 1) else null
}

/** S18: one overall monthly budget. It is a guide, never a limit; nothing is blocked when it is passed. */
@Composable
fun BudgetScreen(monthKey: String?, onBack: () -> Unit, vm: BudgetViewModel = appViewModel { _, app -> BudgetViewModel(app, monthKey) }) {
    val current by vm.current.collectAsStateWithLifecycle()
    var text by remember { mutableStateOf("") }
    var filled by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    LaunchedEffect(current) {
        if (!filled && current != null) { text = Money.toInput(current!!); filled = true }
    }
    ScreenColumn {
        HisaabTopBar("Monthly budget", onBack)
        Text("How much do you plan to spend this month?", style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(12.dp))
        HisaabTextField(
            value = text,
            onValueChange = { text = it.filter { c -> c.isDigit() || c == '.' }; error = false },
            placeholder = "e.g. 25000",
            leading = null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
        )
        if (error) Text("Enter an amount above zero", style = MaterialTheme.typography.bodySmall, color = RedText, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(12.dp))
        InfoBox("A budget is a guide. Hisaab will show how you are doing against it, but it never stops you from spending.")
        Spacer(Modifier.height(16.dp))
        PrimaryButton("Save budget", {
            val minor = Money.parseToMinor(text)
            if (minor == null || minor <= 0) error = true else vm.save(minor, onBack)
        })
        if (current != null) {
            Spacer(Modifier.height(8.dp))
            DangerButton("Remove budget", { vm.remove(onBack) }, soft = true)
        }
        Text("Applies to ${monthLabel(vm.month)}.",
            style = MaterialTheme.typography.bodySmall, color = InkMuted, modifier = Modifier.padding(top = 12.dp))
    }
}
