package com.example.hisaab.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.hisaab.data.insights.InsightCompare
import com.example.hisaab.data.insights.SpendBucket
import com.example.hisaab.ui.theme.Ink
import com.example.hisaab.ui.theme.InkFaint
import com.example.hisaab.ui.theme.InkMuted
import com.example.hisaab.ui.theme.OverBudgetRed
import com.example.hisaab.ui.theme.Teal
import com.example.hisaab.ui.theme.TrackGrey

/** One category's spending for a period. [budgetMinor] is the category's own budget, if it has one. */
data class CategoryBar(
    val name: String,
    val amountMinor: Long,
    /** At 80% or more of the limit but not past it. */
    val nearLimit: Boolean,
    val budgetMinor: Long? = null,
    /** How far past the limit, when it is past it. */
    val overMinor: Long? = null,
    /** True for the "Other" row that also holds the smaller categories (IR11). */
    val grouped: Boolean = false,
)

/** A rounded progress bar. */
@Composable
fun ProgressLine(fraction: Float, color: Color = Teal, modifier: Modifier = Modifier, height: Dp = 8.dp, track: Color = TrackGrey) {
    val filled = fraction.coerceIn(0f, 1f)
    Box(modifier.fillMaxWidth().height(height).clip(CircleShape).background(track)) {
        if (filled > 0f) Box(Modifier.fillMaxWidth(filled).height(height).clip(CircleShape).background(color))
    }
}

/** One row per category: icon, name, amount and a bar. A budget that is nearly or fully used says so in words. */
@Composable
fun CategoryBars(
    bars: List<CategoryBar>,
    modifier: Modifier = Modifier,
    actionLabel: (CategoryBar) -> String = { "Set ${it.name} budget" },
    onClick: ((CategoryBar) -> Unit)? = null,
) {
    val largest = bars.maxOfOrNull { it.amountMinor }?.coerceAtLeast(1L) ?: 1L
    // The room above the first row and below the last matches the other lists and clears the round corners.
    Column(modifier.padding(vertical = 8.dp)) {
        bars.forEach { bar ->
            val amount = formatMoney(bar.amountMinor)
            val budget = bar.budgetMinor
            val warn = bar.nearLimit || bar.overMinor != null
            val status = when {
                bar.overMinor == 0L -> "Limit reached"
                bar.overMinor != null -> "Over budget by ${formatMoney(bar.overMinor)}"
                bar.nearLimit -> "Close to limit"
                else -> null
            }
            val fraction = when {
                bar.overMinor != null -> 1f
                budget != null && budget > 0 -> bar.amountMinor.toFloat() / budget
                else -> bar.amountMinor.toFloat() / largest
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClickLabel = actionLabel(bar)) { onClick(bar) } else Modifier)
                    .heightIn(min = 60.dp)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconTile(categoryStyle(bar.name).icon, size = 38.dp)
                Column(Modifier.weight(1f)) {
                    if (hugeText()) {
                        Text(bar.name, style = MaterialTheme.typography.titleMedium)
                        Text(amount, style = MaterialTheme.typography.titleMedium, maxLines = 1, softWrap = false)
                    } else {
                        Row {
                            Text(bar.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, modifier = Modifier.weight(1f))
                            Text(amount, style = MaterialTheme.typography.titleMedium, maxLines = 1, softWrap = false)
                        }
                    }
                    ProgressLine(fraction, if (warn) OverBudgetRed else Teal, Modifier.padding(top = 6.dp), 6.dp)
                    if (budget != null || status != null) {
                        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (warn) Icon(Icons.Outlined.WarningAmber, null, tint = OverBudgetRed, modifier = Modifier.size(14.dp))
                            Text(
                                listOfNotNull(budget?.let { "of ${formatMoney(it)}" }, status).joinToString(" · "),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (warn) OverBudgetRed else InkMuted,
                            )
                        }
                    }
                }
                if (onClick != null) Icon(Icons.Outlined.ChevronRight, null, tint = InkMuted, modifier = Modifier.size(20.dp))
            }
        }
    }
}

