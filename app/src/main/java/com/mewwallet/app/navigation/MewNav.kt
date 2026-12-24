package com.mewwallet.app.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import com.mewwallet.app.R
import com.mewwallet.app.domain.model.TxType
import com.mewwallet.app.ui.MainViewModel
import com.mewwallet.app.ui.accounts.AccountScreen
import com.mewwallet.app.ui.accounts.AccountsScreen
import com.mewwallet.app.ui.automation.AutomationScreen
import com.mewwallet.app.ui.budgets.BudgetsScreen
import com.mewwallet.app.ui.components.MewIcon
import com.mewwallet.app.ui.dashboard.AlertsScreen
import com.mewwallet.app.ui.dashboard.DashboardScreen
import com.mewwallet.app.ui.recurring.RecurringScreen
import com.mewwallet.app.ui.reports.ReportsScreen
import com.mewwallet.app.ui.savings.GoalsScreen
import com.mewwallet.app.ui.scanner.ScannerScreen
import com.mewwallet.app.ui.scanner.ScannerViewModel
import com.mewwallet.app.ui.settings.*
import com.mewwallet.app.ui.statement.ImportScreen
import com.mewwallet.app.ui.statement.ImportViewModel
import com.mewwallet.app.ui.theme.t
import com.mewwallet.app.ui.transactions.*
import com.mewwallet.app.ui.update.UpdateScreen

val TABS = listOf("home", "list", "scan", "reports", "settings")

fun NavHostController.openTab(route: String) = navigate(route) { popUpTo(graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true }

@Composable
fun MewNav(vm: MainViewModel, scanner: ScannerViewModel, nav: NavHostController, activity: FragmentActivity, start: String) {
    val entry by nav.currentBackStackEntryAsState(); val route = entry?.destination?.route
    val go: (String) -> Unit = { r -> if (r in TABS) nav.openTab(r) else nav.navigate(r) { launchSingleTop = true } }
    val back: () -> Unit = { if (!nav.popBackStack()) nav.openTab("home") }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Box(Modifier.weight(1f)) {
            NavHost(nav, startDestination = "home", enterTransition = { fadeIn() }, exitTransition = { fadeOut() }) {
                composable("home") { DashboardScreen(vm, go) }
                composable("list") { TransactionsScreen(vm, go) }
                composable("scan") { ScannerScreen(vm, scanner, go) { nav.openTab("home") } }
                composable("reports") { ReportsScreen(vm, go) }
                composable("settings") { SettingsScreen(vm, activity, go) }
                composable("edit/{id}/{type}") { e -> EditScreen(vm, viewModel<EditViewModel>(), e.arguments?.getString("id")?.toLongOrNull() ?: 0, TxType.entries.firstOrNull { it.name == e.arguments?.getString("type") } ?: TxType.EXPENSE, back) { go("account/0") } }
                composable("detail/{id}") { e -> DetailScreen(vm, e.arguments?.getString("id")?.toLongOrNull() ?: 0, back, go) }
                composable("review") { ReviewScreen(vm, back, go) }
                composable("alerts") { AlertsScreen(vm, back, go) }
                composable("accounts") { AccountsScreen(vm, back, go) }
                composable("account/{id}") { e -> AccountScreen(vm, e.arguments?.getString("id")?.toLongOrNull() ?: 0, back, go) }
                composable("budgets") { BudgetsScreen(vm, back) }
                composable("goals") { GoalsScreen(vm, back) }
                composable("recurring") { RecurringScreen(vm, back) }
                composable("automation") { AutomationScreen(vm, back, go) }
                composable("categories") { CategoriesScreen(vm, back) }
                composable("backup") { BackupScreen(vm, back) }
                composable("export") { ExportScreen(vm, back) }
                composable("import") { ImportScreen(vm, viewModel<ImportViewModel>(), back) }
                composable("update") { UpdateScreen(vm, back) }
                composable("about") { AboutScreen(vm, back) }
            }
        }
        if (route in TABS) BottomBar(route.orEmpty()) { nav.openTab(it) }
    }
    LaunchedEffect(Unit) { if (start != "home") go(start) }
}

@Composable
private fun BottomBar(current: String, onTab: (String) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.shadow(12.dp)) {
        Row(Modifier.fillMaxWidth().navigationBarsPadding().height(72.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(Triple("home", R.drawable.ic_home, t("หน้าหลัก", "Home")), Triple("list", R.drawable.ic_list, t("รายการ", "Items")), Triple("scan", R.drawable.ic_camera, t("สแกนสลิป", "Scan")), Triple("reports", R.drawable.ic_chart, t("รายงาน", "Reports")), Triple("settings", R.drawable.ic_settings, t("ตั้งค่า", "Settings"))).forEach { (r, icon, label) ->
                val on = r == current; val color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                Column(Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Tab) { onTab(r) }.semantics { selected = on }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    if (r == "scan") Box(Modifier.size(50.dp).shadow(6.dp, CircleShape).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) { MewIcon(icon, label, tint = MaterialTheme.colorScheme.onPrimary, size = 27.dp) }
                    else { MewIcon(icon, null, tint = color); Text(label, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1) }
                }
            }
        }
    }
}
