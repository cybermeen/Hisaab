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
        assertEquals(32_000L, parser.parse("You paid Rs. 320 to Bykea", bank)!!.amountMinor)
        assertEquals(listOf("model-a", "model-b"), asked)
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
