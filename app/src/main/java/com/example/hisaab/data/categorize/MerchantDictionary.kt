package com.example.hisaab.data.categorize

import com.example.hisaab.data.model.Categories

/** A well-known place: the official name shown to the user, and every spelling it is matched by (already normalised). */
internal class Brand(val official: String, val category: String, val aliases: List<String>)

/** Where in a list of spoken words a known place was found. */
internal class BrandHit(val brand: Brand, val start: Int, val length: Int)

internal object MerchantDictionary {
    /**
     * Well-known places in Pakistan, written as "Official name|other way it is said or written|...".
     * The official name is what Category rules shows and what a spoken or typed alias becomes.
     * Supermarkets and grocery stores are Shopping; restaurants, cafes and delivery apps are Food.
     * There is deliberately nothing under Other: it is for everything that is not a known place.
     */
    private val table: List<Pair<String, List<String>>> = listOf(
        Categories.FOOD to listOf(
            "Kababjees|kebabjees", "KFC|kentucky fried chicken", "McDonald's|mcdonalds|mc donalds|macdonalds", "Hardee's|hardees",
            "Burger King", "Domino's|dominos|dominoes|domino's pizza", "Pizza Hut", "Subway", "Cheezious", "Pizza Max", "Broadway Pizza",
            "Roadster", "Ranchers", "Burger Lab", "Student Biryani", "Hot n Spicy|hot and spicy", "Savour Foods|savour|savor foods",
            "Xander's|xanders|xander", "Bundu Khan", "Butt Karahi", "Café Aylanto|cafe aylanto|aylanto", "Gloria Jean's Coffees|gloria jeans|gloria jean",
            "Starbucks", "Espresso", "Second Cup", "Dunkin' Donuts|dunkin|dunkin donuts|dunkin donut|dunkin donuts", "Nando's|nandos",
            "Kolachi", "Lal Qila", "Monal", "foodpanda|food panda", "Cheetay", "Tehzeeb Bakers|tehzeeb", "Butlers Chocolate Café|butlers",
            "Chaaye Khana", "Tea Post",
        ),
        Categories.SHOPPING to listOf(
            "Imtiaz Super Market|imtiaz|imtiaz supermarket", "Carrefour", "Naheed Super Market|naheed|naheed supermarket", "Al-Fatah|al fatah|alfatah",
            "Metro Cash & Carry|metro cash and carry|metro cash n carry", "Hyperstar", "Chase Value Centre|chase value|chase up", "Springs",
            "Jalal Sons", "Euro Store", "Makro", "Khaadi", "Sapphire", "Gul Ahmed", "Alkaram Studio|alkaram", "Junaid Jamshed",
            "Sana Safinaz", "Maria B.|maria b", "Bonanza Satrangi|bonanza", "Nishat Linen|nishat", "Outfitters", "Breakout", "Bata", "Servis",
            "Stylo", "Borjan", "Zellbury", "Limelight", "Beechtree", "Edenrobe", "Uniworth", "Daraz", "Telemart", "Homeshopping|home shopping",
            "Shophive", "OLX", "Amazon", "AliExpress|ali express", "Shein", "Temu", "Dolmen Mall|dolmen", "Packages Mall",
            "Emporium Mall|emporium", "Lucky One Mall|lucky one", "Centaurus Mall|centaurus", "Ocean Mall", "Liberty Books",
        ),
        Categories.TRANSPORT to listOf(
            "inDrive|indrive|in drive", "Careem|karim", "Uber", "Bykea", "Yango", "Swvl", "PSO|pakistan state oil", "Shell", "Total Parco|parco",
            "Attock Petroleum|attock", "Caltex", "Hascol", "M-Tag|m tag|mtag", "Motorway|motorway toll", "Daewoo Express|daewoo", "Faisal Movers",
            "Skyways", "Pakistan Railways|railways", "PIA|pakistan international airlines", "Airblue", "SereneAir|serene air", "Airsial",
        ),
        Categories.BILLS to listOf(
            "K-Electric|k electric|kelectric", "LESCO", "IESCO", "FESCO", "GEPCO", "MEPCO", "PESCO", "HESCO", "QESCO", "SEPCO", "TESCO",
            "SNGPL", "SSGC", "WASA", "KWSB", "PTCL", "StormFiber|storm fiber", "Nayatel", "Wateen", "Cybernet", "Jazz", "Zong", "Telenor",
            "Ufone", "Wi-Tribe|witribe|wi tribe", "Qubee", "Supernet",
        ),
        Categories.HEALTHCARE to listOf(
            "Aga Khan University Hospital|aga khan|agha khan|akuh|aku hospital", "Shaukat Khanum", "Indus Hospital",
            "Liaquat National Hospital|liaquat national", "Chughtai Lab|chughtai|chughtai labs", "Excel Labs|excel lab", "DVAGO", "Medicina",
            "Marham", "Oladoc", "Shifa International|shifa", "Ziauddin Hospital|ziauddin", "Clinix Pharmacy|clinix", "D. Watson|d watson|dwatson",
            "Essa Lab|essa labs", "Evercare Hospital|evercare",
        ),
        Categories.SUBSCRIPTIONS to listOf(
            "Netflix", "Spotify", "Claude", "Anthropic", "OpenAI|open ai", "ChatGPT|chat gpt", "YouTube Premium|youtube premium", "Apple Music",
            "iCloud", "Google One", "Disney+|disney plus|disney", "Amazon Prime|prime video", "Adobe", "Canva", "Notion", "GitHub",
            "Microsoft 365|office 365", "Dropbox", "Tapmad", "Zee5", "Apple TV", "PlayStation Plus|ps plus", "Xbox Game Pass|game pass",
            "Duolingo", "Coursera", "Udemy", "Zoom", "Slack",
        ),
        Categories.ENTERTAINMENT to listOf(
            "Cinepax", "Nueplex", "Atrium Cinemas|atrium", "Cinestar", "Dreamworld Resort|dreamworld", "Sozo Water Park|sozo", "Joyland",
            "Steam", "PlayStation|playstation store|ps store", "Xbox", "Epic Games", "Nintendo", "BookMe|book me",
        ),
    )

