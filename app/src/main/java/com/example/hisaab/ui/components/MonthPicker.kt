package com.example.hisaab.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.dp
import com.example.hisaab.ui.theme.InkFaint
import com.example.hisaab.ui.theme.PanelBlue
import com.example.hisaab.ui.theme.Teal
import com.example.hisaab.ui.theme.TealTint
import com.example.hisaab.util.MonthRange
import com.example.hisaab.util.Months
import java.text.DateFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val FIRST_YEAR = 2020

fun monthLabel(range: MonthRange): String = SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date(range.start))

/** "Oct 2026", for places where the full month name would not fit. */
fun monthLabelShort(range: MonthRange): String = SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(Date(range.start))

/** A month name with a down arrow. Tapping it opens [MonthPickerDialog]. Used by Home, Transactions and Insights. */
@Composable
fun MonthPickerButton(selected: MonthRange, onPick: (MonthRange) -> Unit, modifier: Modifier = Modifier, onDark: Boolean = false) {
    var open by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button) { open = true }
            .semantics { contentDescription = "Month: ${monthLabel(selected)}. Tap to change." },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tint = if (onDark) androidx.compose.ui.graphics.Color.White else MaterialTheme.colorScheme.onSurface
        Text(monthLabel(selected), style = MaterialTheme.typography.labelLarge, color = tint, maxLines = 1, softWrap = false)
        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = tint)
    }
    if (open) MonthPickerDialog(selected, onDismiss = { open = false }, onPick = { open = false; onPick(it) })
}

/** Pick a year with the arrows, then a month. Months after the current one cannot be chosen. */
@Composable
fun MonthPickerDialog(selected: MonthRange, onDismiss: () -> Unit, onPick: (MonthRange) -> Unit) {
    val now = Calendar.getInstance()
    val thisYear = now.get(Calendar.YEAR)
    val thisMonth = now.get(Calendar.MONTH)
    val picked = Calendar.getInstance().apply { timeInMillis = selected.start }
    var year by remember { mutableIntStateOf(picked.get(Calendar.YEAR)) }
    val names = remember { DateFormatSymbols.getInstance().shortMonths }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel", color = Teal) } },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { year-- }, enabled = year > FIRST_YEAR) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous year") }
                Text(year.toString(), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                IconButton(onClick = { year++ }, enabled = year < thisYear) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next year") }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (0 until 12).chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { month ->
                            val future = year > thisYear || (year == thisYear && month > thisMonth)
                            val isSelected = year == picked.get(Calendar.YEAR) && month == picked.get(Calendar.MONTH)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSelected) TealTint else PanelBlue)
                                    .clickable(enabled = !future, role = Role.Button) { onPick(Months.range(year, month)) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    names[month],
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (future) InkFaint else if (isSelected) Teal else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        },
    )
}
