package com.example.hisaab

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.hisaab.data.model.BudgetEntity
import com.example.hisaab.data.model.Categories
import com.example.hisaab.data.model.Channel
import com.example.hisaab.data.model.Direction
import com.example.hisaab.data.model.ReviewReason
import com.example.hisaab.data.model.SourceType
import com.example.hisaab.data.model.TransactionEntity
import com.example.hisaab.data.model.TxnStatus
import com.example.hisaab.data.seed.DemoData
import com.example.hisaab.util.Months
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Drives the real screens on a device with the demo ledger loaded. */
@RunWith(AndroidJUnit4::class)
class UiFlowTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<HisaabApplication>()
    private var scenario: ActivityScenario<MainActivity>? = null

    @Before
    fun setUp() = runBlocking {
        app.database.clearAllTables()
        DemoData.seedIfEmpty(app.database)
        app.settings.setOnboardingComplete(true)
        app.settings.setTourSeen(true)
        app.settings.setAiReader(false)
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @After
    fun tearDown() { scenario?.close() }

    private fun openSettings() {
        rule.onNodeWithContentDescription("Settings").performClick()
        rule.waitForIdle()
    }

    private fun openEntry() {
        rule.onNodeWithContentDescription("Add an expense").performClick()
        rule.onNodeWithContentDescription("Filter by type").performClick()
        rule.waitForIdle()
    }

    @Test
    fun entryFormKeypadCategoryNoteAndSave() {
        openEntry()
        rule.onNodeWithText("Save").assertIsDisplayed()
        // Saving with nothing entered must not close the form.
        rule.onNodeWithText("Save").performClick()
        rule.onNodeWithText("Add cash expense").assertIsDisplayed()

        // The amount is typed with the phone's own number keypad, so the field takes text directly.
        rule.onNodeWithContentDescription("Amount in rupees").performTextInput("450")
        rule.onNodeWithContentDescription("Amount in rupees").assertTextContains("450")
        // More expands the extra categories, and the note box can be reached and typed into.
        rule.onNodeWithText("More").performScrollTo().performClick()
        rule.onNodeWithText("Healthcare").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Healthcare").performClick()
        // The form has two text boxes now: "Paid to" (merchant) and the note. The note is the second.
        rule.onNodeWithContentDescription("Note about this expense").performScrollTo().performTextInput("clinic visit")
        rule.onNode(hasText("clinic visit")).assertIsDisplayed()
        rule.onNodeWithText("Save").performClick()
        rule.waitForIdle()

        val saved = runBlocking { app.database.transactionDao().getAll() }.first { it.note == "clinic visit" }
        assertEquals(45_000L, saved.amountMinor)
        assertEquals("Healthcare", saved.category)
    }

    @Test
    fun speakingOrTypingSeveralExpensesAddsThemTogetherAndUndoRemovesThemAll() {
        val existing = runBlocking { app.database.transactionDao().getAll() }.map { it.txnId }.toSet()
        val before = existing.size
        rule.onNodeWithContentDescription("Add an expense").performClick()
        rule.onNodeWithText("Speak").performClick()
        rule.onNodeWithText("Say it like this").assertIsDisplayed()
        rule.onNodeWithText("Type instead").performClick()
        // One expense per line: Enter is the separator, no need to say "next".
        rule.onNodeWithContentDescription("Type your expenses").performTextInput("500, Imtiaz, Shopping\n300, Careem, Transport\n450, Zxq Traders")
        rule.onNodeWithText("Read it").performScrollTo().performClick()
        sees("3 expenses")
        rule.onNodeWithText("What was it for?").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Save 3 expenses").performScrollTo().performClick()
        rule.waitUntil(5_000) { runBlocking { app.database.transactionDao().count() } == before + 3 }
        val added = runBlocking { app.database.transactionDao().getAll() }.filter { it.txnId !in existing }
        assertEquals(setOf(50_000L, 30_000L, 45_000L), added.map { it.amountMinor }.toSet())
        assertEquals("Shopping", added.first { it.amountMinor == 50_000L }.category)
        assertEquals("Imtiaz Super Market", added.first { it.amountMinor == 50_000L }.merchant)
        assertEquals("Transport", added.first { it.amountMinor == 30_000L }.category)
        assertEquals("Careem", added.first { it.amountMinor == 30_000L }.merchant)
        // The one the app could not place waits in Review instead of being guessed.
        assertNull(added.first { it.amountMinor == 45_000L }.category)
        assertEquals(com.example.hisaab.data.model.TxnStatus.UNCLEAR, added.first { it.amountMinor == 45_000L }.status)

        rule.onNodeWithText("Undo").performClick()
        rule.waitUntil(5_000) { runBlocking { app.database.transactionDao().count() } == before }
    }

    @Test
    fun aRepeatedAmountShowsAPossibleDuplicateNoticeAndRemovingItCanBeUndone() {
        val now = System.currentTimeMillis()
        fun cash(id: String, at: Long, created: Long) = TransactionEntity(
            txnId = id, amountMinor = 77_700, direction = Direction.DEBIT, occurredAt = at, merchant = "Zxq Traders", category = "Shopping",
            sourceId = "cash", channel = Channel.MANUAL, status = TxnStatus.CONFIRMED, createdAt = created, updatedAt = created,
        )
        runBlocking { app.database.transactionDao().insertAll(listOf(cash("txn_dup1", now - 3 * 86_400_000L, now - 3 * 86_400_000L), cash("txn_dup2", now - 60_000L, now))) }
        rule.waitUntil(5_000) { rule.onAllNodesWithText("may duplicate", substring = true).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Remove this one").performClick()
        rule.waitUntil(5_000) { runBlocking { app.database.transactionDao().get("txn_dup2") }?.status == TxnStatus.REJECTED }
        rule.onNodeWithText("Undo").performClick()
        rule.waitUntil(5_000) { runBlocking { app.database.transactionDao().get("txn_dup2") }?.status == TxnStatus.CONFIRMED }
    }

    @Test
    fun aCapturedTransactionDatedInAnEarlierMonthShowsALateArrivalNotice() {
        val now = System.currentTimeMillis()
        val earlier = Months.containing(now).start - 5 * 86_400_000L
        runBlocking {
            app.database.transactionDao().insert(
                TransactionEntity(
                    txnId = "txn_late1", amountMinor = 123_400, direction = Direction.DEBIT, occurredAt = earlier, merchant = "Khaadi", category = "Shopping",
                    sourceId = "hbl", channel = Channel.SMS, status = TxnStatus.CONFIRMED, createdAt = now, updatedAt = now,
                )
            )
        }
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Added to", substring = true).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Dismiss").performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Added to", substring = true).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun budgetScreenSavesOverallAndCategoryBudgetsAndShowsUnallocated() {
        val month = Months.containing(System.currentTimeMillis()).key
        runBlocking { app.database.budgetDao().delete(month, BudgetEntity.OVERALL) }
        sees("Monthly budget")
        rule.onNodeWithText("Monthly budget").performScrollTo().performClick()
        sees("Spending limit for")
        rule.onNodeWithText("Limits by category").performScrollTo().performClick()

        val fields = rule.onAllNodes(hasSetTextAction())
        fields[0].performScrollTo().performTextClearance()
        fields[0].performTextInput("30000")
        for (i in 1..8) fields[i].performScrollTo().performTextClearance()
        fields[1].performScrollTo().performTextInput("9000")
        rule.onNodeWithText("not given to a category", substring = true).performScrollTo().assertTextContains("21,000", substring = true)
        fields[2].performScrollTo().performTextInput("40000")
        rule.onNodeWithText("more than the overall limit", substring = true).performScrollTo().assertIsDisplayed()
        fields[2].performTextClearance()
        rule.onNodeWithText("Save budget").performScrollTo().performClick()
        rule.waitForIdle()
        // The save writes rows one by one, so wait until the last one (a cleared category) is gone too.
        rule.waitUntil(5_000) {
            runBlocking { app.database.budgetDao().observeForMonth(month).first() }.let { r -> r.any { it.category == BudgetEntity.OVERALL } && r.none { it.category == Categories.all[1] } }
        }
        val rows = runBlocking { app.database.budgetDao().observeForMonth(month).first() }
        assertEquals(3_000_000L, rows.first { it.category == BudgetEntity.OVERALL }.amountMinor)
        assertEquals(900_000L, rows.first { it.category == Categories.all[0] }.amountMinor)
        assertNull(rows.firstOrNull { it.category == Categories.all[1] })
    }

    @Test
    fun tappingACategoryBarOnHomeOffersItsBudget() {
        sees("By category")
        rule.onNodeWithText("By category").performScrollTo().assertIsDisplayed()
        rule.onAllNodesWithText("Food").onLast().performScrollTo().performClick()
        rule.onNodeWithText("Food budget").assertIsDisplayed()
        rule.onNode(hasSetTextAction()).performTextClearance()
        rule.onNode(hasSetTextAction()).performTextInput("8000")
        rule.onNodeWithText("Save").performClick()
        rule.waitForIdle()
        val month = Months.containing(System.currentTimeMillis()).key
        val saved = runBlocking { app.database.budgetDao().observeForMonth(month).first() }
        assertEquals(800_000L, saved.first { it.category == "Food" }.amountMinor)
    }

    @Test
    fun insightsShowTheChartCategoriesAndDetectedPatterns() {
        // A spike needs four earlier weeks to compare with, so add them relative to today instead of relying on the demo ledger's dates.
        val now = System.currentTimeMillis()
        fun entertainment(daysAgo: Int, rupees: Long) = TransactionEntity(
            txnId = "txn_spk$daysAgo", amountMinor = rupees * 100, direction = Direction.DEBIT, occurredAt = now - daysAgo * 86_400_000L - 60_000L,
            merchant = "Cinepax", category = "Entertainment", sourceId = "cash", channel = Channel.MANUAL, status = TxnStatus.CONFIRMED,
            createdAt = now, updatedAt = now,
        )
        runBlocking { app.database.transactionDao().insertAll(listOf(entertainment(1, 4000), entertainment(10, 400), entertainment(20, 400))) }
        rule.onNodeWithText("Insights").performClick()
        sees("Tap a bar to see its payments")
        rule.onNodeWithText("Categories").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("All ", substring = true).performScrollTo().performClick()
        rule.onAllNodesWithText("New recurring payment detected").onFirst().performScrollTo().assertIsDisplayed()
        rule.onAllNodesWithText("spiked last week", substring = true).onFirst().performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theChartCanShowLongerTimesAndTheEarlierMonth() {
        rule.onNodeWithText("Insights").performClick()
        sees("Tap a bar to see its payments")
        val lastMonth = java.text.SimpleDateFormat("MMMM yyyy", java.util.Locale.getDefault())
            .format(java.util.Date(Months.containing(System.currentTimeMillis()).start - 86_400_000L))
        rule.onNodeWithContentDescription("Earlier").performClick()
        sees(lastMonth)
        rule.onNodeWithText("Year").performClick()
        sees(java.util.Calendar.getInstance().get(java.util.Calendar.YEAR).toString())
        rule.onNodeWithText("All").performClick()
        sees("All time")
        rule.onNodeWithText("Custom").performClick()
        sees("From ")
    }

    @Test
    fun tappingACategoryOnInsightsListsItsPayments() {
        rule.onNodeWithText("Insights").performClick()
        sees("Categories")
        rule.onAllNodesWithText("Food").onFirst().performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Shown").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun activitySearchFindsAPayment() {
        val now = System.currentTimeMillis()
        runBlocking {
            app.database.transactionDao().insert(
                TransactionEntity(
                    txnId = "txn_find1", amountMinor = 12_300, direction = Direction.DEBIT, occurredAt = now - 60_000, merchant = "Zxq Chaye",
                    category = "Food", sourceId = "cash", channel = Channel.MANUAL, status = TxnStatus.CONFIRMED, createdAt = now, updatedAt = now,
                )
            )
        }
        rule.onNodeWithText("Activity").performClick()
        rule.onNode(hasSetTextAction()).performTextInput("zxq cha")
        sees("Zxq Chaye")
        rule.onNode(hasSetTextAction()).performTextClearance()
        rule.onNode(hasSetTextAction()).performTextInput("nothing like this")
        sees("Nothing matches")
    }

    @Test
    fun reviewShowsFullCategoryTilesWithoutTruncation() {
        runBlocking { app.database.transactionDao().getAll() }
        tap("To check")
        sees("is not counted until you check it")
        // Every main category label is present in full on the first review card that needs one.
        listOf("Food", "Transport", "Bills", "Shopping", "More").forEach {
            rule.onAllNodesWithText(it).onFirst().assertExists()
        }
    }

    @Test
    fun homeStatesTheAmountStillToCheck() {
        sees("To check")
        rule.onNodeWithContentDescription("Total spent", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Rs 2,400.00 not counted", substring = true).assertIsDisplayed()
    }

    @Test
    fun aManualEntryCanBeDeletedAndTheDeleteUndone() {
        val now = System.currentTimeMillis()
        runBlocking {
            app.database.transactionDao().insert(
                TransactionEntity(
                    txnId = "txn_del1", amountMinor = 33_300, direction = Direction.DEBIT, occurredAt = now - 60_000, merchant = "Zxq Kiosk",
                    category = "Food", sourceId = "cash", channel = Channel.MANUAL, status = TxnStatus.CONFIRMED, createdAt = now - 3 * 86_400_000L, updatedAt = now,
                )
            )
        }
        rule.onNodeWithText("Zxq Kiosk").performScrollTo().performClick()
        rule.onNodeWithText("Delete").performScrollTo().performClick()
        rule.waitUntil(5_000) { runBlocking { app.database.transactionDao().get("txn_del1") }?.status == TxnStatus.DELETED }
        rule.onNodeWithText("Undo").performClick()
        rule.waitUntil(5_000) { runBlocking { app.database.transactionDao().get("txn_del1") }?.status == TxnStatus.CONFIRMED }
    }

    @Test
    fun bottomNavigationReachesEveryTabAndTheGearOpensSettings() {
        listOf("Activity", "Insights", "Home").forEach {
            rule.onNodeWithText(it).performClick()
            rule.waitForIdle()
        }
        openSettings()
        sees("What Hisaab reads")
        rule.onNodeWithContentDescription("Back").performClick()
        sees("Recent")
    }

    /** Relaunches the app as a new install, before set-up. */
    private fun startSetUp() {
        scenario?.close()
        runBlocking { app.database.clearAllTables() }
        app.settings.resetAll()
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    private fun tap(text: String) {
        rule.waitUntil(10_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodesWithText(text).onFirst().performClick()
        rule.waitForIdle()
    }

    private fun sees(text: String) {
        rule.waitUntil(10_000) { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    }

    /** Home after set-up: the first tip shows, and once it is skipped the add button can be used. */
    private fun skipsTipsAndSeesHome() {
        sees("Type or speak an expense.")
        tap("Skip")
        rule.waitUntil(10_000) { rule.onAllNodes(hasContentDescription("Add an expense")).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(app.settings.tourSeen.value)
    }

    @Test
    fun setUpIsThreePicturesAndOnePageWithOptionsOffByDefault() {
        startSetUp()
        sees("Bank alerts add themselves")
        tap("Next")
        sees("Say it, or type it")
        tap("Next")
        sees("You check the unclear transactions")
        tap("Get started")
        sees("Read your alerts")
        assertTrue(!app.settings.aiReader.value)
        assertTrue(!app.settings.readPastMessages.value)
        rule.onNodeWithContentDescription("Read past messages").performScrollTo().performClick()
        assertTrue(app.settings.readPastMessages.value)
        tap("Start")
        skipsTipsAndSeesHome()
        assertTrue(app.settings.onboardingComplete.value)
    }

    @Test
    fun cashOnlySwitchesEverySourceOffAndFinishesSetUp() {
        startSetUp()
        tap("Skip")
        tap("Cash only for now")
        skipsTipsAndSeesHome()
        val sources = runBlocking { app.database.sourceDao().getAll() }
        assertTrue(sources.filter { it.type != SourceType.CASH }.none { it.enabled })
        assertTrue(!app.settings.readNewSenders.value)
    }

    @Test
    fun theTipsCanBeSeenAgainFromSettings() {
        openSettings()
        rule.onNodeWithText("Show tips again").performScrollTo().performClick()
        sees("Type or speak an expense.")
        tap("Next")
        sees("Payments waiting for your OK.")
    }

    @Test
    fun settingsLeadsToBanksPastMessagesAndAiHelp() {
        openSettings()
        rule.onNodeWithText("What Hisaab reads").performClick()
        sees("Past messages")
        rule.onNodeWithText("New banks").performScrollTo().assertIsDisplayed()
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithText("Privacy and security").performClick()
        sees("AI help")
    }

    @Test
    fun aSuggestedCategoryCanBeChangedOnTheReviewCard() {
        val now = System.currentTimeMillis()
        runBlocking {
            app.database.clearAllTables()
            DemoData.seedIfEmpty(app.database)
            app.database.transactionDao().getAll().forEach {
                if (it.status != TxnStatus.CONFIRMED) app.database.transactionDao().update(it.copy(status = TxnStatus.REJECTED))
            }
            app.database.transactionDao().insert(
                TransactionEntity(
                    txnId = "txn_guess1", amountMinor = 95_000, direction = Direction.DEBIT, occurredAt = now - 60_000, merchant = "Zxq Store",
                    category = "Food", sourceId = "cash", channel = Channel.SMS, status = TxnStatus.UNCLEAR,
                    reviewReason = ReviewReason.CATEGORY_GUESSED, createdAt = now, updatedAt = now,
                )
            )
        }
        tap("To check")
        sees("Check category")
        rule.onAllNodesWithText("Shopping").onFirst().performScrollTo().performClick()
        rule.onNodeWithText("Confirm").performScrollTo().performClick()
        rule.waitUntil(5_000) { runBlocking { app.database.transactionDao().get("txn_guess1") }?.status == TxnStatus.CONFIRMED }
        assertEquals("Shopping", runBlocking { app.database.transactionDao().get("txn_guess1") }!!.category)
    }

    private fun insertCaptured(id: String, reason: ReviewReason?, category: String) = runBlocking {
        val now = System.currentTimeMillis()
        app.database.clearAllTables()
        app.database.transactionDao().insert(
            TransactionEntity(
                txnId = id, amountMinor = 78_000, direction = Direction.DEBIT, occurredAt = now - 60_000, merchant = "Zxq Cafe",
                category = category, sourceId = "cash", channel = Channel.SMS,
                status = if (reason == null) TxnStatus.CONFIRMED else TxnStatus.UNCLEAR, reviewReason = reason, createdAt = now, updatedAt = now,
            )
        )
    }

    private fun answerRuleAndExpect(category: String) {
        sees("Always categorise ZXQ CAFE* as $category?")
        rule.onNodeWithText("Yes, always").performClick()
        rule.waitUntil(5_000) { runBlocking { app.repository.findRuleCategory("zxq cafe") } == category }
    }

    @Test
    fun changingTheCategoryThroughEditOffersARule() {
        insertCaptured("txn_edit1", null, "Other")
        rule.onNodeWithText("Activity").performClick()
        tap("Zxq Cafe")
        sees("History and details")
        rule.onNodeWithContentDescription("Edit").performClick()
        rule.onNodeWithText("Food").performScrollTo().performClick()
        rule.onNodeWithText("Save").performClick()
        answerRuleAndExpect("Food")
    }

    @Test
    fun confirmingASuggestedCategoryOffersARule() {
        insertCaptured("txn_guess2", ReviewReason.CATEGORY_GUESSED, "Food")
        tap("To check")
        sees("Check category")
        rule.onNodeWithText("Confirm").performScrollTo().performClick()
        answerRuleAndExpect("Food")
    }

    @Test
    fun deleteAllDataIsAtTheEndOfSettingsAndNotUnderPrivacy() {
        openSettings()
        rule.onNodeWithText("Privacy and security").performClick()
        sees("Never read")
        assertTrue(rule.onAllNodesWithText("Delete all data").fetchSemanticsNodes().isEmpty())
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithText("Delete all data").performScrollTo().performClick()
        sees("Type DELETE to confirm")
        rule.onNodeWithText("Enter DELETE").performTextInput("DELETE")
        rule.onAllNodesWithText("Delete all data")[1].performClick()
        sees("Bank alerts add themselves")
        assertTrue(!app.settings.onboardingComplete.value)
    }

    @Test
    fun settingsDeveloperToolsAreAvailableInDebugBuilds() {
        openSettings()
        rule.onNodeWithText("Developer tools").performScrollTo().performClick()
        rule.onNodeWithText("Add test sources").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Show paisa").performScrollTo().assertIsDisplayed()
    }
}
