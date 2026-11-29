package com.example.hisaab.ui.navigation

import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import com.example.hisaab.ui.theme.TealFill
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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
import com.example.hisaab.data.model.Categories
import com.example.hisaab.ui.components.AppIcons
import com.example.hisaab.ui.components.LocalBottomInset
import com.example.hisaab.ui.components.LocalTour
import com.example.hisaab.ui.components.RulePromptSheet
import com.example.hisaab.ui.components.LocalGlass
import com.example.hisaab.ui.components.glassSource
import dev.chrisbanes.haze.rememberHazeState
import com.example.hisaab.ui.components.TourOverlay
import com.example.hisaab.ui.components.TourState
import com.example.hisaab.ui.components.UndoToast
import com.example.hisaab.ui.components.glass
import com.example.hisaab.ui.components.homeTour
import com.example.hisaab.ui.components.pageTexture
import com.example.hisaab.ui.components.raised
import com.example.hisaab.ui.components.tourTarget
import com.example.hisaab.ui.screens.budget.BudgetScreen
import com.example.hisaab.ui.screens.detail.DetailScreen
import com.example.hisaab.ui.screens.entry.EntryScreen
import com.example.hisaab.ui.screens.entry.EntryViewModel
import com.example.hisaab.ui.screens.home.AddSheet
import com.example.hisaab.ui.screens.home.HomeScreen
import com.example.hisaab.ui.screens.home.UnreadableInfo
import com.example.hisaab.ui.screens.insights.InsightsScreen
import com.example.hisaab.ui.screens.onboarding.AllowScreen
import com.example.hisaab.ui.screens.onboarding.WelcomeScreen
import com.example.hisaab.ui.screens.privacy.PrivacyScreen
import com.example.hisaab.ui.screens.reads.ReadsScreen
import com.example.hisaab.ui.screens.review.ClashScreen
import com.example.hisaab.ui.screens.review.ReviewScreen
import com.example.hisaab.ui.screens.settings.RulesScreen
import com.example.hisaab.ui.screens.settings.SettingsScreen
import com.example.hisaab.ui.screens.sources.SourcesScreen
import com.example.hisaab.ui.screens.transactions.TransactionsScreen
import com.example.hisaab.ui.screens.voice.VoiceScreen
import com.example.hisaab.ui.theme.Ink
import com.example.hisaab.ui.theme.Teal
import com.example.hisaab.ui.theme.TealTint
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** The three tabs of the floating bar. Settings is the gear at the top of each of them. */
enum class TopLevelDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    Home("home", "Home", Icons.Outlined.Home),
    Activity("transactions", "Activity", Icons.Outlined.FormatListBulleted),
    Insights("insights", "Insights", AppIcons.Insights),
}

object Routes {
    const val WELCOME = "onboarding/welcome"
    const val ALLOW = "onboarding/allow"