private val ChartHeight = 150.dp
private val MinBarWidth = 48.dp

/**
 * Spending over time as bars. Each bar is a button: tapping it picks that day, month or year; tapping it again clears the
 * choice. A screen reader reads each bar's date and amount. Many bars scroll sideways, starting at the newest.
 */
@Composable
fun SpendChart(buckets: List<SpendBucket>, selected: Int?, onSelect: (Int?) -> Unit, modifier: Modifier = Modifier) {
    val top = buckets.maxOfOrNull { it.amountMinor }?.coerceAtLeast(1L) ?: 1L
    Column(modifier.fillMaxWidth()) {
        Text("Highest bar ${shortMoney(buckets.maxOfOrNull { it.amountMinor } ?: 0L)}", style = MaterialTheme.typography.labelMedium, color = InkMuted)
        Spacer(Modifier.height(8.dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val width = maxOf(MinBarWidth, maxWidth / buckets.size.coerceAtLeast(1))
            val scroll = rememberScrollState()
            val newest = buckets.indexOfLast { it.amountMinor > 0 }
            LaunchedEffect(buckets.firstOrNull()?.start, buckets.size) {
                // Show the newest spending first; older bars are a swipe away.
                if (newest >= 0 && width * buckets.size > maxWidth) scroll.scrollTo(Int.MAX_VALUE.takeIf { newest > buckets.size / 2 } ?: 0)
            }
            Row(Modifier.horizontalScroll(scroll)) {
                buckets.forEachIndexed { i, b ->
                    val on = selected == i
                    val dim = selected != null && !on
                    Column(
                        Modifier
                            .width(width)
                            .clip(RoundedCornerShape(12.dp))
                            .selectable(selected = on, role = Role.Button) { onSelect(if (on) null else i) }
                            .semantics(mergeDescendants = true) { contentDescription = "${b.name}, ${com.example.hisaab.util.Money.format(b.amountMinor)}" },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.height(ChartHeight).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                            val share = b.amountMinor.toFloat() / top
                            val barHeight = if (b.amountMinor > 0) maxOf(6.dp, ChartHeight * share) else 3.dp
                            Box(
                                Modifier
                                    .width(minOf(26.dp, width - 12.dp))
                                    .height(barHeight)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (b.amountMinor == 0L) TrackGrey else if (dim) InkFaint.copy(alpha = 0.55f) else Teal),
                            )
                        }
                        Text(
                            b.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (on) Ink else InkMuted,
                            fontWeight = if (on) FontWeight.Bold else null,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.heightIn(min = 24.dp).padding(top = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

/** A short amount such as "Rs 3.1k", for places where the full one would not fit. */
fun shortMoney(minor: Long): String {
    val rupees = minor / 100.0
    return when {
        rupees >= 1_000_000 -> "Rs %.1fM".format(rupees / 1_000_000)
        rupees >= 1_000 -> "Rs %.1fk".format(rupees / 1_000)
        else -> "Rs %d".format(rupees.toLong())
    }
}

/** This month against last month (or this week against usual): two bars with their amounts. */
@Composable
fun CompareBar(compare: InsightCompare, modifier: Modifier = Modifier) {
    val top = maxOf(compare.firstMinor, compare.secondMinor, 1L).toFloat()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Triple(compare.firstLabel, compare.firstMinor, Teal), Triple(compare.secondLabel, compare.secondMinor, InkFaint)).forEach { (label, amount, color) ->
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Row {
                    Text(label, style = MaterialTheme.typography.labelMedium, color = InkMuted, modifier = Modifier.weight(1f))
                    Text(formatMoney(amount), style = MaterialTheme.typography.labelMedium)
                }
                ProgressLine((amount / top).coerceAtLeast(0.02f), color, Modifier.padding(top = 3.dp))
            }
        }
    }
}
