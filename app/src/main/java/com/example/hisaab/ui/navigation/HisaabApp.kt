package com.example.hisaab.ui.navigation

import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.Alignment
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
import com.example.hisaab.ui.components.AppIcons
import com.example.hisaab.ui.components.UndoToast
import com.example.hisaab.ui.screens.budget.BudgetScreen
import com.example.hisaab.ui.screens.detail.DetailScreen
import com.example.hisaab.ui.screens.entry.EntryScreen
import com.example.hisaab.ui.screens.insights.InsightsScreen
import com.example.hisaab.ui.screens.review.ClashScreen
import com.example.hisaab.ui.screens.review.ReviewScreen
import com.example.hisaab.ui.screens.transactions.TransactionsScreen
import com.example.hisaab.ui.screens.capture.CaptureHealthScreen
import com.example.hisaab.ui.screens.home.HomeScreen
import com.example.hisaab.ui.screens.onboarding.BackgroundActivityScreen
import com.example.hisaab.ui.screens.onboarding.FirstSyncScreen
import com.example.hisaab.ui.screens.onboarding.NotificationAccessScreen
import com.example.hisaab.ui.screens.onboarding.SmsPermissionScreen
import com.example.hisaab.ui.screens.onboarding.SourcesScreen
import com.example.hisaab.ui.screens.onboarding.WelcomeScreen
import com.example.hisaab.ui.screens.privacy.PrivacyScreen
import com.example.hisaab.ui.screens.settings.RulesScreen
import com.example.hisaab.ui.screens.settings.SettingsScreen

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
    const val SOURCES = "onboarding/sources"
    const val SMS = "onboarding/sms"
    const val NOTIFICATIONS = "onboarding/notifications"
    const val BACKGROUND = "onboarding/background"
    const val SYNC = "onboarding/sync"

    const val ENTRY = "entry?txnId={txnId}&category={category}"
    const val DETAIL = "detail/{txnId}"
    const val REVIEW = "review"
    const val CLASH = "clash/{groupId}"
    const val CAPTURE_HEALTH = "capture_health"
    const val BUDGET = "budget"
    const val PRIVACY = "privacy"
    const val RULES = "rules"

    fun entry(txnId: String? = null, category: String? = null): String {
        val parts = listOfNotNull(txnId?.let { "txnId=$it" }, category?.let { "category=$it" })
        return "entry" + if (parts.isEmpty()) "" else "?" + parts.joinToString("&")
    }

    fun detail(txnId: String) = "detail/$txnId"
    fun clash(groupId: String) = "clash/$groupId"
}

@Composable
fun HisaabApp() {
    val app = LocalContext.current.applicationContext as HisaabApplication
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val showBottomBar = TopLevelDestination.entries.any { top -> currentDestination?.hierarchy?.any { it.route == top.route } == true }
    val toast by app.undo.toast.collectAsStateWithLifecycle()
    val startDestination = remember { if (app.settings.onboardingComplete.value) TopLevelDestination.Home.route else Routes.WELCOME }

    // Permissions can change in Android's settings while Hisaab is in the background; check again on return.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { app.captureMonitor.refresh() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    TopLevelDestination.entries.forEach { destination ->
                        val selected = currentDestination?.hierarchy?.any { it.route == destination.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navController.switchTab(destination.route) },
                            icon = { Icon(destination.icon, contentDescription = destination.label) },
                            label = { Text(destination.label, style = MaterialTheme.typography.labelMedium) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            NavHost(navController = navController, startDestination = startDestination) {
                appGraph(navController)
            }
            toast?.let {
                UndoToast(
                    state = it,
                    onUndo = app.undo::undo,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 16.dp, end = if (showBottomBar) 88.dp else 16.dp, bottom = 16.dp),
                )
            }
        }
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
    // Onboarding (S1 to S6)
    composable(Routes.WELCOME) { WelcomeScreen(onGetStarted = { nav.navigate(Routes.SOURCES) }) }
    composable(Routes.SOURCES) {
        SourcesScreen(
            onBack = { nav.popBackStack() },
            onContinue = { hasBank, hasWallet ->
                nav.navigate(if (hasBank) Routes.SMS else if (hasWallet) Routes.NOTIFICATIONS else Routes.BACKGROUND)
            },
        )
    }
    composable(Routes.SMS) {
        // Banks were chosen, so the next step is notifications only if a wallet was too.
        val vm = com.example.hisaab.ui.screens.onboarding.onboardingViewModel()
        SmsPermissionScreen(
            onBack = { nav.popBackStack() },
            onNext = { nav.navigate(if (vm.hasWallet) Routes.NOTIFICATIONS else Routes.BACKGROUND) },
        )
    }
    composable(Routes.NOTIFICATIONS) {
        NotificationAccessScreen(
            onBack = { nav.popBackStack() },
            onNext = { nav.navigate(Routes.BACKGROUND) },
            onPrivacy = { nav.navigate(Routes.PRIVACY) },
        )
    }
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
            onReviewClick = { nav.navigate(Routes.REVIEW) },
            onViewAllClick = { nav.switchTab(TopLevelDestination.Transactions.route) },
            onCaptureStatusClick = { nav.navigate(Routes.CAPTURE_HEALTH) },
            onTransactionClick = { nav.navigate(Routes.detail(it)) },
            onBudgetClick = { nav.navigate(Routes.BUDGET) },
        )
    }
    composable(TopLevelDestination.Transactions.route) {
        TransactionsScreen(
            onTransactionClick = { nav.navigate(Routes.detail(it)) },
            onReviewClick = { nav.navigate(Routes.REVIEW) },
            onAddClick = { nav.navigate(Routes.entry()) },
        )
    }
    composable(TopLevelDestination.Insights.route) { InsightsScreen(onBudget = { nav.navigate(Routes.BUDGET) }) }
    composable(TopLevelDestination.Settings.route) {
        SettingsScreen(
            onBudget = { nav.navigate(Routes.BUDGET) },
            onPrivacy = { nav.navigate(Routes.PRIVACY) },
            onCaptureHealth = { nav.navigate(Routes.CAPTURE_HEALTH) },
            onRules = { nav.navigate(Routes.RULES) },
            onSources = { nav.navigate(Routes.SOURCES) },
        )
    }

    // Secondary screens
    composable(Routes.PRIVACY) {
        PrivacyScreen(onBack = { nav.popBackStack() }, onDeleted = { nav.navigate(Routes.WELCOME) { popUpTo(0) } })
    }
    composable(Routes.CAPTURE_HEALTH) { CaptureHealthScreen(onBack = { nav.popBackStack() }) }
    composable(Routes.RULES) { RulesScreen(onBack = { nav.popBackStack() }) }
    composable(Routes.BUDGET) { BudgetScreen(onBack = { nav.popBackStack() }) }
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
        ),
    ) { entry ->
        EntryScreen(
            txnId = entry.arguments?.getString("txnId"),
            category = entry.arguments?.getString("category"),
            onDone = { nav.popBackStack() },
        )
    }
}
