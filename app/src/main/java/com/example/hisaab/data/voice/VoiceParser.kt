package com.example.hisaab.data.voice

import com.example.hisaab.data.categorize.MerchantDictionary
import com.example.hisaab.data.categorize.RuleBasedCategorizer
import com.example.hisaab.data.model.Categories
import kotlin.math.roundToLong

/**
 * One expense heard in a spoken or typed sentence, e.g. "500, Imtiaz, Shopping, yesterday at 8 pm":
 * amount 500, merchant "Imtiaz Super Market", category Shopping, one day ago, at 8 pm.
 */
data class VoiceDraft(
    /** 0 when no amount was caught, so the user is asked for it. */
    val amountMinor: Long,
    /** The place that was paid, such as "Imtiaz Super Market". Empty when none was named. */
    val merchant: String,
    /** Anything else said about it. */
    val note: String,
    /** One of the app's categories, said as its own part or after the word "category". Null when none was said; the app then decides from the merchant. */
    val category: String? = null,
    /** 0 for today. */
    val daysAgo: Int = 0,
    /** Set only when a time such as "8 pm" was said. */
    val minutesOfDay: Int? = null,
    /** True when [category] was worked out rather than said, so the user's own rule may replace it. */
    val categoryGuessed: Boolean = false,
    /** Where it was paid from ("easypaisa"), only when that was said. */
    val sourceId: String? = null,
)

/**
 * Turns what the speech service heard, or what was typed, into separate expenses. This step runs on the phone and sends nothing anywhere.
 *
 * The format taught is: amount, then the place, then the category, with commas between the parts when typing
 * ("500, Imtiaz, Shopping") or the word "category" when speaking ("500 Imtiaz category shopping").
 * A new expense starts at "next", "then", "also", a full stop, a semicolon, a new line, or simply the next amount.
 * Times are told apart from money by [SpokenTimes]: "at 450" is ten to five, "450 rupees" is money, and a "4:50" that the
 * speech service wrote for 450 is money unless the words around it make it a time. A correction ("250 sorry 200") keeps only the second amount, and common mishearings are fixed ([SpeechFixes]).
 * A word is only taken as a category when it is a whole comma-separated part, or comes after "category", so a place such as
 * "Food Panda" or "Health Plus" is never mistaken for one. A place from the built-in list is recognised under any of its
 * names and shown under its official name. "yesterday", "3 days ago", a weekday or "at 8 pm" set the date and time.
 */
object VoiceParser {
    private val units = mapOf(
        "zero" to 0, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7,
        "eight" to 8, "nine" to 9, "ten" to 10, "eleven" to 11, "twelve" to 12, "thirteen" to 13, "fourteen" to 14,
        "fifteen" to 15, "sixteen" to 16, "seventeen" to 17, "eighteen" to 18, "nineteen" to 19,
        "twenty" to 20, "thirty" to 30, "forty" to 40, "fifty" to 50, "sixty" to 60, "seventy" to 70, "eighty" to 80, "ninety" to 90,
    )
    private val multipliers = mapOf(
        "hundred" to 100.0, "thousand" to 1_000.0, "k" to 1_000.0, "lakh" to 100_000.0, "lac" to 100_000.0,
        // Roman Urdu, as the speech service writes it for mixed Urdu-English speech (NFR7).
        "sau" to 100.0, "hazar" to 1_000.0, "hazaar" to 1_000.0,
    )

    /** Roman Urdu number words: "do hazar paanch sau" is 2,500 (NFR7). */
    private val urduUnits = mapOf(
        "ek" to 1, "do" to 2, "teen" to 3, "char" to 4, "chaar" to 4, "panch" to 5, "paanch" to 5, "chay" to 6, "chhe" to 6, "che" to 6,
        "saat" to 7, "aath" to 8, "nau" to 9, "das" to 10, "gyarah" to 11, "barah" to 12, "pandrah" to 15, "bees" to 20, "pachees" to 25,
        "tees" to 30, "chalees" to 40, "pachas" to 50, "pachaas" to 50, "sattar" to 70, "assi" to 80, "nabbe" to 90,
    )