    const val ENTRY = "entry?txnId={txnId}&category={category}&amount={amount}&note={note}&at={at}&source={source}"
    const val DETAIL = "detail/{txnId}"
    const val VOICE = "voice"
    const val REVIEW = "review"
    const val CLASH = "clash/{groupId}"
    const val SETTINGS = "settings"
    /** What Hisaab reads: permissions, banks and wallets, and whether reading works. */
    const val READS = "reads"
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

/** The height the floating tab bar covers, and the extra the Undo message adds above it. */
private val TabBarSpace = 96.dp
private val ToastSpace = 72.dp

@Composable
fun HisaabApp(openTarget: String? = null, onOpenHandled: () -> Unit = {}) {
    val app = LocalContext.current.applicationContext as HisaabApplication
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val tab = TopLevelDestination.entries.firstOrNull { top -> currentDestination?.hierarchy?.any { it.route == top.route } == true }
    val toast by app.undo.toast.collectAsStateWithLifecycle()
    val rulePrompt by app.rulePrompts.prompt.collectAsStateWithLifecycle()
    val onboarded by app.settings.onboardingComplete.collectAsStateWithLifecycle()
    val tourSeen by app.settings.tourSeen.collectAsStateWithLifecycle()
    val startDestination = remember { if (app.settings.onboardingComplete.value) TopLevelDestination.Home.route else Routes.WELCOME }
    var showAdd by rememberSaveable { mutableStateOf(false) }
    val tour = remember { TourState() }

    // The widget's + opens the add menu once setup is done. The form and voice entry can also be opened directly.
    LaunchedEffect(openTarget, backStackEntry != null) {
        // The screens are not set up until the first back stack entry exists.
        if (openTarget != null && backStackEntry != null) {
            if (app.settings.onboardingComplete.value) {
                when (openTarget) {
                    MainActivity.OPEN_ADD -> showAdd = true
                    MainActivity.OPEN_VOICE -> navController.navigate(Routes.VOICE)
                    else -> navController.navigate(Routes.entry())
                }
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

    // The first-time tips start a moment after Home appears, so what they point at is already in place.
    var tourReady by remember { mutableStateOf(false) }
    val tourWanted = onboarded && !tourSeen && tab == TopLevelDestination.Home && rulePrompt == null && !showAdd
    LaunchedEffect(tourWanted) {
        tourReady = false
        if (tourWanted) {
            delay(600)
            tourReady = true
        }
    }
    val touring = tourWanted && tourReady

    // The tab bar floats over whichever screen is showing and blurs it.
    val pageBehindTabs = rememberHazeState()
    CompositionLocalProvider(LocalTour provides tour) {
        Box(Modifier.fillMaxSize().pageTexture()) {
            // While a tip is showing, a screen reader only meets the tip.
            Scaffold(containerColor = Color.Transparent, modifier = if (touring) Modifier.clearAndSetSemantics {} else Modifier) { innerPadding ->
                Column(Modifier.fillMaxSize().padding(innerPadding)) {
                    Box(Modifier.weight(1f)) {
                        val inset = if (tab == null) 0.dp else TabBarSpace + if (toast != null) ToastSpace else 0.dp
                        CompositionLocalProvider(LocalBottomInset provides inset) {
                            NavHost(navController = navController, startDestination = startDestination, modifier = Modifier.fillMaxSize().glassSource(pageBehindTabs)) {
                                appGraph(navController, onAdd = { showAdd = true }, onAddCategory = { navController.navigate(Routes.entry(category = it)) })
                            }
                        }
                        if (tab != null) {
                            CompositionLocalProvider(LocalGlass provides pageBehindTabs) {
                                Column(Modifier.align(Alignment.BottomCenter)) {
                                    toast?.let { UndoToast(state = it, onUndo = app.undo::undo, modifier = Modifier.padding(horizontal = 16.dp)) }
                                    TabBar(tab, onTab = { navController.switchTab(it.route) }, onAdd = { showAdd = true })
                                }
                            }
                        }
                    }
                    // Away from the tabs the Undo message takes its own space, so it never covers a button such as Save.
                    if (tab == null) toast?.let {
                        UndoToast(state = it, onUndo = app.undo::undo, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                    }
                }
            }
            if (touring) TourOverlay(homeTour, onDone = { app.settings.setTourSeen(true) })
            rulePrompt?.let { RulePromptSheet(it, app.rulePrompts::answer, app.rulePrompts::dismiss) }
            if (showAdd) {
                val recent by remember { app.database.transactionDao().observeRecentCategories().map { used -> (used + Categories.all).distinct() } }
                    .collectAsStateWithLifecycle(Categories.all)
                AddSheet(
                    recentCategories = recent,
                    onDismiss = { showAdd = false },
                    onType = { category -> showAdd = false; navController.navigate(Routes.entry(category = category)) },
                    onSpeak = { showAdd = false; navController.navigate(Routes.VOICE) },
                )
            }
        }
    }
}

/** The floating glass bar with the three tabs, and the round add button beside it. */
@Composable
private fun TabBar(current: TopLevelDestination, onTab: (TopLevelDestination) -> Unit, onAdd: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.weight(1f).glass(CircleShape).padding(6.dp).selectableGroup()) {
            TopLevelDestination.entries.forEach { destination ->
                val selected = destination == current
                val colour = if (selected) Teal else Ink
                Column(
                    Modifier
                        .weight(1f)
                        .tourTarget(destination.label.lowercase())
                        .clip(CircleShape)
                        .background(if (selected) TealTint.copy(alpha = 0.8f) else Color.Transparent)
                        .selectable(selected = selected, role = Role.Tab) { onTab(destination) }
                        .heightIn(min = 56.dp)
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(destination.icon, contentDescription = null, tint = colour, modifier = Modifier.size(24.dp))
                    // Three names share a fixed bar, so they grow only as far as they still fit, as phone tab bars do.
                    val density = LocalDensity.current
                    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.3f))) {
                        Text(destination.label, style = MaterialTheme.typography.labelMedium, fontWeight = if (selected) FontWeight.Bold else null, color = colour, maxLines = 1)
                    }
                }
            }
        }
        Box(
            Modifier
                .size(72.dp)
                .tourTarget("add")
                .glass(CircleShape, 12.dp, TealFill.copy(alpha = 0.86f))
                .clickable(role = Role.Button, onClick = onAdd)
                .semantics { contentDescription = "Add an expense" },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(36.dp)) }
    }
}

