package com.example.hisaab.data.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceParserTest {
    private fun amounts(text: String) = VoiceParser.parse(text).map { it.amountMinor / 100 }
    private fun one(text: String, today: Int = 5) = VoiceParser.parse(text, todayDayOfWeek = today).single()

    @Test
    fun amountPlaceAndCategoryAreSeparatedByCommas() {
        val d = one("500, Imtiaz, Shopping")
        assertEquals(50_000L, d.amountMinor)
        assertEquals("Imtiaz Super Market", d.merchant)
        assertEquals("Shopping", d.category)
        assertEquals("", d.note)
    }

    @Test
    fun aPlaceWithSeveralWordsIsNeverSplitIntoACategory() {
        val d = one("450, Zaitoon Cafe Lahore, Food")
        assertEquals("Zaitoon Cafe Lahore", d.merchant)
        assertEquals("Food", d.category)
        // No commas and no "category": nothing in the name is taken as a category.
        val e = one("450 Health Plus Pharmacy")
        assertEquals("Health Plus Pharmacy", e.merchant)
        assertNull(e.category)
        val f = one("450 Food Court Special")
        assertEquals("Food Court Special", f.merchant)
        assertNull(f.category)
    }

    @Test
    fun spokenCategoryFollowsTheWordCategory() {
        val d = one("500 Zaitoon Cafe category shopping")
        assertEquals("Zaitoon Cafe", d.merchant)
        assertEquals("Shopping", d.category)
        assertEquals("Healthcare", one("800 Dr Ali category health care").category)
        assertEquals("Healthcare", one("800, Dr Ali, healthcare").category)
    }

    @Test
    fun onlyTheAppsOwnCategoriesAreEverProduced() {
        val all = setOf("Food", "Transport", "Bills", "Shopping", "Healthcare", "Subscriptions", "Entertainment", "Other")
        for (text in listOf("100, X, groceries", "100, X, lunch", "100 X category cooking", "100, X, Sports")) {
            val c = one(text).category
            assertEquals(text, true, c == null || c in all)
        }
        assertNull(one("100, Zaitoon, groceries").category)
    }

    @Test
    fun aKnownPlaceBesideACategoryNameTakesTheCategory() {
        val d = one("500 Imtiaz shopping")
        assertEquals("Imtiaz Super Market", d.merchant)
        assertEquals("Shopping", d.category)
    }

    @Test
    fun everyWayOfSayingAPlaceBecomesItsOfficialName() {
        for (said in listOf("Dunkin", "dunkin donuts", "Dunkin Donuts")) assertEquals(said, "Dunkin' Donuts", one("300, $said, Food").merchant)
        for (said in listOf("Xander's", "Xanders", "xanders")) assertEquals(said, "Xander's", one("300 $said category food").merchant)
        assertEquals("Imtiaz Super Market", one("300 imtiaz supermarket").merchant)
    }

    @Test
    fun everydayWordsWithNoPlaceAreJustANote() {
        val d = one("1200 doctor")
        assertEquals("", d.merchant)
        assertEquals("Doctor", d.note)
    }

    @Test
    fun anUnknownPlaceIsTakenAsTheMerchantForTheUserToCorrect() {
        val d = one("450 Zaitoon Cafe Lahore")
        assertEquals("Zaitoon Cafe Lahore", d.merchant)
        assertEquals("", d.note)
    }

    @Test
    fun secondPartIsANoteWhenItIsNotACategory() {
        val d = one("500, Imtiaz, monthly groceries, Shopping")
        assertEquals("Imtiaz Super Market", d.merchant)
        assertEquals("Monthly groceries", d.note)
        assertEquals("Shopping", d.category)
    }

    @Test
    fun nextSeparatesExpenses() {
        val drafts = VoiceParser.parse("500, Imtiaz, Shopping next 300, Careem, Transport next 1,200, Dr Ali, Healthcare")
        assertEquals(listOf(500L, 300L, 1200L), drafts.map { it.amountMinor / 100 })
        assertEquals(listOf("Imtiaz Super Market", "Careem", "Dr Ali"), drafts.map { it.merchant })
        assertEquals(listOf("Shopping", "Transport", "Healthcare"), drafts.map { it.category })
    }

    @Test
    fun aNewLineSeparatesExpenses() {
        val drafts = VoiceParser.parse("500, Imtiaz, Shopping\n300, Careem, Transport\r\n1,200, Dr Ali, Healthcare")
        assertEquals(listOf(500L, 300L, 1200L), drafts.map { it.amountMinor / 100 })
        assertEquals(listOf("Shopping", "Transport", "Healthcare"), drafts.map { it.category })
    }

    @Test
    fun aLineWithoutAnAmountJoinsTheLineBefore() {
        val d = one("500 Imtiaz\nShopping")
        assertEquals("Imtiaz Super Market", d.merchant)
        assertEquals("Shopping", d.category)
    }

    @Test
    fun amountsAlsoStartANewExpense() {
        assertEquals(listOf(500L, 300L, 80L), amounts("500 lunch, 300 petrol then 80 tea"))
        assertEquals(listOf(250L, 100L), amounts("two hundred and fifty tea and 100 parking"))
        assertEquals(listOf(500L, 300L), amounts("500 Imtiaz 300 Careem"))
    }

    @Test
    fun thousandsCommaIsOneNumber() {
        val d = one("Rs 1,250 at Khaadi")
        assertEquals(125_000L, d.amountMinor)
        assertEquals("Khaadi", d.merchant)
    }

    @Test
    fun numberWordsAreUnderstood() {
        assertEquals(listOf(2500L), amounts("two thousand five hundred rupees for rent"))
        assertEquals(listOf(250L), amounts("two hundred and fifty rupees tea"))
        assertEquals(listOf(45L), amounts("forty five rupees chai"))
        assertEquals(listOf(100L), amounts("hundred rupees parking"))
        assertEquals(listOf(1200L), amounts("twelve hundred doctor"))
    }

    @Test
    fun mixedDigitsAndMultipliers() {
        assertEquals(listOf(2000L), amounts("2k school fee"))
        assertEquals(listOf(1500L), amounts("1.5k groceries"))
        assertEquals(listOf(2500L), amounts("2 thousand 500 rent"))
    }

    @Test
    fun decimalAmounts() {
        assertEquals(45_050L, one("450.50 dinner").amountMinor)
    }

    @Test
    fun spokenDaysMoveTheDate() {
        val y = one("300 Bykea ride yesterday")
        assertEquals(1, y.daysAgo)
        assertEquals("Bykea", y.merchant)
        assertEquals(2, one("300 petrol day before yesterday").daysAgo)
        assertEquals(0, one("300 petrol today").daysAgo)
        // Today is a Thursday (5): Monday was three days ago.
        assertEquals(3, one("300 petrol on Monday", today = 5).daysAgo)
    }

    @Test
    fun daysAndWeeksAgoInDigitsOrWords() {
        assertEquals(3, one("300 petrol 3 days ago").daysAgo)
        assertEquals(30_000L, one("300 petrol 3 days ago").amountMinor)
        assertEquals(2, one("300 petrol two days ago").daysAgo)
        assertEquals(14, one("300 rent 2 weeks ago").daysAgo)
        assertEquals(7, one("300 rent a week ago").daysAgo)
    }

    @Test
    fun timesOfDayAreRecordedNotCountedAsMoney() {
        val a = one("300 dinner at 8:30 pm")
        assertEquals(30_000L, a.amountMinor)
        assertEquals(20 * 60 + 30, a.minutesOfDay)
        val b = one("300 lunch at 1 pm yesterday")
        assertEquals(13 * 60, b.minutesOfDay)
        assertEquals(1, b.daysAgo)
        assertEquals("Lunch", b.note)
        assertEquals(8 * 60, one("50 chai at 8 am").minutesOfDay)
        assertEquals(0, one("50 chai at 12 am").minutesOfDay)
        assertNull(one("50 chai").minutesOfDay)
    }

    @Test
    fun nothingHeardOrNoAmountGivesNothing() {
        assertEquals(0, VoiceParser.parse("").size)
        assertEquals(0, VoiceParser.parse("bought some groceries").size)
    }
<<<<<<< HEAD
=======

    @Test
    fun theMerchantCanBeLeftOut() {
        val drafts = VoiceParser.parse("2500, Electricity Bill, next 500, Petrol, next 300, Rickshaw, next 800, Imtiaz")
        assertEquals(listOf(2500L, 500L, 300L, 800L), drafts.map { it.amountMinor / 100 })
        assertEquals(listOf("", "", "", "Imtiaz Super Market"), drafts.map { it.merchant })
        assertEquals(listOf("Electricity bill", "Petrol", "Rickshaw", ""), drafts.map { it.note })
        // Spoken, with no commas at all.
        val spoken = VoiceParser.parse("two thousand five hundred electricity bill next 500 petrol next 300 rickshaw")
        assertEquals(listOf(2500L, 500L, 300L), spoken.map { it.amountMinor / 100 })
        assertEquals(listOf("", "", ""), spoken.map { it.merchant })
        assertEquals(listOf("Electricity bill", "Petrol", "Rickshaw"), spoken.map { it.note })
    }

    @Test
    fun noDayOrTimeMeansNowAndTheCardStillWorks() {
        val d = one("500 petrol")
        assertEquals(0, d.daysAgo)
        assertNull(d.minutesOfDay)
    }
>>>>>>> 7fee3ef54bee5ab47938de456fd3c8444d9b8daa
}
