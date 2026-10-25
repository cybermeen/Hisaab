package com.example.hisaab.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.hisaab.data.model.Categories
import com.example.hisaab.ui.theme.FieldBorder
import com.example.hisaab.ui.theme.InkNavy
import com.example.hisaab.ui.theme.Teal
import com.example.hisaab.ui.theme.TealTint

/** The icon-over-label category grid used by the entry form and the review cards: main categories, then "More". */
@Composable
fun CategoryPicker(selected: String?, onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    var moreOpen by remember { mutableStateOf(selected in Categories.more) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        (Categories.main.map { it as String? } + listOf(null)).chunked(3).forEach { rowItems ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowItems.forEach { c ->
                    if (c == null) CategoryTile("More", Icons.Outlined.MoreHoriz, moreOpen, Modifier.weight(1f), "Show more categories") { moreOpen = !moreOpen }
                    else CategoryTile(c, categoryStyle(c).icon, selected == c, Modifier.weight(1f), "Choose $c") { onPick(c) }
                }
                repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (moreOpen) {
            Categories.more.chunked(3).forEach { rowItems ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowItems.forEach { c -> CategoryTile(c, categoryStyle(c).icon, selected == c, Modifier.weight(1f), "Choose $c") { onPick(c) } }
                    repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun CategoryTile(name: String, icon: ImageVector, selected: Boolean, modifier: Modifier, label: String, onClick: () -> Unit) {
    Column(
        modifier
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) TealTint else Color.White)
            .border(if (selected) 2.dp else 1.dp, if (selected) Teal else FieldBorder, RoundedCornerShape(12.dp))
            .clickable(role = Role.RadioButton, onClickLabel = label, onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = if (name == "More") InkNavy else categoryStyle(name).color, modifier = Modifier.size(22.dp))
        Text(name, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}
