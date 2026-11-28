package com.example.hisaab.ui.navigation

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.WindowInsets
import com.example.hisaab.ui.theme.TealMint
import com.example.hisaab.ui.theme.BarDark
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import android.net.Uri
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.hisaab.HisaabApplication
import com.example.hisaab.MainActivity
import com.example.hisaab.ui.components.AppIcons
import com.example.hisaab.ui.components.RulePromptSheet
import com.example.hisaab.ui.components.UndoToast
import com.example.hisaab.ui.screens.budget.BudgetScreen
import com.example.hisaab.ui.screens.detail.DetailScreen
import com.example.hisaab.ui.screens.entry.EntryScreen
import com.example.hisaab.ui.screens.voice.VoiceScreen
import com.example.hisaab.ui.screens.entry.EntryViewModel
import com.example.hisaab.ui.screens.insights.InsightsScreen
import com.example.hisaab.ui.screens.review.ClashScreen
import com.example.hisaab.ui.screens.review.ReviewScreen
import com.example.hisaab.ui.screens.transactions.TransactionsScreen
import com.example.hisaab.ui.screens.capture.CaptureHealthScreen
import com.example.hisaab.ui.screens.home.HomeScreen
import com.example.hisaab.ui.screens.home.UnreadableInfo
import com.example.hisaab.ui.screens.onboarding.AiReaderScreen
import com.example.hisaab.ui.screens.onboarding.BackgroundActivityScreen
import com.example.hisaab.ui.screens.onboarding.ChooseSourcesScreen
import com.example.hisaab.ui.screens.onboarding.FirstSyncScreen
import com.example.hisaab.ui.screens.onboarding.NotificationAccessScreen
import com.example.hisaab.ui.screens.onboarding.SmsPermissionScreen
import com.example.hisaab.ui.screens.onboarding.WelcomeScreen
import com.example.hisaab.ui.screens.privacy.PrivacyScreen
import com.example.hisaab.ui.screens.settings.RulesScreen
import com.example.hisaab.ui.screens.settings.SettingsScreen
import com.example.hisaab.ui.screens.sources.SourcesScreen

/** The four tabs of the bottom bar, as drawn in the Figma. */
enum class TopLevelDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    Home("home", "Home", Icons.Outlined.Home),
    Transactions("transactions", "Transactions", Icons.Outlined.FormatListBulleted),
    Insights("insights", "Insights", AppIcons.Insights),
    Settings("settings", "Settings", Icons.Outlined.Settings),
}

object Routes {
    const val WELCOME = "onboarding/welcome"
    const val CHOOSE_SOURCES = "onboarding/sources"
    const val AI_READER = "onboarding/ai"
    const val SMS = "onboarding/sms"
    const val NOTIFICATIONS = "onboarding/notifications"
    const val BACKGROUND = "onboarding/background"
    const val SYNC = "onboarding/sync"

    const val ENTRY = "entry?txnId={txnId}&category={category}&amount={amount}&note={note}&at={at}&source={source}"
    const val DETAIL = "detail/{txnId}"
    const val VOICE = "voice"
    const val REVIEW = "review"
    const val CLASH = "clash/{groupId}"
    const val CAPTURE_HEALTH = "capture_health"
    const val BUDGET = "budget?month={month}"
    const val PRIVACY = "privacy"
    const val RULES = "rules"
    const val SOURCES = "sources"

    fun entry(txnId: String? = null, category: String? = null, prefill: UnreadableInfo? = null): String {
        val parts = listOfNotNull(
            txnId?.let { "txnId=$it" },
            category?.let { "category=${Uri.encode(it)}" },
            prefill?.amountMinor?.let { "amount=$it" },
            prefill?.merchant?.let { "note=${Uri.encode(it)}" },
            prefill?.messageAt?.let { "at=$it" },
            prefill?.sourceId?.let { "source=${Uri.encode(it)}" },
        )
        return "entry" + if (parts.isEmpty()) "" else "?" + parts.joinToString("&")
    }

    fun budget(monthKey: String? = null) = "budget" + (monthKey?.let { "?month=$it" } ?: "")

    fun detail(txnId: String) = "detail/$txnId"
    fun clash(groupId: String) = "clash/$groupId"
}

