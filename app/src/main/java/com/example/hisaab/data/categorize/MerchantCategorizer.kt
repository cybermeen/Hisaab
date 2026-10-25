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
 * Works fully offline. In order of trust:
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

        findUserRule(key)?.let { return Categorization(it, CategorySource.USER_RULE) }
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

internal object MerchantDictionary {
    private val brands: List<Pair<String, List<String>>> = listOf(
        Categories.TRANSPORT to listOf(
            "indrive", "in drive", "careem", "uber", "bykea", "yango", "pso", "attock petroleum", "total parco",
            "caltex", "shell", "m tag", "pia", "airblue", "serene air", "daewoo", "faisal movers", "metro bus",
        ),
        Categories.FOOD to listOf(
            "xanders", "imtiaz", "kababjees", "kfc", "mcdonalds", "foodpanda", "hot n spicy", "savour",
            "naheed", "al fatah", "carrefour", "hardees", "dominos", "pizza hut", "subway", "cheezious",
            "burger lab", "student biryani", "gloria jeans", "starbucks", "butlers", "broadway pizza",
            "ranchers", "bundu khan", "cafe aylanto", "hunter", "chaaye khana",
        ),
        Categories.BILLS to listOf(
            "k electric", "kelectric", "lesco", "iesco", "fesco", "mepco", "sngpl", "ssgc", "wapda", "ptcl",
            "stormfiber", "nayatel", "water board",
        ),
        Categories.SHOPPING to listOf(
            "khaadi", "daraz", "sapphire", "gul ahmed", "alkaram", "junaid jamshed", "outfitters", "breakout",
            "bata", "servis", "nishat", "limelight", "zellbury", "chase value", "amazon", "aliexpress", "shein",
        ),
        Categories.BILLS to listOf("jazz", "zong", "telenor", "ufone", "easyload", "scom", "onic"),
        Categories.SUBSCRIPTIONS to listOf(
            "netflix", "spotify", "claude", "anthropic", "openai", "chatgpt", "youtube premium", "apple music",
            "icloud", "google one", "disney", "amazon prime", "prime video", "adobe", "canva", "notion", "github",
            "microsoft 365", "dropbox", "linkedin premium", "tapmad",
        ),
        Categories.ENTERTAINMENT to listOf(
            "cinepax", "nueplex", "atrium cinemas", "steam", "playstation", "xbox", "epic games", "nintendo",
            "bookme", "ticketwala",
        ),
        Categories.HEALTHCARE to listOf(
            "aga khan", "shaukat khanum", "indus hospital", "liaquat national", "chughtai", "dvago", "medicina",
            "sehat", "marham", "oladoc", "excel labs",
        ),
    )

    private val keywords: List<Pair<String, List<String>>> = listOf(
        Categories.FOOD to listOf(
            "restaurant", "cafe", "bakery", "pizza", "burger", "biryani", "bbq", "grill", "kitchen", "tikka",
            "dhaba", "chai", "juice", "sweets", "mithai", "bistro", "eatery", "food", "supermarket", "grocery",
        ),
        Categories.TRANSPORT to listOf("petrol", "fuel", "parking", "toll", "taxi", "rickshaw"),
        Categories.BILLS to listOf("electricity", "sui gas", "broadband", "utility"),
        Categories.SHOPPING to listOf("boutique", "fashion", "garments", "shoes", "footwear", "mall"),
        Categories.BILLS to listOf("mobile load", "recharge"),
        Categories.SUBSCRIPTIONS to listOf("subscription", "membership"),
        Categories.ENTERTAINMENT to listOf("cinema", "movie", "concert", "gaming", "sports", "stadium", "arcade", "bowling"),
        Categories.HEALTHCARE to listOf("pharmacy", "chemist", "medical", "hospital", "clinic", "dental", "doctor", "diagnostic"),
        Categories.OTHER to listOf("school", "academy", "tuition"),
    )

    fun lookupBrand(normalizedMerchant: String): String? = lookup(brands, normalizedMerchant)

    fun lookupKeyword(normalizedMerchant: String): String? = lookup(keywords, normalizedMerchant)

    private fun lookup(table: List<Pair<String, List<String>>>, key: String): String? {
        val padded = " $key "
        val tokens = key.split(' ')
        for ((category, phrases) in table) {
            for (phrase in phrases) {
                if (padded.contains(" $phrase ")) return category
                // "imtiazs" or "careemride" still match, but only for longer names so that
                // short ones like "uber" cannot match inside an unrelated word.
                if (' ' !in phrase && phrase.length >= 5 && tokens.any { it.startsWith(phrase) }) return category
            }
        }
        return null
    }
}
