package com.example.hisaab.ui.screens.home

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.hisaab.ui.components.categoryStyle
import com.example.hisaab.ui.components.raised
import com.example.hisaab.ui.theme.Ink
import com.example.hisaab.ui.theme.InkMuted
import com.example.hisaab.ui.theme.ScreenBackground
import com.example.hisaab.ui.theme.Surface
import com.example.hisaab.ui.theme.Teal

/** The sheet behind the add button: speak or type, or start from a category used lately. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSheet(recentCategories: List<String>, onDismiss: () -> Unit, onType: (category: String?) -> Unit, onSpeak: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = ScreenBackground,
    ) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
            Text("Add expense", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 4.dp).semantics { heading() })
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ActionTile(Icons.Outlined.Mic, "Speak", "\"450 lunch\"", Teal, Color.White, onSpeak, Modifier.weight(1f))
                ActionTile(Icons.Outlined.Keyboard, "Type", "One expense", Surface, Ink, { onType(null) }, Modifier.weight(1f))
            }
            Spacer(Modifier.height(20.dp))
            Text("Quick type", style = MaterialTheme.typography.labelLarge, color = InkMuted, modifier = Modifier.padding(start = 4.dp))
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                recentCategories.take(3).forEach { category ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 72.dp)
                            .raised(RoundedCornerShape(18.dp))
                            .clickable(role = Role.Button, onClickLabel = "Add a $category expense") { onType(category) }
                            .padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(categoryStyle(category).icon, null, tint = Ink, modifier = Modifier.size(22.dp))
                        Text(category, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionTile(icon: ImageVector, label: String, caption: String, fill: Color, content: Color, onClick: () -> Unit, modifier: Modifier) {
    Column(
        modifier = modifier
            .heightIn(min = 140.dp)
            .raised(RoundedCornerShape(28.dp), 6.dp, fill)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(16.dp)
            .semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = content, modifier = Modifier.size(44.dp))
        Spacer(Modifier.height(8.dp))
        Text(label, style = MaterialTheme.typography.titleLarge, color = content)
        Text(caption, style = MaterialTheme.typography.bodySmall, color = content)
    }
}
