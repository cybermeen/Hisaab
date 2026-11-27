package com.example.hisaab.data.capture

import com.example.hisaab.data.model.Direction
import java.math.BigDecimal

enum class MessageKind {
    TRANSACTION, OTP, PROMOTIONAL, UNREADABLE,

    /** Understood, but no money moved: a reminder, a due bill, a declined payment. Ignored like a promotion. */
    NOT_A_PAYMENT,
}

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
    /** A category suggested by the LLM reader; null from the on-phone parser. One of [com.example.hisaab.data.model.Categories.all]. */
    val category: String? = null,
    /** The bank or wallet that sent the message, as named by the LLM reader. Used to name senders found automatically. */
    val institution: String? = null,
)

/**
 * Reads amount, direction and merchant out of the banks and wallets this project supports:
 * Faysal Bank, Meezan Bank and Dubai Islamic (SMS), Easypaisa and NayaPay (wallet notifications).
 *
 * Each source has its own parser keyed to that institution's real message format, because the formats
 * differ too much for one pattern to read them reliably. [parse] routes by source id; if a message from a
 * known source does not fit its format (a new wording, say), it falls back to [parseGeneric] so a best
 * effort is still made. Pure text in, structured result out; the text itself is never stored (NFR2).
 *
 * When a Groq key is set, [com.example.hisaab.data.capture.llm.GroqParser] reads messages first and this parser
 * is the offline fallback (no network, Groq error or rate limit).
 */
object MessageParser {
    const val CONFIDENT = 0.8f

    // ---- shared detectors --------------------------------------------------

    private val otp = Regex("""\b(otp|one[- ]?time (password|pin|code)|verification code|do not share|never share)\b""", RegexOption.IGNORE_CASE)
    private val promo = Regex(
        """\b(win|offer|discount|promo|apply now|click|subscribe|limited time|lucky|congratulations|%\s*off)\b|https?://|www\.""",
        RegexOption.IGNORE_CASE,
    )
    private val debitWords = Regex("""\b(debited|debit|spent|paid|payment|purchase|purchased|withdrawn|withdrawal|sent|transferred to|charged|deducted|used for|mobile load|mobile top[- ]?up|load of)\b""", RegexOption.IGNORE_CASE)
    private val creditWords = Regex("""\b(credited|credit|received|refund|refunded|deposited|reversal|reversed|topped up|added to your|top[- ]?up to your)\b""", RegexOption.IGNORE_CASE)

    /** The transaction amount: the first "PKR 12,000.00" / "Rs. 10.0" / "Rs.10" in the message. */
    private val currencyAmount = Regex("""(?:PKR|Rs)[.:]?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""", RegexOption.IGNORE_CASE)

    /** Dubai Islamic labels some amounts "Amt: 1.00" with no currency. */
    private val labelledAmount = Regex("""\bAmt:?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""", RegexOption.IGNORE_CASE)

    /** Bank or wallet names that trail a counterparty ("ALI RAZA SADA PAY" -> "ALI RAZA"). */
    private val bankTail = Regex(
        """\s+(FAYSAL BANK( LIMITED)?|MEEZAN BANK( LIMITED)?|DUBAI ISLAMIC( BANK)?( PAKISTAN)?( LIMITED)?|HABIB BANK( LIMITED)?|UNITED BANK( LIMITED)?|ALLIED BANK( LIMITED)?|BANK ALFALAH( LIMITED)?|MCB( BANK)?( LIMITED)?|STANDARD CHARTERED( BANK)?( PAKISTAN)?|ASKARI BANK( LIMITED)?|SONERI BANK( LIMITED)?|JS BANK( LIMITED)?|BANK AL HABIB( LIMITED)?|SILKBANK( LIMITED)?|SUMMIT BANK( LIMITED)?|SADA ?PAY|NAYA ?PAY|EASY ?PAISA|JAZZ ?CASH|U ?MICROFINANCE( BANK)?( LIMITED)?|TELENOR( MICROFINANCE)?( BANK)?|MOBILINK( MICROFINANCE)?( BANK)?|FINCA( MICROFINANCE)?( BANK)?|TMFB|ASBL|MBL|DIBPL|FBL)$""",
        RegexOption.IGNORE_CASE,
    )

    // ---- screening -----------------------------------------------------------

    /** An OTP or "do not share" message. Never sent anywhere and never stored. */
    fun isOtp(text: String): Boolean = otp.containsMatchIn(text)

