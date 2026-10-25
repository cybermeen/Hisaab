package com.example.hisaab.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.hisaab.ui.components.categoryStyle
import com.example.hisaab.ui.theme.InkMuted
import com.example.hisaab.ui.theme.InkNavy
import com.example.hisaab.ui.theme.PanelBlue

/**
 * The Add sheet (S11): Speak and Type side by side with equal weight (IR6), then recent categories.
 * Voice recognition is not built yet, so Speak is shown but switched off, with the reason stated.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSheet(recentCategories: List<String>, onDismiss: () -> Unit, onType: (category: String?) -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Add a cash expense", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Normal))
                    Text("Digital spending is captured automatically.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.Close, contentDescription = "Close") }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ActionTile(Icons.Outlined.Mic, "Speak", "Not available yet", enabled = false, onClick = {}, modifier = Modifier.weight(1f))
                ActionTile(Icons.Outlined.Keyboard, "Type", null, enabled = true, onClick = { onType(null) }, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(20.dp))
            Text("Recent categories", style = MaterialTheme.typography.labelLarge, color = InkMuted)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                recentCategories.take(3).forEach { category ->
                    val style = categoryStyle(category)
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(PanelBlue)
                            .clickable(role = Role.Button, onClickLabel = "Add a $category expense") { onType(category) }
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(style.icon, null, tint = InkNavy, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(category, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionTile(icon: ImageVector, label: String, caption: String?, enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    Column(
        modifier = modifier
            .heightIn(min = 100.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(PanelBlue)
            .alpha(if (enabled) 1f else 0.55f)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(16.dp)
            .semantics(mergeDescendants = true) { contentDescription = if (caption != null) "$label. $caption" else label },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = InkNavy, modifier = Modifier.size(26.dp))
        Spacer(Modifier.height(8.dp))
        Text(label, style = MaterialTheme.typography.titleMedium)
        if (caption != null) Text(caption, style = MaterialTheme.typography.labelSmall, color = InkMuted)
    }
}
