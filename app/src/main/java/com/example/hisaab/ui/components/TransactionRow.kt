package com.example.hisaab.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import com.example.hisaab.ui.theme.InkMuted
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.hisaab.data.model.Direction

data class RowBadge(val text: String, val kind: PillKind)

/** Display data for one transaction card. The same card is used in the feed, review, search and detail (IR13). */
data class TransactionRowData(
    val txnId: String,
    val merchant: String,
    val amountMinor: Long,
    val direction: Direction,
    /** e.g. "15:20 · Bank SMS" */
    val subtitle: String,
    val category: String?,
    val badge: RowBadge? = null,
)

@Composable
fun TransactionRow(data: TransactionRowData, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val style = categoryStyle(data.category)
    val amount = formatMoney(data.amountMinor)
    val amountText = if (data.direction == Direction.CREDIT) "+$amount" else amount
    val categoryText = data.category ?: "Category missing"
    val tap = if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier

    Row(
        modifier = modifier
            .then(tap)
            .heightIn(min = 64.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(style.tint, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(style.icon, contentDescription = null, tint = style.color, modifier = Modifier.size(22.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                data.merchant,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                data.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                // Wrap instead of cutting off, so the source is never hidden.
                maxLines = 2,
            )
            data.badge?.let { StatusPill(it.text, it.kind, modifier = Modifier.padding(top = 4.dp)) }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                amountText,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Text(
                categoryText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        if (onClick != null) Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = InkMuted, modifier = Modifier.size(20.dp))
    }
}
