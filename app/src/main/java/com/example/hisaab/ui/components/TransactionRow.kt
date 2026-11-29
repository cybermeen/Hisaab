package com.example.hisaab.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.hisaab.data.model.Direction
import com.example.hisaab.ui.theme.Amber
import com.example.hisaab.ui.theme.GreenText
import com.example.hisaab.ui.theme.Ink
import com.example.hisaab.ui.theme.InkMuted

data class RowBadge(val text: String, val kind: PillKind)

/** Display data for one transaction. The same row is used on Home, Activity, Insights and Review (IR13). */
data class TransactionRowData(
    val txnId: String,
    val merchant: String,
    val amountMinor: Long,
    val direction: Direction,
    /** e.g. "15:20" */
    val subtitle: String,
    val category: String?,
    val badge: RowBadge? = null,
)

/**
 * One payment. A screen reader reads it as a single item.
 * [showCategory] is false where every row in the list has the same category already named above it.
 */
@Composable
fun TransactionRow(data: TransactionRowData, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, showCategory: Boolean = true) {
    val style = categoryStyle(data.category)
    val amount = formatMoney(data.amountMinor)
    val amountText = if (data.direction == Direction.CREDIT) "+$amount" else amount
    val categoryText = data.category ?: "No category"
    val tap = if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier

    val huge = hugeText()

    @Composable
    fun Amount() = Text(
        amountText,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = if (data.direction == Direction.CREDIT) GreenText else Ink,
        maxLines = 1,
    )

    Row(
        modifier = modifier
            .then(tap)
            .heightIn(min = 68.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconTile(style.icon)
        Column(modifier = Modifier.weight(1f)) {
            Text(data.merchant, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val attention = data.badge?.kind == PillKind.Warning || data.badge?.kind == PillKind.Danger
            val lead = data.badge?.text ?: categoryText.takeIf { showCategory }
            val line = buildAnnotatedString {
                if (lead != null) {
                    if (attention) withStyle(SpanStyle(color = Amber, fontWeight = FontWeight.SemiBold)) { append(lead) } else append(lead)
                    append(" · ")
                }
                append(data.subtitle)
            }
            Text(line, style = MaterialTheme.typography.bodySmall, color = InkMuted, maxLines = if (huge) 3 else 2)
            if (huge) Amount()
        }
        if (!huge) Amount()
        if (onClick != null) Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = InkMuted, modifier = Modifier.size(20.dp))
    }
}
