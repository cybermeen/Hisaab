package com.example.hisaab.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.hisaab.ui.RulePrompt
import com.example.hisaab.ui.theme.InkMuted

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RulePromptSheet(ask: RulePrompt, onAnswer: (Boolean) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.background) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Always categorise ${ask.merchantLabel} as ${ask.category}?", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Normal))
            Text("Applies to future payments. Past ones stay the same.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
            PrimaryButton("Yes, always", { onAnswer(true) })
            SecondaryButton("Just this once", { onAnswer(false) })
        }
    }
}