    /**
     * Whether a message is worth reading at all: it names an amount and says money moved. Messages from senders
     * that are not built in, and anything sent to the online reader, must pass this first.
     */
    fun looksLikeMoney(text: String): Boolean {
        val body = text.replace(Regex("\\s+"), " ")
        if (isOtp(body)) return false
        val moved = debitWords.containsMatchIn(body) || creditWords.containsMatchIn(body)
        return moved && (currencyAmount.containsMatchIn(body) || labelledAmount.containsMatchIn(body) || looseNumber.containsMatchIn(body))
    }

    /** Wording that means money moved between the user's own accounts: a wallet top-up, a credit card bill payment. */
    fun isOwnTransferWording(text: String): Boolean = transferLike.containsMatchIn(text.replace(Regex("\\s+"), " "))

    /** Whether a message names an amount at all ("Rs 1,100", "Amt: 500", "1,250.00"). OTPs never count. */
    fun mentionsAmount(text: String): Boolean {
        val body = text.replace(Regex("\\s+"), " ")
        return !isOtp(body) && (currencyAmount.containsMatchIn(body) || labelledAmount.containsMatchIn(body) || looseNumber.containsMatchIn(body))
    }

    // ---- entry point -------------------------------------------------------

    fun parse(text: String, sourceId: String? = null): ParsedMessage {
        val raw = text.trim()
        if (raw.isEmpty()) return ParsedMessage(MessageKind.UNREADABLE)
        // Newlines and runs of spaces vary between phones; one space everywhere makes the formats readable.
        val body = raw.replace(Regex("\\s+"), " ")

        // A bank or wallet OTP must never be read as a transaction, whatever the source.
        if (otp.containsMatchIn(body)) return ParsedMessage(MessageKind.OTP)

        val specific = when (sourceId) {
            "faysal" -> parseFaysal(body)
            "meezan" -> parseMeezan(body)
            "dib" -> parseDubaiIslamic(body)
            "easypaisa" -> parseEasypaisa(body)
            "nayapay" -> parseNayapay(body)
            else -> null
        }
        // The per-source parsers know the merchant and direction; cash withdrawals and own-account moves are
        // recognised from the wording whatever the layout.
        if (specific != null) return specific.copy(
            isCashWithdrawal = cashWithdrawal.containsMatchIn(body),
            isTransferLike = transferLike.containsMatchIn(body),
        )

        if (sourceId != null) parseFlexible(body)?.let {
            return it.copy(isCashWithdrawal = cashWithdrawal.containsMatchIn(body), isTransferLike = transferLike.containsMatchIn(body))
        }
        return parseGeneric(body)
    }

    // ---- per-source parsers ------------------------------------------------

    /** Faysal (FBL), sender 8757. Debit-card purchases carry a real merchant; transfers carry a person's name. */
    private fun parseFaysal(body: String): ParsedMessage? {
        val amount = firstAmount(body) ?: return null
        Regex("""Debit Card purchase at (.+?) from\b""", RegexOption.IGNORE_CASE).find(body)?.let {
            return txn(amount, Direction.DEBIT, clean(it.groupValues[1]))
        }
        Regex("""received from ((?:(?! in your).)+?) A/C\b""", RegexOption.IGNORE_CASE).find(body)?.let {
            // "...NAME <bankcode> A/C" — drop the bank code that sits just before "A/C".
            return txn(amount, Direction.CREDIT, clean(dropLastToken(clean(it.groupValues[1]))))
        }
        Regex("""received from (.+?) in your\b""", RegexOption.IGNORE_CASE).find(body)?.let {
            return txn(amount, Direction.CREDIT, stripBankTail(dropAccountTail(clean(it.groupValues[1]))))
        }
        // Anything else (sent transfers, ATM, bill payments) is read by the flexible parser, which also finds a name.
        return null
    }

    /** Meezan, sender 8079. The SMS gives amount and direction only, never a merchant, so these go to review. */
    private fun parseMeezan(body: String): ParsedMessage? {
        val amount = firstAmount(body) ?: return null
        return when {
            Regex("""has been debited|debited""", RegexOption.IGNORE_CASE).containsMatchIn(body) -> txn(amount, Direction.DEBIT, null)
            Regex("""has been credited|credited""", RegexOption.IGNORE_CASE).containsMatchIn(body) -> txn(amount, Direction.CREDIT, null)
            else -> null
        }
    }

