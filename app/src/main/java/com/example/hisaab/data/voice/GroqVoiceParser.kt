package com.example.hisaab.data.voice

import com.example.hisaab.data.capture.OwnAccounts
import com.example.hisaab.data.capture.llm.GroqParser
import com.example.hisaab.data.capture.llm.Redactor
import com.example.hisaab.data.model.Categories
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

/**
 * Corrects and reads a spoken sentence with a Groq-hosted LLM: the phone hears, the model puts misheard words right and
 * splits the sentence into expenses. Only the words go, never sound, with private numbers and the user's name hidden
 * ([Redactor]). Any failure returns null and the on-phone [VoiceParser] takes over.
 */
class GroqVoiceParser(
    private val apiKey: String,
    private val models: List<String> = GroqParser.modelsFor(""),
    /** The user's own names (Settings > Your name); masked before sending. */
    private val ownerNames: () -> List<String> = { emptyList() },
    /** Sends a request body and returns the response body, or null on any failure. Replaced in tests. */
    private val post: suspend (String) -> String? = { body -> GroqParser.httpPost(apiKey, body) },
) {
    suspend fun parse(transcript: String): List<VoiceDraft>? {
        if (apiKey.isBlank() || transcript.isBlank() || Redactor.holdsSecret(transcript)) return null
        val masked = Redactor.redact(OwnAccounts.mask(transcript, ownerNames()))
        // If hiding details removed a number, an amount could be lost, so the sentence is read on the phone instead.
        if (digitGroups(masked) < digitGroups(transcript)) return null
        // Someone is waiting, so a slow connection gives up and the phone reads the sentence itself.
        return withTimeoutOrNull(WAIT_MS) {
            var drafts: List<VoiceDraft>? = null
            for (model in models) {
                val response = post(requestBody(model, masked)) ?: continue
                drafts = runCatching { readResponse(response, transcript) }.getOrNull()
                if (drafts != null) break
            }
            drafts
        }
    }

    private fun digitGroups(text: String) = Regex("\\d+").findAll(text).count()

    companion object {
        private const val WAIT_MS = 10_000L

        val SYSTEM_PROMPT = """
            You turn what someone said about money they spent into a list of expenses. The text comes from a phone's
            speech-to-text, from a speaker in Pakistan using English, often mixed with Urdu, so words are often misheard.
            Reply with one JSON object only:
            {"expenses": [{
              "amount": number or null,   // rupees
              "paid_to": string,          // the shop or person, only if one was named, else ""
              "note": string,             // what it was for, a few words starting with a capital, else ""
              "category": one of ${Categories.all.joinToString(", ") { "\"$it\"" }}, or null,
              "days_ago": integer,        // 0 unless a day or date was said ("yesterday" or "kal" is 1); count from today
              "paid_from": string,        // "Cash", "Easypaisa", "NayaPay", "JazzCash", "Meezan Bank", "Faysal Bank" or "Dubai Islamic",
                                          // only if the speaker said they paid with it, else ""
              "time": "HH:MM" or null     // 24-hour, only if a time of day was said
            }]}
            Rules:
            - One entry for each thing paid for.
            - Money or time: a number said with "rupees" or "Rs", or followed by "each", is money. A number after "at" without
              those, or followed by am, pm, o'clock, "baje", "in the morning" or "at night", is a time of day and never money:
              "lunch at 450" is 4:50, "chai at 5" is 5 o'clock, "at 830" is 8:30, "half past eight" is 8:30. If am or pm was
              not said, pick what suits what was bought (dinner is in the evening); otherwise 1 to 6 is the afternoon.
            - Otherwise speech-to-text may write an amount such as 450 as "4:50": "4:50 lunch" is 450 rupees, and so is a
              sentence that begins "at 4:50 for lunch".
            - If something has a time but no amount, its amount is null.
            - Never invent or guess an amount. If none was said for something, use null.
            - If the speaker corrects themselves ("250, sorry, 200"), keep only the correction. It replaces just the number
              right before it, so "450 lunch 250 sorry 200 rickshaw" is 450 for lunch and 200 for a rickshaw.
            - Put misheard words right, as a good dictation tool would: for a fare, "Rexham", "Rickshire" or "Diksha" mean
              "rickshaw"; "launch" before food means "lunch".
            - Leave words such as "cash", "payment" and "rupees" out of the note.
            - category: a category the speaker names wins. Otherwise meals, snacks and food delivery are "Food"; rides,
              rickshaws, petrol and other fuel are "Transport"; utilities, rent, internet and mobile load are "Bills";
              clothes and groceries are "Shopping"; doctors and medicine are "Healthcare". Use null if you cannot tell.
            - "paid_to" is who received the money; "paid_from" is how it was paid. "500 to Easypaisa" is paid_to,
              "500 from Easypaisa" is paid_from.
            - A number of things ("2 coffees for 600") is not an amount.
            - When no shop or person is named, "note" must say what was bought, such as "Petrol".
        """.trimIndent()

        fun requestBody(model: String, text: String, now: Long = System.currentTimeMillis()): String = JSONObject()
            .put("model", model)
            .put("temperature", 0)
            .put("max_completion_tokens", 600)
            .put("response_format", JSONObject().put("type", "json_object"))
            .apply { if (model.startsWith("openai/gpt-oss")) put("reasoning_effort", "low") }
            .put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
                    .put(JSONObject().put("role", "user").put("content", "Today is ${SimpleDateFormat("EEEE d MMMM yyyy", Locale.US).format(Date(now))}.\nSaid: $text")),
            )
            .toString()

        /**
         * Turns the API response into drafts, or null if it holds none. [original] is what was heard: when it has digits
         * and no number words, an amount that does not come from them was made up, so the user is asked for it instead.
         */
        fun readResponse(response: String, original: String): List<VoiceDraft>? {
            val content = JSONObject(response).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
            val list = JSONObject(content.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()).getJSONArray("expenses")
            val heard = heardAmounts(original)
            val times = SpokenTimes.find(SpokenTimes.normalise(original))
            val moneyWords = SpokenTimes.remove(original)
            // What the phone itself reads from the same words, for the parts it can be sure of.
            val phone = VoiceParser.parse(original)
            val drafts = (0 until list.length()).map { i ->
                val item = list.getJSONObject(i)
                var minor = item.rupees("amount")
                // An amount that was never said as money is asked for. If it was said as a time ("at 450"), it is one again.
                var asTime: Int? = null
                if (minor != null && heard != null && minor !in heard) {
                    asTime = times.firstOrNull { it.digits != null && toMinor(BigDecimal(it.digits)) == minor }?.minutesOfDay
                    minor = null
                }
                val note = item.text("note")
                // The model may answer 04:50 for "at 450"; what was said settles morning or evening.
                val time = minutes(item.text("time"))?.let { t -> times.firstOrNull { it.sure && it.minutesOfDay % 720 == t % 720 }?.minutesOfDay ?: t }
                VoiceDraft(
                    amountMinor = minor ?: 0L,
                    // A misheard word that has already been put right in the note is not also a shop.
                    merchant = item.text("paid_to").takeUnless { repeatsNote(it, note) }.orEmpty(),
                    note = note,
                    category = item.text("category").let { c -> Categories.all.firstOrNull { it.equals(c, ignoreCase = true) } },
                    daysAgo = (phone.singleOrNull()?.daysAgo?.takeIf { it > 0 && list.length() == 1 } ?: item.optInt("days_ago", 0)).coerceIn(0, 366),
                    sourceId = SpokenDetails.sourceId(item.text("paid_from")) ?: phone.singleOrNull()?.sourceId?.takeIf { list.length() == 1 },
                    minutesOfDay = time?.takeUnless { wasTheAmount(it, minor, moneyWords) } ?: asTime,
                    categoryGuessed = true,
                )
            }
            // An entry with nothing in it is noise.
            return drafts.filter { it.amountMinor > 0 || it.merchant.isNotEmpty() || it.note.isNotEmpty() }.takeIf { it.isNotEmpty() }
        }

        private fun repeatsNote(paidTo: String, note: String): Boolean {
            val heard = paidTo.lowercase()
            val fixed = SpeechFixes.word(heard)
            return fixed != heard && fixed == note.lowercase()
        }

        /** True when the time given is really the amount, which the speech service wrote like a clock: "4:50" for 450. */
        private fun wasTheAmount(minutesOfDay: Int, minor: Long?, original: String): Boolean =
            Regex("(\\d{1,2}):(\\d{2})").findAll(original).any { match ->
                val (hour, minute) = match.destructured
                toMinor(BigDecimal(hour + minute)) == minor && hour.toInt() % 12 == minutesOfDay / 60 % 12 && minute.toInt() == minutesOfDay % 60
            }

        private val numberWords = Regex(
            "\\b(one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|thirteen|fourteen|fifteen|sixteen|seventeen|eighteen|nineteen|" +
                "twenty|thirty|forty|fifty|sixty|seventy|eighty|ninety|hundred|thousand|lakh|lac|sau|hazar|hazaar)\\b",
            RegexOption.IGNORE_CASE,
        )

        /** The amounts the words can stand for, in paisa; null when numbers were said as words, which cannot be listed. */
        private fun heardAmounts(text: String): Set<Long>? {
            if (numberWords.containsMatchIn(text)) return null
            val plain = SpokenDetails.moneyText(text).replace(Regex("(?<=\\d),(?=\\d{3}(?!\\d))"), "")
            val digits = Regex("\\d+(?:\\.\\d+)?").findAll(plain).map { toMinor(BigDecimal(it.value)) }
            val asTimes = Regex("(\\d{1,2}):(\\d{2})").findAll(plain).map { toMinor(BigDecimal(it.groupValues[1] + it.groupValues[2])) }
            // "2k" and the like are worked out by the on-phone reader.
            val read = VoiceParser.parse(text).map { it.amountMinor }
            return (digits + asTimes + read.asSequence()).toSet()
        }

        private fun toMinor(rupees: BigDecimal): Long = rupees.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).toLong()

        private fun JSONObject.rupees(key: String): Long? {
            val value = text(key).replace(",", "").toBigDecimalOrNull() ?: return null
            return if (value.signum() > 0 && value <= BigDecimal(1_000_000_000)) toMinor(value) else null
        }

        private fun JSONObject.text(key: String): String =
            if (!has(key) || isNull(key)) "" else get(key).toString().replace(Regex("""\[[A-Z]+]"""), "").trim().takeUnless { it.equals("null", true) }.orEmpty()

        private fun minutes(time: String): Int? {
            val (h, m) = Regex("(\\d{1,2}):(\\d{2})").matchEntire(time)?.destructured?.let { (a, b) -> a.toInt() to b.toInt() } ?: return null
            return if (h < 24 && m < 60) h * 60 + m else null
        }
    }
}
