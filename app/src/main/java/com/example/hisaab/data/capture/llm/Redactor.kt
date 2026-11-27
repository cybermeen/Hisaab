package com.example.hisaab.data.capture.llm

/**
 * Hides what identifies the user before a message leaves the phone: account and card numbers, phone numbers,
 * CNICs, IBANs, reference ids and balances. The transaction amount, the counterparty's name and the wording
 * stay, because those are what the reader needs.
 */
object Redactor {
    private val iban = Regex("""\bPK\d{2}[A-Z]{4}[0-9A-Z*Xx]{10,}\b""", RegexOption.IGNORE_CASE)
    private val cnic = Regex("""\b\d{5}-\d{7}-\d\b""")
    private val phone = Regex("""(?<![\w*])(?:\+92|0092|0)3\d{2}[\s-]?[\dXx*]{7}\b""")

    /** "Avl Bal PKR 90,000.00", "Available balance: Rs. 1,250", "Bal Rs 500". */
    private val balance = Regex(
        """\b(?:avl\.?|available|current|remaining|total|new)?\s*(?:bal|balance)\b\.?\s*(?:is|:|-)?\s*(?:PKR|Rs)?\.?:?\s*[0-9][0-9,]*(?:\.[0-9]{1,2})?""",
        RegexOption.IGNORE_CASE,
    )

    /** Anything that mixes digits with masking ("*1234", "*-1817", "XXXX1234", "PK**FAYS****1357", "0189-1***7027"). */
    private val masked = Regex("""[A-Za-z0-9]*[*Xx]{2,}[A-Za-z0-9*Xx]*\d[A-Za-z0-9*]*|\*+-?\d{2,}""")

    /** "A/C 1234", "account ending 4471", "card no. 1234". */
    private val accountRef = Regex(
        """\b(a/c|acct|account|card|wallet)(\s+(?:no\.?|number|ending(?:\s+(?:in|with))?|#))?\s*:?\s*\d{3,}\b""",
        RegexOption.IGNORE_CASE,
    )

    /** "Trx ID: 000000", "TID:863071", "Ref No 1234567", "Tx ID DUIB0000000000000000". */
    private val referenceId = Regex(
        """\b(trx|txn|tx|tid|ref|rrn|stan|transaction)\b\.?\s*(?:id|no\.?|#|number)?\s*:?\s*(?=[A-Z0-9-]*\d)[A-Z0-9-]{4,}\b""",
        RegexOption.IGNORE_CASE,
    )

    /** A long bare number with no currency in front: an account, card or reference number, never an amount. */
    private val longNumber = Regex("""(?<!(?:PKR|Rs)[.:]?\s{0,2})(?<![\d,.])\d{7,}(?![\d,.])""", RegexOption.IGNORE_CASE)

    fun redact(text: String): String {
        var out = text
        out = iban.replace(out, "[ACCOUNT]")
        out = cnic.replace(out, "[ID]")
        out = phone.replace(out, "[PHONE]")
        out = balance.replace(out, "[BALANCE]")
        out = referenceId.replace(out) { "${it.groupValues[1]} [REF]" }
        out = accountRef.replace(out) { "${it.groupValues[1]}${it.groupValues[2]} [ACCOUNT]" }
        out = masked.replace(out, "[ACCOUNT]")
        out = longNumber.replace(out, "[NUMBER]")
        return out.replace(Regex("[ \\t]+"), " ").trim()
    }
}