private fun NavHostController.switchTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private fun androidx.navigation.NavGraphBuilder.appGraph(nav: NavHostController, onAdd: () -> Unit, onAddCategory: (String) -> Unit) {
    fun goHome() = nav.navigate(TopLevelDestination.Home.route) { popUpTo(0) }
    fun settings() = nav.navigate(Routes.SETTINGS) { launchSingleTop = true }

    // Set-up: a short picture demo, then one screen that asks for access.
    composable(Routes.WELCOME) { WelcomeScreen(onNext = { nav.navigate(Routes.ALLOW) }) }
    composable(Routes.ALLOW) {
        AllowScreen(onBack = { nav.popBackStack() }, onChooseBanks = { nav.navigate(Routes.SOURCES) }, onDone = ::goHome)
    }

    // Tabs
    composable(TopLevelDestination.Home.route) {
        HomeScreen(
            onSettings = ::settings,
            onAdd = onAdd,
            onReviewClick = { nav.navigate(Routes.REVIEW) },
            onViewAllClick = { nav.switchTab(TopLevelDestination.Activity.route) },
            onCaptureStatusClick = { nav.navigate(Routes.READS) },
            onTransactionClick = { nav.navigate(Routes.detail(it)) },
            onBudgetClick = { nav.navigate(Routes.budget(it)) },
            onTotalClick = { nav.switchTab(TopLevelDestination.Insights.route) },
            onAddUnreadable = { nav.navigate(Routes.entry(prefill = it)) },
        )
    }
    composable(TopLevelDestination.Activity.route) {
        TransactionsScreen(
            onSettings = ::settings,
            onTransactionClick = { nav.navigate(Routes.detail(it)) },
            onReviewClick = { nav.navigate(Routes.REVIEW) },
            onAddClick = { nav.navigate(Routes.entry()) },
        )
    }
    composable(TopLevelDestination.Insights.route) {
        InsightsScreen(onSettings = ::settings, onTransactionClick = { nav.navigate(Routes.detail(it)) })
    }

    // Secondary screens
    composable(Routes.SETTINGS) {
        SettingsScreen(
            onBack = { nav.popBackStack() },
            onReads = { nav.navigate(Routes.READS) },
            onPrivacy = { nav.navigate(Routes.PRIVACY) },
            onRules = { nav.navigate(Routes.RULES) },
            onTour = { goHome() },
            onDeleted = { nav.navigate(Routes.WELCOME) { popUpTo(0) } },
        )
    }
    composable(Routes.PRIVACY) { PrivacyScreen(onBack = { nav.popBackStack() }) }
    composable(Routes.SOURCES) { SourcesScreen(onBack = { nav.popBackStack() }) }
    composable(Routes.READS) { ReadsScreen(onBack = { nav.popBackStack() }) }
    composable(Routes.RULES) { RulesScreen(onBack = { nav.popBackStack() }) }
    composable(Routes.VOICE) { VoiceScreen(onDone = { nav.popBackStack() }, onBack = { nav.popBackStack() }, onType = { amount, place ->
        nav.popBackStack()
        nav.navigate(Routes.entry(prefill = if (amount == null && place == null) null else UnreadableInfo("cash", "Cash", amount, place, null)))
    }) }
    composable(Routes.BUDGET, arguments = listOf(navArgument("month") { type = NavType.StringType; nullable = true; defaultValue = null })) { entry ->
        BudgetScreen(monthKey = entry.arguments?.getString("month"), onBack = { nav.popBackStack() })
    }
    composable(Routes.REVIEW) {
        ReviewScreen(
            onBack = { nav.popBackStack() },
            onEdit = { nav.navigate(Routes.entry(txnId = it)) },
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
            onSourceClick = { nav.navigate(Routes.READS) },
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
