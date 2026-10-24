package com.example.hisaab.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import com.example.hisaab.ui.components.AppIcons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.hisaab.ui.screens.home.HomeScreen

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

/** Screens that sit on top of the tabs. */
object Routes {
    const val ADD = "add"
    const val REVIEW = "review"
    const val CAPTURE_STATUS = "capture_status"
}

@Composable
fun HisaabApp() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                TopLevelDestination.entries.forEach { destination ->
                    val selected = currentDestination?.hierarchy?.any { it.route == destination.route } == true
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            navController.navigate(destination.route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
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
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TopLevelDestination.Home.route,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(TopLevelDestination.Home.route) {
                HomeScreen(
                    onAddClick = { navController.navigate(Routes.ADD) },
                    onReviewClick = { navController.navigate(Routes.REVIEW) },
                    onViewAllClick = {
                        navController.navigate(TopLevelDestination.Transactions.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onCaptureStatusClick = { navController.navigate(Routes.CAPTURE_STATUS) },
                )
            }
            listOf(
                TopLevelDestination.Transactions,
                TopLevelDestination.Insights,
                TopLevelDestination.Settings,
            ).forEach { destination ->
                composable(destination.route) { PlaceholderScreen(destination.label) }
            }
            // Temporary stand-ins, replaced as each screen is built from the Figma.
            composable(Routes.ADD) { PlaceholderScreen("Add cash expense") }
            composable(Routes.REVIEW) { PlaceholderScreen("Needs review") }
            composable(Routes.CAPTURE_STATUS) { PlaceholderScreen("Capture status") }
        }
    }
}

/** Temporary stand-in until each screen is built from the Figma. */
@Composable
private fun PlaceholderScreen(title: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(title, style = MaterialTheme.typography.titleLarge)
    }
}
