package com.example.hisaab

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.hisaab.data.capture.CaptureProcessor
import com.example.hisaab.data.capture.CaptureResult
import com.example.hisaab.data.capture.MessageKind
import com.example.hisaab.data.capture.ParsedMessage
import com.example.hisaab.data.capture.SmartParser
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

/** The capture pipeline end to end, using the real message formats of the supported banks and wallets. */
@RunWith(AndroidJUnit4::class)
class CaptureTest {
    private lateinit var db: HisaabDatabase
    private lateinit var repository: TransactionRepository
    private var paused = false
    private val now = System.currentTimeMillis()
    private val faysal = SourceCatalog.byId("faysal")!!.toEntity()
    private val nayapay = SourceCatalog.byId("nayapay")!!.toEntity()
    private lateinit var processor: CaptureProcessor

    @Before
    fun setUp() = runBlocking {
        db = HisaabDatabase.createInMemory(ApplicationProvider.getApplicationContext())
        db.sourceDao().upsertAll(listOf(faysal, nayapay))
        repository = TransactionRepository(db)
        processor = CaptureProcessor(db, repository, RuleBasedCategorizer(repository::findRuleCategory), { paused })
    }

    @After
    fun tearDown() = db.close()

    private suspend fun send(source: com.example.hisaab.data.model.SourceEntity, text: String, at: Long = now, seed: String = at.toString()) =
        processor.process(source, text, at, seed)

    private fun purchase(amount: String, merchant: String) =
        "PKR $amount Debit Card purchase at $merchant from FBL A/C 1234 on 10/OCT/2026 at 02:16:03 PM"

    @Test
    fun clearMessageBecomesAConfirmedTransactionWithACategory() = runBlocking {
        assertEquals(CaptureResult.SAVED, send(faysal, purchase("450.00", "Imtiaz Super Market")))
        val txn = db.transactionDao().getAll().single()
        assertEquals(45_000L, txn.amountMinor)
        assertEquals("Shopping", txn.category)
        assertEquals(TxnStatus.CONFIRMED, txn.status)
    }

    @Test
    fun unknownMerchantWaitsInReviewAndIsNotCounted() = runBlocking {
        assertEquals(CaptureResult.FLAGGED, send(faysal, purchase("650.00", "Zxq Store")))
        val txn = db.transactionDao().getAll().single()
        assertEquals(TxnStatus.UNCLEAR, txn.status)
        assertEquals(ReviewReason.CATEGORY_UNCLEAR, txn.reviewReason)
        val month = Months.containing(now)
        assertEquals(0L, db.transactionDao().observeSpent(month.start, month.end).first())
        assertEquals(65_000L, db.transactionDao().observeExcluded(month.start, month.end).first().amountMinor)
    }

    @Test
    fun replayingTheSameMessageAddsNothing() = runBlocking {
        send(faysal, purchase("450.00", "Imtiaz Super Market"))
        assertEquals(CaptureResult.REPLAY, send(faysal, purchase("450.00", "Imtiaz Super Market")))
        assertEquals(1, db.transactionDao().count())
    }

    @Test
    fun sameAmountFromTwoSourcesIsLinkedAndHeldOut() = runBlocking {
        send(faysal, purchase("5,000.00", "Zxq Store"), at = now)
        send(nayapay, "Cha-Ching! Rs. 5,000 received from Sara Malik. Just the kind of notification we like.", at = now + 11_000)
        val all = db.transactionDao().getAll()
        assertEquals(2, all.size)
        assertEquals(setOf(TxnStatus.POSSIBLE_DUPLICATE), all.map { it.status }.toSet())
        assertEquals(1, all.mapNotNull { it.groupId }.distinct().size)
    }

    @Test
    fun mergingKeepsBothRecordsAndMarksATransfer() = runBlocking {
        send(faysal, purchase("5,000.00", "Zxq Store"), at = now)
        send(nayapay, "Cha-Ching! Rs. 5,000 received from Sara Malik. Just the kind of notification we like.", at = now + 11_000)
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
        send(faysal, purchase("650.00", "Zxq Store"))
        val txn = db.transactionDao().getAll().single()
        val token = repository.confirm(txn.copy(category = "Food"))
        assertEquals(TxnStatus.CONFIRMED, db.transactionDao().get(txn.txnId)!!.status)
        repository.undo(token)
        assertEquals(TxnStatus.UNCLEAR, db.transactionDao().get(txn.txnId)!!.status)
    }

