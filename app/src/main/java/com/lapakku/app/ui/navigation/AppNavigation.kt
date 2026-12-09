package com.lapakku.app.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.lapakku.app.ui.screen.backup.BackupScreen
import com.lapakku.app.ui.screen.client.ClientDetailScreen
import com.lapakku.app.ui.screen.client.ClientFormScreen
import com.lapakku.app.ui.screen.client.ClientListScreen
import com.lapakku.app.ui.screen.customfield.CustomFieldScreen
import com.lapakku.app.ui.screen.dashboard.DashboardScreen
import com.lapakku.app.ui.screen.lokasi.LokasiListScreen
import com.lapakku.app.ui.screen.receipt.ReceiptScreen
import com.lapakku.app.ui.screen.settings.SettingsScreen

object Routes {
    const val DASHBOARD = "dashboard"
    const val LOKASI_LIST = "lokasi_list"
    const val CLIENT_LIST = "client_list"
    const val CLIENT_FORM = "client_form?clientId={clientId}"
    const val CLIENT_DETAIL = "client_detail/{clientId}"
    const val CUSTOM_FIELDS = "custom_fields"
    const val BACKUP = "backup"
    const val SETTINGS = "settings"
    const val RECEIPT = "receipt"
}

@Composable
fun AppNavigation() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val bottomRoutes = setOf(Routes.DASHBOARD, Routes.LOKASI_LIST, Routes.CLIENT_LIST)

    Scaffold(
        bottomBar = {
            if (currentRoute in bottomRoutes) {
                NavigationBar {
                    NavigationBarItem(
                        selected = currentRoute == Routes.DASHBOARD,
                        onClick = {
                            navController.navigate(Routes.DASHBOARD) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(Icons.Outlined.Dashboard, contentDescription = null) },
                        label = { Text("Dashboard") }
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.LOKASI_LIST,
                        onClick = {
                            navController.navigate(Routes.LOKASI_LIST) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(Icons.Outlined.Storefront, contentDescription = null) },
                        label = { Text("Lokasi Lapak") }
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.CLIENT_LIST,
                        onClick = {
                            navController.navigate(Routes.CLIENT_LIST) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(Icons.Outlined.People, contentDescription = null) },
                        label = { Text("Pelanggan") }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.DASHBOARD,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Routes.DASHBOARD) {
                DashboardScreen(
                    onOpenClientDetail = { id -> navController.navigate("client_detail/$id") },
                    onAddClient = { navController.navigate("client_form?clientId=0") },
                    onOpenCustomFields = { navController.navigate(Routes.CUSTOM_FIELDS) },
                    onOpenBackup = { navController.navigate(Routes.BACKUP) },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    onOpenReceipt = { navController.navigate(Routes.RECEIPT) }
                )
            }

            composable(Routes.LOKASI_LIST) {
                LokasiListScreen(
                    onOpenClientDetail = { id -> navController.navigate("client_detail/$id") }
                )
            }

            composable(Routes.CLIENT_LIST) {
                ClientListScreen(
                    onOpenDetail = { id -> navController.navigate("client_detail/$id") },
                    onAddClient = { navController.navigate("client_form?clientId=0") },
                    onEditClient = { id -> navController.navigate("client_form?clientId=$id") }
                )
            }

            composable(
                route = Routes.CLIENT_FORM,
                arguments = listOf(navArgument("clientId") { type = NavType.LongType; defaultValue = 0L })
            ) {
                ClientFormScreen(
                    onBack = { navController.popBackStack() },
                    onSaved = { savedId ->
                        navController.popBackStack()
                        navController.navigate("client_detail/$savedId")
                    }
                )
            }

            composable(
                route = Routes.CLIENT_DETAIL,
                arguments = listOf(navArgument("clientId") { type = NavType.LongType })
            ) {
                ClientDetailScreen(
                    onBack = { navController.popBackStack() },
                    onEditClient = { id -> navController.navigate("client_form?clientId=$id") }
                )
            }

            composable(Routes.CUSTOM_FIELDS) {
                CustomFieldScreen(onBack = { navController.popBackStack() })
            }

            composable(Routes.BACKUP) {
                BackupScreen(onBack = { navController.popBackStack() })
            }

            composable(Routes.SETTINGS) {
                SettingsScreen(onBack = { navController.popBackStack() })
            }

            composable(Routes.RECEIPT) {
                ReceiptScreen(onBack = { navController.popBackStack() })
            }
        }
    }
}