    /** Also ordinary English words, so they only count as numbers right before "sau", "hazar" or "rupay". */
    private val ambiguousUrdu = setOf("do", "teen", "char")
    private val breakWords = setOf("next", "then", "also", "phir")
    private val currencyWords = setOf("rs", "rupee", "rupees", "pkr", "rupay", "rupaye", "rupaiye")
    private val fillers = setOf(
        "for", "on", "at", "to", "from", "paid", "spent", "spend", "the", "a", "an", "of", "i", "my", "bought", "buy", "got", "was", "in", "with", "cost",
        // Said in passing: "450 cash lunch", "200 rickshaw payment".
        "cash", "payment", "sorry", "um", "uh", "gave", "worth", "about", "around", "total", "just", "only", "me", "some", "approximately",
        // Roman Urdu joining words: "Imtiaz pe 500 kharch kiye".
        "ka", "ki", "ke", "pe", "par", "ko", "se", "liye", "diye", "kiye", "kharch", "kharcha", "kharche",
    )
    /** Small words that show which words name the place and which say what it was for. */
    private val markers = setOf("at", "to", "from", "for", "on", "with", "pe", "par", "ko", "se")
    private const val SOURCE_PREFIX = "source#"
    private const val AGO_PREFIX = "ago#"
    private const val TIME_PREFIX = "time#"

    // Calendar.SUNDAY = 1 ... Calendar.SATURDAY = 7
    private val weekdays = mapOf("sunday" to 1, "monday" to 2, "tuesday" to 3, "wednesday" to 4, "thursday" to 5, "friday" to 6, "saturday" to 7)

    /** Category names a person might say, by the words used. Only the app's own eight categories are ever produced. */
    private val categoryWords = mapOf(
        "food" to Categories.FOOD,
        "transport" to Categories.TRANSPORT, "transportation" to Categories.TRANSPORT,
        "bills" to Categories.BILLS, "bill" to Categories.BILLS,
        "shopping" to Categories.SHOPPING,
        "healthcare" to Categories.HEALTHCARE, "health care" to Categories.HEALTHCARE, "health" to Categories.HEALTHCARE,
        "subscriptions" to Categories.SUBSCRIPTIONS, "subscription" to Categories.SUBSCRIPTIONS,
        "entertainment" to Categories.ENTERTAINMENT,
        "other" to Categories.OTHER,
    )

    private sealed interface Piece {
        data class Amount(val rupees: Double) : Piece
        data class Word(val text: String) : Piece
        /** A comma: the end of one part of an expense ("500, Imtiaz, Shopping"). */
        data object Comma : Piece
        /** The end of an expense. */
        data object Break : Piece
    }

    private class Pending(val minor: Long, val fields: List<List<String>>)

