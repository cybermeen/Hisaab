package com.example.hisaab.data.capture.llm

import com.example.hisaab.data.capture.MessageKind
import com.example.hisaab.data.capture.MessageParser
import com.example.hisaab.data.capture.OwnAccounts
import com.example.hisaab.data.capture.ParsedMessage
import com.example.hisaab.data.capture.SmartParser
import com.example.hisaab.data.capture.SourceCatalog
import com.example.hisaab.data.model.Categories
import com.example.hisaab.data.model.Direction
import com.example.hisaab.data.model.SourceEntity
import com.example.hisaab.data.model.SourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.net.HttpURLConnection
import java.net.URL

/**
 * Reads bank and wallet alerts with a Groq-hosted LLM instead of per-bank rules, so a new bank or a new wording
 * needs no code change. Used only while the user has the AI reader on. Only bank and wallet messages that mention an
 * amount are sent, messages with a code or password never are, and identifying details are masked first ([Redactor]).
 * Any failure returns null and the on-phone [MessageParser] takes over.
 */
class GroqParser(
    private val apiKey: String,
    /**
     * Tried in order. Each Groq model has its own free daily token budget (200,000), so when the first is used up or
     * fails, the next one reads the message; only if all fail does the on-phone parser take over.
     */
    private val models: List<String> = listOf(DEFAULT_MODEL, FALLBACK_MODEL),
    /** The user's own names (Settings > Your name); masked before sending. */
    private val ownerNames: () -> List<String> = { emptyList() },
    /** Sends a request body and returns the response body, or null on any failure. Replaced in tests. */
    private val post: suspend (String) -> String? = { body -> httpPost(apiKey, body) },
) : SmartParser {

    override suspend fun parse(text: String, source: SourceEntity): ParsedMessage? {
        // Anything with a code or password, or without an amount, stays on the phone.
        if (apiKey.isBlank() || MessageParser.isOtp(text) || Redactor.holdsSecret(text) || !MessageParser.mentionsAmount(text)) return null
        // A sender found automatically could be any business, so it must be named like a bank or its message must read like one.
        val unlisted = source.id.startsWith(SourceCatalog.SMS_PREFIX)
        if (unlisted && !SourceCatalog.isBankName(source.identifier.orEmpty()) && !bankWording.containsMatchIn(text)) return null
        val masked = Redactor.redact(OwnAccounts.mask(text, ownerNames()))
        // If hiding details removed the amount too, there is nothing the reader could do with it.
        if (!MessageParser.mentionsAmount(masked)) return null
        for (model in models) {
            val response = post(requestBody(model, masked, source)) ?: continue
            runCatching { readResponse(response, text) }.getOrNull()?.let { return it }
        }
        return null
    }

    companion object {
        /** Words that mark a message from an unlisted sender as a bank's. */
        private val bankWording = Regex(
            """(?<![a-z])(?:a/c|acct|account|iban|ibft|raast|atm|debited|credited|avl\.? ?bal|available balance|trx ?id|tid)(?![a-z])|card\s*(?:ending|no\b|number|\*|x[x\d])|(?:debit|credit|visa|master)\s?card|\byour\s+(?:[a-z]+\s+){0,2}(?:card|wallet)\b""",
            RegexOption.IGNORE_CASE,
        )

        /** Fast, cheap and on Groq's free tier; supports JSON mode. Override with groq.model in local.properties. */
        const val DEFAULT_MODEL = "openai/gpt-oss-20b"

        /** Used when the default model's daily budget is spent or it fails. Larger, slower, separate budget. */
        const val FALLBACK_MODEL = "openai/gpt-oss-120b"

        /** The models to try: the one set in local.properties (if any) first, then the defaults. */
        fun modelsFor(configured: String): List<String> = (listOf(configured.trim()) + DEFAULT_MODEL + FALLBACK_MODEL).filter { it.isNotEmpty() }.distinct()
        private const val ENDPOINT = "https://api.groq.com/openai/v1/chat/completions"

        val SYSTEM_PROMPT = """
            You read transaction alerts from Pakistani banks and mobile wallets (SMS or app notifications) and reply with one JSON object only.
            Account numbers, phone numbers, ids, balances, names in greetings, emails and links were replaced with [ACCOUNT], [PHONE], [ID], [REF], [NUMBER], [BALANCE], [NAME], [EMAIL] and [LINK].
            [YOU] is the account holder's own name. Money sent to or received from [YOU] (for example from their bank to their own
            wallet) is an own_transfer with counterparty "[YOU]". Their name heading an alert ("[YOU] A/C ... debited ... from ATM")
            or on a fee does not make it a transfer. Direction still follows the account that sent the alert: "sent to [YOU] ... from
            your UBL A/C" is a debit, "received from [YOU] in your BAF A/C" is a credit.

            Reply with exactly these keys:
            {
              "kind": "transaction" | "otp" | "promotional" | "other",
              "amount": number or null,       // rupees moved in THIS transaction; never a balance, limit or fee shown alongside it
              "direction": "debit" | "credit" | null,
              "counterparty": string or null, // the shop, company or person on the other side, as written; no bank names, no placeholders
              "institution": string or null,  // the bank or wallet that sent the alert, e.g. "Meezan Bank", "Easypaisa"
              "category": one of ${Categories.all.joinToString(", ") { "\"$it\"" }}, or null,
              "cash_withdrawal": boolean,     // ATM or cash withdrawal
              "own_transfer": boolean,        // money moved between the user's own accounts: wallet top-up, credit card bill, own account
              "confidence": number            // 0 to 1, how sure you are of amount and direction together
            }

            Rules:
            - debit: money left the user (purchase, payment, sent, transferred to, withdrawn, bill, mobile load or top-up to a phone).
            - credit: money came in (received, credited, refund, reversal, salary, deposit).
              Judge it from the account that sent the alert: "Rs. 800 topped up to your NayaPay wallet" from NayaPay is a credit.
            - category: restaurants, cafes, bakeries, food delivery (Foodpanda, Careem Food) = "Food";
              supermarkets, grocery stores, marts, clothing and online shopping = "Shopping";
              ride-hailing, fuel, buses, flights = "Transport"; electricity, gas, water, internet, mobile load, phone bills = "Bills";
              pharmacy, hospital, clinic, lab = "Healthcare";
              recurring digital services (Netflix, Spotify, YouTube Premium, Microsoft 365, iCloud, Google One, Canva, ChatGPT, AWS) = "Subscriptions";
              cinema, games, events = "Entertainment"; person-to-person transfers, salary, bank fees and anything else = "Other".
            - counterparty: the name only, as written, keeping product words ("MICROSOFT*365" -> "Microsoft 365").
              Drop bank names or codes after it (MBL, HBL, FBL, SADA PAY), "A/C", asterisks and placeholders:
              "IMRAN QURESHI KH* MBL A/C [ACCOUNT]" -> "IMRAN QURESHI", "THE CITY SCHOOL MEZNPKKA" -> "THE CITY SCHOOL" (bank code).
              For cash at an ATM or agent it is null, not the place.
            - own_transfer is true for money moved between the user's own accounts: a wallet loaded from the user's bank, a credit card
              bill payment (also when the card side says "Credit card payment of PKR 15,000 received on your card"), own-account transfers.
              A transfer to or from a named person is not an own transfer. Mobile load or a mobile top-up to a phone number is buying
              airtime: a "Bills" debit with own_transfer false.
            - Bank fees, charges and taxes that were deducted are transactions (debit, "Other"). When a message is about the fee
              charged for a transfer ("debited with PKR 5 in fee for IBFT amounting PKR 6,000"), the amount is the fee (5).
            - Use null rather than guessing when the message does not say. A message that is not a completed money movement
              (a reminder, a due bill, a statement, a failed or declined payment, a returned or bounced cheque, an order or delivery
              update) is "other".
        """.trimIndent()

        fun requestBody(model: String, redactedText: String, source: SourceEntity): String = JSONObject()
            .put("model", model)
            .put("temperature", 0)
            // Answers use 110 to 280 tokens with low reasoning. Groq counts this cap against the daily budget, so keep it tight.
            .put("max_completion_tokens", 400)
            .put("response_format", JSONObject().put("type", "json_object"))
            .apply { if (model.startsWith("openai/gpt-oss")) put("reasoning_effort", "low") }
            .put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
                    .put(JSONObject().put("role", "user").put("content", "Channel: ${if (source.type == SourceType.BANK) "SMS" else "app notification"}\nMessage: $redactedText")),
            )
            .toString()

        /**
         * Turns the API response into a [ParsedMessage]. [original] is the unmasked message: an amount that does not
         * appear in it was made up, so the record goes to review instead of being trusted.
         */
        fun readResponse(response: String, original: String): ParsedMessage? {
            val content = JSONObject(response).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
            val json = JSONObject(content.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim())

            val kind = when (json.optString("kind").lowercase()) {
                "transaction" -> MessageKind.TRANSACTION
                "otp" -> return ParsedMessage(MessageKind.OTP)
                "promotional" -> return ParsedMessage(MessageKind.PROMOTIONAL)
                "other" -> return ParsedMessage(MessageKind.NOT_A_PAYMENT)
                else -> MessageKind.UNREADABLE
            }
            val amount = json.optNullableDouble("amount")?.let(::toMinor)
            val direction = when (json.optString("direction").lowercase()) {
                "debit" -> Direction.DEBIT
                "credit" -> Direction.CREDIT
                else -> null
            }
            val cash = json.optBoolean("cash_withdrawal", false)
            // "[YOU]" as the other side means the user paid themself: a move between their own accounts.
            val toSelf = !cash && json.optString("counterparty").contains(OwnAccounts.PLACEHOLDER, ignoreCase = true)
            if (kind != MessageKind.TRANSACTION || amount == null) {
                return ParsedMessage(MessageKind.UNREADABLE, amountMinor = amount, direction = direction, merchant = json.cleanString("counterparty"))
            }

            var confidence = json.optDouble("confidence", 0.7).toFloat().coerceIn(0f, 1f)
            if (!amountAppearsIn(amount, original)) confidence = minOf(confidence, 0.5f)
            if (direction == null) confidence = minOf(confidence, 0.5f)

            return ParsedMessage(
                kind = MessageKind.TRANSACTION,
                amountMinor = amount,
                direction = direction,
                merchant = if (toSelf) OwnAccounts.LABEL else json.cleanString("counterparty")?.let(::tidyName),
                confidence = confidence,
                isCashWithdrawal = cash,
                // The model misses some own-account wording ("credit card bill payment ... received"); the on-phone rule catches it.
                isTransferLike = toSelf || json.optBoolean("own_transfer", false) || MessageParser.isOwnTransferWording(original),
                category = json.cleanString("category")?.let { c -> Categories.all.firstOrNull { it.equals(c, ignoreCase = true) } },
                institution = json.cleanString("institution"),
            )
        }

        private val accountWords = setOf("A/C", "AC", "ACCT", "ACCOUNT", "IBAN")
        /** A Pakistani bank's SWIFT/BIC code, which Raast alerts append to the payer's name ("MEZNPKKA", "HABBPKKA"). */
        private val swiftCode = Regex("^[A-Z]{4}PK[A-Z0-9]{2}([A-Z0-9]{3})?$")
        private val bankCodes = setOf("MBL", "HBL", "FBL", "UBL", "ABL", "MCB", "BAFL", "BAHL", "DIBPL", "ASBL", "JSBL", "SCB", "TMFB", "NBP", "BOP")

        /** Trims what the model sometimes leaves on a name: "IMRAN QURESHI KH* MBL A/C" -> "IMRAN QURESHI". */
        fun tidyName(name: String): String? {
            val tokens = name.split(' ').filter { it.isNotBlank() }.toMutableList()
            while (tokens.isNotEmpty()) {
                val last = tokens.last().trim(',', '.', '-')
                val drop = last.uppercase() in accountWords || last.uppercase() in bankCodes || last.contains('*') ||
                    last.any { it.isDigit() } && last.length >= 4 || swiftCode.matches(last)
                if (!drop) break
                tokens.removeAt(tokens.lastIndex)
            }
            return tokens.joinToString(" ").takeIf { it.length >= 2 }
        }

        private fun toMinor(rupees: Double): Long? {
            val value = BigDecimal.valueOf(rupees)
            if (value.signum() <= 0 || value > BigDecimal(1_000_000_000)) return null
            return value.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).toLong()
        }

        /** Whether the amount is written in the message, ignoring commas and trailing ".00". */
        fun amountAppearsIn(amountMinor: Long, text: String): Boolean {
            val numbers = Regex("""\d[\d,]*(?:\.\d{1,2})?""").findAll(text)
                .mapNotNull { it.value.replace(",", "").toBigDecimalOrNull() }
            return numbers.any { it.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).toLong() == amountMinor }
        }

        private fun JSONObject.optNullableDouble(key: String): Double? =
            if (!has(key) || isNull(key)) null else when (val v = get(key)) {
                is Number -> v.toDouble()
                is String -> v.replace(",", "").replace(Regex("[^0-9.]"), "").toDoubleOrNull()
                else -> null
            }

        /** A non-empty string without masking placeholders, or null. */
        private fun JSONObject.cleanString(key: String): String? {
            if (!has(key) || isNull(key)) return null
            val value = optString(key).replace(Regex("""\[[A-Z]+]"""), "").replace(Regex("\\s+"), " ").trim().trim(',', '.', '-')
            return value.takeIf { it.length >= 2 && !it.equals("null", ignoreCase = true) }
        }

        internal suspend fun httpPost(apiKey: String, body: String): String? = withContext(Dispatchers.IO) {
            runCatching {
                val connection = URL(ENDPOINT).openConnection() as HttpURLConnection
                try {
                    connection.requestMethod = "POST"
                    connection.connectTimeout = 5_000
                    connection.readTimeout = 12_000
                    connection.doOutput = true
                    connection.setRequestProperty("Authorization", "Bearer $apiKey")
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.outputStream.use { it.write(body.toByteArray()) }
                    if (connection.responseCode !in 200..299) {
                        val error = connection.errorStream?.bufferedReader()?.use { it.readText() }?.take(300)
                        android.util.Log.w("HisaabGroq", "Groq returned ${connection.responseCode}: $error")
                        null
                    } else connection.inputStream.bufferedReader().use { it.readText() }
                } finally {
                    connection.disconnect()
                }
            }.onFailure { android.util.Log.w("HisaabGroq", "Groq request failed: ${it.javaClass.simpleName}") }.getOrNull()
        }
    }
}
