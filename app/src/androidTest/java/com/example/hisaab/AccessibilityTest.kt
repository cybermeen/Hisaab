package com.example.hisaab

import android.os.Build
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import com.example.hisaab.data.seed.DemoData
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Android's automatic accessibility checks (labels, touch target size, text contrast) on each main screen.
 * The checks need Android 14 or later.
 */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
class AccessibilityTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<HisaabApplication>()
    private var scenario: ActivityScenario<MainActivity>? = null

    private fun launch(onboarded: Boolean) = runBlocking {
        app.database.clearAllTables()
        if (onboarded) {
            DemoData.seedIfEmpty(app.database)
            app.settings.setOnboardingComplete(true)
            app.settings.setTourSeen(true)
        } else app.settings.resetAll()
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @Before
    fun checkEveryScreen() = rule.enableAccessibilityChecks()

    @After
    fun tearDown() { scenario?.close() }

    private fun sees(text: String) = rule.waitUntil(10_000) { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    private fun check() {
        rule.waitForIdle()
        rule.onRoot().tryPerformAccessibilityChecks()
    }

    private fun tap(text: String) {
        sees(text)
        rule.onAllNodesWithText(text).onFirst().performClick()
        rule.waitForIdle()
    }

    private fun tapIcon(description: String) {
        rule.onNodeWithContentDescription(description).performClick()
        rule.waitForIdle()
    }

    @Test
    fun setUp() {
        launch(onboarded = false)
        sees("Bank alerts add themselves")
        check()
        tap("Skip")
        sees("Read your alerts")
        check()
    }

    @Test
    fun theThreeTabs() {
        launch(onboarded = true)
        sees("Recent")
        check()
        tap("Activity")
        sees("Spent this month")
        check()
        tap("Insights")
        sees("Categories")
        check()
    }

    @Test
    fun addingAnExpense() {
        launch(onboarded = true)
        sees("Recent")
        tapIcon("Add an expense")
        sees("Quick type")
        tap("Type")
        sees("Add cash expense")
        check()
        tapIcon("Back")
        tapIcon("Add an expense")
        tap("Speak")
        sees("Say it like this")
        check()
    }

    @Test
    fun checkingPayments() {
        launch(onboarded = true)
        tap("To check")
        sees("is not counted until you check it")
        check()
    }

    @Test
    fun settingsPages() {
        launch(onboarded = true)
        sees("Recent")
        tapIcon("Settings")
        sees("What Hisaab reads")
        check()
        tap("What Hisaab reads")
        sees("Pause reading")
        check()
        tapIcon("Back")
        rule.onNodeWithText("Privacy and security").performClick()
        sees("Never read")
        check()
    }
}
