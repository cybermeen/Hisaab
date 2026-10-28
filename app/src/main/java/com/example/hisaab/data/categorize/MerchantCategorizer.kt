package com.example.hisaab.data.categorize

import com.example.hisaab.data.model.Categories
import java.util.Locale

enum class CategorySource {
    /** The user told the app (FR12). Most trusted. */
    USER_RULE,

    /** A merchant the app knows by name, e.g. inDrive. */
    KNOWN_MERCHANT,

    /** Only a generic word matched, e.g. "pharmacy". A good guess, not a certainty. */
    KEYWORD,
}

data class Categorization(val category: String, val source: CategorySource)

/**
 * Decides a category from a merchant name alone. Amounts, dates and account numbers are never needed,
 * which is also what would be shared if an optional online helper is added later.
 */
interface MerchantCategorizer {
    /** Returns null when it does not know. The caller then asks the user instead of guessing. */
    suspend fun categorize(merchant: String): Categorization?
}

/**
 * Runs on the phone and needs no network. In order of trust:
 *  1. the user's own rules ("Always categorise KEENU as Food")
 *  2. a built-in list of well-known Pakistani merchants
 *  3. generic keywords such as "pharmacy" or "petrol"
 * Anything else stays uncategorised and goes to the review queue.
 */
class RuleBasedCategorizer(
    /** Looks up the category of a saved user rule for a normalised merchant key. */
    private val findUserRule: suspend (String) -> String?,
) : MerchantCategorizer {

    override suspend fun categorize(merchant: String): Categorization? {
        val key = normalize(merchant)
        if (key.isEmpty()) return null

        // A rule made on one spelling of a known place ("Imtiaz Super Market") also covers the others ("Imtiaz").
        (findUserRule(key) ?: MerchantDictionary.officialKey(key)?.let { findUserRule(it) })?.let { return Categorization(it, CategorySource.USER_RULE) }
        MerchantDictionary.lookupBrand(key)?.let { return Categorization(it, CategorySource.KNOWN_MERCHANT) }
        MerchantDictionary.lookupKeyword(key)?.let { return Categorization(it, CategorySource.KEYWORD) }
        return null
    }

    companion object {
        /** "Xander's" -> "xanders", "K-Electric" -> "k electric". Also used as the key of saved rules. */
        fun normalize(merchant: String): String =
            merchant.lowercase(Locale.ROOT)
                .replace("'", "")
                .replace("’", "")
                .replace(Regex("[^a-z0-9]+"), " ")
                .trim()
    }
}
