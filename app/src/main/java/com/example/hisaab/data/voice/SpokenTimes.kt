package com.example.hisaab.data.voice

/** A time of day heard in a sentence. */
data class SpokenTime(
    /** Where the time is written; "at" itself is not included. */
    val range: IntRange,
    val minutesOfDay: Int,
    /** The number as it could be mistaken for money ("450" for "4:50"), null when said in words. */
    val digits: String?,
    /** False when nothing showed whether a 7 to 11 o'clock time is morning or evening. */
    val sure: Boolean,
)

/**
 * Tells times apart from money. The same words are often both: "450" is Rs 450, but "at 450" is ten to five.
 *
 * A time is a number said after "at" ("at 5", "at 450", "at eight thirty"), unless rupees, "each" and the like follow it;
 * a number followed by am, pm, o'clock or baje; "half past", "quarter past" and "quarter to"; "at noon" and "at midnight";
 * and 24-hour times such as "20:15". Everything else is left to be read as money. One exception: a sentence that begins
 * "at 4:50 for lunch" is an amount, because that is what the speech service wrote when someone said "450 for lunch".
 */
object SpokenTimes {
    private val ones = listOf("one", "two", "three", "four", "five", "six", "seven", "eight", "nine")
    private val teens = listOf("ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen")
    private val tens = mapOf("twenty" to 20, "thirty" to 30, "forty" to 40, "fifty" to 50)
    private val urduHours = mapOf(
        "ek" to 1, "do" to 2, "teen" to 3, "char" to 4, "chaar" to 4, "panch" to 5, "paanch" to 5, "chay" to 6, "chhe" to 6, "che" to 6,
        "saat" to 7, "aath" to 8, "nau" to 9, "das" to 10, "gyarah" to 11, "barah" to 12,
    )

    private val hourWords = (ones + teens.take(3)).joinToString("|")
    private val hour = "(?:1[0-2]|0?[1-9]|(?:$hourWords)\\b)"
    private val minuteWords = "(?:oh\\s+(?:${ones.joinToString("|")})|(?:${tens.keys.joinToString("|")})(?:[\\s-]+(?:${ones.joinToString("|")}))?|${teens.joinToString("|")})\\b"
    private const val HALF_OF_DAY = "am|pm|o'?clock|baje|in the morning|in the afternoon|in the evening|at night|tonight"

    private val clock = Regex("\\b(?:(at)(?:\\s+(?:around|about))?\\s+)?(?<![\\d.,:])($hour)(?:[:.]?([0-5]\\d)|\\s+($minuteWords))?(?!\\d|[.,:]\\d|(?:st|nd|rd|th)\\b)(?:\\s*($HALF_OF_DAY)\\b)?")
    private val fraction = Regex("\\b(half past|quarter past|quarter to)\\s+($hour)(?!\\d)(?:\\s*($HALF_OF_DAY)\\b)?")
    private val named = Regex("(?<=\\bat )(noon|midday|midnight)\\b")
    private val twentyFourHour = Regex("(?<![\\d.,:])([01]?\\d|2[0-3]):([0-5]\\d)(?!\\d)")
    private val urdu = Regex("\\b(${urduHours.keys.joinToString("|")})\\s+baje\\b")
    private val moneyAfter = Regex("^\\s*(?:rs|rupees?|rupay|rupaye|rupaiye|pkr|k|hundred|thousand|lakh|lac|sau|hazar|hazaar|each|per|of)\\b")
    private val priceFor = Regex("^\\s+for\\b(?!\\s+\\d)")
    private val dayCue = Regex("\\b(breakfast|morning|subah|dinner|evening|night|tonight|raat|shaam)\\b")
    private val morningCues = setOf("breakfast", "morning", "subah")

    /** Lower case, with "a.m." written "am". Positions in [find] refer to this text. */
    fun normalise(text: String) = text.lowercase().replace("a.m.", "am").replace("p.m.", "pm")

