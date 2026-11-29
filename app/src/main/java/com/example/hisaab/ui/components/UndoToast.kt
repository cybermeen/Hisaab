package com.example.hisaab.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.hisaab.ui.ToastState
import com.example.hisaab.ui.theme.GreenText
import com.example.hisaab.ui.theme.InkMuted
import com.example.hisaab.ui.theme.Teal

/** The confirmation message with the ten-second Undo (IR4). Announced to screen readers when it appears. */
@Composable
fun UndoToast(state: ToastState, onUndo: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .glass(RoundedCornerShape(22.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = GreenText, modifier = Modifier.size(22.dp))
        // Only the message is announced, not the countdown beside it.
        Text(state.message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite })
        if (state.undoable) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClickLabel = "Undo", onClick = onUndo)
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 12.dp)
                    .semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("Undo", style = MaterialTheme.typography.labelLarge, color = Teal)
                Text("${state.secondsLeft}s", style = MaterialTheme.typography.labelSmall, color = InkMuted)
            }
        }
    }
}
