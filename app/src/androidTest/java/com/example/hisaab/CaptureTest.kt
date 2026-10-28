package com.example.hisaab

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.hisaab.data.capture.CaptureProcessor
import com.example.hisaab.data.capture.CaptureResult
import com.example.hisaab.data.capture.SourceCatalog
import com.example.hisaab.data.categorize.RuleBasedCategorizer
import com.example.hisaab.data.db.HisaabDatabase
import com.example.hisaab.data.model.Direction
import com.example.hisaab.data.model.ReviewReason
import com.example.hisaab.data.model.TxnStatus
import com.example.hisaab.data.repo.TransactionRepository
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
class CaptureTest {
    private lateinit var db: HisaabDatabase
    private lateinit var repository: TransactionRepository
    private var paused = false
    private val now = System.currentTimeMillis()
    private val hbl = SourceCatalog.byId("hbl")!!.toEntity()
    private val nayapay = SourceCatalog.byId("nayapay")!!.toEntity()
    private lateinit var processor: CaptureProcessor

    @Before
    fun setUp() = runBlocking {
        db = HisaabDatabase.createInMemory(ApplicationProvider.getApplicationContext())
        db.sourceDao().upsertAll(listOf(hbl, nayapay))
        repository = TransactionRepository(db)
        processor = CaptureProcessor(db, repository, RuleBasedCategorizer(repository::findRuleCategory), { paused })
    }

    @After
    fun tearDown() = db.close()

    private suspend fun send(source: com.example.hisaab.data.model.SourceEntity, text: String, at: Long = now, seed: String = at.toString()) =
        processor.process(source, text, at, seed)

    @Test
    fun clearMessageBecomesAConfirmedTransactionWithACategory() = runBlocking {
        assertEquals(CaptureResult.SAVED, send(hbl, "PKR 450 spent at Imtiaz Super Market on card ending 4471."))
        val txn = db.transactionDao().getAll().single()
        assertEquals(45_000L, txn.amountMinor)
        assertEquals("Shopping", txn.category)
        assertEquals(TxnStatus.CONFIRMED, txn.status)
    }

    @Test
    fun unknownMerchantWaitsInReviewAndIsNotCounted() = runBlocking {
        assertEquals(CaptureResult.FLAGGED, send(hbl, "Rs.650.00 debited from your account at KEENU*4471."))
        val txn = db.transactionDao().getAll().single()
        assertEquals(TxnStatus.UNCLEAR, txn.status)
        assertEquals(ReviewReason.CATEGORY_UNCLEAR, txn.reviewReason)
        val month = Months.containing(now)
        assertEquals(0L, db.transactionDao().observeSpent(month.start, month.end).first())
        assertEquals(65_000L, db.transactionDao().observeExcluded(month.start, month.end).first().amountMinor)
    }

    @Test
    fun replayingTheSameMessageAddsNothing() = runBlocking {
        send(hbl, "PKR 450 spent at Imtiaz on card.")
        assertEquals(CaptureResult.REPLAY, send(hbl, "PKR 450 spent at Imtiaz on card."))
        assertEquals(1, db.transactionDao().count())
    }

    @Test
    fun sameAmountFromTwoSourcesIsLinkedAndHeldOut() = runBlocking {
        send(hbl, "Rs.5,000.00 debited from your account at NayaPay.", at = now)
        send(nayapay, "Rs 5,000 received from HBL in your wallet", at = now + 11_000)
        val all = db.transactionDao().getAll()
        assertEquals(2, all.size)
        assertEquals(setOf(TxnStatus.POSSIBLE_DUPLICATE), all.map { it.status }.toSet())
        assertEquals(1, all.mapNotNull { it.groupId }.distinct().size)
    }

    @Test
    fun mergingKeepsBothRecordsAndMarksATransfer() = runBlocking {
        send(hbl, "Rs.5,000.00 debited from your account at NayaPay.", at = now)
        send(nayapay, "Rs 5,000 received from HBL in your wallet", at = now + 11_000)
        val group = db.transactionDao().getAll().sortedBy { it.occurredAt }
        val survivor = group.first { it.direction == Direction.DEBIT }
        repository.merge(group, survivor)
        val after = db.transactionDao().getAll().associateBy { it.txnId }
        assertEquals(TxnStatus.CONFIRMED, after[survivor.txnId]!!.status)
        assertEquals(true, after[survivor.txnId]!!.isTransfer)
        assertEquals(TxnStatus.MERGED, after[group.last().txnId]!!.status)
        assertEquals(survivor.txnId, after[group.last().txnId]!!.mergedIntoTxnId)
    }

