package com.example.hisaab.data.capture

import com.example.hisaab.data.capture.llm.GroqParser
import com.example.hisaab.data.model.Direction
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnAccountsTest {
    private val owners = OwnAccounts.parse("Adnan Raza, A. Raza")

    @Test fun parsesSpellingsAndIgnoresTinyOnes() {
        assertEquals(listOf("Adnan Raza", "A. Raza"), owners)
        assertEquals(emptyList<String>(), OwnAccounts.parse(" , Al , "))
    }

    @Test fun recognisesTheNameHoweverTheBankWritesIt() {
        assertTrue(OwnAccounts.isOwner("ADNAN RAZA", owners))
        assertTrue(OwnAccounts.isOwner("ADNAN RAZA NAYAPAY PVT LTD", owners))
        assertTrue(OwnAccounts.isOwner("Mr Adnan  Raza", owners))
        assertFalse(OwnAccounts.isOwner("ADNAN RAZAQ", owners))
        assertFalse(OwnAccounts.isOwner("RAZA ADNAN", listOf("Adnan Raza")))
        assertFalse(OwnAccounts.isOwner(null, owners))
    }

    @Test fun masksTheNameBeforeItLeavesThePhone() {
        val out = OwnAccounts.mask("A/c *4402 debited with PKR 5 in fee for IBFT amounting PKR 6,000.00 to ADNAN RAZA, NAYAPAY PVT LTD.", owners)
        assertFalse(out, out.contains("ADNAN", ignoreCase = true))
        assertTrue(out, out.contains("to [YOU], NAYAPAY"))
        assertEquals("Sent to ADNAN RAZAQ", OwnAccounts.mask("Sent to ADNAN RAZAQ", owners))
    }

    @Test fun aTransferToYourselfIsBetweenYourOwnAccounts() {
        val sent = ParsedMessage(MessageKind.TRANSACTION, 600_000, Direction.DEBIT, merchant = "ADNAN RAZA", confidence = 0.95f)
        val marked = OwnAccounts.apply(sent, owners)
        assertTrue(marked.isTransferLike)
        assertEquals(OwnAccounts.LABEL, marked.merchant)
        assertEquals(null, CaptureProcessor.reviewReason(marked, CaptureProcessor.chooseCategory(marked, null)))
    }

    @Test fun cashWithYourNameOnItIsStillCash() {
        val atm = ParsedMessage(MessageKind.TRANSACTION, 200_000, Direction.DEBIT, merchant = "ADNAN RAZA", confidence = 0.95f, isCashWithdrawal = true)
        assertFalse(OwnAccounts.apply(atm, owners).isTransferLike)
    }

    @Test fun theReaderSayingYouMeansOwnAccounts() {
        val content = """{"kind":"transaction","amount":6000,"direction":"debit","counterparty":"[YOU]","category":"Other","own_transfer":false,"confidence":0.95}"""
        val response = JSONObject().put("choices", JSONArray().put(JSONObject().put("message", JSONObject().put("content", content)))).toString()
        val parsed = GroqParser.readResponse(response, "PKR 6,000.00 sent to ADNAN RAZA NAYAPAY from your UBL A/C *4402")!!
        assertTrue(parsed.isTransferLike)
        assertEquals(OwnAccounts.LABEL, parsed.merchant)
    }
}
