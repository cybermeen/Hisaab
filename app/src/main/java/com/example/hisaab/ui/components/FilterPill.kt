package com.example.hisaab.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.hisaab.ui.theme.Ink
import com.example.hisaab.ui.theme.Surface
import com.example.hisaab.ui.theme.Teal
import com.example.hisaab.ui.theme.TealTint

/**
 * A filter that opens a menu or a picker. The left side gets more padding than the arrow side, because the arrow already
 * carries its own space, so the two sides look even. A long label is cut short before the arrow.
 * [active] marks a filter that is narrowing the list. Pass [cut] as false where the pill sits in a row that scrolls
 * sideways: there is no width to cut against, and the whole label is shown.
 */
@Composable
fun FilterPill(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, active: Boolean = false, cut: Boolean = true) {
    val colour = if (active) Teal else Ink
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .control(CircleShape, fill = if (active) TealTint else Surface)
            .clickable(role = Role.DropdownList, onClick = onClick)
            .padding(start = 14.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            color = colour,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = if (cut) Modifier.weight(1f, fill = false) else Modifier,
        )
        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = colour, modifier = Modifier.size(18.dp))
    }
}
