package com.example.hisaab.ui.screens.budget

import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.hisaab.ui.components.Card
import com.example.hisaab.ui.components.ListRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Alignment
import com.example.hisaab.data.model.Categories
import com.example.hisaab.ui.components.categoryStyle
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
import com.example.hisaab.ui.components.HisaabTextField
import com.example.hisaab.ui.components.HisaabTopBar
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

    /** Every saved budget for the month, keyed by category ([BudgetEntity.OVERALL] for the overall one). */
    val current = app.database.budgetDao().observeForMonth(month.key)
        .map { rows -> rows.associate { it.category to it.amountMinor } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Saves the overall budget and each category budget; a null or zero amount removes that budget. */
    fun save(amounts: Map<String, Long?>, onDone: () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val dao = app.database.budgetDao()
            val before = amounts.keys.associateWith { c -> dao.get(month.key, c)?.amountMinor }
            amounts.forEach { (category, minor) ->
                if (minor != null && minor > 0) dao.upsert(BudgetEntity(month.key, category, minor)) else dao.delete(month.key, category)
            }
            val overall = amounts[BudgetEntity.OVERALL]
            val restore = suspend {
                before.forEach { (c, old) -> if (old != null) dao.upsert(BudgetEntity(month.key, c, old)) else dao.delete(month.key, c) }
            }
            app.undo.show(if (overall != null && overall > 0) "Budget set to ${Money.format(overall)}" else "Budgets saved", com.example.hisaab.data.repo.UndoToken(restore = restore))
            launch(Dispatchers.Main) { onDone() }
        }
    }
}

/** "2026-10" -> that month, or null if the text is not a month key. */
private fun parseMonth(key: String): MonthRange? {
    val (year, month) = key.split('-').takeIf { it.size == 2 }?.map { it.toIntOrNull() ?: return null } ?: return null
    return if (month in 1..12) Months.range(year, month - 1) else null
}

/**
 * S18 / FR16: an overall monthly budget and optional budgets per category, with the amount not yet given to a
 * category shown as it changes. Budgets are a guide, never a limit; nothing is blocked when one is passed.
 */
@Composable
fun BudgetScreen(monthKey: String?, onBack: () -> Unit, vm: BudgetViewModel = appViewModel { _, app -> BudgetViewModel(app, monthKey) }) {
    val saved by vm.current.collectAsStateWithLifecycle()
    var overallText by remember { mutableStateOf("") }
    val categoryText = remember { mutableStateMapOf<String, String>() }
    var filled by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var byCategory by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(saved) {
        val rows = saved
        if (!filled && rows != null) {
            overallText = rows[BudgetEntity.OVERALL]?.let(Money::toInput) ?: ""
            Categories.all.forEach { c -> categoryText[c] = rows[c]?.let(Money::toInput) ?: "" }
            filled = true
        }
    }
    val overall = Money.parseToMinor(overallText)?.takeIf { it > 0 }
    val allocated = Categories.all.sumOf { c -> Money.parseToMinor(categoryText[c] ?: "")?.takeIf { it > 0 } ?: 0L }
    ScreenColumn(topBar = { HisaabTopBar("Monthly budget", onBack) }) {
        Text("Spending limit for ${monthLabel(vm.month)}", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(10.dp))
        HisaabTextField(
            value = overallText,
            onValueChange = { overallText = it.filter { c -> c.isDigit() || c == '.' }; error = null },
            placeholder = "Overall, e.g. 25000",
            filled = false,
            textStyle = MaterialTheme.typography.headlineSmall,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(14.dp))
        Card {
            ListRow(
                Icons.Outlined.Category, "Limits by category", subtitle = if (allocated > 0) "${Money.format(allocated)} set" else "Optional",
                onClick = { byCategory = !byCategory },
                trailing = { Icon(if (byCategory) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown, if (byCategory) "Shown" else "Hidden", tint = InkMuted) },
            )
            if (byCategory) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
                    if (overall != null) {
                        val left = overall - allocated
                        Text(
                            if (left >= 0) "${Money.format(left)} not given to a category" else "${Money.format(-left)} more than the overall limit",
                            style = MaterialTheme.typography.bodySmall, color = if (left >= 0) InkMuted else RedText,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                    Categories.all.forEach { c ->
                        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(categoryStyle(c).icon, null, modifier = Modifier.size(22.dp))
                            Text(c, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            HisaabTextField(
                                value = categoryText[c] ?: "",
                                onValueChange = { categoryText[c] = it.filter { ch -> ch.isDigit() || ch == '.' }; error = null },
                                placeholder = "None",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.width(130.dp).semantics { contentDescription = "Limit for $c" },
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = RedText, modifier = Modifier.padding(bottom = 6.dp)) }
        PrimaryButton("Save budget", {
            val bad = (listOf(overallText) + Categories.all.map { categoryText[it] ?: "" }).any { it.isNotBlank() && (Money.parseToMinor(it) ?: 0L) <= 0 }
            if (bad) error = "Enter an amount above zero, or clear the box."
            else vm.save(
                buildMap {
                    put(BudgetEntity.OVERALL, overall)
                    Categories.all.forEach { c -> put(c, Money.parseToMinor(categoryText[c] ?: "")) }
                },
                onBack,
            )
        })
        Text("A guide only. Nothing is blocked.", style = MaterialTheme.typography.bodySmall, color = InkMuted, modifier = Modifier.padding(top = 12.dp))
    }
}
