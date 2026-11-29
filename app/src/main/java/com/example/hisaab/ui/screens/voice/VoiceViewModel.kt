package com.example.hisaab.ui.screens.voice

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hisaab.HisaabApplication
import com.example.hisaab.data.capture.SourceCatalog
import com.example.hisaab.data.categorize.CategorySource
import com.example.hisaab.data.model.SourceType
import com.example.hisaab.data.repo.NewExpense
import com.example.hisaab.data.voice.VoiceDraft
import com.example.hisaab.data.voice.VoiceParser
import com.example.hisaab.util.Money
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One heard expense the user can still correct before it is saved. */
class DraftRow(val id: Long, amount: String, merchant: String, note: String, category: String?, occurredAt: Long, sourceId: String) {
    var sourceId by mutableStateOf(sourceId)
    var occurredAt by mutableStateOf(occurredAt)
    var amountText by mutableStateOf(amount)
    var merchant by mutableStateOf(merchant)
    var note by mutableStateOf(note)
    var category by mutableStateOf(category)
    /** Whether the card is open for changes. */
    var open by mutableStateOf(false)
    val amountMinor: Long? get() = Money.parseToMinor(amountText.ifEmpty { "0" })?.takeIf { it > 0 }
}

/** Speak or type several cash expenses at once, check them, and save them together. */
class VoiceViewModel(private val app: HisaabApplication) : ViewModel() {
    var partial by mutableStateOf("")
    /** The last words the speech service reported, kept after a failure so the manual form can start with them. */
    var lastPartial = ""
    var listening by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    var typed by mutableStateOf("")
    var saved by mutableStateOf(false)
        private set
    /** True while a sentence is being corrected and read. */
    var tidying by mutableStateOf(false)
        private set
    val rows = mutableStateListOf<DraftRow>()

    /** Where an expense can have been paid from: cash, and the banks and wallets that are switched on. */
    val sources = app.database.sourceDao().observeAll()
        .map { list -> list.filter { it.enabled || it.type == SourceType.CASH } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private var nextId = 0L
    private var reading: Job? = null

    /** Reads what was said or typed and adds each expense found to the list. */
    fun addText(text: String) {
        partial = ""
        message = null
        val said = text.trim()
        if (said.isEmpty()) return
        val before = reading
        tidying = true
        reading = viewModelScope.launch {
            before?.join()
            val drafts = app.readExpenses(said)
            if (drafts.isEmpty()) message = "No amount heard. Try “450 lunch”." else drafts.forEach { add(it) }
            tidying = false
        }
    }

    private fun add(draft: VoiceDraft) {
        val amount = if (draft.amountMinor > 0) Money.toInput(draft.amountMinor) else ""
        val source = draft.sourceId?.takeIf { said -> sources.value.any { it.id == said } } ?: SourceCatalog.CASH_ID
        val row = DraftRow(nextId++, amount, draft.merchant, draft.note, draft.category, whenOf(draft, System.currentTimeMillis()), source)
        rows += row
        // A category said out loud always wins.
        if (draft.category != null && !draft.categoryGuessed) return
        viewModelScope.launch(Dispatchers.IO) {
            // The same offline categoriser as captured messages: your own rules, known merchants, then everyday words.
            val found = listOf(draft.merchant, draft.note, "${draft.merchant} ${draft.note}")
                .filter { it.isNotBlank() }
                .firstNotNullOfOrNull { app.categorizer.categorize(it) } ?: return@launch
            // A category Groq worked out is only replaced by the user's own rule.
            if (draft.category == null || found.source == CategorySource.USER_RULE) withContext(Dispatchers.Main) { row.category = found.category }
        }
    }

    fun remove(row: DraftRow) { rows.remove(row) }

    /** What could be understood before recognition failed: amount and place for the manual form (Flow B failure branch). */
    fun understoodSoFar(): Pair<Long?, String?> {
        val draft = VoiceParser.parse(lastPartial.ifBlank { typed }).firstOrNull()
        return draft?.amountMinor?.takeIf { it > 0 } to draft?.merchant?.ifBlank { null }
    }

    val missingAmount get() = rows.count { it.amountMinor == null }
    val allAmountsValid get() = rows.isNotEmpty() && missingAmount == 0

    fun save() {
        if (!allAmountsValid || saved) return
        saved = true
        val now = System.currentTimeMillis()
        val entries = rows.map {
            NewExpense(it.amountMinor!!, it.category, it.note.trim(), minOf(it.occurredAt, now), it.merchant.trim(), it.sourceId)
        }
        val unplaced = entries.count { it.category == null }
        // The screen closes as soon as Save is pressed; the app scope outlives this ViewModel so the save always finishes.
        app.applicationScope.launch {
            val token = app.repository.addManualBatch(entries, SourceCatalog.CASH_ID)
            val total = entries.sumOf { it.amountMinor }
            app.undo.show(
                "${entries.size} ${if (entries.size == 1) "expense" else "expenses"} saved (${Money.format(total)})" +
                    if (unplaced > 0) ". $unplaced to check." else "",
                token,
            )
        }
    }

    /** The moment a spoken expense happened: the day said (default today) at the time said (default the current time). */
    private fun whenOf(draft: VoiceDraft, now: Long): Long {
        val c = Calendar.getInstance().apply { timeInMillis = now; add(Calendar.DAY_OF_YEAR, -draft.daysAgo) }
        draft.minutesOfDay?.let {
            c.set(Calendar.HOUR_OF_DAY, it / 60)
            c.set(Calendar.MINUTE, it % 60)
            c.set(Calendar.SECOND, 0)
        }
        return minOf(c.timeInMillis, now)
    }
}
