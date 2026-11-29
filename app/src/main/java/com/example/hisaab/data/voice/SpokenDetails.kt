package com.example.hisaab.data.voice

import java.util.Calendar

/** Rewrites the ways of saying a date, a category, a correction or "paid from" into forms [VoiceParser] reads. */
object SpokenDetails {
    private val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private const val MONTH = "january|february|march|april|may|june|july|august|september|october|november|december|jan|feb|mar|apr|jun|jul|aug|sept|sep|oct|nov|dec"
    private val counts = mapOf("a" to 1, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10)
    private val weekdays = listOf("sunday", "monday", "tuesday", "wednesday", "thursday", "friday", "saturday")

    private val dayMonth = Regex("\\b(?:on\\s+)?(?:the\\s+)?(\\d{1,2})(?:st|nd|rd|th)?\\s+(?:of\\s+)?($MONTH)\\b(?:\\s+20\\d\\d)?")
    private val monthDay = Regex("\\b(?:on\\s+)?($MONTH)\\s+(?:the\\s+)?(\\d{1,2})(?:st|nd|rd|th)?\\b(?!\\s*(?:rs|rupees?)\\b)(?:\\s+20\\d\\d\\b)?")
    private val dayOnly = Regex("\\bon\\s+(?:the\\s+)?(\\d{1,2})(?:st|nd|rd|th)\\b")
    private val ago = Regex("\\b(\\d{1,2}|${counts.keys.joinToString("|")})\\s+(days?|din|weeks?|haftay?)\\s+(?:ago|back|before|pehle)\\b")
    private val lastWeek = Regex("\\blast\\s+week\\b")
    private val lastNight = Regex("\\blast\\s+night\\b")
    private val lastWeekday = Regex("\\blast\\s+(${weekdays.joinToString("|")})\\b")
    private val partOfDay = Regex("\\b(yesterday|today|aaj|kal)\\s+(?:morning|afternoon|evening|night)\\b|\\bthis\\s+(?:morning|afternoon|evening)\\b")

    private const val CATEGORY = "food|transport|bills|shopping|healthcare|health care|subscriptions?|entertainment|other"

    /** "under bills", "as shopping", "in food": only where nothing but the end, a number or a joining word follows. */
    private val categoryAfter = Regex("\\b(?:under|as|in)\\s+(?:the\\s+)?($CATEGORY)(?:\\s+category\\b|(?=\\s*(?:[,.;\\n]|$|\\d|(?:and|for|yesterday|today|then|next|paid|from|with|by|at|via|using|through|on|last|kal|aaj)\\b)))")
    private val categoryBefore = Regex("(?<!category )\\b($CATEGORY)\\s+category\\b")
    private val correction = Regex("\\b(?:i mean|no wait|actually|make that|make it)\\b")

    /** The built-in places money is paid from, as people say them. */
    private val sourceNames = listOf(
        "easypaisa" to "easy ?paisa|easy ?pesa",
        "nayapay" to "naya ?pay",
        "jazzcash" to "jaz+ ?cash",
        "meezan" to "(?:meezan|mezan|meezaan)(?: bank)?",
        "faysal" to "faysal(?: bank)?|faisal bank",
        "dib" to "dubai islamic(?: bank)?|dib",
        "cash" to "cash",
    )

    /** "paid with NayaPay", "Meezan se", or just the name; "to Easypaisa" names who was paid, so it is left alone. */
    private val paidFrom = sourceNames.map { (id, names) ->
        val marker = "(?:(?:paid\\s+)?(?:with|by|from|through|via|using|on|in)\\s+(?:(?:my|the)\\s+)?)"
        // Cash alone is only a word said in passing, so it needs "in", "by" or the like.
        val lead = if (id == "cash") marker else "$marker?"
        id to Regex("(?<!\\bto )(?<!\\bto my )\\b$lead(?:$names)\\b(?:\\s+(?:account|wallet|card|app)\\b)?(?:\\s+se\\b)?")
    }

    /** The id of the place named in [name], such as "Naya Pay" or "Meezan Bank", or null. */
    fun sourceId(name: String): String? = name.lowercase().let { said -> sourceNames.firstOrNull { Regex("\\b(?:${it.second})\\b").containsMatchIn(said) }?.first }

    /** Dates become "~days ago"; "today" is needed to count the days. */
    fun markDates(text: String, today: Calendar): String {
        var out = lastNight.replace(text, " ~1 ")
        out = partOfDay.replace(out) { " ${it.groupValues[1]} " }
        out = ago.replace(out) { m ->
            val n = m.groupValues[1].toIntOrNull() ?: counts.getValue(m.groupValues[1])
            " ~${if (m.groupValues[2].startsWith("w") || m.groupValues[2].startsWith("haft")) n * 7 else n} "
        }
        out = lastWeek.replace(out, " ~7 ")
        out = lastWeekday.replace(out) { m ->
            val days = (today.get(Calendar.DAY_OF_WEEK) - 1 - weekdays.indexOf(m.groupValues[1]) + 7) % 7
            " ~${if (days == 0) 7 else days} "
        }
        out = dayMonth.replace(out) { m -> date(m.value, m.groupValues[1].toInt(), months.indexOf(m.groupValues[2].take(3)), today) }
        out = monthDay.replace(out) { m -> date(m.value, m.groupValues[2].toInt(), months.indexOf(m.groupValues[1].take(3)), today) }
        return dayOnly.replace(out) { m -> date(m.value, m.groupValues[1].toInt(), null, today) }
    }

    /** The most recent such day that is not in the future; [said] is kept when it is not a real date. */
    private fun date(said: String, day: Int, month: Int?, today: Calendar): String {
        if (day !in 1..31) return said
        fun noon(c: Calendar) = c.apply { set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        val now = noon(today.clone() as Calendar)
        val then = now.clone() as Calendar
        then.set(Calendar.DAY_OF_MONTH, 1)
        if (month != null) then.set(Calendar.MONTH, month)
        then.set(Calendar.DAY_OF_MONTH, day)
        if (then.after(now)) then.add(if (month != null) Calendar.YEAR else Calendar.MONTH, -1)
        val days = Math.round((now.timeInMillis - then.timeInMillis) / 86_400_000.0)
        return " ~$days "
    }

    /** Category phrases and corrections in one form. */
    fun markWords(text: String): String {
        var out = correction.replace(text, "sorry")
        out = categoryAfter.replace(out) { "category ${it.groupValues[1]}" }
        return categoryBefore.replace(out) { "category ${it.groupValues[1]}" }
    }

    /** "Paid from" phrases become "^id". */
    fun markSources(text: String): String = paidFrom.fold(text) { out, (id, pattern) -> pattern.replace(out, " ^$id ") }

    /** [text] without its times and dates, so their digits are not taken for money. */
    fun moneyText(text: String, today: Calendar = Calendar.getInstance()): String = markDates(SpokenTimes.remove(text), today).replace(Regex("~\\d+"), " ")
}
