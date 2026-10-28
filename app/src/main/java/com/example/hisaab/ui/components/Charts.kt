package com.example.hisaab.ui.components

import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.Icons
import androidx.compose.ui.text.drawText
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.hisaab.data.insights.InsightCompare
import com.example.hisaab.ui.theme.Berry
import com.example.hisaab.ui.theme.OverBudgetRed
import com.example.hisaab.ui.theme.InkMuted
import com.example.hisaab.ui.theme.Teal
import com.example.hisaab.ui.theme.TrackGrey

/** One category's spending for a month. [budgetMinor] is the category's own budget, if it has one. */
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

/** Spending on one day of the month, for the line chart. */
data class DayPoint(val day: Int, val amountMinor: Long)

private const val NEAR_LIMIT = 0.8f

/**
 * A bar that fades from [color] into berry where spending passes 80% of the budget, so the part that is close
 * to the limit is visible without turning the whole bar berry. [fraction] is how much of the track is filled;
 * [berryFrom] is where, as a fraction of the track, the berry zone starts (null for no berry).
 */
@Composable
fun GradientBar(fraction: Float, color: Color, berryFrom: Float?, modifier: Modifier = Modifier, height: androidx.compose.ui.unit.Dp = 8.dp) {
    val filled = fraction.coerceIn(0f, 1f)
    Box(modifier.fillMaxWidth().height(height).clip(CircleShape).background(TrackGrey)) {
        if (filled > 0f) {
            val brush = if (berryFrom != null && filled > berryFrom) {
                val start = (berryFrom / filled - 0.12f).coerceIn(0f, 0.98f)
                val end = (berryFrom / filled + 0.12f).coerceIn(start + 0.01f, 1f)
                Brush.horizontalGradient(start to color, end to OverBudgetRed, 1f to OverBudgetRed)
            } else Brush.horizontalGradient(listOf(color, color))
            Box(Modifier.fillMaxWidth(filled).height(height).clip(CircleShape).background(brush))
        }
    }
}

/** "Where your money went": one row per category with its own colour and a gradient bar. */
@Composable
fun CategoryBars(bars: List<CategoryBar>, modifier: Modifier = Modifier, onClick: ((CategoryBar) -> Unit)? = null) {
    val largest = bars.maxOfOrNull { it.amountMinor }?.coerceAtLeast(1L) ?: 1L
    Column(modifier) {
        bars.forEach { bar ->
            val style = categoryStyle(bar.name)
            val amount = formatMoney(bar.amountMinor)
            val overText = bar.overMinor?.let { formatMoney(it) }
            val budgetText = bar.budgetMinor?.let { " of ${formatMoney(it)} budget" } ?: ""
            val budget = bar.budgetMinor
            val fraction: Float
            val berryFrom: Float?
            if (bar.overMinor != null) {
                // Past the limit: the whole bar is berry and full.
                fraction = 1f
                berryFrom = 0f
            } else if (budget != null && budget > 0) {
                fraction = bar.amountMinor.toFloat() / budget
                berryFrom = NEAR_LIMIT
            } else {
                fraction = bar.amountMinor.toFloat() / largest
                berryFrom = if (bar.nearLimit) NEAR_LIMIT else null
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 4.dp)
                    .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClickLabel = if (bar.grouped) "See every category" else "Set ${bar.name} budget") { onClick(bar) } else Modifier)
                    .semantics(mergeDescendants = true) {
                        contentDescription = "${bar.name}, $amount" + budgetText + (if (bar.overMinor == 0L) ", limit reached" else overText?.let { ", over budget by $it" } ?: if (bar.nearLimit) ", close to the budget limit" else "")
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(style.icon, null, tint = if (bar.overMinor != null) OverBudgetRed else style.color, modifier = Modifier.size(22.dp))
                Column(Modifier.weight(1f)) {
                    Row {
                        Text(bar.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, modifier = Modifier.weight(1f))
                        Text(amount, style = MaterialTheme.typography.bodyMedium, maxLines = 1, softWrap = false)
                    }
                    GradientBar(fraction, style.color, berryFrom, Modifier.padding(top = 5.dp))
                    if (budget != null || bar.nearLimit || bar.overMinor != null) {
                        val status = if (bar.overMinor == 0L) "Limit reached" else overText?.let { "Over budget by $it" } ?: if (bar.nearLimit) "close to limit" else null
                        Text(
                            listOfNotNull(budget?.let { "of ${formatMoney(it)} budget" }, status).joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (bar.overMinor != null) FontWeight.SemiBold else null,
                            color = if (bar.nearLimit || bar.overMinor != null) OverBudgetRed else InkMuted,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
                if (onClick != null) Icon(Icons.Outlined.ChevronRight, null, tint = InkMuted)
            }
        }
    }
}

/** This month against last month (or this week against usual) as ONE bar: the comparison behind, the current figure on top. */
@Composable
fun CompareBar(compare: InsightCompare, modifier: Modifier = Modifier) {
    val top = maxOf(compare.firstMinor, compare.secondMinor, 1L).toFloat()
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Legend(Teal, compare.firstLabel, formatMoney(compare.firstMinor))
            Legend(Berry, compare.secondLabel, formatMoney(compare.secondMinor))
        }
        Spacer(Modifier.height(8.dp))
        // One bar: the current figure fills the track in teal; the comparison is a thinner berry bar drawn over it,
        // so both stay visible whichever is longer.
        Box(Modifier.fillMaxWidth().height(18.dp), contentAlignment = Alignment.CenterStart) {
            Box(Modifier.fillMaxWidth().height(18.dp).clip(CircleShape).background(TrackGrey))
            Box(Modifier.fillMaxWidth((compare.firstMinor / top).coerceAtLeast(0.02f)).height(18.dp).clip(CircleShape).background(Teal))
            Box(
                Modifier.fillMaxWidth((compare.secondMinor / top).coerceAtLeast(0.02f)).height(8.dp).clip(CircleShape)
                    .background(Berry).border(1.5.dp, Color.White, CircleShape),
            )
        }
    }
}

