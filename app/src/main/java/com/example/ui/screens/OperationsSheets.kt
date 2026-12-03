package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.BusinessTransaction
import com.example.data.Company
import com.example.data.Party
import com.example.data.PartyType
import com.example.data.PaymentMode
import com.example.data.Product
import com.example.data.StockModel
import com.example.data.TxStatus
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StockoraAmber
import com.example.ui.theme.StockoraCrimson
import com.example.ui.theme.StockoraEmerald
import com.example.ui.theme.StockoraTeal
import com.example.util.FormatUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PartyStatementSheet(
    party: Party,
    company: Company,
    transactions: List<BusinessTransaction>,
    exchangeProducts: List<Product>,
    onDismiss: () -> Unit,
    onRecordPayment: (amount: Double, mode: PaymentMode, notes: String?) -> Unit,
    onSettleEmpties: (product: Product?, qty: Double, notes: String?) -> Unit
) {
    val isCustomer = party.partyType == PartyType.CUSTOMER.name
    var paymentAmountText by remember(party.id) {
        mutableStateOf(if (party.balance > 0) String.format("%.2f", party.balance) else "")
    }
    var paymentMode by remember { mutableStateOf(PaymentMode.CASH) }
    var paymentNote by remember { mutableStateOf("") }

    var showEmptySection by remember { mutableStateOf(false) }
    var emptyQtyText by remember(party.id) {
        mutableStateOf(if (party.pendingEmptyReturns > 0) party.pendingEmptyReturns.toInt().toString() else "1")
    }
    var selectedEmptyProduct by remember {
        mutableStateOf(
            exchangeProducts.firstOrNull { it.stockModel == StockModel.EXCHANGE.name }
                ?: exchangeProducts.firstOrNull()
        )
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(party.name, style = MaterialTheme.typography.titleLarge)
                    Text(
                        listOfNotNull(party.phone, party.email, party.taxId?.let { "Tax ID: $it" })
                            .joinToString(" · ")
                            .ifBlank { if (isCustomer) "Customer Account" else "Supplier Account" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    label = if (isCustomer) "CUSTOMER" else "SUPPLIER",
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // Account Balance & Credit Limit Card
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text(
                                if (isCustomer) "Outstanding Receivable" else "Outstanding Payable",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                FormatUtils.formatCurrency(party.balance, company.currencySymbol, company.currencyCode),
                                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = if (party.balance > 0) StockoraAmber else StockoraEmerald
                            )
                        }
                        if (company.enableExchangeEngine && isCustomer) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Pending Empties", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    FormatUtils.formatQuantity(party.pendingEmptyReturns),
                                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFamily),
                                    color = StockoraTeal
                                )
                            }
                        }
                    }
                    if (party.creditLimit > 0.0) {
                        val util = (party.balance / party.creditLimit).toFloat().coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { util },
                            color = if (util > 0.85f) StockoraCrimson else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp))
                        )
                        Text(
                            "Credit Limit: ${FormatUtils.formatCurrency(party.creditLimit, company.currencySymbol)} (${(util * 100).toInt()}% used)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Settlement Action Console
            Text(
                if (isCustomer) "Collect Payment (Receipt)" else "Record Supplier Payment",
                style = MaterialTheme.typography.titleMedium
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = paymentAmountText,
                    onValueChange = { paymentAmountText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Amount") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = paymentNote,
                    onValueChange = { paymentNote = it },
                    label = { Text("Reference / Ref #") },
                    singleLine = true,
                    modifier = Modifier.weight(1.2f)
                )
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(PaymentMode.CASH, PaymentMode.BANK).forEach { mode ->
                    FilterChip(
                        selected = paymentMode == mode,
                        onClick = { paymentMode = mode },
                        label = { Text(mode.label) }
                    )
                }
            }
            Button(
                enabled = (paymentAmountText.toDoubleOrNull() ?: 0.0) > 0.0,
                onClick = {
                    val amt = paymentAmountText.toDoubleOrNull() ?: return@Button
                    onRecordPayment(amt, paymentMode, paymentNote)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth().testTag("record_party_settlement_btn")
            ) {
                Text(if (isCustomer) "Record Payment Received" else "Record Supplier Payout")
            }

            if (company.enableExchangeEngine && isCustomer && party.pendingEmptyReturns > 0) {
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Empty Return Settlement", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { showEmptySection = !showEmptySection }) {
                        Text(if (showEmptySection) "Hide" else "Settle Empties")
                    }
                }
                if (showEmptySection) {
                    if (exchangeProducts.isNotEmpty()) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            exchangeProducts.forEach { prod ->
                                FilterChip(
                                    selected = selectedEmptyProduct?.id == prod.id,
                                    onClick = { selectedEmptyProduct = prod },
                                    label = { Text(prod.name) }
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = emptyQtyText,
                            onValueChange = { emptyQtyText = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("Returned Qty") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            enabled = (emptyQtyText.toDoubleOrNull() ?: 0.0) > 0.0,
                            onClick = {
                                val qty = emptyQtyText.toDoubleOrNull() ?: return@Button
                                onSettleEmpties(selectedEmptyProduct, qty, "Customer empty return settlement")
                                onDismiss()
                            }
                        ) { Text("Confirm Return") }
                    }
                }
            }

            HorizontalDivider()
            Text("Account Statement (${transactions.size} entries)", style = MaterialTheme.typography.titleMedium)
            if (transactions.isEmpty()) {
                Text(
                    "No transactions recorded for this account yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                transactions.take(12).forEach { tx ->
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${tx.txNumber} · ${tx.txType}", style = MaterialTheme.typography.labelLarge)
                                Text(tx.itemsSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(FormatUtils.formatTimestamp(tx.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    FormatUtils.formatCurrency(tx.totalAmount, company.currencySymbol),
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily)
                                )
                                if (tx.balanceDue > 0) {
                                    Text(
                                        "Due ${FormatUtils.formatCurrency(tx.balanceDue, company.currencySymbol)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StockoraCrimson
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionDetailSheet(
    tx: BusinessTransaction,
    company: Company,
    canApprove: Boolean,
    onDismiss: () -> Unit,
    onApprove: () -> Unit,
    onCancel: () -> Unit,
    onFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    val isPending = tx.status == TxStatus.PENDING_APPROVAL.name

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        tx.txNumber,
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "${tx.txType} · ${FormatUtils.formatTimestamp(tx.createdAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    label = tx.status,
                    color = when (tx.status) {
                        TxStatus.COMPLETED.name -> StockoraEmerald
                        TxStatus.PENDING_APPROVAL.name -> StockoraAmber
                        else -> StockoraCrimson
                    }
                )
            }

            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Party: ${tx.partyName ?: "Walk-in"}", style = MaterialTheme.typography.titleSmall)
                    if (!tx.warehouseName.isNullOrBlank()) {
                        Text("Location: ${tx.warehouseName}", style = MaterialTheme.typography.bodySmall)
                    }
                    Text("Items: ${tx.itemsSummary}", style = MaterialTheme.typography.bodyMedium)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    DetailMoneyRow("Subtotal", FormatUtils.formatCurrency(tx.subtotal, company.currencySymbol))
                    if (tx.discountAmount > 0) DetailMoneyRow("Discount", "-${FormatUtils.formatCurrency(tx.discountAmount, company.currencySymbol)}")
                    if (tx.taxAmount > 0) DetailMoneyRow(company.taxName ?: "Tax", FormatUtils.formatCurrency(tx.taxAmount, company.currencySymbol))
                    if (tx.deliveryCharge > 0) DetailMoneyRow("Delivery", FormatUtils.formatCurrency(tx.deliveryCharge, company.currencySymbol))
                    DetailMoneyRow(
                        "Grand Total",
                        FormatUtils.formatCurrency(tx.totalAmount, company.currencySymbol, tx.currencyCode),
                        bold = true
                    )
                    DetailMoneyRow("Paid (${tx.paymentMode})", FormatUtils.formatCurrency(tx.paidAmount, company.currencySymbol))
                    if (tx.balanceDue > 0) {
                        DetailMoneyRow("Balance Due", FormatUtils.formatCurrency(tx.balanceDue, company.currencySymbol))
                    }
                    if (!tx.notes.isNullOrBlank()) {
                        Text("Notes: ${tx.notes}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        "Created by: ${tx.createdByName ?: "Workspace User"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isPending && canApprove) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { onApprove(); onDismiss() },
                        colors = ButtonDefaults.buttonColors(containerColor = StockoraEmerald),
                        modifier = Modifier.weight(1f).testTag("approve_tx_btn")
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Approve")
                    }
                    OutlinedButton(
                        onClick = { onCancel(); onDismiss() },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StockoraCrimson),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Cancel")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val receipt = FormatUtils.buildTextReceipt(company, tx)
                        FormatUtils.shareTextReport(context, "${company.name} ${tx.txNumber}", receipt)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Share Receipt")
                }
                Button(
                    onClick = {
                        FormatUtils.generateTransactionInvoicePdf(context, company, tx)
                            .onSuccess { file ->
                                FormatUtils.sharePdfFile(context, file, "${company.name} Invoice ${tx.txNumber}")
                            }
                            .onFailure { err ->
                                onFeedback("Invoice PDF failed: ${err.localizedMessage}")
                            }
                    },
                    modifier = Modifier.weight(1f).testTag("share_invoice_pdf_btn")
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("PDF Invoice")
                }
            }
        }
    }
}

@Composable
private fun DetailMoneyRow(label: String, value: String, bold: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            label,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall
        )
        Text(
            value,
            style = (if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall)
                .copy(fontFamily = JetBrainsMonoFamily, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
        )
    }
}

@Composable
fun ExpenseEntryDialog(
    company: Company,
    onDismiss: () -> Unit,
    onSave: (category: String, description: String, amount: Double, mode: PaymentMode, notes: String?) -> Unit
) {
    val categories = listOf("Fuel & Delivery", "Rent & Utilities", "Staff Payroll", "Maintenance", "Packaging", "Other")
    var selectedCategory by remember { mutableStateOf(categories.first()) }
    var description by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var paymentMode by remember { mutableStateOf(PaymentMode.CASH) }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log Business Expense") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Expense Category", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat) }
                        )
                    }
                }
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Amount (${company.currencyCode}) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(PaymentMode.CASH, PaymentMode.BANK).forEach { mode ->
                        FilterChip(
                            selected = paymentMode == mode,
                            onClick = { paymentMode = mode },
                            label = { Text(mode.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Voucher / Receipt Note") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = description.trim().isNotEmpty() && (amountText.toDoubleOrNull() ?: 0.0) > 0.0,
                onClick = {
                    onSave(selectedCategory, description, amountText.toDoubleOrNull() ?: 0.0, paymentMode, notes)
                }
            ) { Text("Record Expense") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