@Composable
fun HisaabApp(openTarget: String? = null, onOpenHandled: () -> Unit = {}) {
    val app = LocalContext.current.applicationContext as HisaabApplication
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val showBottomBar = TopLevelDestination.entries.any { top -> currentDestination?.hierarchy?.any { it.route == top.route } == true }
    val toast by app.undo.toast.collectAsStateWithLifecycle()
    val rulePrompt by app.rulePrompts.prompt.collectAsStateWithLifecycle()
    val startDestination = remember { if (app.settings.onboardingComplete.value) TopLevelDestination.Home.route else Routes.WELCOME }

    // A tap on the home-screen widget opens the expense form or voice entry once setup is done.
    LaunchedEffect(openTarget, backStackEntry != null) {
        // The screens are not set up until the first back stack entry exists.
        if (openTarget != null && backStackEntry != null) {
            if (app.settings.onboardingComplete.value) {
                navController.navigate(if (openTarget == MainActivity.OPEN_VOICE) Routes.VOICE else Routes.entry())
            }
            onOpenHandled()
        }
    }

    // Permissions can change in Android's settings while Hisaab is in the background; check again on return.
    // Also read any bank SMS that arrived while Android had stopped the app (NFR5). Replays are recognised and skipped.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        app.captureMonitor.refresh()
        if (app.settings.onboardingComplete.value) {
            app.applicationScope.launch {
                runCatching { app.captureEngine.catchUp() }
                // Installs from before the history read, or SMS access granted later, get it on the next open.
                runCatching { app.captureEngine.backfillOnce() }.getOrNull()?.let { added ->
                    if (added > 0) app.undo.show("Read $added older transaction${if (added == 1) "" else "s"} for Insights.")
                }
            }
        }
    }

    // Screens with the dark title bar extend it under the status bar; Home and setup stay light.
    val route = currentDestination?.route
    val darkTop = route != null && route != TopLevelDestination.Home.route && !route.startsWith("onboarding/")
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !darkTop
        controller.isAppearanceLightNavigationBars = false
    }

    Box(Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(containerColor = BarDark) {
                    TopLevelDestination.entries.forEach { destination ->
                        val selected = currentDestination?.hierarchy?.any { it.route == destination.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navController.switchTab(destination.route) },
                            icon = { Icon(destination.icon, contentDescription = destination.label) },
                            label = { Text(destination.label, style = MaterialTheme.typography.labelMedium) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = BarDark,
                                selectedTextColor = TealMint,
                                indicatorColor = TealMint,
                                unselectedIconColor = Color.White.copy(alpha = 0.78f),
                                unselectedTextColor = Color.White.copy(alpha = 0.78f),
                            ),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        // The Undo message takes its own space under the screen, so it never covers a button such as Save.
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            Box(Modifier.weight(1f)) {
                NavHost(navController = navController, startDestination = startDestination) {
                    appGraph(navController)
                }
            }
            toast?.let {
                UndoToast(state = it, onUndo = app.undo::undo, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
        }
    }
    if (darkTop) {
        Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(BarDark))
    }
    rulePrompt?.let { RulePromptSheet(it, app.rulePrompts::answer, app.rulePrompts::dismiss) }
    }
}

