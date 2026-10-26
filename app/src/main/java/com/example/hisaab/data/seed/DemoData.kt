package com.example.hisaab.data.seed

import com.example.hisaab.data.db.HisaabDatabase
import com.example.hisaab.data.model.BudgetEntity
import com.example.hisaab.data.model.Categories
import com.example.hisaab.data.model.Channel
import com.example.hisaab.data.model.Direction
import com.example.hisaab.data.model.ReviewReason
import com.example.hisaab.data.model.SourceEntity
import com.example.hisaab.data.model.SourceType
import com.example.hisaab.data.model.TransactionEntity
import com.example.hisaab.data.model.TxnStatus
import com.example.hisaab.util.Months
import java.util.Calendar
import java.util.UUID

/**
 * Sample data that reproduces the Figma home screen (Rs 18,420 spent of Rs 25,000, three items
 * needing review worth Rs 2,400) plus two earlier months for Insights. Debug builds load it from
 * Settings, and only when the database is empty.
 */
object DemoData {
    suspend fun seedIfEmpty(db: HisaabDatabase, now: Long = System.currentTimeMillis()) {
        if (db.transactionDao().count() > 0) return

        db.sourceDao().upsertAll(
            listOf(
                SourceEntity("hbl", "HBL", SourceType.BANK, "HBL"),
                SourceEntity("nayapay", "NayaPay", SourceType.WALLET, "com.nayapay.app"),
                SourceEntity("sadapay", "SadaPay", SourceType.WALLET, "com.sadapay.app"),
                SourceEntity("cash", "Cash", SourceType.CASH, null),
            )
        )

        val month = Months.containing(now)
        db.budgetDao().upsertAll(
            listOf(
                BudgetEntity(month.key, BudgetEntity.OVERALL, 2_500_000),
                BudgetEntity(month.key, Categories.FOOD, 800_000),
                BudgetEntity(month.key, Categories.TRANSPORT, 400_000),
                BudgetEntity(month.key, Categories.BILLS, 500_000),
                BudgetEntity(month.key, Categories.SHOPPING, 300_000),
            )
        )

        fun at(daysAgo: Int, hour: Int, minute: Int): Long {
            val c = Calendar.getInstance().apply {
                timeInMillis = now
                add(Calendar.DAY_OF_MONTH, -daysAgo)
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            // A time later today has not happened yet, so use the same time yesterday.
            if (c.timeInMillis > now) c.add(Calendar.DAY_OF_MONTH, -1)
            // Early in the month there are fewer days to go back; keep everything inside the month,
            // and never in the future.
            return minOf(maxOf(c.timeInMillis, month.start + hour * 3_600_000L + minute * 60_000L), now - 60_000L)
        }

        fun inMonthsAgo(monthsAgo: Int, day: Int, hour: Int = 14): Long = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, -monthsAgo)
            set(Calendar.DAY_OF_MONTH, day.coerceAtMost(getActualMaximum(Calendar.DAY_OF_MONTH)))
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        fun txn(
            merchant: String,
            rupees: Long,
            category: String?,
            sourceId: String,
            time: Long,
            status: TxnStatus = TxnStatus.CONFIRMED,
            confidence: Float? = 0.97f,
            reason: ReviewReason? = null,
        ) = TransactionEntity(
            txnId = "txn_" + UUID.randomUUID().toString().substring(0, 6),
            amountMinor = rupees * 100,
            direction = Direction.DEBIT,
            occurredAt = time,
            merchant = merchant,
            category = category,
            sourceId = sourceId,
            channel = when (sourceId) {
                "cash" -> Channel.MANUAL
                "hbl" -> Channel.SMS
                else -> Channel.NOTIFICATION
            },
            status = status,
            confidence = if (sourceId == "cash") null else confidence,
            reviewReason = reason,
            createdAt = time,
            updatedAt = time,
        )

        db.transactionDao().insertAll(
            listOf(
                // Food: 4,950
                txn("Imtiaz", 1250, Categories.SHOPPING, "hbl", at(0, 15, 20)),
                txn("Cafe Aylanto", 650, Categories.FOOD, "hbl", at(1, 20, 5)),
                txn("Kababjees", 1800, Categories.FOOD, "sadapay", at(3, 21, 10)),
                txn("Savour Foods", 1500, Categories.FOOD, "hbl", at(5, 13, 45)),
                txn("Chai", 450, Categories.FOOD, "cash", at(2, 17, 30)),
                txn("Hot n Spicy", 550, Categories.FOOD, "nayapay", at(7, 14, 0)),
                // Transport: 3,100
                txn("Bykea", 320, Categories.TRANSPORT, "nayapay", at(0, 13, 10)),
                txn("Careem", 780, Categories.TRANSPORT, "sadapay", at(2, 9, 15)),
                txn("Petrol", 1500, Categories.TRANSPORT, "cash", at(4, 18, 0)),
                txn("Uber", 500, Categories.TRANSPORT, "hbl", at(6, 8, 40)),
                // Bills: 2,800
                txn("K-Electric", 2800, Categories.BILLS, "hbl", at(0, 11, 35)),
                // Shopping: 4,270 (Imtiaz is a supermarket, so Shopping)
                txn("Khaadi", 1900, Categories.SHOPPING, "hbl", at(0, 10, 15)),
                // Mobile: 900
                txn("Jazz", 900, Categories.BILLS, "nayapay", at(0, 9, 40)),
                // Healthcare, subscriptions and cash withdrawals
                txn("Clinix Pharmacy", 1200, Categories.HEALTHCARE, "hbl", at(3, 16, 20)),
                txn("Netflix", 1200, Categories.SUBSCRIPTIONS, "hbl", at(8, 9, 0)),
                txn("Stationery", 1120, Categories.SHOPPING, "cash", at(9, 12, 10)),
                // Needs review: 2,400 total, kept out of every total
                txn("Hamza Traders", 1200, null, "hbl", at(1, 22, 30), TxnStatus.UNCLEAR, 0.55f, ReviewReason.CATEGORY_UNCLEAR),
                txn("ATM withdrawal", 800, Categories.OTHER, "hbl", at(2, 12, 0), TxnStatus.UNCLEAR, 0.6f, ReviewReason.CASH_WITHDRAWAL),
                txn("Wallet payment", 400, null, "nayapay", at(2, 18, 45), TxnStatus.UNCLEAR, 0.5f, ReviewReason.MERCHANT_MISSING),
                // Last month, for Insights comparisons: Food 2,930 in the first 18 days
                txn("Imtiaz", 1500, Categories.SHOPPING, "hbl", inMonthsAgo(1, 2)),
                txn("Savour Foods", 1180, Categories.FOOD, "hbl", inMonthsAgo(1, 6)),
                txn("Kababjees", 900, Categories.FOOD, "sadapay", inMonthsAgo(1, 10)),
                txn("Cafe Aylanto", 850, Categories.FOOD, "hbl", inMonthsAgo(1, 15)),
                txn("Careem", 800, Categories.TRANSPORT, "sadapay", inMonthsAgo(1, 3)),
                txn("Uber", 700, Categories.TRANSPORT, "hbl", inMonthsAgo(1, 11)),
                txn("Petrol", 1500, Categories.TRANSPORT, "cash", inMonthsAgo(1, 20)),
                txn("K-Electric", 2600, Categories.BILLS, "hbl", inMonthsAgo(1, 5)),
                txn("Netflix", 1200, Categories.SUBSCRIPTIONS, "hbl", inMonthsAgo(1, 8, 9)),
                // Two months ago
                txn("Netflix", 1200, Categories.SUBSCRIPTIONS, "hbl", inMonthsAgo(2, 8, 9)),
                txn("Imtiaz", 2100, Categories.SHOPPING, "hbl", inMonthsAgo(2, 9)),
                txn("K-Electric", 2400, Categories.BILLS, "hbl", inMonthsAgo(2, 5)),
            )
        )
    }
}
