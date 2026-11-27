package com.example.hisaab.data.model

enum class Direction { DEBIT, CREDIT }

/** How a transaction got into the app. */
enum class Channel { SMS, NOTIFICATION, VOICE, MANUAL }

/**
 * Lifecycle of a transaction (Phase 2 doc section 4.6, which has no readable text).
 * Only [CONFIRMED] records count towards totals (FR6).
 */
enum class TxnStatus {
    CONFIRMED,
    UNCLEAR,
    POSSIBLE_DUPLICATE,
    MERGED,
    REJECTED,
    DELETED,
}

/** Why a record is waiting in the Review inbox. Shown on the card in words (IR7). */
enum class ReviewReason(val label: String, val hint: String) {
    CATEGORY_UNCLEAR("Category unclear", "Choose a category."),
    /** The category is filled in, but only the AI reader suggested it, so the user checks it first. */
    CATEGORY_GUESSED("Check category", "The AI reader suggested it. Confirm or change it."),
    AMOUNT_UNCLEAR("Amount unclear", "Check the amount."),
    MERCHANT_MISSING("No merchant", "The message did not name one. Choose a category."),
    CASH_WITHDRAWAL("Cash withdrawal", "Moved your own money? Mark it as between own accounts."),
    POSSIBLE_DUPLICATE("Possible duplicate", "Same amount from two sources."),
}

enum class SourceType { BANK, WALLET, CASH }

enum class CaptureOutcome { PARSED, FLAGGED, IGNORED, UNREADABLE }

object Categories {
    const val FOOD = "Food"
    const val TRANSPORT = "Transport"
    const val BILLS = "Bills"
    const val SHOPPING = "Shopping"
    const val HEALTHCARE = "Healthcare"
    const val SUBSCRIPTIONS = "Subscriptions"
    const val ENTERTAINMENT = "Entertainment"
    const val OTHER = "Other"

    /** Shown first everywhere. Mobile top-ups and phone bills are part of Bills. */
    val main = listOf(FOOD, TRANSPORT, BILLS, SHOPPING)

    /** Behind the "More" tile. */
    val more = listOf(HEALTHCARE, SUBSCRIPTIONS, ENTERTAINMENT, OTHER)

    val all = main + more
}