private fun NavHostController.switchTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private fun androidx.navigation.NavGraphBuilder.appGraph(nav: NavHostController) {
    // Onboarding: welcome, banks and wallets, SMS, notifications, AI reader, background activity, first sync
    composable(Routes.WELCOME) { WelcomeScreen(onGetStarted = { nav.navigate(Routes.CHOOSE_SOURCES) }) }
    composable(Routes.CHOOSE_SOURCES) {
        ChooseSourcesScreen(
            onBack = { nav.popBackStack() },
            onNext = { nav.navigate(Routes.SMS) },
            onCashOnly = { nav.navigate(TopLevelDestination.Home.route) { popUpTo(0) } },
        )
    }
    composable(Routes.SMS) {
        SmsPermissionScreen(
            onBack = { nav.popBackStack() },
            onNext = { nav.navigate(Routes.NOTIFICATIONS) },
        )
    }
    composable(Routes.NOTIFICATIONS) {
        NotificationAccessScreen(
            onBack = { nav.popBackStack() },
            onNext = { nav.navigate(Routes.AI_READER) },
            onPrivacy = { nav.navigate(Routes.PRIVACY) },
        )
    }
    composable(Routes.AI_READER) { AiReaderScreen(onBack = { nav.popBackStack() }, onNext = { nav.navigate(Routes.BACKGROUND) }) }
    composable(Routes.BACKGROUND) { BackgroundActivityScreen(onBack = { nav.popBackStack() }, onNext = { nav.navigate(Routes.SYNC) }) }
    composable(Routes.SYNC) {
        FirstSyncScreen(
            onBack = { nav.popBackStack() },
            onDone = { nav.navigate(TopLevelDestination.Home.route) { popUpTo(0) } },
        )
    }

    // Tabs
    composable(TopLevelDestination.Home.route) {
        HomeScreen(
            onAddType = { category -> nav.navigate(Routes.entry(category = category)) },
            onAddSpeak = { nav.navigate(Routes.VOICE) },
            onReviewClick = { nav.navigate(Routes.REVIEW) },
            onViewAllClick = { nav.switchTab(TopLevelDestination.Transactions.route) },
            onCaptureStatusClick = { nav.navigate(Routes.CAPTURE_HEALTH) },
            onTransactionClick = { nav.navigate(Routes.detail(it)) },
            onBudgetClick = { nav.navigate(Routes.budget()) },
            onTotalClick = { nav.switchTab(TopLevelDestination.Insights.route) },
            onAddUnreadable = { nav.navigate(Routes.entry(prefill = it)) },
        )
    }
    composable(TopLevelDestination.Transactions.route) {
        TransactionsScreen(
            onTransactionClick = { nav.navigate(Routes.detail(it)) },
            onReviewClick = { nav.navigate(Routes.REVIEW) },
            onAddClick = { nav.navigate(Routes.entry()) },
        )
    }
    composable(TopLevelDestination.Insights.route) { InsightsScreen(onBudget = { nav.navigate(Routes.budget(it)) }) }
    composable(TopLevelDestination.Settings.route) {
        SettingsScreen(
            onBudget = { nav.navigate(Routes.budget()) },
            onPrivacy = { nav.navigate(Routes.PRIVACY) },
            onCaptureHealth = { nav.navigate(Routes.CAPTURE_HEALTH) },
            onRules = { nav.navigate(Routes.RULES) },
            onSources = { nav.navigate(Routes.SOURCES) },
            onDeleted = { nav.navigate(Routes.WELCOME) { popUpTo(0) } },
        )
    }

    // Secondary screens
    composable(Routes.PRIVACY) { PrivacyScreen(onBack = { nav.popBackStack() }) }
    composable(Routes.SOURCES) { SourcesScreen(onBack = { nav.popBackStack() }) }
    composable(Routes.CAPTURE_HEALTH) { CaptureHealthScreen(onBack = { nav.popBackStack() }) }
    composable(Routes.RULES) { RulesScreen(onBack = { nav.popBackStack() }) }
    composable(Routes.VOICE) { VoiceScreen(onDone = { nav.popBackStack() }, onBack = { nav.popBackStack() }) }
    composable(Routes.BUDGET, arguments = listOf(navArgument("month") { type = NavType.StringType; nullable = true; defaultValue = null })) { entry ->
        BudgetScreen(monthKey = entry.arguments?.getString("month"), onBack = { nav.popBackStack() })
    }
    composable(Routes.REVIEW) {
        ReviewScreen(
            onBack = { nav.popBackStack() },
            onEdit = { nav.navigate(Routes.detail(it)) },
            onCompare = { nav.navigate(Routes.clash(it)) },
        )
    }
    composable(Routes.CLASH, arguments = listOf(navArgument("groupId") { type = NavType.StringType })) { entry -> ClashScreen(entry.arguments?.getString("groupId").orEmpty(), onBack = { nav.popBackStack() }) }
    composable(Routes.DETAIL, arguments = listOf(navArgument("txnId") { type = NavType.StringType })) { entry ->
        DetailScreen(
            txnId = entry.arguments?.getString("txnId").orEmpty(),
            onBack = { nav.popBackStack() },
            onEdit = { nav.navigate(Routes.entry(txnId = it)) },
            onOpenMerged = { nav.navigate(Routes.detail(it)) },
        )
    }
    composable(
        Routes.ENTRY,
        arguments = listOf(
            navArgument("txnId") { type = NavType.StringType; nullable = true; defaultValue = null },
            navArgument("category") { type = NavType.StringType; nullable = true; defaultValue = null },
            navArgument("amount") { type = NavType.StringType; nullable = true; defaultValue = null },
            navArgument("note") { type = NavType.StringType; nullable = true; defaultValue = null },
            navArgument("at") { type = NavType.StringType; nullable = true; defaultValue = null },
            navArgument("source") { type = NavType.StringType; nullable = true; defaultValue = null },
        ),
    ) { entry ->
        EntryScreen(
            txnId = entry.arguments?.getString("txnId"),
            category = entry.arguments?.getString("category"),
            prefill = entry.arguments?.let { args ->
                val amount = args.getString("amount")?.toLongOrNull()
                val note = args.getString("note")
                val at = args.getString("at")?.toLongOrNull()
                if (amount == null && note == null && at == null) null
                else EntryViewModel.Prefill(amount, note, at, args.getString("source"))
            },
            onDone = { nav.popBackStack() },
        )
    }
}
