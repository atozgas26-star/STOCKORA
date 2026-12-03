package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.TxType
import com.example.localization.LocalStockoraStrings
import com.example.viewmodel.StockoraViewModel
import com.example.viewmodel.WorkspaceUiState

private data class NavDestination(
    val index: Int,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainShellScreen(
    state: WorkspaceUiState,
    viewModel: StockoraViewModel,
    onSignOut: () -> Unit
) {
    val strings = LocalStockoraStrings.current
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val banner by viewModel.statusBanner.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by remember { mutableIntStateOf(0) }
    var inventorySubTab by remember { mutableIntStateOf(0) }
    var pendingTradeDialog by remember { mutableStateOf<TxType?>(null) }
    var showCreateCompanyWizard by remember { mutableStateOf(false) }
    var showCompanyDropdown by remember { mutableStateOf(false) }

    LaunchedEffect(banner) {
        if (!banner.isNullOrBlank()) {
            snackbarHostState.showSnackbar(banner!!)
            viewModel.clearBanner()
        }
    }

    LaunchedEffect(state.errorMessage) {
        if (!state.errorMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(state.errorMessage)
        }
    }

    // Loading state before companies stream resolves
    if (state.loading) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CircularProgressIndicator()
                Text(strings.loadingWorkspace, style = MaterialTheme.typography.bodyMedium)
            }
        }
        return
    }

    // Company Registration / Onboarding Wizard when user has no tenant yet OR explicitly registers another company
    val activeCompany = state.activeCompany
    if (activeCompany == null || showCreateCompanyWizard) {
        OnboardingWizardScreen(
            isBusy = busy,
            allowCancel = activeCompany != null,
            onCancel = { showCreateCompanyWizard = false },
            onCreateCompany = { name, type, country, curCode, curSym, lang, taxName, taxRate, taxInc, invPrefix, pHex, aHex, logo, qr, exch, plan, starter ->
                viewModel.registerCompany(
                    name, type, country, curCode, curSym, lang, taxName, taxRate, taxInc,
                    invPrefix, pHex, aHex, logo, qr, exch, plan, starter
                ) {
                    showCreateCompanyWizard = false
                    selectedTab = 0
                }
            }
        )
        return
    }

    // Back press on secondary tabs returns cleanly to Dashboard
    if (selectedTab != 0) {
        BackHandler { selectedTab = 0 }
    }

    val destinations = listOf(
        NavDestination(0, strings.navDashboard, Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
        NavDestination(1, strings.navInventory, Icons.Filled.Inventory2, Icons.Outlined.Inventory2, "nav_inventory"),
        NavDestination(2, strings.navTrade, Icons.Filled.PointOfSale, Icons.Outlined.PointOfSale, "nav_trade"),
        NavDestination(3, strings.navReports, Icons.Filled.Assessment, Icons.Outlined.Assessment, "nav_reports"),
        NavDestination(4, strings.navWorkspace, Icons.Filled.Tune, Icons.Outlined.Tune, "nav_workspace")
    )

    val isAdmin = viewModel.currentUserId in activeCompany.adminUids || viewModel.isPlatformSuperAdmin

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 720.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    title = {
                        Box {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { showCompanyDropdown = true }
                                    .testTag("company_switcher_pill")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Apartment,
                                        contentDescription = "Company workspace",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column {
                                        Text(
                                            text = activeCompany.name,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "STOCKORA · ${activeCompany.currencyCode}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Default.ExpandMore,
                                        contentDescription = "Switch workspace",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = showCompanyDropdown,
                                onDismissRequest = { showCompanyDropdown = false }
                            ) {
                                state.companies.forEach { tenant ->
                                    DropdownMenuItem(
                                        text = { Text("${tenant.name} (${tenant.planTier})") },
                                        onClick = {
                                            viewModel.selectCompany(tenant.id)
                                            showCompanyDropdown = false
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("+ ${strings.registerCompany}") },
                                    onClick = {
                                        showCompanyDropdown = false
                                        showCreateCompanyWizard = true
                                    }
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { selectedTab = 4 },
                            modifier = Modifier.testTag("notifications_bell_btn")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (state.metrics.unreadNotifications > 0) {
                                        Badge { Text(state.metrics.unreadNotifications.toString()) }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Notifications,
                                    contentDescription = strings.notifications
                                )
                            }
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        destinations.forEach { dest ->
                            val selected = selectedTab == dest.index
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectedTab = dest.index },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.testTag(dest.tag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        destinations.forEach { dest ->
                            val selected = selectedTab == dest.index
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectedTab = dest.index },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag(dest.tag)
                            )
                        }
                    }
                    Spacer(Modifier.width(4.dp))
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (selectedTab) {
                        0 -> DashboardScreen(
                            state = state,
                            company = activeCompany,
                            isAdmin = isAdmin,
                            onQuickSale = {
                                pendingTradeDialog = TxType.SALE
                                selectedTab = 2
                            },
                            onQuickPurchase = {
                                pendingTradeDialog = TxType.PURCHASE
                                selectedTab = 2
                            },
                            onQuickTransfer = {
                                inventorySubTab = 3
                                selectedTab = 1
                            },
                            onQuickQr = {
                                inventorySubTab = 4
                                selectedTab = 1
                            },
                            onSaveDashboardWidgets = { widgets, asCompanyDefault ->
                                viewModel.saveDashboardWidgets(widgets, asCompanyDefault)
                            }
                        )

                        1 -> InventoryScreen(
                            state = state,
                            company = activeCompany,
                            viewModel = viewModel,
                            initialSubTab = inventorySubTab
                        )

                        2 -> OperationsScreen(
                            state = state,
                            company = activeCompany,
                            viewModel = viewModel,
                            initialDialogTxType = pendingTradeDialog,
                            onConsumedInitialDialog = { pendingTradeDialog = null }
                        )

                        3 -> ReportsScreen(
                            state = state,
                            company = activeCompany,
                            onFeedback = { msg ->
                                viewModel.showBanner(msg)
                            }
                        )

                        else -> WorkspaceScreen(
                            state = state,
                            company = activeCompany,
                            viewModel = viewModel,
                            onRegisterNewCompany = { showCreateCompanyWizard = true },
                            onSignOut = onSignOut
                        )
                    }
                }
            }
        }
    }
}
