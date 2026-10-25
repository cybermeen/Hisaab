package com.example.hisaab.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.hisaab.HisaabApplication
import com.example.hisaab.data.model.CategoryRuleEntity
import com.example.hisaab.ui.appViewModel
import com.example.hisaab.ui.components.Card
import com.example.hisaab.ui.components.HisaabTopBar
import com.example.hisaab.ui.components.ScreenColumn
import com.example.hisaab.ui.components.categoryStyle
import com.example.hisaab.ui.theme.InkMuted
import com.example.hisaab.ui.theme.PanelBlue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class RulesViewModel(private val app: HisaabApplication) : ViewModel() {
    val rules = app.database.categoryRuleDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun delete(rule: CategoryRuleEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            app.database.categoryRuleDao().delete(rule.id)
            app.undo.show("Rule for ${rule.merchantKey} removed. Existing transactions keep their category.")
        }
    }
}

/** The rules the user created by changing a category (FR12). They only affect transactions captured later. */
@Composable
fun RulesScreen(onBack: () -> Unit, vm: RulesViewModel = appViewModel { _, app -> RulesViewModel(app) }) {
    val rules by vm.rules.collectAsStateWithLifecycle()
    ScreenColumn {
        HisaabTopBar("Category rules", onBack)
        Text(
            "When you change a category, Hisaab can remember it for future transactions from the same merchant. Existing transactions are never changed by a rule.",
            style = MaterialTheme.typography.bodySmall,
            color = InkMuted,
        )
        Spacer(Modifier.height(16.dp))
        if (rules.isEmpty()) {
            Card {
                Text("No rules yet. Change a category on a transaction and choose \"Yes, always\" to create one.", Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            Card {
                rules.forEachIndexed { index, rule ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 16.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(categoryStyle(rule.category).icon, null, tint = categoryStyle(rule.category).color, modifier = Modifier.size(22.dp))
                        Column(Modifier.weight(1f)) {
                            Text("${rule.merchantKey.replaceFirstChar { it.uppercase() }}*", style = MaterialTheme.typography.titleMedium)
                            Text("Always categorised as ${rule.category}", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                        }
                        IconButton(onClick = { vm.delete(rule) }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove rule for ${rule.merchantKey}")
                        }
                    }
                    if (index < rules.lastIndex) HorizontalDivider(color = PanelBlue)
                }
            }
        }
    }
}
