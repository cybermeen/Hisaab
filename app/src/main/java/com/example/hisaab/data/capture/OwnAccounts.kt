package com.example.hisaab.data.capture

/**
 * The user's own name, as their bank writes it, so money moved between their own accounts ("IBFT ... to ALI RAZA,
 * NAYAPAY") is not counted as spending or income. Also keeps that name from leaving the phone: it is replaced with
 * [PLACEHOLDER] before a message is sent to the online reader.
 */
object OwnAccounts {
    /** Shown as the other side of a move between the user's own accounts. */
    const val LABEL = "Own account"

    /** What the user's name becomes in a message sent to the online reader. */
    const val PLACEHOLDER = "[YOU]"

    /** "Ali Raza, A. Raza" -> ["Ali Raza", "A. Raza"]. Names with fewer than 3 letters are ignored: they would match too much. */
    fun parse(raw: String): List<String> =
        raw.split(',', ';', '\n').map { it.trim().replace(Regex("\\s+"), " ") }.filter { name -> name.count { it.isLetter() } >= 3 }.distinct()

    private fun words(s: String) = s.lowercase().split(Regex("[^\\p{L}0-9]+")).filter { it.isNotEmpty() }

    /** Whether [name] is one of the user's names: every word of a saved name appears, in order, in it. */
    fun isOwner(name: String?, owners: List<String>): Boolean {
        if (name.isNullOrBlank()) return false
        val words = words(name)
        return owners.any { owner ->
            val own = words(owner)
            own.isNotEmpty() && words.size >= own.size && words.windowed(own.size).any { it == own }
        }
    }

    /** Replaces the user's names in [text] with [PLACEHOLDER] ("ALI RAZA" and "Ali  Raza" alike). */
    fun mask(text: String, owners: List<String>): String = owners.fold(text) { acc, owner ->
        val own = words(owner).map { Regex.escape(it) }
        if (own.isEmpty()) acc
        else Regex("(?<![\\p{L}0-9])" + own.joinToString("[\\s.*]+") + "(?![\\p{L}0-9])", setOf(RegexOption.IGNORE_CASE)).replace(acc, PLACEHOLDER)
    }

    /**
     * A transfer to or from the user's own name is a move between their own accounts. A cash withdrawal is not, even
     * when the bank puts the account holder's name on it.
     */
    fun apply(parsed: ParsedMessage, owners: List<String>): ParsedMessage =
        if (parsed.kind == MessageKind.TRANSACTION && !parsed.isCashWithdrawal && isOwner(parsed.merchant, owners))
            parsed.copy(merchant = LABEL, isTransferLike = true)
        else parsed
}
