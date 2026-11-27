package com.example.hisaab

import com.example.hisaab.data.capture.MessageKind
import com.example.hisaab.data.capture.MessageParser
import com.example.hisaab.data.model.Direction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageParserTest {
    @Test
    fun bankDebitWithMerchant() {
        val r = MessageParser.parse("Rs.1,250.00 has been debited from your account ending 1234 at KEENU*4471 on 16-Oct-2026 14:02. Avl balance Rs 90,000.")
        assertEquals(MessageKind.TRANSACTION, r.kind)
        assertEquals(125_000L, r.amountMinor)
        assertEquals(Direction.DEBIT, r.direction)
        assertEquals("KEENU*4471", r.merchant)
        assertTrue(r.confidence >= MessageParser.CONFIDENT)
        assertFalse(r.ambiguousAmount)
    }

    @Test
    fun balanceIsNotTheAmount() {
        val r = MessageParser.parse("PKR 450 spent at Imtiaz Super Market. Available balance: PKR 10,000.")
        assertEquals(45_000L, r.amountMinor)
        assertFalse(r.ambiguousAmount)
    }

    @Test
    fun walletPayment() {
        val r = MessageParser.parse("You paid Rs. 320 to Bykea")
        assertEquals(32_000L, r.amountMinor)
        assertEquals(Direction.DEBIT, r.direction)
        assertEquals("Bykea", r.merchant)
    }

    @Test
    fun creditAndRefund() {
        val r = MessageParser.parse("Rs 5,000 received from Ali Khan in your wallet")
        assertEquals(Direction.CREDIT, r.direction)
        assertEquals(500_000L, r.amountMinor)
    }

    @Test
    fun paisaAreKeptExactly() {
        assertEquals(125_050L, MessageParser.parse("Rs 1,250.50 debited at KFC").amountMinor)
    }

    @Test
    fun allCapsMerchantIsTidied() {
        assertEquals("Imtiaz Super Market", MessageParser.parse("Rs 900 debited at IMTIAZ SUPER MARKET on 12-Oct").merchant)
        // Short all-caps names are acronyms and keep their capitals.
        assertEquals("KFC Gulberg", MessageParser.parse("Rs 900 debited at KFC GULBERG on 12-Oct").merchant)
    }

    @Test
    fun missingMerchantLowersConfidence() {
        val r = MessageParser.parse("Rs 400 debited from your wallet")
        assertNull(r.merchant)
        assertTrue(r.confidence < MessageParser.CONFIDENT)
    }

    @Test
    fun twoDifferentAmountsAreAmbiguous() {
        val r = MessageParser.parse("Rs 500 debited at Shell. Fuel surcharge Rs 25 included")
        assertTrue(r.ambiguousAmount)
    }

    @Test
    fun otpIsNeverTreatedAsATransaction() {
        assertEquals(MessageKind.OTP, MessageParser.parse("Your OTP is 482913 for payment of Rs 500. Do not share.").kind)
    }

    @Test
    fun promotionsAreIgnored() {
        assertEquals(MessageKind.PROMOTIONAL, MessageParser.parse("Win big! Get 20% off at partner stores. Click http://x.co").kind)
    }

    @Test
    fun messageWithoutAmountIsUnreadable() {
        assertEquals(MessageKind.UNREADABLE, MessageParser.parse("Your account statement is ready").kind)
    }

    @Test
    fun ordinaryDebitFromYourAccountIsNotATransfer() {
        assertFalse(MessageParser.parse("Rs.650.00 debited from your account at KEENU*4471.").isTransferLike)
        assertFalse(MessageParser.parse("Rs 5,000 received from HBL in your wallet").isTransferLike)
    }

    @Test
    fun atmAndTopUpAreFlagged() {
        assertTrue(MessageParser.parse("Rs 800 withdrawn at ATM Gulshan").isCashWithdrawal)
        assertTrue(MessageParser.parse("Rs 2,000 top up to your wallet successful").isTransferLike)
    }

    @Test
    fun labelledAmountIsRead() {
        val r = MessageParser.parse("Txn alert: Amt: 450.00 debited at Daraz from your account")
        assertEquals(MessageKind.TRANSACTION, r.kind)
        assertEquals(45_000L, r.amountMinor)
    }

    @Test
    fun unreadableMessageKeepsWhatWasUnderstood() {
        // No Rs/PKR marker, so no amount in a known format, but one money-looking number and a merchant.
        val r = MessageParser.parse("Card used for 1,250.00 at Imtiaz Super Market on 24-Oct.")
        assertEquals(MessageKind.UNREADABLE, r.kind)
        assertEquals(125_000L, r.amountMinor)
        assertEquals("Imtiaz Super Market", r.merchant)
    }

    @Test
    fun merchantStopsBeforeInYourWallet() {
        // "received from HBL in your wallet": the merchant is HBL, not the rest of the sentence.
        assertEquals("HBL", MessageParser.parse("Rs 5,000 received from HBL in your wallet").merchant)
        assertEquals("Xanders", MessageParser.parse("PKR 900 spent at Xanders in Karachi on card ending 4471.").merchant)
    }

    @Test
    fun aRaastPayersBankCodeIsNotPartOfTheirName() {
        val r = MessageParser.parse("PKR 100000 received from THE CITY GRAMMAR SCHOOL MEZNPKKA in your BAF A/C *5518 via your Raast ID on 06-11-26 at 01:29 Tx ID FT263100KQWPL7XA", "sms:8287")
        assertEquals("THE CITY GRAMMAR SCHOOL", r.merchant)
    }

    @Test
    fun ambiguousNumbersAreNotGuessedAsTheAmount() {
        val r = MessageParser.parse("Card used for 1,250.00 and 3,000.00 today")
        assertEquals(MessageKind.UNREADABLE, r.kind)
        assertNull(r.amountMinor)
    }
}
