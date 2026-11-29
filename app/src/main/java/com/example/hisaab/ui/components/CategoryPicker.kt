package com.example.hisaab.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.hisaab.data.model.Categories
import com.example.hisaab.ui.theme.Ink
import com.example.hisaab.ui.theme.Surface
import com.example.hisaab.ui.theme.Teal
import com.example.hisaab.ui.theme.TealTint

/**
 * The icon-over-label category grid used by the entry form, review cards and voice cards: main categories, then "More".
 * With [recent] (newest first), the categories the user picked lately come first, up to five, so the usual choice
 * is visible without opening "More" (IR8: recognition rather than recall).
 */
@Composable
fun CategoryPicker(selected: String?, onPick: (String) -> Unit, modifier: Modifier = Modifier, recent: List<String> = emptyList()) {
    val primary = if (recent.isEmpty()) Categories.main
    else (recent.filter { it in Categories.all } + Categories.main).distinct().take(5)
    val extra = Categories.all - primary.toSet()
    var moreOpen by remember { mutableStateOf(selected in extra) }
    val across = if (hugeText()) 1 else 3
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        (primary.map { it as String? } + listOf(null)).chunked(across).forEach { rowItems ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowItems.forEach { c ->
                    if (c == null) CategoryTile("More", Icons.Outlined.MoreHoriz, false, Modifier.weight(1f), "Show more categories") { moreOpen = !moreOpen }
                    else CategoryTile(c, categoryStyle(c).icon, selected == c, Modifier.weight(1f), "Choose $c") { onPick(c) }
                }
                repeat(across - rowItems.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (moreOpen) {
            extra.chunked(across).forEach { rowItems ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowItems.forEach { c -> CategoryTile(c, categoryStyle(c).icon, selected == c, Modifier.weight(1f), "Choose $c") { onPick(c) } }
                    repeat(across - rowItems.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun CategoryTile(name: String, icon: ImageVector, isSelected: Boolean, modifier: Modifier, label: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val tile = modifier
        .heightIn(min = 68.dp)
        .raised(shape, if (isSelected) 1.dp else 3.dp, if (isSelected) TealTint else Surface)
        .then(if (isSelected) Modifier.border(2.dp, Teal, shape) else Modifier)
        .clickable(role = Role.RadioButton, onClickLabel = label, onClick = onClick)
        .semantics { selected = isSelected }
        .padding(8.dp)

    @Composable
    fun Picture() = Icon(icon, null, tint = if (isSelected) Teal else Ink, modifier = Modifier.size(22.dp))

    @Composable
    fun Name() = Text(name, style = MaterialTheme.typography.labelMedium, fontWeight = if (isSelected) FontWeight.Bold else null)

    if (hugeText()) {
        Row(tile.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Picture()
            Name()
        }
    } else {
        Column(tile, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Picture()
            Name()
        }
    }
}
