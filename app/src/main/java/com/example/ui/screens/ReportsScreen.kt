package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.Company
import com.example.data.PartyType
import com.example.data.TxStatus
import com.example.data.TxType
import com.example.localization.LocalStockoraStrings
import com.example.ui.components.RevenueComparisonChart
import com.example.ui.components.StatusPill
import com.example.ui.components.StockoraSectionHeader
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StockoraAmber
import com.example.ui.theme.StockoraCrimson
import com.example.ui.theme.StockoraEmerald
import com.example.ui.theme.StockoraSkyAccent
import com.example.ui.theme.StockoraTeal
import com.example.util.FinancialCalculator
import com.example.util.FormatUtils
import com.example.viewmodel.WorkspaceUiState
import java.util.concurrent.TimeUnit

@Composable
fun ReportsScreen(
    state: WorkspaceUiState,
    company: Company,
    onFeedback: (String) -> Unit
) {
    val strings = LocalStockoraStrings.current
    val context = LocalContext.current

    var selectedRangeDays by remember { mutableIntStateOf(30) }
    var selectedReportTab by remember { mutableStateOf("FINANCIAL") }

    val filteredTx = remember(state.transactions, selectedRangeDays) {
        val nonCancelled = state.transactions.filter { it.status != TxStatus.CANCELLED.name }
        if (selectedRangeDays <= 0) nonCancelled
        else {
            val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(selectedRangeDays.toLong())
            nonCancelled.filter { (it.createdAt?.toDate()?.time ?: System.currentTimeMillis()) >= cutoff }
        }
    }

    val chartBuckets = remember(filteredTx, selectedRangeDays) {
        FormatUtils.computeChronologicalBuckets(filteredTx, selectedRangeDays)
    }

    val cashbook = remember(filteredTx) {
        FinancialCalculator.calculateCashbookSummary(filteredTx)
    }
    val totalSales = cashbook.grossSales
    val totalPurchases = cashbook.totalPurchases
    val totalExpenses = cashbook.totalExpenses
    val totalCollected = filteredTx.filter { it.txType == TxType.PAYMENT_IN.name }.sumOf { it.totalAmount }
    val totalTaxCollected = cashbook.totalTaxCollected
    val netProfit = cashbook.netOperatingProfit

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            StockoraSectionHeader(
                title = strings.navReports,
                subtitle = "${company.name} · Real-Time Analytics Engine"
            )
        }

        // Date Range Filter Chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(1 to "Today", 7 to "7 Days", 30 to "30 Days", 0 to "All Time").forEach { (days, label) ->
                    FilterChip(
                        selected = selectedRangeDays == days,
                        onClick = { selectedRangeDays = days },
                        label = { Text(label) }
                    )
                }
            }
        }

        // Export Action Bar (CSV Share + Branded PDF Generation & Share via FileProvider)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        val csv = FormatUtils.buildCsvReport(company, state.products, filteredTx)
                        FormatUtils.shareTextReport(context, "${company.name} Stockora CSV Report", csv)
                    },
                    modifier = Modifier.weight(1f).testTag("export_csv_btn")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.exportCsv)
                }
                OutlinedButton(
                    onClick = {
                        val res = FormatUtils.generateLocalPdfSummary(context, company, state.products, filteredTx)
                        res.onSuccess { file ->
                            FormatUtils.sharePdfFile(context, file, "${company.name} Stockora Executive Report")
                            onFeedback("PDF report ready: ${file.name}")
                        }.onFailure { err ->
                            onFeedback("PDF export failed: ${err.localizedMessage}")
                        }
                    },
                    modifier = Modifier.weight(1f).testTag("export_pdf_btn")
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.exportPdf)
                }
            }
        }

        // Report Category Switcher
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "FINANCIAL" to "P&L & Tax",
                    "CASHBOOK" to "Cashbook",
                    "INVENTORY" to "Stock Valuation",
                    "RISKS" to "Low Stock & Expiry",
                    "LEDGER" to "Receivables & Payables",
                    "EXCHANGE" to "Exchange Ledger",
                    "AUDIT" to "User Activity"
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = selectedReportTab == key,
                        onClick = { selectedReportTab = key },
                        label = { Text(label) }
                    )
                }
            }
        }

        when (selectedReportTab) {
            "FINANCIAL" -> {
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
                            ReportMoneyRow("Total Sales", totalSales, company, StockoraEmerald)
                            ReportMoneyRow("Total Purchases", totalPurchases, company, StockoraSkyAccent)
                            ReportMoneyRow("Operating Expenses", totalExpenses, company, StockoraCrimson)
                            ReportMoneyRow("Receivables Collected", totalCollected, company, StockoraTeal)
                            ReportMoneyRow("${company.taxName ?: "Tax"} Collected", totalTaxCollected, company, MaterialTheme.colorScheme.onSurface)
                            HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Net Operating Profit", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    FormatUtils.formatCurrency(netProfit, company.currencySymbol, company.currencyCode),
                                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFamily),
                                    color = if (netProfit >= 0) StockoraEmerald else StockoraCrimson
                                )
                            }
                        }
                    }
                }
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Chronological Sales vs Purchases", style = MaterialTheme.typography.titleMedium)
                            RevenueComparisonChart(
                                salesValues = chartBuckets.sales,
                                purchaseValues = chartBuckets.purchases,
                                labels = chartBuckets.labels,
                                salesColor = MaterialTheme.colorScheme.primary,
                                purchaseColor = StockoraTeal
                            )
                        }
                    }
                }
            }

            "CASHBOOK" -> {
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
                            Text("Cashbook & Treasury Ledger", style = MaterialTheme.typography.titleMedium)
                            ReportMoneyRow("Cash Inflow", cashbook.cashIn, company, StockoraEmerald)
                            ReportMoneyRow("Bank / Card Inflow", cashbook.bankIn, company, StockoraTeal)
                            ReportMoneyRow("Total Receipts", cashbook.totalInflow, company, StockoraEmerald)
                            HorizontalDivider()
                            ReportMoneyRow("Cash Outflow", cashbook.cashOut, company, StockoraAmber)
                            ReportMoneyRow("Bank / Card Outflow", cashbook.bankOut, company, StockoraCrimson)
                            ReportMoneyRow("Total Disbursements", cashbook.totalOutflow, company, StockoraCrimson)
                            HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Net Cashflow", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    FormatUtils.formatCurrency(cashbook.netCashflow, company.currencySymbol, company.currencyCode),
                                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFamily),
                                    color = if (cashbook.netCashflow >= 0) StockoraEmerald else StockoraCrimson
                                )
                            }
                        }
                    }
                }
            }

            "INVENTORY" -> {
                items(state.products.filter { !it.archived }, key = { it.id }) { p ->
                    val valuation = p.currentStock * p.purchasePrice
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(p.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${p.sku} · Stock: ${FormatUtils.formatQuantity(p.currentStock, p.unit)} @ ${FormatUtils.formatCurrency(p.purchasePrice, company.currencySymbol)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                FormatUtils.formatCurrency(valuation, company.currencySymbol),
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily)
                            )
                        }
                    }
                }
            }

            "RISKS" -> {
                val riskItems = state.products.filter {
                    !it.archived && (it.currentStock <= it.minStockLevel || !it.expiryDateIso.isNullOrBlank())
                }
                if (riskItems.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Default.WarningAmber, contentDescription = null, tint = StockoraEmerald)
                                Text("All active SKUs are above minimum thresholds with no expiry risks flagged.", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                } else {
                    items(riskItems, key = { it.id }) { prod ->
                        val isOut = prod.currentStock <= 0.0
                        val isLow = prod.currentStock <= prod.minStockLevel
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(prod.name, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${prod.sku} · Stock ${FormatUtils.formatQuantity(prod.currentStock, prod.unit)} (Min ${FormatUtils.formatQuantity(prod.minStockLevel)})" +
                                            if (!prod.expiryDateIso.isNullOrBlank()) " · Exp: ${prod.expiryDateIso}" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusPill(
                                    label = when {
                                        isOut -> "OUT"
                                        isLow -> "LOW"
                                        else -> "EXPIRY"
                                    },
                                    color = if (isOut) StockoraCrimson else StockoraAmber
                                )
                            }
                        }
                    }
                }
            }

            "LEDGER" -> {
                val activeBalances = state.parties.filter { it.balance > 0.0 }.sortedByDescending { it.balance }
                if (activeBalances.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Default.Assessment, contentDescription = null, tint = StockoraEmerald)
                                Text("Zero outstanding receivables or supplier payables.", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                } else {
                    items(activeBalances, key = { it.id }) { party ->
                        val isCustomer = party.partyType == PartyType.CUSTOMER.name
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(party.name, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${if (isCustomer) "Customer Receivable" else "Supplier Payable"} · ${party.phone ?: "No phone"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    FormatUtils.formatCurrency(party.balance, company.currencySymbol, company.currencyCode),
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = if (isCustomer) StockoraAmber else StockoraCrimson
                                )
                            }
                        }
                    }
                }
            }

            "EXCHANGE" -> {
                val customersWithPending = state.parties.filter {
                    it.partyType == PartyType.CUSTOMER.name && it.pendingEmptyReturns > 0
                }
                if (customersWithPending.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Default.Assessment, contentDescription = null, tint = StockoraTeal)
                                Text(
                                    "No pending empty item returns. Enable Smart Exchange Engine in Workspace to track item-for-item exchanges.",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                } else {
                    items(customersWithPending, key = { it.id }) { party ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(party.name, style = MaterialTheme.typography.titleSmall)
                                    Text(party.phone ?: "Customer account", style = MaterialTheme.typography.bodySmall)
                                }
                                StatusPill(
                                    label = "${FormatUtils.formatQuantity(party.pendingEmptyReturns)} pending",
                                    color = StockoraTeal
                                )
                            }
                        }
                    }
                }
            }

            else -> {
                items(state.auditLogs.take(25), key = { it.id }) { log ->
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                StatusPill(log.module, MaterialTheme.colorScheme.primary)
                                Text(
                                    FormatUtils.formatTimestamp(log.createdAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(log.summary, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Actor: ${log.actorName} · Action: ${log.action}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportMoneyRow(
    label: String,
    amount: Double,
    company: Company,
    color: androidx.compose.ui.graphics.Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(
            FormatUtils.formatCurrency(amount, company.currencySymbol, company.currencyCode),
            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
            color = color
        )
    }
}
