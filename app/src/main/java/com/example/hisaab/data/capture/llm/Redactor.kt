package com.example.hisaab.data.capture.llm

/**
 * Hides what identifies the user before a message leaves the phone: account, card and phone numbers, CNICs, IBANs,
 * reference ids, balances and limits, emails, links and the name in a greeting. Messages that carry a code or a
 * password are not sent at all ([holdsSecret]). The transaction amount, the counterparty's name and the wording stay,
 * because those are what the reader needs.
 */
object Redactor {
    /** "PK36SCBL0000001123456702", also written in groups with spaces or dashes. */
    private val iban = Regex("""\bPK\d{2}[ -]?[A-Z]{4}(?:[0-9A-Z*]{10,}|(?:[ -]?[0-9*Xx]){10,20})""", RegexOption.IGNORE_CASE)
    private val cnic = Regex("""(?<!\d)\d{5}[ -]?\d{7}[ -]?\d(?!\d)""")

    /** "03001234567", "0300-1234567", "0300 123 4567", "+92 300 1234567". */
    private val phone = Regex("""(?<![\w*])(?:\+ ?92|0092|0)[ -]?3\d{2}(?:[ -]?[\dXx*]){7}(?![\dXx*])""")
    private val email = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(?:\.[A-Za-z0-9-]+)+""")
    private val link = Regex("""(?:https?://|www\.)\S+""", RegexOption.IGNORE_CASE)

    /** "Dear ALI RAZA," and "Dear Mr. Ali your ..." (but not "Dear Customer"). */
    private val greeting = Regex(
        """\b((?i:dear|hello))[ ,]+(?!(?i:customer|valued|client|sir|madam|account|card|user|member)\b)(?:(?:Mr|Mrs|Ms|Miss|Dr)\.? ?)?""" +
            """[A-Z][A-Za-z'.]*(?: [A-Z][A-Za-z'.]*){0,3}?(?=[,!:\n]| (?i:your|you|ur|we|an?|the)\b)""",
    )

    /** "Avl Bal PKR 90,000.00", "Available balance: Rs. 1,250", "Credit limit is PKR 200,000", "Outstanding Rs 4,000". */
    private val balance = Regex(
        """(?<!insufficient )\b(?:(?:avl|avail|available)\.?\s*(?:credit|funds|amount)|""" +
            """(?:(?:avl|avail|available|current|remaining|total|new|closing|ledger|book|account|a/c|acct|credit|card|spending|usable|wallet|your)\.?\s*){0,4}""" +
            """(?:balance|bal|limit|outstanding|o/s))\b\.?(?:\s*(?:is|of|now|amount|amt|:|-|=))*\s*(?:PKR|Rs)?\.?\s*:?\s*-?\s*[0-9][0-9,]*(?:\.[0-9]{1,2})?""",
        RegexOption.IGNORE_CASE,
    )

    /** A card number written in groups, possibly part-masked: "4111 1111 1111 1111", "4111-11**-****-1111". */
    private val cardNumber = Regex("""(?<!\d)\d{4}(?:[ -]?[\d*Xx]{4}){2,3}(?:[ -]?\d{1,4})?(?!\d)""")

    /** Anything that mixes digits with masking ("*1234", "*-1817", "XXXX 1234", "PK**FAYS****1357", "0189-1***7027"). */
    private val masked = Regex("""[A-Za-z0-9]*[*Xx]{2,}[A-Za-z0-9*Xx]*\d[A-Za-z0-9*]*|(?:[*Xx]{2,}[ -]*)+\d{2,}|\*+[ -]?\d{2,}""")

    /** "A/C 1234", "account ending 4471", "card no. 1234", "account 0123 4567". */
    private val accountRef = Regex(
        """\b(a/c|acct|account|card|wallet)(\s+(?:no\.?|number|ending(?:\s+(?:in|with))?|#))?\s*[:#]?\s*\d{3,}(?:[ -]\d{3,})*\b""",
        RegexOption.IGNORE_CASE,
    )

    /** "ending 4471" with some other word in front of it. */
    private val ending = Regex("""\b(ending(?:\s+(?:in|with))?)\s*[:#]?\s*\d{2,}\b""", RegexOption.IGNORE_CASE)

    /** "Trx ID: 000000", "TID:863071", "Ref No 1234567", "Tx ID DUIB0000000000000000". */
    private val referenceId = Regex(
        """\b(trx|txn|tx|tid|ref|rrn|stan|transaction)\b\.?\s*(?:id|no\.?|#|number)?\s*:?\s*(?=[A-Z0-9-]*\d)[A-Z0-9-]{4,}\b""",
        RegexOption.IGNORE_CASE,
    )

    /** Numbers written in groups ("021 111 225 111"): nine digits or more is never an amount or a date. */
    private val groupedNumber = Regex("""(?<!(?:PKR|Rs)[.:]?\s{0,2})(?<![\d,.])\d{3,}(?:[ -]\d{3,})+(?!\d|[,.]\d)""", RegexOption.IGNORE_CASE)

    /** A long bare number with no currency in front: an account, card or reference number, never an amount. */
    private val longNumber = Regex("""(?<!(?:PKR|Rs)[.:]?\s{0,2})(?<![\d,.])\d{7,}(?!\d|[,.]\d)""", RegexOption.IGNORE_CASE)

    /** A code or password and its value, however the bank or service words it. */
    private val secret = Regex(
        """\b(?:otp|pin|tpin|mpin|cvv|passcode|password|code)\b[^.\n]{0,30}?(?<![\d,])\d{3,8}(?![\d,])""" +
            """|(?<![\d,])\d{4,8}\s+is\s+(?:your|the)\b[^.\n]{0,30}?\b(?:otp|pin|passcode|password|code)\b""" +
            """|\buse\s+\d{4,8}\s+(?:to|for|as)\b""" +
            """|\b(?:password|passcode)\s*(?:is|:|-|=)\s*\S+""",
        RegexOption.IGNORE_CASE,
    )

    fun holdsSecret(text: String): Boolean = secret.containsMatchIn(text)

    fun redact(text: String): String {
        var out = text
        out = link.replace(out, "[LINK]")
        out = email.replace(out, "[EMAIL]")
        out = iban.replace(out, "[ACCOUNT]")
        out = cnic.replace(out, "[ID]")
        out = phone.replace(out, "[PHONE]")
        out = greeting.replace(out) { "${it.groupValues[1]} [NAME]" }
        out = balance.replace(out, "[BALANCE]")
        out = referenceId.replace(out) { "${it.groupValues[1]} [REF]" }
        out = cardNumber.replace(out, "[ACCOUNT]")
        out = accountRef.replace(out) { "${it.groupValues[1]}${it.groupValues[2]} [ACCOUNT]" }
        out = masked.replace(out, "[ACCOUNT]")
        out = ending.replace(out) { "${it.groupValues[1]} [ACCOUNT]" }
        out = groupedNumber.replace(out) { if (it.value.count(Char::isDigit) >= 9) "[NUMBER]" else it.value }
        out = longNumber.replace(out, "[NUMBER]")
        return out.replace(Regex("[ \\t]+"), " ").trim()
    }
}
