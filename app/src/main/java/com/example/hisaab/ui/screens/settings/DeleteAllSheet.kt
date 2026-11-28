package com.example.hisaab.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.hisaab.ui.components.DangerFilledButton
import com.example.hisaab.ui.components.HisaabTextField
import com.example.hisaab.ui.components.SecondaryButton
import com.example.hisaab.ui.theme.InkMuted
import com.example.hisaab.ui.theme.RedText

/** Delete all data: only after typing DELETE. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DeleteAllSheet(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    val ready = typed == "DELETE"
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Outlined.DeleteOutline, null, tint = RedText, modifier = Modifier.size(26.dp))
                Text("Delete all data?", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold))
            }
            Text(
                "Erases every record and setting on this phone. This cannot be undone.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text("Type DELETE to confirm", style = MaterialTheme.typography.titleMedium)
            HisaabTextField(typed, { typed = it }, "Enter DELETE", filled = false)
            Text(
                if (ready) "Ready to confirm. Nothing has been deleted yet." else "Type DELETE to enable deletion.",
                style = MaterialTheme.typography.bodySmall,
                color = InkMuted,
            )
            Spacer(Modifier.height(8.dp))
            if (ready) DangerFilledButton("Delete all data", onClick = onConfirm)
            else SecondaryButton("Delete all data", onClick = {}, enabled = false)
            SecondaryButton("Cancel", onClick = onDismiss)
        }
    }
}
