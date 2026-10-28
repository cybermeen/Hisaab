package com.example.hisaab.ui.screens.voice

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hisaab.HisaabApplication
import com.example.hisaab.data.capture.SourceCatalog
import com.example.hisaab.data.repo.NewExpense
import com.example.hisaab.data.voice.VoiceDraft
import com.example.hisaab.data.voice.VoiceParser
import com.example.hisaab.util.Money
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One heard expense the user can still correct before it is saved. */
class DraftRow(val id: Long, amount: String, merchant: String, note: String, category: String?, occurredAt: Long) {
    var occurredAt by mutableStateOf(occurredAt)
    var amountText by mutableStateOf(amount)
    var merchant by mutableStateOf(merchant)
    var note by mutableStateOf(note)
    var category by mutableStateOf(category)
    val amountMinor: Long? get() = Money.parseToMinor(amountText.ifEmpty { "0" })?.takeIf { it > 0 }
}

/** Speak or type several cash expenses at once, check them, and save them together. */
class VoiceViewModel(private val app: HisaabApplication) : ViewModel() {
    var heard by mutableStateOf("")
        private set
    var partial by mutableStateOf("")
    /** The last words the speech service reported, kept after a failure so the manual form can start with them. */
    var lastPartial = ""
    /** Microphone loudness, 0 to 1, while listening. */
    var level by mutableStateOf(0f)
    var listening by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    /** True when the phone could not listen offline: the screen then offers the voice settings or online speech once. */
    var offlineUnavailable by mutableStateOf(false)
    var typed by mutableStateOf("")
    var saved by mutableStateOf(false)
        private set
    val rows = mutableStateListOf<DraftRow>()

    private var nextId = 0L

    /** Reads what was said or typed and adds each expense found to the list. */
    fun addText(text: String) {
        val drafts = VoiceParser.parse(text)
        partial = ""
        if (drafts.isEmpty()) {
            message = "I couldn't find an amount in that. Start with the amount, then the place and the category, for example \"500, Imtiaz, Shopping\"."
            return
        }
        message = null
        heard = listOf(heard, text.trim()).filter { it.isNotEmpty() }.joinToString("\n")
        drafts.forEach { add(it) }
    }

    private fun add(draft: VoiceDraft) {
        val row = DraftRow(nextId++, Money.toInput(draft.amountMinor), draft.merchant, draft.note, draft.category, whenOf(draft, System.currentTimeMillis()))
        rows += row
        // The same offline categoriser as captured messages: your own rules, known merchants, then everyday words.
        // A category the user said out loud always wins.
        if (draft.category != null) return
        viewModelScope.launch(Dispatchers.IO) {
            val guess = listOf(draft.merchant, draft.note, "${draft.merchant} ${draft.note}")
                .filter { it.isNotBlank() }
                .firstNotNullOfOrNull { app.categorizer.categorize(it)?.category }
            if (guess != null) withContext(Dispatchers.Main) { if (row.category == null) row.category = guess }
        }
    }

    fun remove(row: DraftRow) { rows.remove(row) }

    /** What could be understood before recognition failed: amount and place for the manual form (Flow B failure branch). */
    fun understoodSoFar(): Pair<Long?, String?> {
        val draft = VoiceParser.parse(lastPartial.ifBlank { typed }).firstOrNull()
        return draft?.amountMinor to draft?.merchant?.ifBlank { null }
    }

    fun startOver() {
        rows.clear()
        heard = ""
        lastPartial = ""
        partial = ""
        message = null
    }

    val missingCategory get() = rows.count { it.category == null }
    val allAmountsValid get() = rows.isNotEmpty() && rows.all { it.amountMinor != null }

    fun save() {
        if (!allAmountsValid || saved) return
        saved = true
        val now = System.currentTimeMillis()
        val entries = rows.map {
            NewExpense(it.amountMinor!!, it.category, it.note.trim(), minOf(it.occurredAt, now), it.merchant.trim())
        }
        val unplaced = entries.count { it.category == null }
        // The screen closes as soon as Save is pressed; the app scope outlives this ViewModel so the save always finishes.
        app.applicationScope.launch {
            val token = app.repository.addManualBatch(entries, SourceCatalog.CASH_ID)
            val total = entries.sumOf { it.amountMinor }
            app.undo.show(
                "${entries.size} ${if (entries.size == 1) "expense" else "expenses"} saved (${Money.format(total)})" +
                    if (unplaced > 0) ". $unplaced waiting in Review for a category." else "",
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