    /** Dubai Islamic (DIBPL), sender 2828. Raast transfers to or from a named person (and their bank). */
    private fun parseDubaiIslamic(body: String): ParsedMessage? {
        val amount = firstAmount(body) ?: return null
        // Labelled layout: "IBFT Received ... Frm Title: NAME Amt: ..." and "Raast Payment Trf ... To Title: NAME Purpose: ...".
        if (Regex("""\bAmt:""", RegexOption.IGNORE_CASE).containsMatchIn(body)) {
            val received = Regex("""\breceived\b""", RegexOption.IGNORE_CASE).containsMatchIn(body)
            val field = if (received) "Frm Title" else "(?:To|Beneficiary) Title"
            val name = Regex("""$field:\s*(.+?)\s+(?:Amt|Date|To A/C|Frm A/C|Purpose|RefNo|For Details)\b""", RegexOption.IGNORE_CASE).find(body)?.groupValues?.get(1)
            return txn(amount, if (received) Direction.CREDIT else Direction.DEBIT, name?.let { stripBankTail(clean(it)) })
        }
        // "PKR: 2,000.00 received in your DIBPL A/C ... From A/C: ***1357 - NAME On 26-MAR-2026 ... via RAAST".
        Regex("""received in your\b.*?From A/C:?\s*\S+\s*-\s*(.+?)\s+On\s+\d""", RegexOption.IGNORE_CASE).find(body)?.let {
            return txn(amount, Direction.CREDIT, stripBankTail(clean(it.groupValues[1])))
        }
        Regex("""sent to\s+(.+?) from your\b""", RegexOption.IGNORE_CASE).find(body)?.let {
            return txn(amount, Direction.DEBIT, stripBankTail(clean(it.groupValues[1])))
        }
        Regex("""received from\s+(.+?) in your\b""", RegexOption.IGNORE_CASE).find(body)?.let {
            return txn(amount, Direction.CREDIT, stripBankTail(clean(it.groupValues[1])))
        }
        return null
    }

    /** Easypaisa wallet notification. "sent to NAME" (debit) or "received ... from NAME" (credit). */
    private fun parseEasypaisa(body: String): ParsedMessage? {
        val amount = firstAmount(body) ?: return null
        Regex("""sent to (.+?) via\b""", RegexOption.IGNORE_CASE).find(body)?.let {
            return txn(amount, Direction.DEBIT, dropAccountTail(clean(it.groupValues[1])))
        }
        if (Regex("""you have received|received Rs""", RegexOption.IGNORE_CASE).containsMatchIn(body)) {
            val name = Regex(""" from (.+?) via\b""", RegexOption.IGNORE_CASE).find(body)?.let { dropAccountTail(clean(it.groupValues[1])) }
            return txn(amount, Direction.CREDIT, name)
        }
        return null
    }

    /** NayaPay wallet notification. The title ("Off it goes", "Cha-Ching!") is noise; the body carries the facts. */
    private fun parseNayapay(body: String): ParsedMessage? {
        val amount = firstAmount(body) ?: return null
        if (Regex("""\bsent to\b""", RegexOption.IGNORE_CASE).containsMatchIn(body)) {
            val n = Regex("""sent to (.+?)(?:\s*\(|\.|$)""", RegexOption.IGNORE_CASE).find(body)?.groupValues?.get(1)
            return txn(amount, Direction.DEBIT, n?.let(::clean))
        }
        if (Regex("""received from\b""", RegexOption.IGNORE_CASE).containsMatchIn(body)) {
            val n = Regex("""received from (.+?)(?:\.|$)""", RegexOption.IGNORE_CASE).find(body)?.groupValues?.get(1)
            return txn(amount, Direction.CREDIT, n?.let(::clean))
        }
        return null
    }

    // ---- helpers -----------------------------------------------------------

    private fun txn(amountMinor: Long, direction: Direction, merchant: String?) = ParsedMessage(
        kind = MessageKind.TRANSACTION,
        amountMinor = amountMinor,
        direction = direction,
        merchant = merchant?.takeIf { it.isNotBlank() },
        // A format-matched parse is trusted; whether it needs review is decided by the merchant/category, not this.
        confidence = 0.95f,
    )

    private fun firstAmount(body: String): Long? =
        (currencyAmount.find(body) ?: labelledAmount.find(body))?.let { toMinor(it.groupValues[1]) }

    private fun toMinor(raw: String): Long? {
        val value = raw.replace(",", "").toBigDecimalOrNull() ?: return null
        if (value.signum() <= 0 || value > BigDecimal(1_000_000_000)) return null
        return value.multiply(BigDecimal(100)).setScale(0, java.math.RoundingMode.HALF_UP).toLong()
    }

    private fun clean(s: String): String =
        s.replace(Regex("\\s+"), " ").trim().trim('*', ',', '.', '-', ' ').replace(Regex("\\s+"), " ").trim()