    /** The times in [text], which must be [normalise]d, in the order said. */
    fun find(text: String): List<SpokenTime> {
        val found = mutableListOf<SpokenTime>()
        fun add(time: SpokenTime) {
            if (found.none { it.range.first <= time.range.last && time.range.first <= it.range.last }) found += time
        }
        for (m in fraction.findAll(text)) {
            val past = m.groupValues[1]
            val (minutes, sure) = timeOfDay(number(m.groupValues[2]), 0, m.groupValues[3], text, m.range)
            val shift = when (past) { "half past" -> 30; "quarter past" -> 15; else -> -15 }
            add(SpokenTime(m.range, (minutes + shift + 1440) % 1440, null, sure))
        }
        for (m in named.findAll(text)) add(SpokenTime(m.range, if (m.value == "midnight") 0 else 720, null, true))
        for (m in twentyFourHour.findAll(text)) {
            val h = m.groupValues[1].toInt()
            if (h == 0 || h >= 13) add(SpokenTime(m.range, h * 60 + m.groupValues[2].toInt(), null, true))
        }
        for (m in urdu.findAll(text)) {
            val (minutes, sure) = timeOfDay(urduHours.getValue(m.groupValues[1]), 0, "", text, m.range)
            add(SpokenTime(m.range, minutes, null, sure))
        }
        for (m in clock.findAll(text)) {
            val (at, h, digitMinutes, wordMinutes, half) = m.destructured
            val after = text.substring(m.range.last + 1)
            if (half.isEmpty()) {
                if (at.isEmpty() || moneyAfter.containsMatchIn(after)) continue
                val hasMinutes = digitMinutes.isNotEmpty() || wordMinutes.isNotEmpty()
                if (hasMinutes && text.substring(0, m.range.first).isBlank() && priceFor.containsMatchIn(after)) continue
            } else if (at.isEmpty() && (half.startsWith("in ") || half.startsWith("at ") || half == "tonight")) {
                // "spent 200 at night" is money.
                continue
            }
            val minute = if (digitMinutes.isNotEmpty()) digitMinutes.toInt() else minutes(wordMinutes)
            val (minutes, sure) = timeOfDay(number(h), minute, half, text, m.range)
            val start = m.groups[2]!!.range.first
            add(SpokenTime(start..m.range.last, minutes, if (h[0].isDigit()) h + digitMinutes else null, sure))
        }
        return found.sortedBy { it.range.first }
    }

    /** [text] without its times, so their digits are not taken for money. */
    fun remove(text: String): String {
        val said = normalise(text)
        return find(said).asReversed().fold(said) { out, time -> out.replaceRange(time.range, " ") }
    }

    private fun number(word: String): Int = word.toIntOrNull() ?: ((ones + teens).indexOf(word) + 1)

    private fun minutes(words: String): Int {
        if (words.isEmpty()) return 0
        val parts = words.split(Regex("[\\s-]+")).filter { it != "oh" }
        return parts.sumOf { tens[it] ?: number(it) }
    }

    /** Minutes after midnight, and whether something said settles morning or evening. */
    private fun timeOfDay(h: Int, minute: Int, half: String, text: String, at: IntRange): Pair<Int, Boolean> {
        val am = h % 12
        val pm = am + 12
        val (hour24, sure) = when (half) {
            "am", "in the morning" -> am to true
            "pm", "in the afternoon", "in the evening", "tonight" -> pm to true
            "at night" -> (if (h in 5..11) pm else am) to true
            else -> {
                // The nearest word before the time, such as "dinner", else the first one after it.
                val cue = (dayCue.findAll(text.substring(0, at.first)).lastOrNull() ?: dayCue.find(text, at.last + 1))?.value
                when {
                    cue != null && cue in morningCues -> am to true
                    cue != null && h in 5..11 -> pm to true
                    // With nothing else to go on, 1 to 6 is the afternoon.
                    h in 1..6 -> pm to true
                    else -> h to (h == 12)
                }
            }
        }
        return (hour24 * 60 + minute) to sure
    }
}
