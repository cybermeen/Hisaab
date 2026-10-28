package com.example.hisaab.data.voice

import com.example.hisaab.data.capture.MessageKind
import com.example.hisaab.data.capture.MessageParser
import com.example.hisaab.data.model.Direction
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every kind of payment each supported source can report, written in the layouts the real samples imply.
 * All names, numbers and merchants are invented. Each case states what must be read: amount, direction,
 * who it was to or from (null when the message never says), and whether it is a cash withdrawal or a top-up.
 */
class PaymentTypesTest {
    private class Case(
        val source: String,
        val text: String,
        val amount: Long,
        val direction: Direction,
        val who: String? = null,
        val cash: Boolean = false,
        val topUp: Boolean = false,
    )

    private val d = Direction.DEBIT
    private val c = Direction.CREDIT

    private val cases = listOf(
        // ---- Faysal Bank (SMS) ----
        Case("faysal", "PKR 4,500.00 Debit Card purchase at DARAZ.PK from A/C *1234 on 08/SEP/2026 at 05:22 PM", 450_000, d, "DARAZ.PK"),
        Case("faysal", "Your FBL Debit Card *1234 was used for PKR 2,000.00 at AMAZON on 08/SEP/2026", 200_000, d, "AMAZON"),
        Case("faysal", "PKR 1,200.00 withdrawn from ATM Clifton using FBL Debit Card *1234 on 08/SEP/2026", 120_000, d, null, cash = true),
        Case("faysal", "PKR 10,000.00 transferred to SARA MALIK MEEZAN BANK A/C *5678 via IBFT on 08/SEP/2026", 1_000_000, d, "SARA MALIK"),
        Case("faysal", "PKR 2,500.00 sent to ALI RAZA MBL A/C *5678 via IBFT from FBL A/C *1234 on 08/SEP/2026", 250_000, d, "ALI RAZA"),
        Case("faysal", "PKR 750.00 received from USMAN TARIQ SHEIKH HBL A/C *5678 in your FBL A/C *1234 on 08/SEP/2026", 75_000, c, "USMAN TARIQ SHEIKH"),
        Case("faysal", "PKR 750.00 received from USMAN TARIQ SHEIKH in your FBL A/C *1234 via Raast on 08/SEP/2026", 75_000, c, "USMAN TARIQ SHEIKH"),
        Case("faysal", "Bill payment of PKR 3,450.00 to K-ELECTRIC from FBL A/C *1234 successful on 08/SEP/2026", 345_000, d, "K-ELECTRIC"),
        Case("faysal", "PKR 500.00 has been debited from your A/C *1234 as annual card fee", 50_000, d),
        Case("faysal", "PKR 50,000.00 has been credited to your A/C *1234 on 25/SEP/2026", 5_000_000, c),
        Case("faysal", "Mobile top-up of PKR 500.00 to 0300XXXXXXX from FBL A/C *1234 successful", 50_000, d),
        Case("faysal", "Credit card payment of PKR 15,000.00 received on your FBL card *9876", 1_500_000, c, topUp = true),

        // ---- Meezan Bank (SMS) ----
        Case("meezan", "Your a/c ending 1234 has been debited by PKR 2,500.00 on 08-Sep-2026", 250_000, d),
        Case("meezan", "Rs 5,000.00 withdrawn at ATM Gulshan from Meezan A/C *1234", 500_000, d, null, cash = true),
        Case("meezan", "Rs. 12,000.00 has been credited to your Meezan A/C *1234 on 25-Sep-2026", 1_200_000, c),
        Case("meezan", "Rs 8,000.00 transferred to ALI RAZA via Raast from your Meezan A/C *1234", 800_000, d, "ALI RAZA"),
        Case("meezan", "Rs 8,000.00 received from SARA MALIK in your Meezan A/C *1234 via Raast", 800_000, c, "SARA MALIK"),
        Case("meezan", "Meezan Debit Card purchase of Rs 1,850.00 at HYPERSTAR on 08-Sep-2026", 185_000, d, "HYPERSTAR"),
        Case("meezan", "Bill payment Rs 2,300.00 to SNGPL successful from A/C *1234", 230_000, d, "SNGPL"),

        // ---- Dubai Islamic Bank (SMS) ----
        Case("dib", "Dear Customer, PKR 3,000.00 has been debited from your DIBPL A/C ***1234 at POS HYPERSTAR on 08-SEP-2026", 300_000, d, "HYPERSTAR"),
        Case("dib", "PKR 2,000.00 withdrawn from ATM Defence from your DIBPL A/C ***1234", 200_000, d, null, cash = true),
        Case("dib", "Dear Customer, PKR 5,000.00 sent to ALI RAZA from your DIBPL A/C ***1234 via RAAST On 08-SEP-2026", 500_000, d, "ALI RAZA"),
        Case("dib", "Dear Customer, PKR 5,000.00 received from SARA MALIK in your DIBPL A/C ***1234 via RAAST", 500_000, c, "SARA MALIK"),
        Case("dib", "DIBPL IBFT Sent\nFrm A/C: ***1234\nAmt: 750.00\nDate: 08-09-26 14:10\nTo Title: USMAN TARIQ SHEIKH\nTo A/C: ***5678", 75_000, d, "USMAN TARIQ SHEIKH"),
        Case("dib", "DIBPL Bill Payment\nAmt: 4,200.00\nDate: 08-09-26 14:10\nBeneficiary Title: PTCL\nRefNo: 0000", 420_000, d, "PTCL"),
        Case("dib", "Dear Customer, PKR 85,000.00 has been credited to your DIBPL A/C ***1234 as Salary", 8_500_000, c),

        // ---- Easypaisa (notification) ----
        Case("easypaisa", "You have paid Rs. 1,200 to K-Electric via Easypaisa on 2026-10-28 at 16:41:09.", 120_000, d, "K-Electric"),
        Case("easypaisa", "Dear Sara Malik, Rs. 3,000 sent to ALI RAZA via Easypaisa. Trx ID: 000000", 300_000, d, "ALI RAZA"),
        Case("easypaisa", "You have received Rs. 2,000 from ALI RAZA via Easypaisa. Trx ID: 000000", 200_000, c, "ALI RAZA"),
        Case("easypaisa", "Bill payment of Rs. 3,000 to SNGPL successful. Trx ID: 000000", 300_000, d, "SNGPL"),
        Case("easypaisa", "Rs. 200 mobile load to 0300XXXXXXX successful. Trx ID: 000000", 20_000, d, topUp = false),
        Case("easypaisa", "You have withdrawn Rs. 5,000 from Easypaisa agent. Trx ID: 000000", 500_000, d, null, cash = false),
        Case("easypaisa", "You have received Rs. 5,000 as cash deposit from agent. Trx ID: 000000", 500_000, c),
        Case("easypaisa", "Rs. 450 paid to Imtiaz Super Market via QR. Trx ID: 000000", 45_000, d, "Imtiaz Super Market"),
        Case("easypaisa", "Rs. 1,000 has been added to your Easypaisa account from your bank account. Trx ID: 000000", 100_000, c),

        // ---- NayaPay (notification) ----
        Case("nayapay", "Off it goes! You sent Rs. 2,000 to ALI RAZA (0300XXXXXXX).", 200_000, d, "ALI RAZA"),
        Case("nayapay", "Cha-Ching! You received Rs. 1,500 from SARA MALIK.", 150_000, c, "SARA MALIK"),
        Case("nayapay", "Rs. 450 paid to Imtiaz Super Market. Thanks for paying with us.", 45_000, d, "Imtiaz Super Market"),
        Case("nayapay", "Your NayaPay card was used for Rs. 3,200 at CAREEM.", 320_000, d, "CAREEM"),
        Case("nayapay", "Rs. 800 topped up to your NayaPay wallet from your bank account.", 80_000, c, topUp = true),
        Case("nayapay", "Bill payment of Rs. 1,000 to PTCL was successful.", 100_000, d, "PTCL"),
        Case("nayapay", "Mobile load of Rs. 200 to 0300XXXXXXX was successful.", 20_000, d),
        Case("nayapay", "Rs. 5,000 withdrawn at ATM Saddar using your NayaPay card.", 500_000, d, null, cash = true),
        Case("nayapay", "Rs. 1,200 refunded from DARAZ.PK to your NayaPay wallet.", 120_000, c, "DARAZ.PK"),
    )

    @Test fun everyPaymentTypeIsReadFromEverySource() {
        val problems = mutableListOf<String>()
        for (case in cases) {
            val r = MessageParser.parse(case.text, case.source)
            val got = "${r.kind} ${r.amountMinor} ${r.direction} who=${r.merchant} cash=${r.isCashWithdrawal} topUp=${r.isTransferLike} conf=${r.confidence}"
            val ok = r.kind == MessageKind.TRANSACTION && r.amountMinor == case.amount && r.direction == case.direction &&
                r.merchant == case.who && r.isCashWithdrawal == case.cash && r.isTransferLike == case.topUp
            if (!ok) problems += "[${case.source}] ${case.text.replace("\n", " | ")}\n    wanted ${case.amount} ${case.direction} who=${case.who} cash=${case.cash} topUp=${case.topUp}\n    got    $got"
        }
        assertTrue("${problems.size} of ${cases.size} not read correctly:\n" + problems.joinToString("\n"), problems.isEmpty())
    }
}
