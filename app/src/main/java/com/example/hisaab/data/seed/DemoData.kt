package com.example.hisaab.data.seed

import com.example.hisaab.data.db.HisaabDatabase
import com.example.hisaab.data.model.BudgetEntity
import com.example.hisaab.data.model.Categories
import com.example.hisaab.data.model.Channel
import com.example.hisaab.data.model.Direction
import com.example.hisaab.data.model.SourceEntity
import com.example.hisaab.data.model.SourceType
import com.example.hisaab.data.model.TransactionEntity
import com.example.hisaab.data.model.TxnStatus
import com.example.hisaab.util.Months
import java.util.Calendar
import java.util.UUID

/**
 * Sample data that reproduces the Figma home screen (Rs 18,420 spent of Rs 25,000, three items
 * needing review worth Rs 2,400). Only inserted into debug builds, and only when the
 * database is empty. Real capture replaces this later.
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
        db.budgetDao().upsert(BudgetEntity(month.key, BudgetEntity.OVERALL, 2_500_000))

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

        fun txn(
            merchant: String,
            rupees: Long,
            category: String?,
            sourceId: String,
            time: Long,
            status: TxnStatus = TxnStatus.CONFIRMED,
            confidence: Float? = 0.97f,
        ) = TransactionEntity(
            txnId = UUID.randomUUID().toString(),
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
            createdAt = time,
            updatedAt = time,
        )

        db.transactionDao().insertAll(
            listOf(
                // Food: 6,200
                txn("Imtiaz", 1250, Categories.FOOD, "hbl", at(0, 15, 20)),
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
                // Shopping: 1,900
                txn("Khaadi", 1900, Categories.SHOPPING, "hbl", at(0, 10, 15)),
                // Mobile: 900
                txn("Jazz", 900, Categories.MOBILE, "nayapay", at(0, 9, 40)),
                // Other: 3,520
                txn("Clinix Pharmacy", 1200, Categories.OTHER, "hbl", at(3, 16, 20)),
                txn("Gift", 1500, Categories.OTHER, "cash", at(8, 19, 0)),
                txn("Stationery", 820, Categories.OTHER, "cash", at(9, 12, 10)),
                // Needs review: 2,400 total, kept out of every total
                txn("Daraz", 1200, null, "hbl", at(1, 22, 30), TxnStatus.UNCLEAR, 0.55f),
                txn("ATM withdrawal", 800, Categories.OTHER, "hbl", at(2, 12, 0), TxnStatus.UNCLEAR, 0.6f),
                txn("Wallet payment", 400, null, "nayapay", at(2, 18, 45), TxnStatus.UNCLEAR, 0.5f),
            )
        )
    }
}
