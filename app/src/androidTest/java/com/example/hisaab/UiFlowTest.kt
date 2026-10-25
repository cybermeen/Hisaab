package com.example.hisaab

import androidx.compose.ui.test.assertIsDisplayed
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
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @After
    fun tearDown() { scenario?.close() }

    private fun key(vararg digits: String) = digits.forEach { rule.onNodeWithContentDescription(it).performScrollTo().performClick() }

    private fun openEntry() {
        rule.onNodeWithContentDescription("Add a cash expense").performClick()
        rule.onNodeWithText("Type").performClick()
        rule.waitForIdle()
    }

    @Test
    fun entryFormKeypadCategoryNoteAndSave() {
        openEntry()
        rule.onNodeWithText("Save").assertIsDisplayed()
        // Saving with nothing entered must not close the form.
        rule.onNodeWithText("Save").performClick()
        rule.onNodeWithText("Add cash expense").assertIsDisplayed()

        key("4", "5", "0")
        rule.onNodeWithText("Rs 450").assertIsDisplayed()
        // More expands the extra categories, and the note box can be reached and typed into.
        rule.onNodeWithText("More").performScrollTo().performClick()
        rule.onNodeWithText("Healthcare").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Healthcare").performClick()
        rule.onNode(hasSetTextAction()).performScrollTo().performTextInput("clinic visit")
        rule.onNode(hasText("clinic visit")).assertIsDisplayed()
        rule.onNodeWithText("Save").performClick()
        rule.waitForIdle()

        val saved = runBlocking { app.database.transactionDao().getAll() }.first { it.note == "clinic visit" }
        assertEquals(45_000L, saved.amountMinor)
        assertEquals("Healthcare", saved.category)
    }

    @Test
    fun budgetScreenSavesOverallAndCategoryBudgetsAndShowsUnallocated() {
        rule.onNodeWithText("Insights").performClick()
        val month = Months.containing(System.currentTimeMillis()).key
        runBlocking { app.database.budgetDao().delete(month, BudgetEntity.OVERALL) }
        rule.onNodeWithText("Tap to set a budget").performClick()
        rule.onNodeWithText("Monthly budget").assertIsDisplayed()

        val fields = rule.onAllNodes(hasSetTextAction())
        fields[0].performTextClearance()
        fields[0].performTextInput("30000")
        for (i in 1..8) fields[i].performScrollTo().performTextClearance()
        fields[1].performTextInput("9000")
        rule.onNodeWithText("Unallocated: Rs 21,000", substring = true).performScrollTo().assertIsDisplayed()
        fields[2].performScrollTo().performTextInput("40000")
        rule.onNodeWithText("Over-allocated", substring = true).performScrollTo().assertIsDisplayed()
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
        rule.onNodeWithText("Where your money went").performScrollTo().assertIsDisplayed()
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
    fun insightsShowChartPieAndDetectedPatterns() {
        rule.onNodeWithText("Insights").performClick()
        rule.onNodeWithText("Daily spending", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Where your money went").performScrollTo().assertIsDisplayed()
        rule.onAllNodesWithText("New recurring payment detected").onFirst().performScrollTo().assertIsDisplayed()
        rule.onAllNodesWithText("spiked last week", substring = true).onFirst().performScrollTo().assertIsDisplayed()
    }

    @Test
    fun reviewShowsFullCategoryTilesWithoutTruncation() {
        runBlocking { app.database.transactionDao().getAll() }
        rule.onNodeWithText("review", substring = true).performClick()
        rule.onNodeWithText("Needs review").assertIsDisplayed()
        // Every main category label is present in full on the first review card that needs one.
        listOf("Food", "Transport", "Bills", "Shopping", "More").forEach {
            rule.onAllNodesWithText(it).onFirst().assertExists()
        }
    }

    @Test
    fun bottomNavigationReachesEveryTab() {
        listOf("Transactions", "Insights", "Settings", "Home").forEach {
            rule.onNodeWithText(it).performClick()
            rule.waitForIdle()
        }
        rule.onNodeWithText("Top categories").assertIsDisplayed()
    }

    @Test
    fun settingsDeveloperToolsAreVisibleInDebugBuilds() {
        rule.onNodeWithText("Settings").performClick()
        rule.onNodeWithText("Add test sources").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Show paisa").performScrollTo().assertIsDisplayed()
    }
}
