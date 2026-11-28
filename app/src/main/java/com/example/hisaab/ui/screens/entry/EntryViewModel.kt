package com.example.hisaab.ui.screens.entry

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hisaab.HisaabApplication
import com.example.hisaab.data.capture.SourceCatalog
import com.example.hisaab.data.model.Categories
import com.example.hisaab.data.model.Channel
import com.example.hisaab.data.model.SourceEntity
import com.example.hisaab.data.model.SourceType
import com.example.hisaab.data.model.TransactionEntity
import com.example.hisaab.util.Money
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** S13: add a cash expense, or edit one the user entered earlier. */
class EntryViewModel(
    private val app: HisaabApplication,
    private val editingId: String?,
    presetCategory: String?,
    prefill: Prefill? = null,
) : ViewModel() {
    /** What was understood from a message that could not be fully read (7.2 case 2). */
    data class Prefill(val amountMinor: Long?, val merchant: String?, val at: Long?, val sourceId: String?, val note: String? = null)

    /** What the user typed, as plain digits with at most one point and two decimals ("450", "12.5"). */
    var amountText by mutableStateOf("")
        private set
    var category by mutableStateOf(presetCategory?.takeIf { it in Categories.all })
        private set
    var occurredAt by mutableStateOf(System.currentTimeMillis())
        private set
    var note by mutableStateOf("")
    /** Who was paid. Editable on every record, including captured ones whose merchant was misread (FR11). */
    var merchant by mutableStateOf("")
    var sourceId by mutableStateOf(SourceCatalog.CASH_ID)
        private set
    /** Only true after the user pressed Save once, so the hint does not nag while they are still typing. */
    var showHint by mutableStateOf(false)
        private set
    var saved by mutableStateOf(false)
        private set

    private var original: TransactionEntity? = null

    val isEditing get() = editingId != null

    /** True when editing a record that came from an SMS or notification rather than from the user. */
    var editingCaptured by mutableStateOf(false)
        private set

    /** Most recently used categories first, for the category grid (IR8). */
    val recentCategories = app.database.transactionDao().observeRecentCategories()
        .map { it.distinct() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val sources = app.database.sourceDao().observeAll()
        .map { list -> list.filter { it.enabled || it.type == SourceType.CASH }.ifEmpty { listOf(SourceEntity("cash", "Cash", SourceType.CASH, null)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), listOf(SourceEntity("cash", "Cash", SourceType.CASH, null)))

    init {
        if (prefill != null) {
            prefill.amountMinor?.let { amountText = Money.toInput(it) }
            prefill.merchant?.let { merchant = it }
            prefill.note?.let { note = it }
            prefill.at?.let { occurredAt = it }
            prefill.sourceId?.let { sourceId = it }
            // The same offline categoriser the capture engine uses, so a known merchant arrives with its category.
            prefill.merchant?.let { merchant ->
                viewModelScope.launch(Dispatchers.IO) {
                    val guess = app.categorizer.categorize(merchant)?.category
                    if (guess != null && category == null) withContext(Dispatchers.Main) { category = guess }
                }
            }
        }
        if (editingId != null) viewModelScope.launch(Dispatchers.IO) {
            app.database.transactionDao().get(editingId)?.let { t ->
                original = t
                withContext(Dispatchers.Main) {
                    amountText = Money.toInput(t.amountMinor)
                    category = t.category
                    occurredAt = t.occurredAt
                    note = t.note
                    merchant = t.merchant
                    sourceId = t.sourceId
                    editingCaptured = t.channel == Channel.SMS || t.channel == Channel.NOTIFICATION
                }
            }
        }
    }

    val amountMinor: Long? get() = Money.parseToMinor(amountText.ifEmpty { "0" })?.takeIf { it > 0 }

    /** Why Save can't go ahead yet, in words (IR8). Null when everything is fine. */
    val hint: String?
        get() = when {
            amountMinor == null -> "Enter an amount to save"
            category == null -> "Choose a category to save"
            else -> null
        }

    /** Takes what was typed on the phone's keypad: digits and one point, at most two decimals. */
    fun setAmount(typed: String) {
        showHint = false
        var seenPoint = false
        val cleaned = buildString {
            for (c in typed) when {
                c.isDigit() -> append(c)
                (c == '.' || c == ',') && !seenPoint -> { seenPoint = true; append('.') }
            }
        }
        val whole = cleaned.substringBefore('.').trimStart('0').ifEmpty { if ('.' in cleaned || cleaned.isNotEmpty()) "0" else "" }
        val decimals = cleaned.substringAfter('.', "").take(2)
        val result = if ('.' in cleaned) "$whole.$decimals" else whole
        if (result.length <= 10) amountText = result
    }

    fun pickCategory(c: String) { category = c; showHint = false }
    fun pickDate(millis: Long) { occurredAt = millis }
    fun pickSource(id: String) { sourceId = id }

    fun save() {
        val minor = amountMinor
        val chosen = category
        if (minor == null || chosen == null) {
            showHint = true
            return
        }
        saved = true
        // The screen closes as soon as Save is pressed; the app scope outlives this ViewModel so the save always finishes.
        app.applicationScope.launch {
            val repo = app.repository
            val before = original
            if (before != null) {
                val token = repo.applyEdit(
                    before,
                    before.copy(
                        amountMinor = minor, category = chosen, note = note.trim(), occurredAt = occurredAt, sourceId = sourceId,
                        merchant = merchant.trim().ifEmpty { before.merchant },
                    ),
                )
                app.undo.show("Changes saved", token)
                if (chosen != before.category) app.rulePrompts.offer(before.channel, merchant.trim().ifEmpty { before.merchant }, chosen)
            } else {
                val (_, token) = repo.addManual(minor, chosen, note.trim(), occurredAt, sourceId, merchant.trim())
                app.undo.show("${Money.format(minor)} saved to $chosen", token)
            }
        }
    }
}
