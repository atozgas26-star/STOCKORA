package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.material3.Switch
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.Category
import com.example.data.Company
import com.example.data.LocationType
import com.example.data.Product
import com.example.data.TxType
import com.example.data.Warehouse
import com.example.data.safeEnum
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StockoraAmber
import com.example.ui.theme.StockoraCrimson
import com.example.ui.theme.StockoraEmerald
import com.example.ui.theme.StockoraTeal
import com.example.util.FormatUtils

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProductDetailSheet(
    product: Product,
    company: Company,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onShowQr: () -> Unit,
    onQuickAdjust: (TxType, Double, String) -> Unit
) {
    var adjustMode by remember { mutableStateOf(TxType.ADJUSTMENT) }
    var isPositive by remember { mutableStateOf(true) }
    var adjustQtyText by remember { mutableStateOf("1") }
    var adjustReason by remember { mutableStateOf("") }

    val marginPct = if (product.purchasePrice > 0.0) {
        ((product.sellingPrice - product.purchasePrice) / product.purchasePrice) * 100.0
    } else 0.0
    val stockRatio = (product.currentStock / product.maxStockLevel.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
    val stockColor = when {
        product.currentStock <= 0.0 -> StockoraCrimson
        product.currentStock <= product.minStockLevel -> StockoraAmber
        else -> StockoraEmerald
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
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!product.imageUri.isNullOrBlank()) {
                    AsyncImage(
                        model = product.imageUri,
                        contentDescription = product.name,
                        modifier = Modifier.size(60.dp).clip(RoundedCornerShape(14.dp)),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(60.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Inventory2, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(product.name, style = MaterialTheme.typography.titleLarge)
                    Text(
                        "${product.sku} · ${product.categoryName} · ${product.stockModel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(FormatUtils.formatQuantity(product.currentStock, product.unit), stockColor)
            }

            // Valuation & Margin Snapshot
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("Cost Price", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                FormatUtils.formatCurrency(product.purchasePrice, company.currencySymbol),
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily)
                            )
                        }
                        Column {
                            Text("Sell Price", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                FormatUtils.formatCurrency(product.sellingPrice, company.currencySymbol),
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily)
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Markup", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                String.format("%.1f%%", marginPct),
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold),
                                color = if (marginPct >= 0) StockoraEmerald else StockoraCrimson
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = { stockRatio },
                        color = stockColor,
                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(999.dp))
                    )
                    Text(
                        "Min Alert: ${FormatUtils.formatQuantity(product.minStockLevel, product.unit)} · Reorder: ${FormatUtils.formatQuantity(product.reorderLevel)} · Valuation: ${FormatUtils.formatCurrency(product.currentStock * product.purchasePrice, company.currencySymbol)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (company.enableExchangeEngine && product.emptyStock > 0) {
                        Text(
                            "Empty Stock on Hand: ${FormatUtils.formatQuantity(product.emptyStock, product.unit)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = StockoraTeal
                        )
                    }
                    if (!product.batchNumber.isNullOrBlank() || !product.expiryDateIso.isNullOrBlank()) {
                        Text(
                            "Batch: ${product.batchNumber ?: "N/A"} · Expiry: ${product.expiryDateIso ?: "N/A"}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (!product.serialNumber.isNullOrBlank()) {
                        Text("Serial #: ${product.serialNumber}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            if (product.customFieldValues.isNotEmpty()) {
                Text("Custom Fields", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    product.customFieldValues.forEach { (k, v) ->
                        if (v.isNotBlank()) {
                            StatusPill("$k: $v", MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            HorizontalDivider()

            // Quick Stock Adjustment Console
            Text("Quick Stock Adjustment", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = adjustMode == TxType.ADJUSTMENT && isPositive,
                    onClick = { adjustMode = TxType.ADJUSTMENT; isPositive = true },
                    label = { Text("Stock In (+)") }
                )
                FilterChip(
                    selected = adjustMode == TxType.ADJUSTMENT && !isPositive,
                    onClick = { adjustMode = TxType.ADJUSTMENT; isPositive = false },
                    label = { Text("Stock Out (-)") }
                )
                FilterChip(
                    selected = adjustMode == TxType.DAMAGE,
                    onClick = { adjustMode = TxType.DAMAGE; isPositive = false },
                    label = { Text("Damage") }
                )
                FilterChip(
                    selected = adjustMode == TxType.LOSS,
                    onClick = { adjustMode = TxType.LOSS; isPositive = false },
                    label = { Text("Loss") }
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = adjustQtyText,
                    onValueChange = { adjustQtyText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Qty") },
                    singleLine = true,
                    modifier = Modifier.weight(0.6f)
                )
                OutlinedTextField(
                    value = adjustReason,
                    onValueChange = { adjustReason = it },
                    label = { Text("Reason / Note") },
                    singleLine = true,
                    modifier = Modifier.weight(1.4f)
                )
            }
            Button(
                enabled = (adjustQtyText.toDoubleOrNull() ?: 0.0) > 0.0,
                onClick = {
                    val qty = (adjustQtyText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.1)
                    val signed = if (isPositive && adjustMode == TxType.ADJUSTMENT) qty else -qty
                    onQuickAdjust(adjustMode, signed, adjustReason)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth().testTag("apply_quick_stock_adjust_btn")
            ) {
                Text("Apply Stock Adjustment")
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (company.enableQrTracking) {
                    OutlinedButton(onClick = { onDismiss(); onShowQr() }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("QR & Barcode")
                    }
                }
                OutlinedButton(onClick = { onDismiss(); onEdit() }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Edit Master")
                }
            }
        }
    }
}

@Composable
fun CategoryEditorDialog(
    existing: Category?,
    allCategories: List<Category>,
    onDismiss: () -> Unit,
    onSave: (categoryId: String?, name: String, parentId: String?, description: String?) -> Unit
) {
    var catName by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var catDesc by remember(existing) { mutableStateOf(existing?.description.orEmpty()) }
    var parentId by remember(existing) { mutableStateOf(existing?.parentCategoryId) }

    val availableParents = remember(allCategories, existing) {
        allCategories.filter { it.id != existing?.id }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Category / Subcategory" else "Edit Category") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = catName,
                    onValueChange = { catName = it },
                    label = { Text("Category Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (availableParents.isNotEmpty()) {
                    Text("Parent Category (Optional Subcategory)", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = parentId == null,
                            onClick = { parentId = null },
                            label = { Text("Top-Level") }
                        )
                        availableParents.forEach { p ->
                            FilterChip(
                                selected = parentId == p.id,
                                onClick = { parentId = p.id },
                                label = { Text(p.name) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = catDesc,
                    onValueChange = { catDesc = it },
                    label = { Text("Description") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = catName.trim().isNotEmpty(),
                onClick = { onSave(existing?.id, catName, parentId, catDesc) }
            ) { Text(if (existing == null) "Create" else "Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun WarehouseEditorDialog(
    existing: Warehouse?,
    onDismiss: () -> Unit,
    onSave: (id: String?, name: String, code: String, type: LocationType, address: String?, racks: String?, active: Boolean) -> Unit
) {
    var whName by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var whCode by remember(existing) { mutableStateOf(existing?.code.orEmpty()) }
    var whType by remember(existing) { mutableStateOf(safeEnum(existing?.locationType, LocationType.WAREHOUSE)) }
    var whAddress by remember(existing) { mutableStateOf(existing?.address.orEmpty()) }
    var whRacks by remember(existing) { mutableStateOf(existing?.racksInfo.orEmpty()) }
    var active by remember(existing) { mutableStateOf(existing?.active ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Warehouse / Branch" else "Edit Location") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = whName,
                    onValueChange = { whName = it },
                    label = { Text("Location Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = whCode,
                    onValueChange = { whCode = it.uppercase() },
                    label = { Text("Location Code (e.g., BR-02)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LocationType.entries.forEach { t ->
                        FilterChip(
                            selected = whType == t,
                            onClick = { whType = t },
                            label = { Text(t.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = whAddress,
                    onValueChange = { whAddress = it },
                    label = { Text("Address / Route") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = whRacks,
                    onValueChange = { whRacks = it },
                    label = { Text("Rack & Bin Info") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (existing != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Location Active", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = whName.trim().isNotEmpty(),
                onClick = { onSave(existing?.id, whName, whCode, whType, whAddress, whRacks, active) }
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
