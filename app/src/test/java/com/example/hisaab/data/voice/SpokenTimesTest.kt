package com.example.hisaab.data.voice

import org.junit.Assert.assertEquals
import org.junit.Test

/** Money and times said with the same numbers. */
class SpokenTimesTest {
    /** Each expense as "rupees" or "rupees@h:mm" in the 24-hour clock; 0 rupees means the app asks for the amount. */
    private fun read(text: String) = VoiceParser.parse(text, todayDayOfWeek = 5).joinToString(" ") { d ->
        "${d.amountMinor / 100}" + (d.minutesOfDay?.let { "@%d:%02d".format(it / 60, it % 60) } ?: "")
    }

    private fun check(vararg cases: Pair<String, String>) = cases.forEach { (said, expected) -> assertEquals(said, expected, read(said)) }

    @Test
    fun aNumberAfterAtIsATime() = check(
        "200 lunch at 450" to "200@16:50",
        "200 lunch at 4:50" to "200@16:50",
        "200 lunch at 4.50" to "200@16:50",
        "200 lunch at four fifty" to "200@16:50",
        "200 lunch at around 215" to "200@14:15",
        "100 chai at 5" to "100@17:00",
        "100 chai at five" to "100@17:00",
        "900 groceries at 1230" to "900@12:30",
        "300 snacks at eight thirty" to "300@8:30",
        "at 3 I paid 250 for parking" to "250@15:00",
        "500 petrol yesterday at 9" to "500@9:00",
    )

    @Test
    fun rupeesAndPricesStayMoney() = check(
        "450 rupees lunch" to "450",
        "lunch at 450 rupees" to "450",
        "lunch at rs 450" to "450",
        "lunch at 4:50 rupees" to "450",
        "lunch at four fifty rupees" to "450",
        "lunch for 450" to "450",
        "4:50 lunch" to "450",
        "four fifty lunch" to "450",
        "shoes at 1,200" to "1200",
        "shoes at 5000" to "5000",
        "shoes at 475" to "475",
        "phone case at five hundred" to "500",
        "rent at 20 thousand" to "20000",
        "fees at 2k" to "2000",
        "samosas at 50 each" to "50",
        "spent 200 at night" to "200",
        "150 in the morning" to "150",
        "800 at Imtiaz" to "800",
    )

    @Test
    fun otherWaysOfSayingTheTime() = check(
        "300 chai 5 pm" to "300@17:00",
        "300 chai at 830 pm" to "300@20:30",
        "300 chai 830 am" to "300@8:30",
        "300 chai eight thirty p.m." to "300@20:30",
        "300 chai at 6 o'clock" to "300@18:00",
        "300 chai 5 baje" to "300@17:00",
        "300 chai paanch baje" to "300@17:00",
        "300 chai at half past four" to "300@16:30",
        "300 chai quarter to 5" to "300@16:45",
        "300 chai quarter past 11 am" to "300@11:15",
        "300 chai at noon" to "300@12:00",
        "300 chai at midnight" to "300@0:00",
        "300 chai at 9 at night" to "300@21:00",
        "300 chai at 1 at night" to "300@1:00",
        "300 chai at 8 in the morning" to "300@8:00",
        "300 chai at 20:15" to "300@20:15",
    )

    @Test
    fun theMealSettlesMorningOrEvening() = check(
        "900 dinner at 8" to "900@20:00",
        "dinner at 9 for 900" to "900@21:00",
        "200 breakfast at 9" to "200@9:00",
        "200 breakfast at 9 and 900 dinner at 9" to "200@9:00 900@21:00",
    )

    @Test
    fun severalExpensesEachKeepTheirOwn() = check(
        "450 lunch at 2 and 200 rickshaw at 530" to "450@14:00 200@17:30",
        "450 rupees lunch at 450" to "450@16:50",
    )

    @Test
    fun aTimeWithNoAmountStillMakesACardThatAsks() = check(
        "lunch at 450" to "0@16:50",
        "chai at 5" to "0@17:00",
    )
}
