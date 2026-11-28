package com.example.hisaab.ui

import com.example.hisaab.data.model.Channel
import com.example.hisaab.data.repo.TransactionRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The "Always categorise KEENU* as Food?" question shown after a category change (S21). */
data class RulePrompt(val merchantLabel: String, val category: String, val merchant: String)

/** Holds that question for the whole app, so it appears wherever the category was changed: detail, edit or Review. */
class RulePromptController(
    private val scope: CoroutineScope,
    private val repository: TransactionRepository,
    private val undo: UndoController,
) {
    private val _prompt = MutableStateFlow<RulePrompt?>(null)
    val prompt: StateFlow<RulePrompt?> = _prompt.asStateFlow()

    /** Asks whether to remember [category] for this payee. Call off the main thread. */
    suspend fun offer(channel: Channel, merchant: String, category: String) {
        // Only captured or spoken records carry a payee worth remembering.
        if (channel == Channel.MANUAL) return
        val key = repository.ruleKey(merchant)
        if (key.isBlank() || repository.findRuleCategory(key) == category) return
        _prompt.value = RulePrompt(key.uppercase() + "*", category, merchant)
    }

    fun answer(always: Boolean) {
        val asked = _prompt.value ?: return
        _prompt.value = null
        if (!always) return
        scope.launch {
            val token = repository.saveRule(asked.merchant, asked.category)
            undo.show("Rule created: ${asked.merchantLabel} → ${asked.category}. See Settings › Category rules.", token)
        }
    }

    fun dismiss() {
        _prompt.value = null
    }
}
