package com.example.hisaab.data.capture

import com.example.hisaab.data.model.Direction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The per-bank and per-wallet parsers, checked against the real sample messages the formats were built from. */
class BankMessageParserTest {
    private fun p(sourceId: String, text: String) = MessageParser.parse(text, sourceId)

    // ---- Faysal (8757) ----
    @Test fun faysalDebitCardPurchaseHasMerchant() {
        val r = p("faysal", "PKR 310.00 Debit Card purchase at Snacks Yard, Kar from FBL A/C 1234 on 10/OCT/2026 at 02:16:03 PM")
        assertEquals(MessageKind.TRANSACTION, r.kind)
        assertEquals(31_000L, r.amountMinor)
        assertEquals(Direction.DEBIT, r.direction)
        assertEquals("Snacks Yard, Kar", r.merchant)
    }

    @Test fun faysalDebitCardPurchaseTruncatedMerchant() {
        val r = p("faysal", "PKR 5608.00 Debit Card purchase at Anthropic  Claud* from FBL A/C *1234 on 05/AUG/2026 at 06:36:52 PM")
        assertEquals(560_800L, r.amountMinor)
        assertEquals(Direction.DEBIT, r.direction)
        assertEquals("Anthropic Claud", r.merchant)
    }

    @Test fun faysalCreditFromPerson() {
        val r = p("faysal", "PKR 12,000.00 received from IMRAN QURESHI KH* MBL A/C*1234 via IBFT in FBL A/C *1234 on 08/SEP/2026 at 05:22 PM")
        assertEquals(1_200_000L, r.amountMinor)
        assertEquals(Direction.CREDIT, r.direction)
        assertEquals("IMRAN QURESHI KH", r.merchant)
    }

    @Test fun faysalCreditFromInstitution() {
        val r = p("faysal", "PKR 4,000.00 received from INSTITUTE OF BUSI* FBL A/C *1234 in FBL A/C *1234 on 07/OCT/2026 at 05:38 PM")
        assertEquals(400_000L, r.amountMinor)
        assertEquals(Direction.CREDIT, r.direction)
        assertEquals("INSTITUTE OF BUSI", r.merchant)
    }

    @Test fun faysalCreditViaRaastWithRef() {
        val r = p("faysal", "PKR 1,000.00 received from Sara Malik TMFB A/C *1234 via RAAST in FBL A/C *1234 on 08-Sep-26 at 05:46 PM Ref # 000000000000")
        assertEquals(100_000L, r.amountMinor)
        assertEquals("Sara Malik", r.merchant)
    }

    // ---- Meezan (8079): amount and direction only, no merchant ----
    @Test fun meezanDebitHasNoMerchant() {
        val r = p("meezan", "PKR 1,035.00 has been debited at 12:35 on 15-Oct-2026 TID:863071, If you have not done this transaction, please inform us at 021111331331")
        assertEquals(103_500L, r.amountMinor)
        assertEquals(Direction.DEBIT, r.direction)
        assertNull(r.merchant)
    }

    @Test fun meezanPhoneNumberIsNotReadAsAmount() {
        val r = p("meezan", "PKR 554.00 has been debited at 17:23 on 13-Oct-2026, If you have not done this transaction, please inform us at 021111331331")
        assertEquals(55_400L, r.amountMinor)
    }

    // ---- Dubai Islamic (2828): Raast transfers, bank name stripped from the counterparty ----
    @Test fun dibSentToStripsBankName() {
        val r = p("dib", "PKR 59,782.00 sent to  BILAL AHMED RAZA FAYSAL BANK LIMITED from your DIBPL A/C *1234 On 20-Oct-2026 12:10 via Raast Tx ID  DUIB0000000000000000")
        assertEquals(5_978_200L, r.amountMinor)
        assertEquals(Direction.DEBIT, r.direction)
        assertEquals("BILAL AHMED RAZA", r.merchant)
    }

    @Test fun dibSentToWallet() {
        val r = p("dib", "PKR 5,500.00 sent to  ALI RAZA SADA PAY from your DIBPL A/C *1234 On 07-Oct-2026 23:35 via Raast Tx ID  DUIB0000000000000000")
        assertEquals(550_000L, r.amountMinor)
        assertEquals(Direction.DEBIT, r.direction)
        assertEquals("ALI RAZA", r.merchant)
    }

    @Test fun dibReceivedAcrossNewlines() {
        val r = p("dib", "PKR 64,000.00 received from\n ALI RAZA\nFAYSAL BANK LIMITED in your DIBPL A/C *1234 via your Raast ID On 10-Sep-2026 15:46 Tx ID  FAYS0000000000000000")
        assertEquals(6_400_000L, r.amountMinor)
        assertEquals(Direction.CREDIT, r.direction)
        assertEquals("ALI RAZA", r.merchant)
    }

    // ---- Easypaisa (notification) ----
    @Test fun easypaisaSent() {
        val r = p("easypaisa", "easypaisa Dear Sara Malik , An amount of Rs. 10.0 has been successfully sent to ZAINAB MALIK via Raast Payment from your Easypaisa account *******1357 on 2026-10-28 at 16:41:09.364870627. Trx ID: 000000")
        assertEquals(1_000L, r.amountMinor)
        assertEquals(Direction.DEBIT, r.direction)
        assertEquals("ZAINAB MALIK", r.merchant)
    }

    @Test fun easypaisaReceivedDropsIbanTail() {
        val r = p("easypaisa", "easypaisa Dear Sara Malik , You have received Rs.10 in your Easypaisa account ***********1357 from SARA MALIK PK**FAYSPKKA****1357 via Raast Payment on 28-10-2026 at 16:39:05. Trx ID: 000000")
        assertEquals(1_000L, r.amountMinor)
        assertEquals(Direction.CREDIT, r.direction)
        assertEquals("SARA MALIK", r.merchant)
    }

    // ---- NayaPay (notification): playful title is ignored ----
    @Test fun nayapaySentIgnoresTitleAndAsaanAc() {
        val r = p("nayapay", "Off it goes 💸 Rs. 15 sent to Usman Tariq Sheikh (Asaan Ac). Your wallet's seen better days.")
        assertEquals(1_500L, r.amountMinor)
        assertEquals(Direction.DEBIT, r.direction)
        assertEquals("Usman Tariq Sheikh", r.merchant)
    }

    @Test fun nayapayReceived() {
        val r = p("nayapay", "Cha-Ching! 🤑 Rs. 12 received from Usman Tariq Sheikh. Just the kind of notification we like.")
        assertEquals(1_200L, r.amountMinor)
        assertEquals(Direction.CREDIT, r.direction)
        assertEquals("Usman Tariq Sheikh", r.merchant)
    }

    // ---- safety ----
    @Test fun bankOtpIsNeverATransaction() {
        assertEquals(MessageKind.OTP, p("faysal", "Your OTP for Faysal Digital is 482913. Do not share it with anyone.").kind)
    }
}
