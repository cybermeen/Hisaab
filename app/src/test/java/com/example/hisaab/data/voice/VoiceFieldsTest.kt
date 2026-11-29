package com.example.hisaab.data.voice

import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Test

/** Every part of an expense that can be said: amount, who was paid, note, category, day, and where it was paid from. */
class VoiceFieldsTest {
    // Monday 30 November 2026.
    private val today = Calendar.getInstance().apply { clear(); set(2026, Calendar.NOVEMBER, 30, 15, 0) }
    private fun read(text: String) = VoiceParser.parse(text, today.get(Calendar.DAY_OF_WEEK), today)

    /** Each expense as "rupees|paid to|note|category|days ago|paid from", with only what was found. */
    private fun describe(text: String) = read(text).joinToString(" ; ") { d ->
        listOf("${d.amountMinor / 100}", d.merchant, d.note, d.category.orEmpty(), if (d.daysAgo > 0) "${d.daysAgo}d" else "", d.sourceId.orEmpty()).joinToString("|")
    }

    private fun check(vararg cases: Pair<String, String>) {
        val wrong = cases.mapNotNull { (said, expected) -> describe(said).takeIf { it != expected }?.let { "$said\n    expected $expected\n    got      $it" } }
        assertEquals(wrong.joinToString("\n"), 0, wrong.size)
    }

    @Test
    fun whoWasPaidAndWhatFor() = check(
        "500 lunch" to "500||Lunch|||",
        "500 for lunch" to "500||Lunch|||",
        "dinner at cafe aylanto 1800" to "1800|Café Aylanto|Dinner|||",
        "500 to Ahmed for dinner" to "500|Ahmed|Dinner|||",
        "paid Ahmed 500 for lunch" to "500|Ahmed|Lunch|||",
        "800 at Imtiaz" to "800|Imtiaz Super Market||||",
        "800 groceries from Imtiaz" to "800|Imtiaz Super Market|Groceries|||",
        "300 lunch with friends" to "300||Lunch with friends|||",
        "250 Ali ko" to "250|Ali||||",
        "1200 doctor" to "1200||Doctor|||",
        "I just spent around 650 on petrol" to "650||Petrol|||",
    )

    @Test
    fun aCategoryThatIsSaid() = check(
        "500 Imtiaz category shopping" to "500|Imtiaz Super Market||Shopping||",
        "500 books under shopping" to "500|Books||Shopping||",
        "400 taxi as transport" to "400||Taxi|Transport||",
        "900 gift in entertainment" to "900||Gift|Entertainment||",
        "700 shopping category, shoes" to "700||Shoes|Shopping||",
        "600 food court" to "600|Food Court||||",
    )

    @Test
    fun theDayItHappened() = check(
        "500 lunch today" to "500||Lunch|||",
        "500 lunch yesterday" to "500||Lunch||1d|",
        "500 lunch yesterday evening" to "500||Lunch||1d|",
        "500 dinner last night" to "500||Dinner||1d|",
        "500 lunch this morning" to "500||Lunch|||",
        "500 lunch day before yesterday" to "500||Lunch||2d|",
        "500 lunch 3 days ago" to "500||Lunch||3d|",
        "500 lunch two days back" to "500||Lunch||2d|",
        "500 lunch a week ago" to "500||Lunch||7d|",
        "500 lunch last week" to "500||Lunch||7d|",
        "500 lunch 2 weeks ago" to "500||Lunch||14d|",
        "500 lunch on Saturday" to "500||Lunch||2d|",
        "500 lunch last Monday" to "500||Lunch||7d|",
        "500 lunch on the 25th" to "500||Lunch||5d|",
        "500 lunch on 25 November" to "500||Lunch||5d|",
        "500 lunch on November 25th" to "500||Lunch||5d|",
        "500 lunch 5th of November" to "500||Lunch||25d|",
        "200 parking 5th floor" to "200|Parking 5th Floor||||",
    )

    @Test
    fun whereItWasPaidFrom() = check(
        "500 lunch from Easypaisa" to "500||Lunch|||easypaisa",
        "500 lunch paid with naya pay" to "500||Lunch|||nayapay",
        "500 lunch by Jazz Cash" to "500||Lunch|||jazzcash",
        "500 lunch through my Meezan account" to "500||Lunch|||meezan",
        "500 lunch Faysal Bank se" to "500||Lunch|||faysal",
        "500 lunch easypaisa" to "500||Lunch|||easypaisa",
        "500 lunch in cash" to "500||Lunch|||cash",
        "500 cash lunch" to "500||Lunch|||",
        "500 to Easypaisa" to "500|Easypaisa||||",
        "450 lunch from nayapay and 200 rickshaw" to "450||Lunch|||nayapay ; 200||Rickshaw|||",
    )

    @Test
    fun correctionsAndCounts() = check(
        "250 sorry 200 petrol" to "200||Petrol|||",
        "250 actually 200 petrol" to "200||Petrol|||",
        "250 I mean 200 petrol" to "200||Petrol|||",
        "250 no wait 200 petrol" to "200||Petrol|||",
        "2 coffees for 600" to "600||2 coffees|||",
        "20 samosas 400" to "400||20 samosas|||",
        "15 parking 50 chai" to "15||Parking||| ; 50||Chai|||",
    )

    @Test
    fun everythingAtOnce() {
        val drafts = read("yesterday 1500 dinner at cafe aylanto at 9 under food paid with nayapay")
        val d = drafts.single()
        assertEquals(150_000L, d.amountMinor)
        assertEquals("Café Aylanto", d.merchant)
        assertEquals("Dinner", d.note)
        assertEquals("Food", d.category)
        assertEquals(1, d.daysAgo)
        assertEquals(21 * 60, d.minutesOfDay)
        assertEquals("nayapay", d.sourceId)
    }
}
