package com.example.hisaab.data.voice

/**
 * Words the phone's speech service gets wrong, put right before an expense is read, so the user does not have to.
 * This is the simple on-phone version; with AI help on, [GroqVoiceParser] corrects far more.
 */
internal object SpeechFixes {
    /** Mishearings seen when people tested Hisaab, and close spellings of them. */
    private val heardWrong = mapOf(
        "rexham" to "rickshaw", "diksha" to "rickshaw", "rickshire" to "rickshaw", "rikshaw" to "rickshaw",
        "riksha" to "rickshaw", "rickshah" to "rickshaw", "rickshow" to "rickshaw", "richshaw" to "rickshaw",
        "launch" to "lunch", "lanch" to "lunch", "dinar" to "dinner", "patrol" to "petrol",
        "kareem" to "careem", "bikea" to "bykea", "baikia" to "bykea", "bykia" to "bykea",
    )

    /** Longer everyday words: one wrong, missing or extra letter is still taken to mean the word. */
    private val closeEnough = listOf("rickshaw", "groceries", "medicine", "breakfast", "electricity", "parking")

    fun word(heard: String): String {
        heardWrong[heard]?.let { return it }
        if (heard.length < 6) return heard
        return closeEnough.firstOrNull { oneLetterApart(heard, it) } ?: heard
    }

    private fun oneLetterApart(a: String, b: String): Boolean {
        if (a == b) return true
        if (kotlin.math.abs(a.length - b.length) > 1) return false
        var start = 0
        while (start < a.length && start < b.length && a[start] == b[start]) start++
        var end = 0
        while (end < a.length - start && end < b.length - start && a[a.length - 1 - end] == b[b.length - 1 - end]) end++
        return a.length - start - end <= 1 && b.length - start - end <= 1
    }
}