    /** [todayDayOfWeek] is a [java.util.Calendar] day of the week; it only matters when the user names a weekday. */
    fun parse(
        transcript: String,
        todayDayOfWeek: Int = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_WEEK),
        today: java.util.Calendar = java.util.Calendar.getInstance(),
    ): List<VoiceDraft> {
        val pending = mutableListOf<Pending>()
        var amount: Double? = null
        var fields = mutableListOf<List<String>>()
        var words = mutableListOf<String>()
        var carried = mutableListOf<String>()

        fun closeField() {
            if (words.isNotEmpty()) fields += words.toList()
            words = mutableListOf()
        }

        fun finish() {
            closeField()
            val a = amount
            if (a != null) {
                val minor = (a * 100).roundToLong()
                if (minor > 0) {
                    val all = fields.toMutableList()
                    if (carried.isNotEmpty()) {
                        if (all.isEmpty()) all += carried.toList() else all[0] = carried + all[0]
                        carried = mutableListOf()
                    }
                    pending += Pending(minor, all)
                }
            } else if (fields.isNotEmpty()) {
                // Words with no amount belong to the expense before them ("500 Imtiaz" then "Shopping" on the next line), or else to the next one.
                val last = pending.lastOrNull()
                if (last != null && carried.isEmpty()) pending[pending.lastIndex] = Pending(last.minor, last.fields + fields)
                else carried += fields.flatten()
            }
            amount = null
            fields = mutableListOf()
        }

        for (piece in withoutQuantities(withoutCorrected(tokenize(transcript, today)))) {
            when (piece) {
                Piece.Break -> finish()
                Piece.Comma -> closeField()
                is Piece.Amount -> {
                    if (amount != null) finish()
                    amount = piece.rupees
                }
                is Piece.Word -> words += piece.text
            }
        }
        finish()
        // Only a time was heard ("lunch at 450"): the card is still made, and asks for the amount.
        if (pending.isEmpty() && carried.any { it.startsWith(TIME_PREFIX) }) pending += Pending(0, listOf(carried))
        return pending.map { classify(it, todayDayOfWeek) }
    }

    /** "250 sorry 200": whatever number came just before "sorry" is dropped, so only the correction is read. */
    private fun withoutCorrected(pieces: List<Piece>): List<Piece> {
        val out = pieces.toMutableList()
        var i = 1
        while (i < out.size - 1) {
            val before = out[i - 1]
            val number = before is Piece.Amount || (before is Piece.Word && before.text.startsWith(TIME_PREFIX))
            val next = out.drop(i + 1).firstOrNull { it != Piece.Comma }
            if (out[i] == Piece.Word("sorry") && number && next is Piece.Amount) {
                out.removeAt(i)
                out.removeAt(i - 1)
                if (out.getOrNull(i - 2) == Piece.Word("at")) out.removeAt(i - 2)
                i = 1
            } else i++
        }
        return out
    }

    /** "2 coffees for 600" and "20 samosas 400": the small number says how many, not how much. */
    private fun withoutQuantities(pieces: List<Piece>): List<Piece> = pieces.mapIndexed { i, piece ->
        if (piece !is Piece.Amount || piece.rupees > 20 || piece.rupees % 1 != 0.0) return@mapIndexed piece
        val words = pieces.drop(i + 1).takeWhile { it is Piece.Word }.map { (it as Piece.Word).text }
        val first = words.firstOrNull()
        val priced = pieces.getOrNull(i + 1 + words.size) is Piece.Amount
        if (first != null && first !in fillers && '#' !in first && priced && (words.last() == "for" || first.endsWith("s"))) {
            Piece.Word(piece.rupees.toInt().toString())
        } else piece
    }

    /** Splits one expense's parts into date, time, category, merchant and note. */
    private fun classify(p: Pending, todayDayOfWeek: Int): VoiceDraft {
        var daysAgo = 0
        var minutes: Int? = null
        var category: String? = null
        var source: String? = null
        val parts = mutableListOf<List<String>>()

        for (w in p.fields) {
            val rest = mutableListOf<String>()
            var i = 0
            while (i < w.size) {
                val word = w[i]
                when {
                    word == "day" && w.getOrNull(i + 1) == "before" && w.getOrNull(i + 2) == "yesterday" -> { daysAgo = 2; i += 3; continue }
                    word == "week" && w.getOrNull(i + 1) == "ago" -> { daysAgo = 7; i += 2; continue }
                    word == "yesterday" || word == "kal" -> daysAgo = 1
                    word == "parson" || word == "parsoon" -> daysAgo = 2
                    word == "today" || word == "last" || word == "aaj" -> {}
                    word.startsWith(TIME_PREFIX) -> minutes = word.removePrefix(TIME_PREFIX).toIntOrNull()
                    word.startsWith(AGO_PREFIX) -> daysAgo = word.removePrefix(AGO_PREFIX).toIntOrNull() ?: 0
                    word.startsWith(SOURCE_PREFIX) -> source = word.removePrefix(SOURCE_PREFIX)
                    word in weekdays -> daysAgo = (todayDayOfWeek - weekdays.getValue(word) + 7) % 7
                    word == "category" -> {
                        // "category shopping" or "category health care".
                        val phrase = listOf(2, 1).firstNotNullOfOrNull { n -> w.drop(i + 1).take(n).takeIf { it.size == n }?.let { it to categoryWords[it.joinToString(" ")] } }
                        val found = phrase?.second
                        if (found != null) { if (category == null) category = found; i += 1 + phrase.first.size; continue }
                    }
                    word in markers -> rest += word
                    word in fillers || word in currencyWords -> {}
                    else -> rest += word
                }
                i++
            }
            // "tea and" before the next amount: the joining word is not part of the expense.
            while (rest.lastOrNull() == "and") rest.removeAt(rest.lastIndex)
            while (rest.firstOrNull() == "and") rest.removeAt(0)
            if (rest.all { it in markers }) continue
            // A whole comma-separated part that is a category name: "500, Imtiaz, Shopping".
            val whole = categoryWords[rest.filter { it !in markers }.joinToString(" ")]
            if (whole != null && p.fields.size > 1 && category == null) { category = whole; continue }
            parts += rest
        }

        val (merchant, note, spoken) = when {
            parts.isEmpty() -> Triple("", "", null)
            parts.size == 1 -> splitMerchant(parts[0])
            else -> {
                // Several parts: the first is the place, the rest is a note.
                val first = parts[0].filter { it !in markers }
                val rest = parts.drop(1).flatten().filter { it !in markers || it == "with" }
                if (everyday(first)) Triple("", sentence(first + rest), null) else Triple(placeName(first), sentence(rest), null)
            }
        }
        return VoiceDraft(p.minor, merchant, note, category ?: spoken, daysAgo, minutes, sourceId = source)
    }

    /**
     * One part with no commas. A known place becomes the merchant under its official name, and what is left is the note
     * (a category name beside a known place is taken as the category, since the place is certain). Otherwise "at", "to"
     * and "from" point to the place ("dinner at Cafe Aylanto"), as does "Ali for lunch"; "with friends" stays in the note.
     * Only everyday words ("lunch", "doctor") are a note. Anything else is taken to be the name of a place.
     */
    private fun splitMerchant(words: List<String>): Triple<String, String, String?> {
        val withAt = words.indexOf("with").takeIf { it >= 0 } ?: words.size
        val head = words.take(withAt)
        val tail = words.drop(withAt).filter { it == "with" || it !in markers }.takeIf { it.size > 1 }.orEmpty()
        fun plain(list: List<String>) = list.filter { it !in markers }
        val clean = plain(head)

        val hit = MerchantDictionary.findBrand(clean)
        if (hit != null) {
            val left = clean.subList(0, hit.start) + clean.subList(hit.start + hit.length, clean.size)
            val category = left.firstNotNullOfOrNull { categoryWords[it] }
            val note = left.filter { categoryWords[it] == null }
            return Triple(hit.brand.official, sentence(note + tail), category)
        }
        // "dinner at Cafe Aylanto", "500 to Ahmed for dinner".
        val before = head.indexOfFirst { it == "at" || it == "to" || it == "from" }
        if (before >= 0) {
            val place = head.drop(before + 1).takeWhile { it !in markers }
            if (place.isNotEmpty() && !everyday(place)) {
                val other = plain(head.take(before) + head.drop(before + 1 + place.size))
                return Triple(display(place), sentence(other + tail), null)
            }
        }
        // Roman Urdu puts the word after the place: "Ali ko", "Student Biryani se".
        val after = head.indexOfFirst { it == "pe" || it == "par" || it == "ko" || it == "se" }
        if (after > 0) {
            val place = head.take(after).takeLastWhile { it !in markers }
            if (place.isNotEmpty() && !everyday(place)) {
                val other = plain(head.take(after - place.size) + head.drop(after))
                return Triple(display(place), sentence(other + tail), null)
            }
        }
        // "paid Ahmed for lunch".
        val what = head.indexOfFirst { it == "for" || it == "on" }
        if (what > 0) {
            val who = plain(head.take(what))
            val thing = plain(head.drop(what + 1))
            if (who.isNotEmpty() && thing.isNotEmpty() && who.none { everyday(listOf(it)) } && everyday(thing)) {
                return Triple(display(who), sentence(thing + tail), null)
            }
        }
        return when {
            clean.isEmpty() -> Triple("", sentence(tail), null)
            everyday(clean) -> Triple("", sentence(clean + tail), null)
            else -> Triple(display(clean), sentence(tail), null)
        }
    }

    /** Everyday things, including plurals and how many ("2 coffees"), as opposed to the name of a place. */
    private fun everyday(words: List<String>) = words.any { it.any(Char::isLetter) } && words.all { word ->
        word.all(Char::isDigit) || listOf(word, word.removeSuffix("s"), word.removeSuffix("es")).any { MerchantDictionary.isKeywordToken(RuleBasedCategorizer.normalize(it)) }
    }

    /** A known place under its official name, otherwise the words as spoken, capitalised. */
    private fun placeName(words: List<String>): String = MerchantDictionary.findBrand(words)?.takeIf { it.start == 0 && it.length == words.size }?.brand?.official ?: display(words)

    private fun display(words: List<String>) = MerchantDictionary.display(words.joinToString(" "))

    private fun sentence(words: List<String>) = words.joinToString(" ").replaceFirstChar { it.uppercase() }

    private fun tokenize(transcript: String, today: java.util.Calendar): List<Piece> {
        // Times are marked "@minutes" first. "1,250" is one number; any other comma ends one part of an expense.
        val said = SpokenDetails.markWords(SpokenTimes.normalise(transcript))
        val timed = SpokenTimes.find(said).asReversed().fold(said) { out, time -> out.replaceRange(time.range, " @${time.minutesOfDay} ") }
        val marked = SpokenDetails.markSources(SpokenDetails.markDates(timed, today))
        val text = marked.replace(Regex("(?<=\\d),(?=\\d{3}(?!\\d))"), "")
        val raw = Regex("(@\\d+)|(~\\d+)|(\\^[a-z]+)|(\\d+(?:st|nd|rd|th)\\b)|(\\d{1,2}:\\d{2})|(\\d+(?:\\.\\d+)?)|([a-z']+)|([,.;\\n])").findAll(text).map { SpeechFixes.word(it.value) }.toList()

        val out = mutableListOf<Piece>()
        var i = 0
        while (i < raw.size) {
            val token = raw[i]
            val marked = when {
                token[0] == '@' -> TIME_PREFIX + token.drop(1)
                token[0] == '~' -> AGO_PREFIX + token.drop(1)
                token[0] == '^' -> SOURCE_PREFIX + token.drop(1)
                // "5th floor" is not money.
                token[0].isDigit() && token.last().isLetter() -> token
                else -> null
            }
            if (marked != null) {
                out += Piece.Word(marked)
                i++
                continue
            }
            if (':' in token) {
                // Not a time, so the speech service wrote an amount as one: "4:50 lunch" is 450.
                val (h, m) = token.split(':').map { it.toInt() }
                out += Piece.Amount(h * 100.0 + m)
                i++
                continue
            }
            val startsNumber = token[0].isDigit() || token in units || token in multipliers.keys - "k" ||
                isUrduNumber(token, raw.getOrNull(i + 1))
            if (!startsNumber) {
                out += when {
                    token in currencyWords -> { i++; continue }
                    token == "," -> Piece.Comma
                    token == "." || token == ";" || token == "\n" || token in breakWords -> Piece.Break
                    else -> Piece.Word(token.replace("'", ""))
                }
                i++
                continue
            }
            // Read one whole number: "two thousand five hundred", "2 thousand 500", "1.5k".
            var total = 0.0
            var current = 0.0
            var lastWasMultiplier = false
            var consumed = 0
            var j = i
            while (j < raw.size) {
                val t = raw[j]
                val digit = t[0].isDigit()
                val canContinue = when {
                    ':' in t -> false
                    digit -> j == i || lastWasMultiplier
                    t in units -> true
                    t in urduUnits -> (j == i && isUrduNumber(t, raw.getOrNull(j + 1))) || (lastWasMultiplier && isUrduNumber(t, raw.getOrNull(j + 1)))
                    t in multipliers -> j > i || t != "k"
                    t == "and" -> lastWasMultiplier && j + 1 < raw.size && (raw[j + 1] in units || raw[j + 1][0].isDigit())
                    else -> false
                }
                if (!canContinue) break
                when {
                    digit -> { current += t.toDouble(); lastWasMultiplier = false }
                    t in units -> {
                        // "four fifty" is how 450 is often said.
                        val value = units.getValue(t)
                        current = if (current in 1.0..9.0 && value >= 20 && !lastWasMultiplier) current * 100 + value else current + value
                        lastWasMultiplier = false
                    }
                    t in urduUnits -> { current += urduUnits.getValue(t); lastWasMultiplier = false }
                    t == "and" -> {}
                    else -> {
                        val m = multipliers.getValue(t)
                        if (m == 100.0) current = (if (current == 0.0) 1.0 else current) * 100
                        else { total += (if (current == 0.0) 1.0 else current) * m; current = 0.0 }
                        lastWasMultiplier = true
                    }
                }
                j++
                consumed = j - i
            }
            // "3 days ago" and "2 weeks ago" are dates, not money.
            val after = i + consumed
            if (raw.getOrNull(after) in setOf("day", "days") && raw.getOrNull(after + 1) == "ago") {
                out += Piece.Word(AGO_PREFIX + (total + current).toInt())
                i = after + 2
                continue
            }
            if (raw.getOrNull(after) in setOf("week", "weeks") && raw.getOrNull(after + 1) == "ago") {
                out += Piece.Word(AGO_PREFIX + (total + current).toInt() * 7)
                i = after + 2
                continue
            }
            out += Piece.Amount(total + current)
            i += consumed.coerceAtLeast(1)
        }
        return out
    }

    /** An Urdu number word counts as a number unless it is also an English word and nothing money-like follows it. */
    private fun isUrduNumber(token: String, next: String?): Boolean {
        if (token !in urduUnits) return false
        if (token !in ambiguousUrdu) return true
        return next != null && (next in multipliers.keys - "k" || next in currencyWords)
    }
}
