package com.example.hisaab.data.capture

import com.example.hisaab.data.model.Direction
import java.math.BigDecimal

enum class MessageKind { TRANSACTION, OTP, PROMOTIONAL, UNREADABLE }

data class ParsedMessage(
    val kind: MessageKind,
    val amountMinor: Long? = null,
    val direction: Direction? = null,
    val merchant: String? = null,
    /** 0.0 to 1.0. Below [MessageParser.CONFIDENT] the item goes to the Review inbox (FR5, FR6). */
    val confidence: Float = 0f,
    /** More than one different amount was found, so which one is the payment is a guess. */
    val ambiguousAmount: Boolean = false,
    val isCashWithdrawal: Boolean = false,
    /** Looks like a move between the user's own accounts (wallet top-up, card bill), not spending (FR20). */
    val isTransferLike: Boolean = false,
)

/**
 * Reads amount, direction and merchant out of a bank SMS or wallet notification (FR3).
 * Pure text in, structured result out; the text itself is never stored (NFR2).
 */
object MessageParser {
    const val CONFIDENT = 0.8f

    private val otp = Regex("""\b(otp|one[- ]?time (password|pin|code)|verification code|do not share|never share)\b""", RegexOption.IGNORE_CASE)
    private val promo = Regex(
        """\b(win|offer|discount|promo|apply now|click|subscribe|limited time|lucky|congratulations|free|%\s*off)\b|https?://|www\.""",
        RegexOption.IGNORE_CASE,
    )
    private val debitWords = Regex(
        """\b(debited|debit|spent|paid|payment|purchase|purchased|withdrawn|withdrawal|sent|transferred to|charged|deducted)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val creditWords = Regex(
        """\b(credited|credit|received|refund|refunded|deposited|reversal|reversed)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val amountPattern = Regex(
        """(?:rs\.?|pkr|rupees)\s*[:.]?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)|([0-9][0-9,]*(?:\.[0-9]{1,2})?)\s*(?:rs\b\.?|pkr\b)|\b(?:amount|amt)\s*(?:of)?\s*[:\-]?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE,
    )
    private val cashWithdrawal = Regex("""\b(atm|cash withdrawal|cash withdrawn|cash advance)\b""", RegexOption.IGNORE_CASE)
    private val transferLike = Regex(
        """top[- ]?up|topped up|loaded (to|into)|own account|credit card (bill|payment)|card payment received""",
        RegexOption.IGNORE_CASE,
    )
    private val merchantPattern = Regex(
        """\b(?:at|to|from|@)\s+([A-Za-z0-9][A-Za-z0-9 &'*._#\-]{1,40}?)(?=\s+(?:on|for|via|using|with|dated|ref|txn|trx|id|bal|balance|avl|available|successful|successfully|has|have|was|is|completed|approved|declined|from|at|in|into)\b|[.,;:\n]|$)""",
        RegexOption.IGNORE_CASE,
    )
    private val notMerchant = Regex("""^(your|you|account|a/c|ac|acct|card|wallet|bank|ending|xxxx|\d+)\b""", RegexOption.IGNORE_CASE)

    fun parse(text: String): ParsedMessage {
        val body = text.trim()
        if (body.isEmpty()) return ParsedMessage(MessageKind.UNREADABLE)

        val hasDebit = debitWords.containsMatchIn(body)
        val hasCredit = creditWords.containsMatchIn(body)
        if (otp.containsMatchIn(body)) return ParsedMessage(MessageKind.OTP)
        if (promo.containsMatchIn(body) && !hasDebit && !hasCredit) return ParsedMessage(MessageKind.PROMOTIONAL)

        val direction = when {
            hasDebit && !hasCredit -> Direction.DEBIT
            hasCredit && !hasDebit -> Direction.CREDIT
            hasDebit && hasCredit ->
                if (debitWords.find(body)!!.range.first < creditWords.find(body)!!.range.first) Direction.DEBIT else Direction.CREDIT
            else -> null
        }
        val merchant = findMerchant(body)

        val amounts = findAmounts(body)
        // No amount in a recognised format: keep whatever else was understood so the manual form can start filled in.
        if (amounts.isEmpty()) return ParsedMessage(MessageKind.UNREADABLE, amountMinor = looseAmount(body), direction = direction, merchant = merchant)
        val ambiguous = amounts.distinct().size > 1

        var confidence = if (ambiguous) 0.20f else 0.40f
        confidence += if (direction == null) 0f else if (hasDebit && hasCredit) 0.10f else 0.25f
        if (merchant != null) confidence += 0.25f
        if (Regex("""\b(a/c|account|card|wallet)\b""", RegexOption.IGNORE_CASE).containsMatchIn(body)) confidence += 0.10f

        return ParsedMessage(
            kind = MessageKind.TRANSACTION,
            amountMinor = amounts.first(),
            direction = direction,
            merchant = merchant,
            confidence = confidence.coerceAtMost(1f),
            ambiguousAmount = ambiguous,
            isCashWithdrawal = cashWithdrawal.containsMatchIn(body),
            isTransferLike = transferLike.containsMatchIn(body),
        )
    }

    /** Amounts in paisa, skipping balances and limits, which are not the payment. */
    private fun findAmounts(body: String): List<Long> =
        amountPattern.findAll(body).mapNotNull { match ->
            val before = body.substring(maxOf(0, match.range.first - 28), match.range.first).lowercase()
            if (listOf("bal", "available", "avl", "limit").any { before.contains(it) }) return@mapNotNull null
            val digits = (match.groups[1] ?: match.groups[2] ?: match.groups[3])?.value?.replace(",", "") ?: return@mapNotNull null
            val value = digits.toBigDecimalOrNull() ?: return@mapNotNull null
            if (value.signum() <= 0 || value > BigDecimal(1_000_000_000)) return@mapNotNull null
            value.multiply(BigDecimal(100)).setScale(0, java.math.RoundingMode.HALF_UP).toLong()
        }.toList()

    private val looseNumber = Regex("""\b[0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?\b|\b[0-9]+\.[0-9]{2}\b""")

    /** A lone number that looks like money (1,250 or 450.00) in a message with no currency marker; null if unsure. */
    private fun looseAmount(body: String): Long? {
        val values = looseNumber.findAll(body).mapNotNull { it.value.replace(",", "").toBigDecimalOrNull() }
            .filter { it.signum() > 0 && it <= BigDecimal(1_000_000_000) }.distinct().toList()
        return values.singleOrNull()?.multiply(BigDecimal(100))?.setScale(0, java.math.RoundingMode.HALF_UP)?.toLong()
    }

    private fun findMerchant(body: String): String? {
        for (match in merchantPattern.findAll(body)) {
            val candidate = match.groupValues[1].trim().trimEnd('.', '-', ' ')
            if (candidate.length < 2 || notMerchant.containsMatchIn(candidate)) continue
            if (candidate.all { it.isDigit() || it == ' ' }) continue
            return tidy(candidate)
        }
        return null
    }

    /** "IMTIAZ SUPER MARKET" -> "Imtiaz Super Market"; short acronyms (HBL, KFC) and names with * or digits (KEENU*4471) stay as sent. */
    private fun tidy(raw: String): String {
        val collapsed = raw.replace(Regex("\\s+"), " ")
        if (collapsed.any { it == '*' || it == '#' } || collapsed != collapsed.uppercase()) return collapsed
        return collapsed.split(' ').joinToString(" ") { word ->
            if (word.any { it.isDigit() } || word.length <= 3) word else word.lowercase().replaceFirstChar { it.uppercase() }
        }
    }
}
