package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Warehouse
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.Company
import com.example.data.DashboardWidgetKey
import com.example.data.DefaultDashboardWidgets
import com.example.data.TxType
import com.example.localization.LocalStockoraStrings
import com.example.ui.components.RevenueComparisonChart
import com.example.ui.components.StatusPill
import com.example.ui.components.StockoraEmptyState
import com.example.ui.components.StockoraMetricCard
import com.example.ui.components.StockoraSectionHeader
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StockoraAmber
import com.example.ui.theme.StockoraCrimson
import com.example.ui.theme.StockoraEmerald
import com.example.ui.theme.StockoraNavy
import com.example.ui.theme.StockoraSkyAccent
import com.example.ui.theme.StockoraTeal
import com.example.util.FormatUtils
import com.example.viewmodel.WorkspaceUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    state: WorkspaceUiState,
    company: Company,
    isAdmin: Boolean,
    onQuickSale: () -> Unit,
    onQuickPurchase: () -> Unit,
    onQuickTransfer: () -> Unit,
    onQuickQr: () -> Unit,
    onSaveDashboardWidgets: (List<String>, Boolean) -> Unit
) {
    val strings = LocalStockoraStrings.current
    var showCustomizer by remember { mutableStateOf(false) }

    val activeWidgets = remember(state.userProfile?.dashboardWidgets, company.dashboardWidgets) {
        val personal = state.userProfile?.dashboardWidgets.orEmpty()
        val companyDef = company.dashboardWidgets
        (personal.ifEmpty { companyDef }.ifEmpty { DefaultDashboardWidgets })
            .filter { key ->
                if (key == DashboardWidgetKey.EMPTY_STOCK.name) company.enableExchangeEngine else true
            }
    }

    val chartData = remember(state.transactions) {
        val series = FormatUtils.computeChronologicalBuckets(state.transactions, rangeDays = 30)
        Triple(series.sales, series.purchases, series.labels)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Tenant Suspension / Expiry Notice Banner
        if (state.isTenantSuspended) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = StockoraCrimson.copy(alpha = 0.14f)),
                    border = BorderStroke(1.dp, StockoraCrimson)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.WarningAmber, contentDescription = "Workspace suspended", tint = StockoraCrimson)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Workspace ${company.subscriptionStatus}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = StockoraCrimson
                            )
                            Text(
                                text = "Subscription requires renewal or Super Admin reactivation before plan changes.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // Executive Tenant Hero Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    StockoraNavy,
                                    MaterialTheme.colorScheme.primary
                                )
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                if (!company.logoUri.isNullOrBlank()) {
                                    AsyncImage(
                                        model = company.logoUri,
                                        contentDescription = "${company.name} logo",
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(RoundedCornerShape(12.dp)),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color.White.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = company.name.take(2).uppercase(),
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = Color.White
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = company.name,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${company.industry ?: company.businessType} · ${company.country}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.80f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color.White.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = com.example.data.PlanTier.fromRaw(company.planTier).label.uppercase(),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                Text(
                                    text = state.currentMemberRoleLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.82f)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = strings.inventoryValue,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                                Text(
                                    text = FormatUtils.formatCurrency(state.metrics.inventoryValuation, company.currencySymbol, company.currencyCode),
                                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = Color.White
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = strings.monthlySales,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                                Text(
                                    text = FormatUtils.formatCurrency(state.metrics.monthlySales, company.currencySymbol, company.currencyCode),
                                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFamily),
                                    color = Color(0xFF86EFAC)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Quick Actions Command Bar
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StockoraSectionHeader(title = strings.quickActions)
                val perms = state.currentPermissions
                val canSell = isAdmin || "CREATE_SALES" in perms
                val canPurchase = isAdmin || "CREATE_PURCHASES" in perms
                val canTransfer = isAdmin || "APPROVE_TRANSFERS" in perms || "EDIT_INVENTORY" in perms
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (canSell) {
                        QuickActionTile(
                            label = strings.newSale,
                            icon = Icons.Default.PointOfSale,
                            tint = StockoraEmerald,
                            onClick = onQuickSale,
                            modifier = Modifier.weight(1f).testTag("quick_new_sale_btn")
                        )
                    }
                    if (canPurchase) {
                        QuickActionTile(
                            label = strings.newPurchase,
                            icon = Icons.Default.ShoppingCart,
                            tint = MaterialTheme.colorScheme.primary,
                            onClick = onQuickPurchase,
                            modifier = Modifier.weight(1f).testTag("quick_new_purchase_btn")
                        )
                    }
                    if (canTransfer) {
                        QuickActionTile(
                            label = strings.stockTransfer,
                            icon = Icons.Default.SwapHoriz,
                            tint = StockoraSkyAccent,
                            onClick = onQuickTransfer,
                            modifier = Modifier.weight(1f).testTag("quick_transfer_btn")
                        )
                    }
                    if (company.enableQrTracking) {
                        QuickActionTile(
                            label = strings.qrLookup,
                            icon = Icons.Default.QrCodeScanner,
                            tint = StockoraAmber,
                            onClick = onQuickQr,
                            modifier = Modifier.weight(1f).testTag("quick_qr_btn")
                        )
                    }
                }
            }
        }

        // Customizable KPI Widgets Header
        item {
            StockoraSectionHeader(
                title = strings.navDashboard,
                subtitle = "${activeWidgets.size} active widgets",
                actionLabel = strings.customizeDashboard,
                onAction = { showCustomizer = true }
            )
        }

        // 2-Column Customizable KPI Widget Grid
        val widgetPairs = activeWidgets.chunked(2)
        items(widgetPairs) { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                pair.forEach { key ->
                    val cardData = resolveWidgetCard(key, state, company, strings)
                    StockoraMetricCard(
                        title = cardData.title,
                        value = cardData.value,
                        subtitle = cardData.subtitle,
                        icon = cardData.icon,
                        accentColor = cardData.color,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (pair.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }

        // Sales vs Purchases Visual Analytics Card
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Trade Activity Overview",
                        style = MaterialTheme.typography.titleMedium
                    )
                    RevenueComparisonChart(
                        salesValues = chartData.first,
                        purchaseValues = chartData.second,
                        labels = chartData.third,
                        salesColor = MaterialTheme.colorScheme.primary,
                        purchaseColor = StockoraTeal
                    )
                }
            }
        }

        // Recent Transactions Feed
        item {
            StockoraSectionHeader(
                title = strings.recentTransactions,
                subtitle = "${state.transactions.size} total entries"
            )
        }

        if (state.transactions.isEmpty()) {
            item {
                StockoraEmptyState(
                    icon = Icons.Default.ReceiptLong,
                    title = strings.emptyStateTitle,
                    subtitle = strings.emptyStateSubtitle,
                    actionLabel = strings.newSale,
                    onAction = onQuickSale
                )
            }
        } else {
            items(state.transactions.take(6), key = { it.id }) { tx ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = tx.txNumber,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                StatusPill(
                                    label = tx.txType,
                                    color = if (tx.txType == TxType.SALE.name) StockoraEmerald else StockoraSkyAccent
                                )
                            }
                            Text(
                                text = tx.itemsSummary,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${tx.partyName ?: "Walk-in"} · ${FormatUtils.formatTimestamp(tx.createdAt)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = FormatUtils.formatCurrency(tx.totalAmount, company.currencySymbol, company.currencyCode),
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily)
                            )
                            if (tx.balanceDue > 0) {
                                Text(
                                    text = "Due ${FormatUtils.formatCurrency(tx.balanceDue, company.currencySymbol)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StockoraAmber
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCustomizer) {
        DashboardCustomizerSheet(
            initialWidgets = activeWidgets,
            isAdmin = isAdmin,
            onDismiss = { showCustomizer = false },
            onSave = { updated, asCompanyDefault ->
                onSaveDashboardWidgets(updated, asCompanyDefault)
                showCustomizer = false
            }
        )
    }
}

@Composable
private fun QuickActionTile(
    label: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DashboardCustomizerSheet(
    initialWidgets: List<String>,
    isAdmin: Boolean,
    onDismiss: () -> Unit,
    onSave: (List<String>, Boolean) -> Unit
) {
    var orderedKeys by remember {
        mutableStateOf(
            initialWidgets + DashboardWidgetKey.entries.map { it.name }.filterNot { it in initialWidgets }
        )
    }
    var enabledSet by remember { mutableStateOf(initialWidgets.toSet()) }
    var saveAsCompanyDefault by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.DashboardCustomize, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text("Customize Dashboard", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Toggle cards on/off and reorder your KPI priorities.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(320.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(orderedKeys.size) { index ->
                    val key = orderedKeys[index]
                    val widgetEnum = DashboardWidgetKey.entries.firstOrNull { it.name == key }
                    if (widgetEnum != null) {
                        val isChecked = key in enabledSet
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        enabledSet = if (checked) enabledSet + key else enabledSet - key
                                    }
                                )
                                Text(
                                    text = widgetEnum.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    enabled = index > 0,
                                    onClick = {
                                        val mutable = orderedKeys.toMutableList()
                                        val item = mutable.removeAt(index)
                                        mutable.add(index - 1, item)
                                        orderedKeys = mutable
                                    }
                                ) {
                                    Icon(Icons.Default.ArrowUpward, contentDescription = "Move up")
                                }
                                IconButton(
                                    enabled = index < orderedKeys.lastIndex,
                                    onClick = {
                                        val mutable = orderedKeys.toMutableList()
                                        val item = mutable.removeAt(index)
                                        mutable.add(index + 1, item)
                                        orderedKeys = mutable
                                    }
                                ) {
                                    Icon(Icons.Default.ArrowDownward, contentDescription = "Move down")
                                }
                            }
                        }
                    }
                }
            }

            if (isAdmin) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Save as company default layout", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = saveAsCompanyDefault, onCheckedChange = { saveAsCompanyDefault = it })
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        val finalOrder = orderedKeys.filter { it in enabledSet }
                        onSave(finalOrder, saveAsCompanyDefault)
                    },
                    modifier = Modifier.weight(1f).testTag("save_dashboard_layout_btn")
                ) {
                    Text("Save Layout")
                }
            }
        }
    }
}

