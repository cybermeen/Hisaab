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
    CATEGORY_UNCLEAR("Category unclear", "Choose a category for this merchant."),
    AMOUNT_UNCLEAR("Amount unclear", "Check the amount before adding it."),
    MERCHANT_MISSING("Merchant missing", "Check the merchant and select a category."),
    CASH_WITHDRAWAL("Cash withdrawal", "Confirm whether this is an expense or cash transfer."),
    POSSIBLE_DUPLICATE("Possible duplicate", "The same amount appeared from two sources."),
}

enum class SourceType { BANK, WALLET, CASH }

enum class CaptureOutcome { PARSED, FLAGGED, IGNORED, UNREADABLE }

object Categories {
    const val FOOD = "Food"
    const val TRANSPORT = "Transport"
    const val BILLS = "Bills"
    const val SHOPPING = "Shopping"
    const val MOBILE = "Mobile"
    const val OTHER = "Other"

    val all = listOf(FOOD, TRANSPORT, BILLS, SHOPPING, MOBILE, OTHER)
}
