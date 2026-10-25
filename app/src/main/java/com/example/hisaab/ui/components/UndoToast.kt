package com.example.hisaab.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.hisaab.ui.ToastState
import com.example.hisaab.ui.theme.FieldBorder
import com.example.hisaab.ui.theme.GreenSoft
import com.example.hisaab.ui.theme.GreenText
import com.example.hisaab.ui.theme.InkNavy

/** The confirmation toast with the ten-second Undo (IR4). Announced to screen readers when it appears. */
@Composable
fun UndoToast(state: ToastState, onUndo: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(GreenSoft)
            .border(1.dp, FieldBorder.copy(alpha = 0.6f), shape)
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .heightIn(min = 48.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = GreenText, modifier = Modifier.size(20.dp))
        Text(state.message, style = MaterialTheme.typography.bodyMedium, color = GreenText, modifier = Modifier.weight(1f))
        if (state.undoable) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White)
                    .clickable(role = Role.Button, onClickLabel = "Undo", onClick = onUndo)
                    .heightIn(min = 40.dp)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("Undo", style = MaterialTheme.typography.labelLarge, color = InkNavy)
                Text("${state.secondsLeft}s left", style = MaterialTheme.typography.labelSmall, color = GreenText)
            }
        }
    }
}
