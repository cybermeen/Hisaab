package com.example.hisaab

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.hisaab.data.db.HisaabDatabase
import com.example.hisaab.data.model.Channel
import com.example.hisaab.data.model.Direction
import com.example.hisaab.data.model.TransactionEntity
import com.example.hisaab.data.model.TxnStatus
import com.example.hisaab.data.seed.DemoData
import com.example.hisaab.util.Months
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseTest {
    private lateinit var db: HisaabDatabase
    private val now = System.currentTimeMillis()
    private val month = Months.containing(now)

    @Before
    fun setUp() {
        db = HisaabDatabase.createInMemory(ApplicationProvider.getApplicationContext())
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun demoDataMatchesFigmaHomeScreen() = runBlocking {
        DemoData.seedIfEmpty(db, now)
        val dao = db.transactionDao()

        assertEquals(1_842_000L, dao.observeSpent(month.start, month.end).first())

        val excluded = dao.observeExcluded(month.start, month.end).first()
        assertEquals(3, excluded.count)
        assertEquals(240_000L, excluded.amountMinor)

        val totals = dao.observeCategoryTotals(month.start, month.end).first().associate { it.category to it.totalMinor }
        // The Figma lists Imtiaz under Food; a supermarket is Shopping everywhere in the app, so the demo does too.
        assertEquals(495_000L, totals["Food"])
        assertEquals(427_000L, totals["Shopping"])
        assertEquals(370_000L, totals["Bills"])
        assertEquals(120_000L, totals["Healthcare"])
        assertEquals(120_000L, totals["Subscriptions"])
        assertNull(totals["Other"])
    }

    @Test
    fun seedingTwiceDoesNotDuplicate() = runBlocking {
        DemoData.seedIfEmpty(db, now)
        val first = db.transactionDao().count()
        DemoData.seedIfEmpty(db, now)
        assertEquals(first, db.transactionDao().count())
    }

    @Test
    fun replayedMessageIsIgnored() = runBlocking {
        fun txn(id: String) = TransactionEntity(
            txnId = id, amountMinor = 45_000, direction = Direction.DEBIT, occurredAt = now,
            merchant = "Chai", category = "Food", sourceId = "hbl", channel = Channel.SMS,
            status = TxnStatus.CONFIRMED, dedupeKey = "hbl|450|$now", createdAt = now, updatedAt = now,
        )
        val dao = db.transactionDao()
        assert(dao.insert(txn("a")) != -1L)
        assertEquals(-1L, dao.insert(txn("b")))
        assertEquals(1, dao.count())
    }

    @Test
    fun incomeIsNotDeductedAndTransfersExcluded() = runBlocking {
        fun txn(id: String, minor: Long, dir: Direction, transfer: Boolean = false) = TransactionEntity(
            txnId = id, amountMinor = minor, direction = dir, occurredAt = month.start + 1000,
            merchant = "M", category = "Food", sourceId = "cash", channel = Channel.MANUAL,
            status = TxnStatus.CONFIRMED, isTransfer = transfer, createdAt = now, updatedAt = now,
        )
        val dao = db.transactionDao()
        dao.insert(txn("spend", 100_000, Direction.DEBIT))
        dao.insert(txn("refund", 30_000, Direction.CREDIT))
        dao.insert(txn("topup", 500_000, Direction.DEBIT, transfer = true))
        assertEquals(100_000L, dao.observeSpent(month.start, month.end).first())
    }
}