@Composable
private fun Legend(color: Color, label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall, color = InkMuted)
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        }
    }
}

private fun sliceBrush(color: Color, center: Offset, radius: Float) =
    Brush.radialGradient(
        listOf(androidx.compose.ui.graphics.lerp(color, Color.White, 0.22f), color, androidx.compose.ui.graphics.lerp(color, Color.Black, 0.07f)),
        center, radius,
    )

/** A pie of the month's categories in their own colours, with a legend underneath that carries the same numbers. */
@Composable
fun CategoryPie(bars: List<CategoryBar>, modifier: Modifier = Modifier) {
    val total = bars.sumOf { it.amountMinor }.coerceAtLeast(1L)
    val summary = bars.joinToString(", ") { "${it.name} ${(it.amountMinor * 100 / total)} percent" }
    Column(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxWidth(0.62f).aspectRatio(1f).semantics { contentDescription = "Spending by category: $summary" }) {
                val center = Offset(size.width / 2, size.height / 2)
                val radius = size.width / 2
                // Soft shadow under the pie, then shaded slices, then a glossy sheen over the top.
                drawCircle(Color.Black.copy(alpha = 0.10f), radius * 0.97f, center + Offset(0f, 7.dp.toPx()))
                var start = -90f
                bars.forEach { bar ->
                    val sweep = 360f * bar.amountMinor / total
                    drawArc(sliceBrush(categoryStyle(bar.name).color, center, radius), start, (sweep - 1.5f).coerceAtLeast(0.5f), useCenter = true, size = Size(size.width, size.height))
                    val percent = (bar.amountMinor * 100 / total).toInt()
                    if (percent >= 8) {
                        val mid = Math.toRadians((start + sweep / 2).toDouble())
                        val r = size.width * 0.33f
                        val x = size.width / 2 + (r * Math.cos(mid)).toFloat()
                        val y = size.height / 2 + (r * Math.sin(mid)).toFloat()
                        val paint = android.graphics.Paint().apply {
                            color = android.graphics.Color.WHITE
                            textSize = 15.dp.toPx()
                            isFakeBoldText = true
                            textAlign = android.graphics.Paint.Align.CENTER
                            isAntiAlias = true
                        }
                        drawContext.canvas.nativeCanvas.drawText("$percent%", x, y + paint.textSize / 3, paint)
                    }
                    start += sweep
                }
                drawCircle(
                    Brush.linearGradient(
                        listOf(Color.White.copy(alpha = 0.38f), Color.White.copy(alpha = 0.06f), Color.Transparent),
                        start = Offset(size.width * 0.12f, size.height * 0.06f),
                        end = Offset(size.width * 0.6f, size.height * 0.6f),
                    ),
                    radius, center,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        bars.forEach { bar ->
            Row(Modifier.fillMaxWidth().heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(categoryStyle(bar.name).color))
                Text(bar.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text("${bar.amountMinor * 100 / total}%", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                Text(formatMoney(bar.amountMinor), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private val ChartTop = Color(0xFF14707A)
private val ChartBottom = Color(0xFF0E5560)
private val ChartLine = Color(0xFF8BF3DC)

/** Daily spending as a line on a teal card, with the busiest day labelled and every number also in the summary text. */
@Composable
/** [highlightDay] is today when the month shown is the current one; its point is labelled, or the latest point if today has none. */
fun DailyChart(title: String, points: List<DayPoint>, modifier: Modifier = Modifier, highlightDay: Int? = null) {
    val peak = points.maxByOrNull { it.amountMinor }
    val marked = points.firstOrNull { it.day == highlightDay } ?: points.lastOrNull()
    val summary = "$title. Amount in rupees by day of the month. " + (marked?.let { "Day ${it.day}, ${formatMoney(it.amountMinor)}." } ?: "No spending yet.")
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Brush.verticalGradient(listOf(ChartTop, ChartBottom))).padding(16.dp)
            .semantics(mergeDescendants = true) { contentDescription = summary },
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)
        Spacer(Modifier.height(10.dp))
        if (points.size < 2 || peak == null || peak.amountMinor <= 0) {
            Text("Shows once spending is on two different days.", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
            return@Column
        }
        Text("Amount spent (Rs)", style = MaterialTheme.typography.labelMedium, color = Color.White)
        Spacer(Modifier.height(4.dp))
        val top = peak.amountMinor.toFloat()
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        val labelStyle = MaterialTheme.typography.labelSmall.copy(color = Color.White.copy(alpha = 0.85f))
        val markedText = marked?.let { formatMoney(it.amountMinor) }
        Canvas(Modifier.fillMaxWidth().height(150.dp)) {
            val w = size.width
            val h = size.height - 6.dp.toPx()
            val first = points.first().day
            val span = (points.last().day - first).coerceAtLeast(1)
            val left = 46.dp.toPx()
            fun x(day: Int) = (day - first).toFloat() / span * (w - left - 6.dp.toPx()) + left
            fun y(v: Long) = h - (v / top) * (h - 14.dp.toPx())
            listOf(0f, 0.5f, 1f).forEach { f ->
                val gy = h - f * (h - 14.dp.toPx())
                drawLine(Color.White.copy(alpha = 0.18f), Offset(left, gy), Offset(w, gy), strokeWidth = 1.dp.toPx())
                val label = measurer.measure(axisLabel((top * f).toLong()), labelStyle)
                drawText(label, topLeft = Offset(left - label.size.width - 6.dp.toPx(), gy - label.size.height / 2f))
            }
            val line = Path()
            val fill = Path()
            points.forEachIndexed { i, p ->
                if (i == 0) { line.moveTo(x(p.day), y(p.amountMinor)); fill.moveTo(x(p.day), h); fill.lineTo(x(p.day), y(p.amountMinor)) }
                else { line.lineTo(x(p.day), y(p.amountMinor)); fill.lineTo(x(p.day), y(p.amountMinor)) }
            }
            fill.lineTo(x(points.last().day), h); fill.close()
            drawPath(fill, Brush.verticalGradient(listOf(ChartLine.copy(alpha = 0.30f), Color.Transparent)))
            drawPath(line, ChartLine, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
            points.forEach { p -> drawCircle(Color.White, 3.5.dp.toPx(), Offset(x(p.day), y(p.amountMinor))) }
            if (marked != null) {
                val at = Offset(x(marked.day), y(marked.amountMinor))
                drawCircle(ChartLine, 6.dp.toPx(), at)
                drawCircle(Color.White, 3.dp.toPx(), at)
                val tag = measurer.measure(markedText.orEmpty(), labelStyle.copy(color = Color.White, fontWeight = FontWeight.SemiBold))
                val nearRight = at.x > w * 0.7f
                val tx = if (nearRight) at.x - tag.size.width - 12.dp.toPx() else (at.x - tag.size.width / 2f).coerceAtLeast(left)
                val ty = if (nearRight) (at.y - tag.size.height / 2f).coerceAtLeast(0f) else (at.y - tag.size.height - 10.dp.toPx()).coerceAtLeast(0f)
                drawText(tag, topLeft = Offset(tx, ty))
            }
        }
        Spacer(Modifier.height(6.dp))
        val first = points.first().day
        val last = points.last().day
        // Every day while the range is short enough to fit, otherwise every fifth day.
        val ticks = if (last - first <= 10) (first..last).toList() else (first..last).filter { it % 5 == 0 }
        Canvas(Modifier.fillMaxWidth().height(16.dp)) {
            val left = 46.dp.toPx()
            val span = (last - first).coerceAtLeast(1)
            ticks.forEach { day ->
                val label = measurer.measure(day.toString(), labelStyle)
                val cx = (day - first).toFloat() / span * (size.width - left - 6.dp.toPx()) + left
                drawText(label, topLeft = Offset((cx - label.size.width / 2f).coerceIn(0f, size.width - label.size.width), 0f))
            }
        }
        Text("Day of the month", style = MaterialTheme.typography.labelMedium, color = Color.White, modifier = Modifier.fillMaxWidth().padding(start = 40.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** Short y-axis amount such as "Rs 3.1k"; the axis is in whole rupees whatever the paisa setting. */
private fun axisLabel(minor: Long): String {
    val rupees = minor / 100.0
    return when {
        rupees >= 1_000_000 -> "Rs %.1fM".format(rupees / 1_000_000)
        rupees >= 1_000 -> "Rs %.1fk".format(rupees / 1_000)
        else -> "Rs %d".format(rupees.toLong())
    }
}