    @Test
    fun undoRestoresThePreviousState() = runBlocking {
        send(hbl, "Rs.650.00 debited from your account at KEENU*4471.")
        val txn = db.transactionDao().getAll().single()
        val token = repository.confirm(txn.copy(category = "Food"))
        assertEquals(TxnStatus.CONFIRMED, db.transactionDao().get(txn.txnId)!!.status)
        repository.undo(token)
        assertEquals(TxnStatus.UNCLEAR, db.transactionDao().get(txn.txnId)!!.status)
    }

    @Test
    fun catchUpDoesNotSaveAMessageAlreadyCapturedLive() = runBlocking {
        // Live: the receiver saw it. Catch-up then finds the same SMS in the inbox; on some phones the inbox has no
        // network timestamp, so the fingerprint differs and only the replay guard can recognise it (NFR4).
        assertEquals(CaptureResult.SAVED, send(hbl, "PKR 450 spent at Imtiaz on card.", at = now, seed = "sms-sent:1"))
        val catchUpStarted = System.currentTimeMillis() + 1
        assertEquals(
            CaptureResult.REPLAY,
            processor.process(hbl, "PKR 450 spent at Imtiaz on card.", now + 3_000, "sms-recv:2", replayGuardBefore = catchUpStarted),
        )
        assertEquals(1, db.transactionDao().count())
    }

    @Test
    fun catchUpStillSavesAMessageThatWasMissed() = runBlocking {
        val catchUpStarted = System.currentTimeMillis()
        assertEquals(
            CaptureResult.SAVED,
            processor.process(hbl, "PKR 450 spent at Imtiaz on card.", now - 3_600_000, "sms-sent:3", replayGuardBefore = catchUpStarted),
        )
        assertEquals(1, db.transactionDao().count())
    }

    @Test
    fun liveAndInboxSeedsMatchForTheSameSms() {
        // The receiver passes SmsMessage.timestampMillis; the inbox stores the same value as DATE_SENT, sometimes without milliseconds.
        assertEquals(
            com.example.hisaab.data.capture.CaptureEngine.smsSeed(1_761_633_005_123L, 1L),
            com.example.hisaab.data.capture.CaptureEngine.smsSeed(1_761_633_005_000L, 2L),
        )
    }

    @Test
    fun otpAndPromotionsAreNotStored() = runBlocking {
        assertEquals(CaptureResult.IGNORED, send(hbl, "Your OTP is 482913. Do not share it."))
        assertEquals(CaptureResult.IGNORED, send(hbl, "Win big with 20% off. Click http://x.example", seed = "b"))
        assertEquals(0, db.transactionDao().count())
    }

    @Test
    fun pausedCaptureReadsNothing() = runBlocking {
        paused = true
        assertEquals(CaptureResult.SKIPPED, send(hbl, "PKR 450 spent at Imtiaz on card."))
        assertEquals(0, db.transactionDao().count())
    }

    @Test
    fun savedRuleCategorisesLaterMerchantsWithTheSameName() = runBlocking {
        repository.saveRule("KEENU*4471", "Food")
        send(hbl, "Rs.300.00 debited from your account at KEENU*9912.")
        assertEquals("Food", db.transactionDao().getAll().single().category)
    }

    @Test
    fun editsAreRecordedInHistory() = runBlocking {
        send(hbl, "PKR 450 spent at Imtiaz on card.")
        val txn = db.transactionDao().getAll().single()
        repository.setCategory(txn, "Bills")
        val history = db.auditLogDao().observeForTransaction(txn.txnId).first()
        assertEquals("category", history.single().field)
        assertEquals("Shopping", history.single().oldValue)
        assertNull(history.firstOrNull { it.field == "amount" })
    }
}