    private val brands: List<Brand> = table.flatMap { (category, entries) ->
        entries.map { entry ->
            val names = entry.split('|')
            Brand(names.first(), category, names.map(RuleBasedCategorizer::normalize).filter { it.isNotEmpty() }.distinct())
        }
    }

    /** Every (alias, place) pair, longest alias first, so "amazon prime" is found before "amazon". */
    private val aliasIndex: List<Pair<String, Brand>> = brands
        .flatMap { b -> b.aliases.map { it to b } }
        .sortedWith(compareByDescending<Pair<String, Brand>> { it.first.count { c -> c == ' ' } }.thenByDescending { it.first.length })

    /** Generic words that point at a category when no known place is named. Spoken everyday words are included. */
    private val keywords: List<Pair<String, List<String>>> = listOf(
        Categories.FOOD to listOf(
            "restaurant", "cafe", "bakery", "pizza", "burger", "biryani", "bbq", "grill", "kitchen", "tikka",
            "dhaba", "chai", "juice", "sweets", "mithai", "bistro", "eatery", "food", "lunch", "dinner", "breakfast",
            "snacks", "tea", "coffee", "meal", "karahi", "nihari", "haleem", "paratha", "roll",
        ),
        Categories.SHOPPING to listOf(
            "supermarket", "grocery", "groceries", "boutique", "fashion", "garments", "shoes", "footwear", "mall",
            "clothes", "shirt", "shirts", "shopping", "kapray", "stationery", "electronics", "furniture", "gift",
        ),
        Categories.TRANSPORT to listOf("petrol", "fuel", "parking", "toll", "taxi", "rickshaw", "ride", "fare", "bus", "cng", "diesel"),
        Categories.BILLS to listOf(
            "electricity", "sui gas", "broadband", "utility", "bill", "bills", "rent", "internet", "wifi", "water bill",
            "mobile load", "recharge", "maintenance",
        ),
        Categories.SUBSCRIPTIONS to listOf("subscription", "membership"),
        Categories.ENTERTAINMENT to listOf("cinema", "movie", "concert", "gaming", "sports", "stadium", "arcade", "bowling", "game", "games"),
        Categories.HEALTHCARE to listOf(
            "pharmacy", "chemist", "medical", "hospital", "clinic", "dental", "doctor", "diagnostic", "medicine", "medicines", "lab test",
        ),
        Categories.OTHER to listOf("school", "academy", "tuition", "donation", "zakat", "sadqa", "charity", "courier"),
    )

    fun lookupBrand(normalizedMerchant: String): String? = brandFor(normalizedMerchant)?.category

    fun lookupKeyword(normalizedMerchant: String): String? = lookup(keywords, normalizedMerchant)

    /** The key of a place's official name ("imtiaz" -> "imtiaz super market"), so a rule made on one spelling covers the others. */
    fun officialKey(normalizedMerchant: String): String? = brandFor(normalizedMerchant)?.let { RuleBasedCategorizer.normalize(it.official) }

    /** The built-in list shown in Category rules: category to official place names. Categories with none are left out. */
    fun builtIn(): List<Pair<String, List<String>>> =
        brands.groupBy { it.category }.map { (category, list) -> category to list.map { it.official }.sortedBy { it.lowercase() } }

    /** The first known place in [words] (already lower case, no punctuation), preferring the longest name. */
    fun findBrand(words: List<String>): BrandHit? {
        for ((alias, brand) in aliasIndex) {
            val parts = alias.split(' ')
            val at = (0..words.size - parts.size).firstOrNull { start ->
                parts.indices.all { k -> words[start + k] == parts[k] || (parts.size == 1 && parts[0].length >= 5 && words[start + k].startsWith(parts[0])) }
            } ?: continue
            return BrandHit(brand, at, parts.size)
        }
        return null
    }

    /** "k electric" -> "K Electric", "pso" -> "PSO". For names that are not in the list. */
    fun display(phrase: String): String = phrase.split(' ').joinToString(" ") { word ->
        if (word in ACRONYMS) word.uppercase() else word.replaceFirstChar { it.uppercase() }
    }

    /** True when [token] is one of the everyday words that point at a category. */
    fun isKeywordToken(token: String): Boolean = keywords.any { (_, words) -> words.any { w -> token == w || w.split(' ').contains(token) } }

    private val ACRONYMS = setOf("pso", "pia", "kfc", "ptcl", "cng", "olx", "tcs", "nha")

    private fun brandFor(key: String): Brand? {
        val padded = " $key "
        val tokens = key.split(' ')
        for ((alias, brand) in aliasIndex) {
            if (padded.contains(" $alias ")) return brand
            // "imtiazs" or "careemride" still match, but only for longer names so that short ones like "uber" cannot match inside an unrelated word.
            if (' ' !in alias && alias.length >= 5 && tokens.any { it.startsWith(alias) }) return brand
        }
        return null
    }

    private fun lookup(table: List<Pair<String, List<String>>>, key: String): String? {
        val padded = " $key "
        val tokens = key.split(' ')
        for ((category, phrases) in table) for (phrase in phrases) {
            if (padded.contains(" $phrase ")) return category
            if (' ' !in phrase && phrase.length >= 5 && tokens.any { it.startsWith(phrase) }) return category
        }
        return null
    }
}
