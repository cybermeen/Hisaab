package com.example.hisaab.data.capture.llm

import com.example.hisaab.data.capture.MessageKind
import com.example.hisaab.data.capture.SourceCatalog
import com.example.hisaab.data.model.Direction
import com.example.hisaab.data.model.SourceEntity
import com.example.hisaab.data.model.SourceType
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GroqParserTest {
    private val bank = SourceEntity("sms:HBL", "HBL", SourceType.BANK, "HBL")

    private fun reply(content: String) =
        JSONObject().put("choices", org.json.JSONArray().put(JSONObject().put("message", JSONObject().put("content", content)))).toString()

    // ---- redaction ----------------------------------------------------------

    @Test fun masksAccountsPhonesBalancesAndIds() {
        val out = Redactor.redact(
            "PKR 1,250.00 spent at IMTIAZ SUPER MARKET on card ending 4471. Avl balance PKR 90,000.00. " +
                "Sent to 03001234567 from A/C *1234, Trx ID: 000123456 IBAN PK36SCBL0000001123456702"
        )
        assertTrue(out, out.contains("PKR 1,250.00"))
        assertTrue(out, out.contains("IMTIAZ SUPER MARKET"))
        listOf("4471", "90,000", "03001234567", "1234,", "000123456", "PK36SCBL").forEach { assertFalse("$it leaked: $out", out.contains(it)) }
    }

    @Test fun masksUblAndAlfalahCardAndAccountFormats() {
        val ubl = Redactor.redact("UBL MasterCard *-1817 is charged on 02/10/26 at 04:11 PM for PKR 1,426.00 at SHAKE N BA.")
        assertFalse(ubl, ubl.contains("1817"))
        assertTrue(ubl, ubl.contains("PKR 1,426.00"))
        val alfalah = Redactor.redact("Dear Customer, PKR 94.00 Credited to your A/C: 0189-1***7027 on 30-Oct-26 at 11:32:29 Bal: Reply with AB 02111225111")
        assertFalse(alfalah, alfalah.contains("7027"))
        assertFalse(alfalah, alfalah.contains("02111225111"))
        assertTrue(alfalah, alfalah.contains("PKR 94.00"))
    }

    @Test fun keepsAmountsWithoutCommas() {
        val out = Redactor.redact("Rs. 1500000 sent to ALI RAZA via Raast. Tx ID DUIB0000000000000000")
        assertTrue(out, out.contains("Rs. 1500000"))
        assertFalse(out, out.contains("DUIB0000"))
    }

    @Test fun keepsOrdinaryWordsAfterReferenceKeywords() {
        val out = Redactor.redact("Refund of PKR 1,000.00 credited to your account from KHAADI.")
        assertEquals("Refund of PKR 1,000.00 credited to your account from KHAADI.", out)
    }

    @Test fun masksDetailsWrittenWithSpacesAndOtherWordings() {
        val cases = mapOf(
            "Rs 500 sent to PK36 SCBL 0000 0011 2345 6702 by IBFT" to "2345",
            "PKR 900 spent on card 4111 1111 1111 1234 at DARAZ" to "1111",
            "PKR 900 spent at DARAZ using 4111-11**-****-1234" to "1234",
            "Rs 200 sent to 0300 123 4567 from your wallet" to "4567",
            "Rs 200 sent to +92 300 1234567 from your wallet" to "1234567",
            "PKR 750 paid at KFC. Available credit limit PKR 145,000" to "145,000",
            "PKR 750 paid at KFC. Avl.Bal: PKR 88,120.50" to "88,120",
            "PKR 750 paid at KFC. Your Outstanding is Rs 12,400" to "12,400",
            "Dear SARA MALIK, PKR 750 was paid at KFC" to "SARA MALIK",
            "Rs 100 received from sara.malik@example.com" to "sara.malik",
            "Rs 100 paid. Receipt: https://pay.example/r/abc123" to "abc123",
            "Rs 100 paid. Helpline 021 111 225 111." to "225",
            "Rs 100 paid with card ending with 98 76" to "98 76",
        )
        cases.forEach { (message, hidden) ->
            val out = Redactor.redact(message)
            assertFalse("$hidden leaked: $out", out.contains(hidden))
            assertTrue("amount lost: $out", Regex("(PKR|Rs) [0-9]").containsMatchIn(out))
        }
    }

    @Test fun keepsDatesAmountsAndShopNames() {
        val message = "Dear Customer, PKR 125,000.00 paid to THE CITY SCHOOL on 02-11-26 at 09:12"
        assertEquals(message, Redactor.redact(message))
    }

    @Test fun messagesWithCodesOrPasswordsAreNeverSent() = runBlocking {
        var sent = 0
        val parser = GroqParser("key", post = { sent++; null })
        listOf(
            "Use 482913 to confirm your payment of Rs 500",
            "Rs 500 card added. PIN: 4829",
            "Rs 100 reward. Your new password is Ab12xy9",
            "482913 is your login code for the Rs 900 order",
        ).forEach { assertNull(parser.parse(it, SourceCatalog.byId("faysal")!!.toEntity())) }
        assertEquals(0, sent)
    }

    @Test fun unlistedSendersMustReadLikeABank() = runBlocking {
        var sent = 0
        val parser = GroqParser("key", post = { sent++; null })
        val shop = SourceEntity("sms:CITYLAB", "CityLab", SourceType.BANK, "CityLab")
        parser.parse("Received Rs 1,500 for your lab test. Thank you.", shop)
        assertEquals(0, sent)
        parser.parse("PKR 540 spent at KFC on your HBL card ending 1234.", shop)
        assertTrue(sent > 0)
        // A sender named like a bank is sent whatever its wording.
        sent = 0
        parser.parse("You have successfully paid Rs. 1,240 to CAREEM.", SourceCatalog.autoSmsSource("Alfalah"))
        assertTrue(sent > 0)
    }

    // ---- reading the reply ------------------------------------------------------

    @Test fun readsATransaction() {
        val parsed = GroqParser.readResponse(
            reply("""{"kind":"transaction","amount":1250,"direction":"debit","counterparty":"Imtiaz Super Market","institution":"HBL","category":"food","cash_withdrawal":false,"own_transfer":false,"confidence":0.95}"""),
            "PKR 1,250.00 spent at IMTIAZ SUPER MARKET on card ending 4471.",
        )!!
        assertEquals(MessageKind.TRANSACTION, parsed.kind)
        assertEquals(125_000L, parsed.amountMinor)
        assertEquals(Direction.DEBIT, parsed.direction)
        assertEquals("Imtiaz Super Market", parsed.merchant)
        assertEquals("Food", parsed.category)
        assertEquals("HBL", parsed.institution)
        assertEquals(0.95f, parsed.confidence, 0.001f)
    }

    @Test fun anAmountNotInTheMessageIsNotTrusted() {
        val parsed = GroqParser.readResponse(
            reply("""{"kind":"transaction","amount":90000,"direction":"debit","counterparty":"Imtiaz","category":"Food","confidence":0.99}"""),
            "PKR 1,250.00 spent at IMTIAZ on card ending 4471.",
        )!!
        assertTrue(parsed.confidence < 0.8f)
    }

    @Test fun placeholdersAndUnknownCategoriesAreDropped() {
        val parsed = GroqParser.readResponse(
            reply("""{"kind":"transaction","amount":"Rs 500","direction":"credit","counterparty":"[PHONE]","category":"Salary","confidence":0.9}"""),
            "Rs 500 received from 0300XXXXXXX",
        )!!
        assertEquals(50_000L, parsed.amountMinor)
        assertNull(parsed.merchant)
        assertNull(parsed.category)
    }

    @Test fun bankTailsAreTrimmedFromNames() {
        assertEquals("IMRAN QURESHI", GroqParser.tidyName("IMRAN QURESHI KH* MBL A/C"))
        assertEquals("Imtiaz Super Market", GroqParser.tidyName("Imtiaz Super Market"))
        assertEquals("ALI RAZA", GroqParser.tidyName("ALI RAZA HBL"))
        assertEquals("THE CITY GRAMMAR SCHOOL", GroqParser.tidyName("THE CITY GRAMMAR SCHOOL MEZNPKKA"))
    }

    @Test fun nonTransactionsAreNotSaved() {
        assertEquals(MessageKind.PROMOTIONAL, GroqParser.readResponse(reply("""{"kind":"promotional"}"""), "x")!!.kind)
        assertEquals(MessageKind.NOT_A_PAYMENT, GroqParser.readResponse(reply("""{"kind":"other","amount":null}"""), "x")!!.kind)
        assertEquals(MessageKind.UNREADABLE, GroqParser.readResponse(reply("""{"kind":"transaction","amount":null}"""), "x")!!.kind)
    }

    @Test fun codeFencedJsonIsAccepted() {
        val parsed = GroqParser.readResponse(reply("```json\n{\"kind\":\"transaction\",\"amount\":320,\"direction\":\"debit\",\"counterparty\":\"Bykea\",\"category\":\"Transport\",\"confidence\":0.9}\n```"), "You paid Rs. 320 to Bykea")!!
        assertEquals(32_000L, parsed.amountMinor)
        assertEquals("Transport", parsed.category)
    }

    // ---- what is sent ---------------------------------------------------------

    @Test fun otpsAndChatAreNeverSent() = runBlocking {
        var sent = 0
        val parser = GroqParser("key", post = { sent++; null })
        assertNull(parser.parse("Your OTP is 482913. Do not share it with anyone.", bank))
        assertNull(parser.parse("Are we still on for dinner tonight?", bank))
        assertEquals(0, sent)
    }

    @Test fun sendsTheMaskedTextAndFallsBackOnFailure() = runBlocking {
        var body = ""
        val parser = GroqParser("key", post = { body = it; null })
        assertNull(parser.parse("PKR 1,250.00 spent at IMTIAZ on card ending 4471. Avl balance PKR 90,000.", bank))
        assertTrue(body.contains("IMTIAZ"))
        assertFalse(body.contains("4471"))
        assertFalse(body.contains("90,000"))
    }

    @Test fun triesTheNextModelWhenOneFails() = runBlocking {
        val asked = mutableListOf<String>()
        val parser = GroqParser("key", listOf("model-a", "model-b"), post = { body ->
            asked += JSONObject(body).getString("model")
            if (asked.size == 1) null else reply("""{"kind":"transaction","amount":320,"direction":"debit","counterparty":"Bykea","category":"Transport","confidence":0.9}""")
        })
        assertEquals(32_000L, parser.parse("You paid Rs. 320 to Bykea from your account", bank)!!.amountMinor)
        assertEquals(listOf("model-a", "model-b"), asked)
    }

    @Test fun bankSenderNamesAreRecognised() {
        listOf("HBL", "UBL", "MCB", "ABL", "Alfalah", "Bank Alfalah", "BAHL", "Askari", "JSBank", "SCB", "NBP", "HBL-PK", "UBL Digital")
            .forEach { assertTrue(it, SourceCatalog.isBankName(it)) }
        listOf("CityLab", "Daraz", "ABLE", "Foodpanda", "8287", "KE").forEach { assertFalse(it, SourceCatalog.isBankName(it)) }
    }

    @Test fun noKeyMeansNoCall() = runBlocking {
        var sent = 0
        assertNull(GroqParser("", post = { sent++; null }).parse("PKR 1,250.00 spent at IMTIAZ.", bank))
        assertEquals(0, sent)
    }

    // ---- automatic sources -----------------------------------------------------

    @Test fun peopleAreNotBanks() {
        assertTrue(SourceCatalog.isPersonalNumber("+923001234567"))
        assertTrue(SourceCatalog.isPersonalNumber("0300 1234567"))
        assertFalse(SourceCatalog.isPersonalNumber("8757"))
        assertFalse(SourceCatalog.isPersonalNumber("HBL"))
        assertFalse(SourceCatalog.isPersonalNumber("1234"))
    }
}