    private fun dropLastToken(s: String): String {
        val t = s.trim()
        val i = t.lastIndexOf(' ')
        return if (i <= 0) t else t.substring(0, i)
    }

    private fun stripBankTail(name: String): String {
        var out = name
        // Raast alerts append the payer's bank SWIFT code ("THE CITY SCHOOL MEZNPKKA"); drop it first.
        out = out.replace(swiftTail, "")
        // A counterparty may be "NAME <BANK>"; strip one trailing bank/wallet name if present.
        bankTail.find(out)?.let { out = out.substring(0, it.range.first) }
        return out.trim()
    }

    /** A Pakistani bank's SWIFT/BIC code at the end of a name: four letters, "PK", two more (and an optional branch). */
    private val swiftTail = Regex("""\s+[A-Z]{4}PK[A-Z0-9]{2}(?:[A-Z0-9]{3})?$""")

    /** Drops trailing account-reference tokens such as "PK**FAYSPKKA****1357" from a captured name. */
    private fun dropAccountTail(name: String): String {
        val tokens = name.split(' ').toMutableList()
        while (tokens.isNotEmpty() && looksLikeAccountRef(tokens.last())) tokens.removeAt(tokens.lastIndex)
        return tokens.joinToString(" ").trim()
    }

    private fun looksLikeAccountRef(t: String): Boolean =
        t.contains('*') || Regex("""\d{4,}""").containsMatchIn(t) || (t.length >= 6 && t.any { it.isDigit() } && t == t.uppercase())

    // ---- generic fallback (kept for message shapes the specific parsers miss) ----