private data class WidgetDisplay(
    val title: String,
    val value: String,
    val subtitle: String,
    val icon: ImageVector,
    val color: Color
)

@Composable
private fun resolveWidgetCard(
    key: String,
    state: WorkspaceUiState,
    company: Company,
    strings: com.example.localization.StockoraStrings
): WidgetDisplay {
    val m = state.metrics
    val sym = company.currencySymbol
    val code = company.currencyCode
    return when (key) {
        DashboardWidgetKey.TOTAL_PRODUCTS.name -> WidgetDisplay(
            strings.totalProducts, m.totalProducts.toString(), "${state.categories.size} categories", Icons.Default.Category, MaterialTheme.colorScheme.primary
        )
        DashboardWidgetKey.TOTAL_STOCK.name -> WidgetDisplay(
            strings.totalStock, FormatUtils.formatQuantity(m.totalStock), "Active full stock", Icons.Default.Inventory2, StockoraSkyAccent
        )
        DashboardWidgetKey.EMPTY_STOCK.name -> WidgetDisplay(
            strings.emptyStock, FormatUtils.formatQuantity(m.emptyStock), "Returned empties", Icons.Default.SwapHoriz, StockoraTeal
        )
        DashboardWidgetKey.LOW_STOCK.name -> WidgetDisplay(
            strings.lowStock, m.lowStockCount.toString(), "At or below min", Icons.Default.WarningAmber, StockoraAmber
        )
        DashboardWidgetKey.OUT_OF_STOCK.name -> WidgetDisplay(
            strings.outOfStock, m.outOfStockCount.toString(), "Needs restock", Icons.Default.WarningAmber, StockoraCrimson
        )
        DashboardWidgetKey.TODAY_SALES.name -> WidgetDisplay(
            strings.todaySales, FormatUtils.formatCurrency(m.todaySales, sym, code), "Live today", Icons.Default.PointOfSale, StockoraEmerald
        )
        DashboardWidgetKey.MONTHLY_SALES.name -> WidgetDisplay(
            strings.monthlySales, FormatUtils.formatCurrency(m.monthlySales, sym, code), "Current month", Icons.Default.TrendingUp, StockoraEmerald
        )
        DashboardWidgetKey.TODAY_PURCHASES.name -> WidgetDisplay(
            strings.todayPurchases, FormatUtils.formatCurrency(m.todayPurchases, sym, code), "Goods received", Icons.Default.ShoppingCart, MaterialTheme.colorScheme.primary
        )
        DashboardWidgetKey.RECEIVABLES.name -> WidgetDisplay(
            strings.receivables, FormatUtils.formatCurrency(m.totalReceivables, sym, code), "${m.customerCount} customers", Icons.Default.AccountBalanceWallet, StockoraAmber
        )
        DashboardWidgetKey.PAYABLES.name -> WidgetDisplay(
            strings.payables, FormatUtils.formatCurrency(m.totalPayables, sym, code), "${m.supplierCount} suppliers", Icons.Default.AccountBalanceWallet, StockoraCrimson
        )
        DashboardWidgetKey.CUSTOMERS.name -> WidgetDisplay(
            strings.customers, m.customerCount.toString(), "Registered accounts", Icons.Default.Groups, StockoraSkyAccent
        )
        DashboardWidgetKey.SUPPLIERS.name -> WidgetDisplay(
            strings.suppliers, m.supplierCount.toString(), "Active vendors", Icons.Default.LocalShipping, StockoraTeal
        )
        DashboardWidgetKey.WAREHOUSES.name -> WidgetDisplay(
            strings.warehouses, m.warehouseCount.toString(), "Active locations", Icons.Default.Warehouse, MaterialTheme.colorScheme.primary
        )
        DashboardWidgetKey.PENDING_APPROVALS.name -> WidgetDisplay(
            strings.pendingApprovals, m.pendingApprovals.toString(), "Awaiting review", Icons.Default.PendingActions, StockoraAmber
        )
        else -> WidgetDisplay(
            strings.inventoryValue, FormatUtils.formatCurrency(m.inventoryValuation, sym, code), "Purchase cost basis", Icons.Default.AccountBalanceWallet, MaterialTheme.colorScheme.primary
        )
    }
}
