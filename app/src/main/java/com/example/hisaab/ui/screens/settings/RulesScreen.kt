package com.example.hisaab.ui.screens.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import com.example.hisaab.data.categorize.MerchantDictionary
import com.example.hisaab.data.categorize.RuleBasedCategorizer
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AssistChip
import com.example.hisaab.data.model.Categories
import com.example.hisaab.ui.components.HisaabTextField
import com.example.hisaab.ui.theme.Teal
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

    /** Changes a rule's merchant and category. Only transactions captured from now on are affected. */
    fun update(rule: CategoryRuleEntity, merchant: String, category: String) {
        val key = RuleBasedCategorizer.normalize(merchant.substringBefore('*').substringBefore('#'))
        if (key.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val dao = app.database.categoryRuleDao()
            dao.upsert(rule.copy(merchantKey = key, category = category))
            app.undo.show("Rule updated.", com.example.hisaab.data.repo.UndoToken(restore = { dao.upsert(rule) }))
        }
    }

    /** Gives a built-in place a different category of the user's own. Their rule is checked before the built-in list. */
    fun override(place: String, category: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val token = app.repository.saveRule(place, category)
            app.undo.show("$place is now $category.", token)
        }
    }

    /** Gives a built-in place a different category of the user's own. Their rule is checked before the built-in list. */
    fun override(place: String, category: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val token = app.repository.saveRule(place, category)
            app.undo.show("$place will now be $category. Existing transactions keep their category.", token)
        }
    }

    fun delete(rule: CategoryRuleEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val dao = app.database.categoryRuleDao()
            dao.delete(rule.id)
            app.undo.show("Rule for ${rule.merchantKey} removed.", com.example.hisaab.data.repo.UndoToken(restore = { dao.upsert(rule) }))
        }
    }
}

/** The rules the user created by changing a category (FR12). They only affect transactions captured later. */
@Composable
fun RulesScreen(onBack: () -> Unit, vm: RulesViewModel = appViewModel { _, app -> RulesViewModel(app) }) {
    val rules by vm.rules.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<CategoryRuleEntity?>(null) }
    editing?.let { rule ->
        EditRuleDialog(rule, onDismiss = { editing = null }, onSave = { merchant, category -> vm.update(rule, merchant, category); editing = null })
    }
    var changingPlace by remember { mutableStateOf<Pair<String, String>?>(null) }
    changingPlace?.let { (place, category) ->
        EditRuleDialog(
            CategoryRuleEntity(merchantKey = RuleBasedCategorizer.normalize(place), category = category, createdAt = System.currentTimeMillis()),
            onDismiss = { changingPlace = null },
            onSave = { merchant, chosen -> vm.override(merchant, chosen); changingPlace = null },
        )
    }
    val builtIn = remember { MerchantDictionary.builtIn() }
    var open by remember { mutableStateOf(setOf<String>()) }
    ScreenColumn(topBar = { HisaabTopBar("Category rules", onBack) }) {
        Text("Your rules", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            "A rule sets the category for future payments to a merchant. Past transactions do not change.",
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
                        Column(Modifier.weight(1f).clickable(role = Role.Button, onClickLabel = "Edit rule") { editing = rule }.padding(vertical = 10.dp)) {
                            Text("${rule.merchantKey.replaceFirstChar { it.uppercase() }}*", style = MaterialTheme.typography.titleMedium)
                            Text("Always categorised as ${rule.category}", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                        }
                        IconButton(onClick = { editing = rule }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Outlined.Edit, contentDescription = "Edit rule for ${rule.merchantKey}")
                        }
                        IconButton(onClick = { vm.delete(rule) }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove rule for ${rule.merchantKey}")
                        }
                    }
                    if (index < rules.lastIndex) HorizontalDivider(color = PanelBlue)
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        Text("Built-in places", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
<<<<<<< HEAD
            "Hisaab already knows these common places in Pakistan, so they are categorised automatically. Tap one to give it a different category. Your own rules above always come first.",
=======
            "Common places in Pakistan, categorised automatically. Tap one to change its category. Your rules come first.",
>>>>>>> 7fee3ef54bee5ab47938de456fd3c8444d9b8daa
            style = MaterialTheme.typography.bodySmall,
            color = InkMuted,
        )
        Spacer(Modifier.height(12.dp))
        builtIn.forEach { (category, places) ->
            val style = categoryStyle(category)
            val expanded = category in open
            Card(border = true) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable(role = Role.Button, onClickLabel = if (expanded) "Hide the $category places" else "Show the $category places") {
                            open = if (expanded) open - category else open + category
                        }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(style.icon, null, tint = style.color, modifier = Modifier.size(22.dp))
                    Text(category, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text("${places.size} places", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                    Icon(if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null, tint = InkMuted)
                }
                if (expanded) {
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        places.forEach { place ->
                            AssistChip(
                                onClick = { changingPlace = place to category },
                                label = { Text(place) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        Spacer(Modifier.height(16.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditRuleDialog(rule: CategoryRuleEntity, onDismiss: () -> Unit, onSave: (merchant: String, category: String) -> Unit) {
    var merchant by remember { mutableStateOf(rule.merchantKey.replaceFirstChar { it.uppercase() }) }
    var category by remember { mutableStateOf(rule.category) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit rule") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                HisaabTextField(merchant, { merchant = it }, "Merchant name", Modifier.fillMaxWidth())
                Text("Always categorise as", style = MaterialTheme.typography.labelLarge, color = InkMuted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Categories.all.forEach { c ->
                        FilterChip(
                            selected = category == c,
                            onClick = { category = c },
                            label = { Text(c) },
                            leadingIcon = { Icon(categoryStyle(c).icon, null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(merchant, category) }, enabled = merchant.isNotBlank(), modifier = Modifier.heightIn(min = 48.dp)) { Text("Save", color = Teal) } },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") } },
    )
}