    private val amountPattern = Regex(
        """(?:rs\.?|pkr|rupees)\s*[:.]?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)|([0-9][0-9,]*(?:\.[0-9]{1,2})?)\s*(?:rs\b\.?|pkr\b)|\b(?:amount|amt)\s*(?:of)?\s*[:\-]?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE,
    )
    private val cashWithdrawal = Regex("""\b(atm|cash withdrawal|cash withdrawn|cash advance)\b""", RegexOption.IGNORE_CASE)
    private val transferLike = Regex("""(?<!mobile )top[- ]?up|topped up|loaded (to|into)|credit card (bill|payment)|card payment received""", RegexOption.IGNORE_CASE)
    private val merchantPattern = Regex(
        """\b(?:at|to|from|@)\s+([A-Za-z0-9][A-Za-z0-9 &'*._#\-]{1,40}?)(?=\s+(?:on|for|via|using|with|dated|ref|txn|trx|id|bal|balance|avl|available|successful|successfully|has|have|was|is|completed|approved|declined|from|at|in|into)\b|[.,;:\n]|$)""",
        RegexOption.IGNORE_CASE,
    )
    /** A masked mobile number ("0300XXXXXXX") names no one; the payment is airtime. */
    private val phoneLike = Regex("""[0-9X*+ -]{7,}""", RegexOption.IGNORE_CASE)
    private val notMerchant = Regex("""^(your|you|account|a/c|ac|acct|card|wallet|bank|ending|xxxx|\d+)\b""", RegexOption.IGNORE_CASE)

    /**
     * Reads a message in a layout no per-source parser knows, using what every bank and wallet message shares:
     * a currency amount, a debit or credit word, and a counterparty after "to", "from" or a labelled title.
     * Used before the generic fallback so new layouts from a known source still give a clean name.
     */
    private fun parseFlexible(body: String): ParsedMessage? {
        val amount = firstAmount(body) ?: return null
        val hasDebit = debitWords.containsMatchIn(body)
        val hasCredit = creditWords.containsMatchIn(body)
        val fromTitle = Regex("""\b(?:Frm|From) Title:""", RegexOption.IGNORE_CASE).containsMatchIn(body)
        val toTitle = Regex("""\b(?:To|Beneficiary) Title:""", RegexOption.IGNORE_CASE).containsMatchIn(body)
        val direction = when {
            fromTitle && !toTitle -> Direction.CREDIT
            toTitle && !fromTitle -> Direction.DEBIT
            hasDebit && !hasCredit -> Direction.DEBIT
            hasCredit && !hasDebit -> Direction.CREDIT
            hasDebit && hasCredit ->
                if (debitWords.find(body)!!.range.first < creditWords.find(body)!!.range.first) Direction.DEBIT else Direction.CREDIT
            else -> return null
        }
        val stop = """(?=\s+(?:from|via|on|using|with|in|at|to|A/C|account|ref|tx|trx|dated|for|successful|successfully|was|is|has|have|completed)\b|\s*\(|[.,;](?=\s|$)|$)"""
        val titleField = if (direction == Direction.CREDIT) "(?:Frm|From)" else "(?:To|Beneficiary)"
        val name = Regex("""$titleField Title:\s*(.+?)\s+(?:Amt|Date|To A/C|Frm A/C|Purpose|RefNo|For Details)\b""", RegexOption.IGNORE_CASE).find(body)?.groupValues?.get(1)
            ?: if (direction == Direction.DEBIT) {
                Regex("""\b(?:sent|transferred|paid|payment|transfer|load|top[- ]?up)\s+(?:of \s*)?(?:(?:PKR|Rs)[.:]?\s*[0-9][0-9,.]*\s+)?to\s+(.+?)$stop""", RegexOption.IGNORE_CASE)
                    .find(body)?.groupValues?.get(1)
                    ?: Regex("""(?:\b(?:at)|@)\s+(?:POS\s+)?(.+?)$stop""", RegexOption.IGNORE_CASE).findAll(body)
                        .map { it.groupValues[1] }.firstOrNull { !it.first().isDigit() && !cashWithdrawal.containsMatchIn(it) }
            } else Regex("""\b(?:received|credited|refunded|refund|reversed|deposited)\b.*?\bfrom\s+(.+?)$stop""", RegexOption.IGNORE_CASE).find(body)?.groupValues?.get(1)
        val merchant = name?.let { stripBankTail(dropAccountTail(clean(it))) }
            ?.takeIf { it.length >= 2 && !notMerchant.containsMatchIn(it) && !phoneLike.matches(it) }
        return txn(amount, direction, merchant).copy(confidence = 0.85f)
    }

    private fun parseGeneric(body: String): ParsedMessage {
        val hasDebit = debitWords.containsMatchIn(body)
        val hasCredit = creditWords.containsMatchIn(body)
        if (promo.containsMatchIn(body) && !hasDebit && !hasCredit) return ParsedMessage(MessageKind.PROMOTIONAL)

        val direction = when {
            hasDebit && !hasCredit -> Direction.DEBIT
            hasCredit && !hasDebit -> Direction.CREDIT
            hasDebit && hasCredit ->
                if (debitWords.find(body)!!.range.first < creditWords.find(body)!!.range.first) Direction.DEBIT else Direction.CREDIT
            else -> null
        }
        val merchant = findMerchant(body)?.let { stripBankTail(it) }?.takeIf { it.isNotBlank() }
        val amounts = findAmounts(body)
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

    private val looseNumber = Regex("""\b[0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?\b|\b[0-9]+\.[0-9]{2}\b""")

    /** A lone number that looks like money (1,250 or 450.00) in a message with no currency marker; null if unsure. */
    private fun looseAmount(body: String): Long? {
        val values = looseNumber.findAll(body).mapNotNull { it.value.replace(",", "").toBigDecimalOrNull() }
            .filter { it.signum() > 0 && it <= BigDecimal(1_000_000_000) }.distinct().toList()
        return values.singleOrNull()?.multiply(BigDecimal(100))?.setScale(0, java.math.RoundingMode.HALF_UP)?.toLong()
    }

    private fun findAmounts(body: String): List<Long> =
        amountPattern.findAll(body).mapNotNull { match ->
            val before = body.substring(maxOf(0, match.range.first - 28), match.range.first).lowercase()
            if (listOf("bal", "available", "avl", "limit").any { before.contains(it) }) return@mapNotNull null
            val digits = (match.groups[1] ?: match.groups[2] ?: match.groups[3])?.value?.replace(",", "") ?: return@mapNotNull null
            toMinor(digits)
        }.toList()

    private fun findMerchant(body: String): String? {
        for (match in merchantPattern.findAll(body)) {
            val candidate = match.groupValues[1].trim().trimEnd('.', '-', ' ')
            if (candidate.length < 2 || notMerchant.containsMatchIn(candidate)) continue
            if (candidate.all { it.isDigit() || it == ' ' }) continue
            return tidy(candidate)
        }
        return null
    }

    private fun tidy(raw: String): String {
        val collapsed = raw.replace(Regex("\\s+"), " ")
        if (collapsed.any { it == '*' || it == '#' } || collapsed != collapsed.uppercase()) return collapsed
        return collapsed.split(' ').joinToString(" ") { word ->
            if (word.any { it.isDigit() } || word.length <= 3) word else word.lowercase().replaceFirstChar { it.uppercase() }
        }
    }
}
