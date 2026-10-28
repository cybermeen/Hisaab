package com.example.hisaab.data.seed

import com.example.hisaab.HisaabApplication
import com.example.hisaab.data.capture.SourceCatalog
import com.example.hisaab.data.model.SourceEntity
import com.example.hisaab.data.model.SourceType

/** Debug-build helpers for trying the capture pipeline without waiting for real bank messages. */
object DevTools {
    const val TEST_WALLET_ID = "test-wallet"
    const val TEST_BANK_ID = "test-bank"

    /**
     * Adds sources the real listeners can be tested with. The test wallet is this app's own package, so a
     * notification the debug receiver posts reaches it through the real notification listener; a test bank with
     * [senderId] (for example a friend's phone number) receives real SMS from it.
     */
    suspend fun addTestSources(app: HisaabApplication, senderId: String? = null) {
        val sources = listOfNotNull(
            SourceEntity(TEST_WALLET_ID, "Test wallet", SourceType.WALLET, app.packageName),
            senderId?.takeIf { it.isNotBlank() }?.let { SourceEntity(TEST_BANK_ID, "Test bank", SourceType.BANK, it.trim()) },
        )
        app.database.sourceDao().upsertAll(sources)
    }

    /**
     * Pushes real-format sample messages through the live parser and processor: two debit-card purchases that
     * categorise and confirm themselves, several person-to-person transfers that wait in review, a clash pair,
     * and an OTP and a promotion that are both ignored.
     */
    suspend fun simulateMessages(app: HisaabApplication, now: Long = System.currentTimeMillis()) {
        val sources = listOf("faysal", "meezan", "dib", "easypaisa", "nayapay").mapNotNull { SourceCatalog.byId(it)?.toEntity() }
        app.database.sourceDao().upsertAll(sources)
        val (faysal, meezan, dib, easypaisa, nayapay) = sources
        val run = now / 1000

        suspend fun send(source: SourceEntity, text: String, secondsAgo: Int) =
            app.captureEngine.processFor(source, text, now - secondsAgo * 1000L, seed = "sim-$run-$secondsAgo-${text.hashCode()}")

        // Debit-card purchases: a real merchant, so these categorise and confirm on their own.
        send(faysal, "PKR 310.00 Debit Card purchase at Snacks Yard, Kar from FBL A/C 1234 on 10/OCT/2026 at 02:16:03 PM", 3600)
        send(faysal, "PKR 5608.00 Debit Card purchase at Anthropic  Claud* from FBL A/C *1234 on 05/AUG/2026 at 06:36:52 PM", 3400)
        // Transfers to or from a person: no merchant to categorise, so they wait in review.
        send(faysal, "PKR 12,000.00 received from IMRAN QURESHI KH* MBL A/C*1234 via IBFT in FBL A/C *1234 on 08/SEP/2026 at 05:22 PM", 3200)
        send(meezan, "PKR 1,035.00 has been debited at 12:35 on 15-Oct-2026 TID:863071, If you have not done this transaction, please inform us at 021111331331", 3000)
        send(dib, "PKR 5,500.00 sent to  ALI RAZA SADA PAY from your DIBPL A/C *1234 On 07-Oct-2026 23:35 via Raast Tx ID  DUIB0000000000000000", 2800)
        send(easypaisa, "easypaisa Dear Sara Malik , An amount of Rs. 10.0 has been successfully sent to ZAINAB MALIK via Raast Payment from your Easypaisa account *******1357 on 2026-10-28 at 16:41:09. Trx ID: 000000", 2600)
        send(nayapay, "Cha-Ching! Rs. 12 received from Usman Tariq Sheikh. Just the kind of notification we like.", 2400)
        // A clash: the same amount from two sources seconds apart, held out of totals until the user decides.
        send(easypaisa, "easypaisa Dear Sara Malik , An amount of Rs. 3,000 has been successfully sent to ALI RAZA via Raast Payment from your Easypaisa account *******1357 on 2026-10-28 at 16:50:00. Trx ID: 000000", 1500)
        send(nayapay, "Cha-Ching! Rs. 3,000 received from Sara Malik. Just the kind of notification we like.", 1489)
        // Never stored.
        send(faysal, "Your OTP for Faysal Digital is 482913. Do not share it with anyone.", 1200)
        send(faysal, "Enjoy 20% off at partner stores this weekend. Click http://offer.example", 900)
    }
}
