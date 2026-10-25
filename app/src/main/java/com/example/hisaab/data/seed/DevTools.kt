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
     * notification the debug receiver posts reaches it through the real notification listener; a test bank with [senderId] (for example a friend's phone number) receives real SMS from it.
     */
    suspend fun addTestSources(app: HisaabApplication, senderId: String? = null) {
        val sources = listOfNotNull(
            SourceEntity(TEST_WALLET_ID, "Test wallet", SourceType.WALLET, app.packageName),
            senderId?.takeIf { it.isNotBlank() }?.let { SourceEntity(TEST_BANK_ID, "Test bank", SourceType.BANK, it.trim()) },
        )
        app.database.sourceDao().upsertAll(sources)
    }

    /** Pushes sample messages through the real parser and processor, including a duplicate pair and an unreadable one. */
    suspend fun simulateMessages(app: HisaabApplication, now: Long = System.currentTimeMillis()) {
        val sources = listOf("hbl", "nayapay", "sadapay").mapNotNull { SourceCatalog.byId(it)?.toEntity() }
        app.database.sourceDao().upsertAll(sources)
        val hbl = sources[0]
        val nayapay = sources[1]
        val run = now / 1000

        suspend fun send(source: com.example.hisaab.data.model.SourceEntity, text: String, secondsAgo: Int) =
            app.captureEngine.processFor(source, text, now - secondsAgo * 1000L, seed = "sim-$run-$secondsAgo-${text.hashCode()}")

        send(hbl, "PKR 1,250.00 spent at IMTIAZ SUPER MARKET on card ending 4471. Avl balance PKR 90,000.", 3600)
        send(hbl, "Rs.650.00 has been debited from your account ending 4471 at KEENU*4471.", 3000)
        send(hbl, "Rs 800 withdrawn at ATM Gulshan from your account.", 2600)
        send(nayapay, "You paid Rs. 320 to Bykea", 2400)
        send(nayapay, "Rs 400 debited from your wallet", 2000)
        send(hbl, "Rs.5,000.00 debited from your account ending 4471 at NayaPay.", 1500)
        send(nayapay, "Rs 5,000 received from HBL in your wallet", 1489)
        send(hbl, "Your OTP is 482913. Do not share it with anyone.", 1200)
        send(hbl, "Win big! 20% off at partner stores. Click http://offer.example", 900)
        send(hbl, "Your e-statement for this month is ready.", 600)
    }
}
