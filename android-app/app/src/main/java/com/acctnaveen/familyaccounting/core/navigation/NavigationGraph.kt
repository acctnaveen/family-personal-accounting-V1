
package com.acctnaveen.familyaccounting.core.navigation

import androidx.room.InvalidationTracker
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.feature.reports.PostedVoucherDetailDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.withContext
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.acctnaveen.familyaccounting.core.security.AppLockStore
import com.acctnaveen.familyaccounting.core.security.AppLockScreen


import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.acctnaveen.familyaccounting.feature.accounts.AccountsScreen
import com.acctnaveen.familyaccounting.feature.dashboard.DashboardScreen
import com.acctnaveen.familyaccounting.feature.reports.ReportsHubScreen
import com.acctnaveen.familyaccounting.feature.reports.MoneyOutflowAnalysisScreen
import com.acctnaveen.familyaccounting.feature.settings.SettingsScreen
import com.acctnaveen.familyaccounting.feature.settings.ContactUsScreen
import com.acctnaveen.familyaccounting.feature.transactions.TransactionsScreen
import com.acctnaveen.familyaccounting.feature.transactions.QuickEntryScreen
import com.acctnaveen.familyaccounting.feature.transactions.NewVoucherScreen
import com.acctnaveen.familyaccounting.feature.transactions.VoucherHistoryScreen
import com.acctnaveen.familyaccounting.feature.transactions.SmsReviewScreen
import com.acctnaveen.familyaccounting.feature.search.GlobalSearchDialog
import com.acctnaveen.familyaccounting.feature.ai.AiAccountingAssistantScreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NavigationGraph(
    isDarkTheme: Boolean,
    onThemeChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val database = remember(context) {
        DatabaseProvider.getDatabase(context.applicationContext)
    }
    var pendingPostedVoucherIds by remember { mutableStateOf<List<String>>(emptyList()) }

    // Observe only committed journal-entry inserts. This is deliberately at
    // the app shell so every posting path gets the same post-success detail.
    LaunchedEffect(database) {
        var lastSeenSequence = withContext(Dispatchers.IO) {
            database.journalEntryDao().getMaxPostingSequence() ?: 0L
        }
        callbackFlow {
            val observer = object : InvalidationTracker.Observer("journal_entries") {
                override fun onInvalidated(tables: Set<String>) {
                    trySend(Unit)
                }
            }
            database.invalidationTracker.addObserver(observer)
            trySend(Unit)
            awaitClose { database.invalidationTracker.removeObserver(observer) }
        }.debounce(120).collectLatest {
            val newEntries = withContext(Dispatchers.IO) {
                database.journalEntryDao().getAfterPostingSequence(lastSeenSequence)
            }
            if (newEntries.isNotEmpty()) {
                newEntries.mapNotNull { it.postingSequence }.maxOrNull()?.let {
                    lastSeenSequence = it
                }
                val newVoucherIds = newEntries
                    .sortedBy { it.postingSequence ?: Long.MAX_VALUE }
                    .map { it.voucherId }
                    .distinct()
                pendingPostedVoucherIds = (pendingPostedVoucherIds + newVoucherIds).distinct()
            }
        }
    }
    // One consistent personal-accounting workspace; there is no Simple/Pro mode split.
    var appLockEnabled by remember { mutableStateOf(AppLockStore.isEnabled(context)) }
    var appUnlocked by remember { mutableStateOf(!AppLockStore.isEnabled(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(appLockEnabled) {
        if (!appLockEnabled) appUnlocked = true
    }
    DisposableEffect(lifecycleOwner, appLockEnabled) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && appLockEnabled) {
                appUnlocked = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (appLockEnabled && !appUnlocked) {
        AppLockScreen(onUnlocked = { appUnlocked = true })
    } else {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    var dashboardRefreshKey by remember { mutableIntStateOf(0) }
    var transactionsRefreshKey by remember { mutableIntStateOf(0) }
    var accountsRefreshKey by remember { mutableIntStateOf(0) }
    var reportsRefreshKey by remember { mutableIntStateOf(0) }
    var moneyOutflowRefreshKey by remember { mutableIntStateOf(0) }
    var showGlobalSearch by remember { mutableStateOf(false) }
    LaunchedEffect(currentRoute) {
        if (currentRoute == NavRoute.Dashboard.route) dashboardRefreshKey++
        if (currentRoute == NavRoute.Transactions.route) transactionsRefreshKey++
        if (currentRoute == NavRoute.Accounts.route) accountsRefreshKey++
        if (currentRoute == NavRoute.Reports.route) reportsRefreshKey++
        if (currentRoute == NavRoute.MoneyOutflow.route) moneyOutflowRefreshKey++
    }

    val pageTitle = when (currentRoute) {
        NavRoute.Dashboard.route -> "Overview"
        NavRoute.Transactions.route -> "Activity"
        NavRoute.Accounts.route -> "Accounts"
        NavRoute.Reports.route -> "Reports Centre"
        NavRoute.MoneyOutflow.route -> "Money Outflow Analysis"
        NavRoute.Settings.route -> "Settings"
        NavRoute.ContactUs.route -> "Contact Us"
        NavRoute.QuickAdd.route -> "Quick Add"
        NavRoute.NewVoucher.route -> "New Voucher"
        NavRoute.VoucherHistory.route -> "Voucher History"
        NavRoute.SmsReview.route -> "SMS & UPI Review"
        NavRoute.AiAssistant.route -> "AI Accounting Assistant"
        else -> "Overview"
    }

    Scaffold(
        topBar = {
            val isTaskRoute = currentRoute in setOf(
                NavRoute.QuickAdd.route,
                NavRoute.NewVoucher.route,
                NavRoute.VoucherHistory.route,
                NavRoute.SmsReview.route,
                NavRoute.Reports.route,
                NavRoute.MoneyOutflow.route,
                NavRoute.AiAssistant.route
            )
            TopAppBar(
                title = {
                    Column {
                        if (!isTaskRoute) Text("Family & Personal", style = MaterialTheme.typography.titleLarge)
                        Text(
                            pageTitle,
                            style = if (isTaskRoute) MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    if (isTaskRoute) {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(Icons.Outlined.ArrowBack, contentDescription = "Back")
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.AccountBalanceWallet,
                            contentDescription = "Family Ledger",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                actions = {
                    if (!isTaskRoute) {
                        IconButton(onClick = { showGlobalSearch = true }) {
                            Icon(Icons.Outlined.Search, contentDescription = "Search vouchers, accounts and SMS drafts")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            )
        },
        bottomBar = {
            if (currentRoute !in setOf(
                    NavRoute.QuickAdd.route,
                    NavRoute.NewVoucher.route,
                    NavRoute.VoucherHistory.route,
                    NavRoute.SmsReview.route,
                    NavRoute.Reports.route,
                    NavRoute.MoneyOutflow.route,
                    NavRoute.AiAssistant.route
                )
            ) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 2.dp
                ) {
                    val navigationItems = BottomNavItem.items.map { item ->
                        when (item.route) {
                            NavRoute.Transactions.route -> item.copy(label = "Activity")
                            NavRoute.Accounts.route -> item.copy(label = "Accounts")
                            NavRoute.Settings.route -> item.copy(label = "Settings")
                            else -> item
                        }
                    }
                    navigationItems.forEach { item ->
                        NavigationBarItem(
                            selected = currentRoute == item.route,
                            onClick = {
                                navController.navigate(item.route) {
                                    popUpTo(navController.graph.startDestinationId) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(imageVector = item.icon, contentDescription = item.label) },
                            label = { Text(item.label) }
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            if (currentRoute == NavRoute.Dashboard.route) {
                FloatingActionButton(
                    onClick = {
                        navController.navigate(NavRoute.QuickAdd.route) {
                            launchSingleTop = true
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "Add transaction")
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = NavRoute.Dashboard.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(NavRoute.Dashboard.route) {
                DashboardScreen(
                    refreshKey = dashboardRefreshKey,
                    onAddTransaction = {
                        navController.navigate(NavRoute.Transactions.route) { launchSingleTop = true }
                    },
                    onOpenSmsReview = {
                        navController.navigate(NavRoute.SmsReview.route) { launchSingleTop = true }
                    },
                    onOpenAccounts = {
                        navController.navigate(NavRoute.Accounts.route) { launchSingleTop = true }
                    },
                    onOpenReports = {
                        navController.navigate(NavRoute.Reports.route) { launchSingleTop = true }
                    },
                    onOpenMoneyOutflow = {
                        navController.navigate(NavRoute.MoneyOutflow.route) { launchSingleTop = true }
                    }
                )
            }
            composable(NavRoute.Transactions.route) {
                TransactionsScreen(
                    externalRefreshKey = transactionsRefreshKey,
                    onOpenQuickAdd = { navController.navigate(NavRoute.QuickAdd.route) },
                    onOpenVoucherForm = { navController.navigate(NavRoute.NewVoucher.route) },
                    onOpenVoucherHistory = { navController.navigate(NavRoute.VoucherHistory.route) },
                    onOpenSmsReview = { navController.navigate(NavRoute.SmsReview.route) }
                )
            }
            composable(NavRoute.QuickAdd.route) { QuickEntryScreen(externalRefreshKey = transactionsRefreshKey) }
            composable(NavRoute.NewVoucher.route) { NewVoucherScreen(externalRefreshKey = transactionsRefreshKey) }
            composable(NavRoute.VoucherHistory.route) { VoucherHistoryScreen(externalRefreshKey = transactionsRefreshKey) }
            composable(NavRoute.SmsReview.route) {
                SmsReviewScreen(onAskAiAboutSms = { smsContext ->
                    navController.currentBackStackEntry?.savedStateHandle?.set("ai_context", smsContext)
                    navController.navigate(NavRoute.AiAssistant.route) { launchSingleTop = true }
                })
            }
            composable(NavRoute.AiAssistant.route) {
                AiAccountingAssistantScreen(
                    initialContext = navController.previousBackStackEntry?.savedStateHandle?.get<String>("ai_context")
                )
            }
            composable(NavRoute.Accounts.route) { AccountsScreen(externalRefreshKey = accountsRefreshKey) }
            composable(NavRoute.Reports.route) { ReportsHubScreen(refreshKey = reportsRefreshKey) }
            composable(NavRoute.MoneyOutflow.route) {
                MoneyOutflowAnalysisScreen(refreshKey = moneyOutflowRefreshKey)
            }
            composable(NavRoute.Settings.route) {
                SettingsScreen(
                    isDarkTheme = isDarkTheme,
                    onThemeChanged = onThemeChanged,
                    onOpenSmsReview = {
                        navController.navigate(NavRoute.SmsReview.route) { launchSingleTop = true }
                    },
                    onOpenContactUs = {
                        navController.navigate(NavRoute.ContactUs.route)
                    },
                    onOpenAiAssistant = {
                        navController.navigate(NavRoute.AiAssistant.route) { launchSingleTop = true }
                    },
                    onAppLockChanged = { enabled ->
                        appLockEnabled = enabled
                        if (!enabled) appUnlocked = true
                    }
                )
            }
            composable(NavRoute.ContactUs.route) { ContactUsScreen() }
        }
    }
    if (showGlobalSearch) {
        GlobalSearchDialog(
            database = database,
            onDismiss = { showGlobalSearch = false },
            onOpenVoucher = { voucherId ->
                showGlobalSearch = false
                pendingPostedVoucherIds = (pendingPostedVoucherIds + voucherId).distinct()
            },
            onOpenLedger = {
                showGlobalSearch = false
                navController.navigate(NavRoute.Accounts.route) { launchSingleTop = true }
            },
            onOpenDraft = {
                showGlobalSearch = false
                navController.navigate(NavRoute.SmsReview.route) { launchSingleTop = true }
            }
        )
    }
    pendingPostedVoucherIds.firstOrNull()?.let { postedVoucherId ->
        PostedVoucherDetailDialog(
            voucherId = postedVoucherId,
            onDismiss = {
                pendingPostedVoucherIds = pendingPostedVoucherIds.drop(1)
            }
        )
    }
    }
}