    @Test
    fun otpAndPromotionsAreNotStored() = runBlocking {
        assertEquals(CaptureResult.IGNORED, send(faysal, "Your OTP for Faysal Digital is 482913. Do not share it."))
        assertEquals(CaptureResult.IGNORED, send(faysal, "Enjoy 20% off at partner stores. Click http://x.example", seed = "b"))
        assertEquals(0, db.transactionDao().count())
    }

    @Test
    fun pausedCaptureReadsNothing() = runBlocking {
        paused = true
        assertEquals(CaptureResult.SKIPPED, send(faysal, purchase("450.00", "Imtiaz Super Market")))
        assertEquals(0, db.transactionDao().count())
    }

    @Test
    fun savedRuleCategorisesLaterMerchantsWithTheSameName() = runBlocking {
        repository.saveRule("KEENU*4471", "Food")
        send(faysal, purchase("300.00", "KEENU*9912"))
        assertEquals("Food", db.transactionDao().getAll().single().category)
    }

    /** A processor whose AI reader answers with [reply] and counts how often it was asked. */
    private fun withAiReader(reply: ParsedMessage, asked: () -> Unit = {}) = CaptureProcessor(
        db, repository, RuleBasedCategorizer(repository::findRuleCategory), { paused },
        smartParser = SmartParser { _, _ -> asked(); reply },
    )

    private fun aiPurchase(merchant: String, category: String, institution: String? = null) = ParsedMessage(
        MessageKind.TRANSACTION, amountMinor = 95_000, direction = Direction.DEBIT, merchant = merchant,
        confidence = 0.95f, category = category, institution = institution,
    )

    @Test
    fun aCategoryOnlyTheAiReaderSuggestedWaitsInReviewFilledIn() = runBlocking {
        val result = withAiReader(aiPurchase("Zxq Store", "Food")).process(faysal, purchase("950.00", "Zxq Store"), now, "a")
        assertEquals(CaptureResult.FLAGGED, result)
        val txn = db.transactionDao().getAll().single()
        assertEquals(ReviewReason.CATEGORY_GUESSED, txn.reviewReason)
        assertEquals("Food", txn.category)
    }

    @Test
    fun aKnownShopIsCountedWithTheAiReaderOn() = runBlocking {
        val result = withAiReader(aiPurchase("Imtiaz Super Market", "Shopping")).process(faysal, purchase("950.00", "Imtiaz Super Market"), now, "a")
        assertEquals(CaptureResult.SAVED, result)
    }

    @Test
    fun anOlderMessageNeverReachesTheAiReader() = runBlocking {
        var asked = 0
        withAiReader(aiPurchase("Zxq Store", "Food")) { asked++ }
            .process(faysal, purchase("950.00", "Zxq Store"), now, "a", onPhoneOnly = true)
        assertEquals(0, asked)
        assertEquals(ReviewReason.CATEGORY_UNCLEAR, db.transactionDao().getAll().single().reviewReason)
    }

    @Test
    fun aSwitchedOffSourceIsNotRead() = runBlocking {
        db.sourceDao().setEnabled(faysal.id, false)
        var asked = 0
        val off = db.sourceDao().get(faysal.id)!!
        val result = withAiReader(aiPurchase("Zxq Store", "Food")) { asked++ }.process(off, purchase("950.00", "Zxq Store"), now, "a")
        assertEquals(CaptureResult.SKIPPED, result)
        assertEquals(0, asked)
        assertEquals(0, db.transactionDao().count())
    }

    @Test
    fun aNamedSenderIsNeverRenamedButANumberIs() = runBlocking {
        val hbl = SourceCatalog.autoSmsSource("HBL")
        val number = SourceCatalog.autoSmsSource("8757")
        db.sourceDao().upsertAll(listOf(hbl, number))
        withAiReader(aiPurchase("Ali", "Other", institution = "NayaPay")).process(hbl, purchase("950.00", "Ali"), now, "a")
        withAiReader(aiPurchase("Ali", "Other", institution = "UBL")).process(number, purchase("960.00", "Ali"), now, "b")
        assertEquals("HBL", db.sourceDao().get(hbl.id)!!.displayName)
        assertEquals("UBL", db.sourceDao().get(number.id)!!.displayName)
    }

    @Test
    fun editsAreRecordedInHistory() = runBlocking {
        send(faysal, purchase("450.00", "Imtiaz Super Market"))
        val txn = db.transactionDao().getAll().single()
        repository.setCategory(txn, "Bills")
        val history = db.auditLogDao().observeForTransaction(txn.txnId).first()
        assertEquals("category", history.single().field)
        assertEquals("Shopping", history.single().oldValue)
        assertNull(history.firstOrNull { it.field == "amount" })
    }
}
