package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.BusinessTransaction
import com.example.data.Company
import com.example.data.Party
import com.example.data.PartyType
import com.example.data.PaymentMode
import com.example.data.Product
import com.example.data.TransactionLineDraft
import com.example.data.TxStatus
import com.example.data.TxType
import com.example.data.Warehouse
import com.example.localization.LocalStockoraStrings
import com.example.ui.components.StatusPill
import com.example.ui.components.StockoraEmptyState
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StockoraAmber
import com.example.ui.theme.StockoraCrimson
import com.example.ui.theme.StockoraEmerald
import com.example.ui.theme.StockoraSkyAccent
import com.example.ui.theme.StockoraTeal
import com.example.util.FinancialCalculator
import com.example.util.FormatUtils
import com.example.viewmodel.StockoraViewModel
import com.example.viewmodel.WorkspaceUiState

@Composable
fun OperationsScreen(
    state: WorkspaceUiState,
    company: Company,
    viewModel: StockoraViewModel,
    initialDialogTxType: TxType? = null,
    onConsumedInitialDialog: () -> Unit = {}
) {
    val strings = LocalStockoraStrings.current
    var subTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var activeTxDialogType by remember(initialDialogTxType) { mutableStateOf(initialDialogTxType) }
    var showExpenseDialog by remember { mutableStateOf(false) }
    var showPartyDialogType by remember { mutableStateOf<PartyType?>(null) }
    var inspectingTx by remember { mutableStateOf<BusinessTransaction?>(null) }
    var inspectingParty by remember { mutableStateOf<Party?>(null) }

    val customers = remember(state.parties) { state.parties.filter { it.partyType == PartyType.CUSTOMER.name } }
    val suppliers = remember(state.parties) { state.parties.filter { it.partyType == PartyType.SUPPLIER.name } }
    val isAdmin = viewModel.currentUserId in company.adminUids || viewModel.isPlatformSuperAdmin

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    when (subTab) {
                        0 -> activeTxDialogType = TxType.SALE
                        1 -> showPartyDialogType = PartyType.CUSTOMER
                        2 -> showPartyDialogType = PartyType.SUPPLIER
                    }
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("operations_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Create trade record")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(selected = subTab == 0, onClick = { subTab = 0 }, label = { Text("Invoices & Stock Moves") })
                FilterChip(selected = subTab == 1, onClick = { subTab = 1 }, label = { Text("${strings.customers} (${customers.size})") })
                FilterChip(selected = subTab == 2, onClick = { subTab = 2 }, label = { Text("${strings.suppliers} (${suppliers.size})") })
            }

            when (subTab) {
                0 -> {
                    // Quick Transaction Mode Chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(onClick = { activeTxDialogType = TxType.SALE }) { Text(strings.recordSale) }
                        OutlinedButton(onClick = { activeTxDialogType = TxType.PURCHASE }) { Text(strings.recordPurchase) }
                        if (company.enableExchangeEngine) {
                            OutlinedButton(onClick = { activeTxDialogType = TxType.EXCHANGE }) { Text(strings.exchangeEngine) }
                        }
                        OutlinedButton(onClick = { showExpenseDialog = true }, modifier = Modifier.testTag("log_expense_btn")) {
                            Text("Expense")
                        }
                        OutlinedButton(onClick = { activeTxDialogType = TxType.RETURN_IN }) { Text("Return") }
                        OutlinedButton(onClick = { activeTxDialogType = TxType.ADJUSTMENT }) { Text(strings.stockAdjustment) }
                    }

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search invoice #, party, or items...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    )

                    val filteredTx = remember(state.transactions, searchQuery) {
                        if (searchQuery.isBlank()) state.transactions
                        else state.transactions.filter { tx ->
                            tx.txNumber.contains(searchQuery, ignoreCase = true) ||
                                tx.itemsSummary.contains(searchQuery, ignoreCase = true) ||
                                (tx.partyName?.contains(searchQuery, ignoreCase = true) == true) ||
                                tx.txType.contains(searchQuery, ignoreCase = true)
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (filteredTx.isEmpty()) {
                            item {
                                StockoraEmptyState(
                                    icon = Icons.Default.ReceiptLong,
                                    title = "No Trade Records Found",
                                    subtitle = "Record multi-product sales, purchases, expenses, credit invoices, or item exchanges.",
                                    actionLabel = strings.recordSale,
                                    onAction = { activeTxDialogType = TxType.SALE }
                                )
                            }
                        } else {
                            items(filteredTx, key = { it.id }) { tx ->
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.clickable { inspectingTx = tx }
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = tx.txNumber,
                                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                StatusPill(
                                                    label = tx.txType,
                                                    color = when (tx.txType) {
                                                        TxType.SALE.name, TxType.PAYMENT_IN.name -> StockoraEmerald
                                                        TxType.PURCHASE.name, TxType.PAYMENT_OUT.name -> StockoraSkyAccent
                                                        TxType.EXCHANGE.name -> StockoraTeal
                                                        TxType.EXPENSE.name, TxType.DAMAGE.name, TxType.LOSS.name -> StockoraCrimson
                                                        else -> StockoraAmber
                                                    }
                                                )
                                                if (tx.status == TxStatus.PENDING_APPROVAL.name) {
                                                    StatusPill("PENDING", StockoraAmber)
                                                }
                                            }
                                            Text(
                                                text = FormatUtils.formatCurrency(tx.totalAmount, company.currencySymbol, tx.currencyCode),
                                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily)
                                            )
                                        }
                                        Text(tx.itemsSummary, style = MaterialTheme.typography.bodyMedium)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "${tx.partyName ?: "Walk-in"} · ${tx.paymentMode} · ${FormatUtils.formatTimestamp(tx.createdAt)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (tx.balanceDue > 0) {
                                                Text(
                                                    text = "Balance: ${FormatUtils.formatCurrency(tx.balanceDue, company.currencySymbol)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = StockoraCrimson
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(72.dp)) }
                    }
                }

                1 -> PartyListTab(
                    parties = customers,
                    company = company,
                    partyType = PartyType.CUSTOMER,
                    onInspect = { inspectingParty = it },
                    onAdd = { showPartyDialogType = PartyType.CUSTOMER }
                )

                2 -> PartyListTab(
                    parties = suppliers,
                    company = company,
                    partyType = PartyType.SUPPLIER,
                    onInspect = { inspectingParty = it },
                    onAdd = { showPartyDialogType = PartyType.SUPPLIER }
                )
            }
        }
    }

    if (inspectingTx != null) {
        val liveTx = state.transactions.firstOrNull { it.id == inspectingTx!!.id } ?: inspectingTx!!
        TransactionDetailSheet(
            tx = liveTx,
            company = company,
            canApprove = isAdmin,
            onDismiss = { inspectingTx = null },
            onApprove = { viewModel.updateTransactionStatus(liveTx, TxStatus.COMPLETED, "Approved by workspace admin") },
            onCancel = { viewModel.updateTransactionStatus(liveTx, TxStatus.CANCELLED, "Cancelled by workspace admin") },
            onFeedback = { viewModel.showBanner(it) }
        )
    }

    if (inspectingParty != null) {
        val liveParty = state.parties.firstOrNull { it.id == inspectingParty!!.id } ?: inspectingParty!!
        val partyTxs = state.transactions.filter { it.partyId == liveParty.id }
        PartyStatementSheet(
            party = liveParty,
            company = company,
            transactions = partyTxs,
            exchangeProducts = state.products.filter { !it.archived },
            onDismiss = { inspectingParty = null },
            onRecordPayment = { amount, mode, note ->
                viewModel.recordPartySettlement(liveParty, amount, mode, note)
            },
            onSettleEmpties = { prod, qty, note ->
                viewModel.settleEmptyReturns(liveParty, prod, qty, note)
            }
        )
    }

    if (showExpenseDialog) {
        ExpenseEntryDialog(
            company = company,
            onDismiss = { showExpenseDialog = false },
            onSave = { cat, desc, amt, mode, notes ->
                viewModel.recordExpense(cat, desc, amt, mode, notes)
                showExpenseDialog = false
            }
        )
    }

    if (activeTxDialogType != null) {
        val txType = activeTxDialogType!!
        MultiItemTransactionDialog(
            company = company,
            txType = txType,
            products = state.products.filter { !it.archived },
            parties = if (txType == TxType.PURCHASE || txType == TxType.RETURN_OUT) suppliers else customers,
            warehouses = state.warehouses,
            onDismiss = {
                activeTxDialogType = null
                onConsumedInitialDialog()
            },
            onSubmit = { mode, party, wh, lines, discount, delivery, paid, notes, requireApproval ->
                viewModel.recordTransaction(txType, mode, party, wh, lines, discount, delivery, paid, notes, requireApproval)
                activeTxDialogType = null
                onConsumedInitialDialog()
            }
        )
    }

    if (showPartyDialogType != null) {
        val type = showPartyDialogType!!
        var name by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var email by remember { mutableStateOf("") }
        var address by remember { mutableStateOf("") }
        var taxId by remember { mutableStateOf("") }
        var creditLimit by remember { mutableStateOf("0") }
        AlertDialog(
            onDismissRequest = { showPartyDialogType = null },
            title = { Text("Add ${type.label}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("${type.label} Name *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("Phone") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Email") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        label = { Text("Address") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = taxId,
                            onValueChange = { taxId = it },
                            label = { Text("Tax / VAT ID") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = creditLimit,
                            onValueChange = { creditLimit = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("Credit Limit") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = name.trim().isNotEmpty(),
                    onClick = {
                        viewModel.saveParty(
                            type, name, phone, email, address, taxId, creditLimit.toDoubleOrNull() ?: 0.0
                        )
                        showPartyDialogType = null
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showPartyDialogType = null }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
private fun PartyListTab(
    parties: List<Party>,
    company: Company,
    partyType: PartyType,
    onInspect: (Party) -> Unit,
    onAdd: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (parties.isEmpty()) {
            item {
                StockoraEmptyState(
                    icon = if (partyType == PartyType.CUSTOMER) Icons.Default.Groups else Icons.Default.LocalShipping,
                    title = "No ${partyType.label}s Registered",
                    subtitle = "Track account statements, credit balances, and exchange returns.",
                    actionLabel = "Add ${partyType.label}",
                    onAction = onAdd
                )
            }
        } else {
            items(parties, key = { it.id }) { party ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.clickable { onInspect(party) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(party.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = listOfNotNull(party.phone, party.email).joinToString(" · ").ifBlank { "No contact details" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (company.enableExchangeEngine && party.pendingEmptyReturns > 0) {
                                Text(
                                    text = "Pending Empty Returns: ${FormatUtils.formatQuantity(party.pendingEmptyReturns)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StockoraTeal
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = FormatUtils.formatCurrency(party.balance, company.currencySymbol, company.currencyCode),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (party.balance > 0) StockoraAmber else StockoraEmerald
                            )
                            Text(
                                text = if (partyType == PartyType.CUSTOMER) "Receivable" else "Payable",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun MultiItemTransactionDialog(
    company: Company,
    txType: TxType,
    products: List<Product>,
    parties: List<Party>,
    warehouses: List<Warehouse>,
    onDismiss: () -> Unit,
    onSubmit: (
        PaymentMode, Party?, Warehouse?, List<TransactionLineDraft>, Double, Double, Double, String?, Boolean
    ) -> Unit
) {
    var selectedParty by remember { mutableStateOf<Party?>(null) }
    var selectedWarehouse by remember { mutableStateOf(warehouses.firstOrNull()) }
    var paymentMode by remember { mutableStateOf(PaymentMode.CASH) }
    var selectedProduct by remember { mutableStateOf(products.firstOrNull()) }
    var lineQtyText by remember { mutableStateOf("1") }
    var lineReturnEmptyText by remember { mutableStateOf("0") }
    var lines by remember { mutableStateOf<List<TransactionLineDraft>>(emptyList()) }
    var discountText by remember { mutableStateOf("0") }
    var deliveryText by remember { mutableStateOf("0") }
    var paidText by remember { mutableStateOf("0") }
    var notes by remember { mutableStateOf("") }
    var requireApproval by remember { mutableStateOf(false) }

    val discount = discountText.toDoubleOrNull() ?: 0.0
    val delivery = deliveryText.toDoubleOrNull() ?: 0.0
    val totals = FinancialCalculator.calculateTransactionTotals(
        lines = lines,
        discountAmount = discount,
        deliveryCharge = delivery,
        taxRatePercent = company.taxRatePercent,
        taxInclusive = company.taxInclusive,
        paymentMode = paymentMode,
        paidAmountInput = paidText.toDoubleOrNull() ?: 0.0
    )
    val subtotal = totals.subtotal
    val tax = totals.taxAmount
    val grandTotal = totals.grandTotal

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New ${txType.label}") },
        text = {
            if (products.isEmpty()) {
                Text("Add at least one active product in Inventory before creating a transaction.")
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (parties.isNotEmpty()) {
                        Text(if (txType == TxType.PURCHASE) "Supplier" else "Customer", style = MaterialTheme.typography.labelLarge)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = selectedParty == null,
                                onClick = { selectedParty = null },
                                label = { Text("Walk-in") }
                            )
                            parties.forEach { p ->
                                FilterChip(
                                    selected = selectedParty?.id == p.id,
                                    onClick = { selectedParty = p },
                                    label = { Text(p.name) }
                                )
                            }
                        }
                    }

                    Text("Add Product Line", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        products.forEach { prod ->
                            FilterChip(
                                selected = selectedProduct?.id == prod.id,
                                onClick = { selectedProduct = prod },
                                label = { Text("${prod.name} (${prod.currentStock.toInt()})") }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = lineQtyText,
                            onValueChange = { lineQtyText = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("Qty") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        if (company.enableExchangeEngine && (txType == TxType.SALE || txType == TxType.EXCHANGE)) {
                            OutlinedTextField(
                                value = lineReturnEmptyText,
                                onValueChange = { lineReturnEmptyText = it.filter { c -> c.isDigit() || c == '.' } },
                                label = { Text("Ret. Empty") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                val p = selectedProduct ?: return@OutlinedButton
                                val qty = (lineQtyText.toDoubleOrNull() ?: 1.0).coerceAtLeast(0.1)
                                val retEmpty = (lineReturnEmptyText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
                                val unitPrice = if (txType == TxType.PURCHASE) p.purchasePrice else p.sellingPrice
                                lines = lines + TransactionLineDraft(p, qty, unitPrice, retEmpty)
                                lineQtyText = "1"
                                lineReturnEmptyText = "0"
                            }
                        ) { Text("+ Line") }
                    }

                    if (lines.isNotEmpty()) {
                        HorizontalDivider()
                        lines.forEachIndexed { idx, line ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${line.product.name} × ${line.quantity.toInt()} = ${FormatUtils.formatCurrency(line.quantity * line.unitPrice, company.currencySymbol)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { lines = lines.filterIndexed { i, _ -> i != idx } }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Remove line")
                                }
                            }
                        }
                        HorizontalDivider()
                    }

                    Text("Payment Mode", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(PaymentMode.CASH, PaymentMode.CREDIT, PaymentMode.PARTIAL, PaymentMode.BANK).forEach { mode ->
                            FilterChip(
                                selected = paymentMode == mode,
                                onClick = { paymentMode = mode },
                                label = { Text(mode.label) }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = discountText,
                            onValueChange = { discountText = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("Discount") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = deliveryText,
                            onValueChange = { deliveryText = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("Delivery") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (paymentMode == PaymentMode.PARTIAL) {
                        OutlinedTextField(
                            value = paidText,
                            onValueChange = { paidText = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("Amount Paid Now") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes / Reference") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Submit for Manager Approval", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = requireApproval, onCheckedChange = { requireApproval = it })
                    }

                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                            Text("Subtotal: ${FormatUtils.formatCurrency(subtotal, company.currencySymbol)}", style = MaterialTheme.typography.bodySmall)
                            Text("${company.taxName ?: "Tax"} (${company.taxRatePercent}%): ${FormatUtils.formatCurrency(tax, company.currencySymbol)}", style = MaterialTheme.typography.bodySmall)
                            Text(
                                "Grand Total: ${FormatUtils.formatCurrency(grandTotal, company.currencySymbol, company.currencyCode)}",
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = lines.isNotEmpty(),
                onClick = {
                    onSubmit(
                        paymentMode, selectedParty, selectedWarehouse, lines,
                        discount, delivery, paidText.toDoubleOrNull() ?: 0.0, notes, requireApproval
                    )
                }
            ) { Text("Save Transaction") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
