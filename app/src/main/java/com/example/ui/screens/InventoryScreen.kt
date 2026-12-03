package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.Warehouse
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.Category
import com.example.data.Company
import com.example.data.CustomFieldDef
import com.example.data.CustomFieldEntity
import com.example.data.LocationType
import com.example.data.Product
import com.example.data.StockModel
import com.example.data.StockTransfer
import com.example.data.TransferStatus
import com.example.data.Warehouse
import com.example.data.safeEnum
import com.example.localization.LocalStockoraStrings
import com.example.ui.components.DeterministicBarcodeCanvas
import com.example.ui.components.DeterministicQrCanvas
import com.example.ui.components.StatusPill
import com.example.ui.components.StockoraEmptyState
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StockoraAmber
import com.example.ui.theme.StockoraCrimson
import com.example.ui.theme.StockoraEmerald
import com.example.ui.theme.StockoraSkyAccent
import com.example.ui.theme.StockoraTeal
import com.example.util.FormatUtils
import com.example.viewmodel.StockoraViewModel
import com.example.viewmodel.WorkspaceUiState

@Composable
fun InventoryScreen(
    state: WorkspaceUiState,
    company: Company,
    viewModel: StockoraViewModel,
    initialSubTab: Int = 0
) {
    val strings = LocalStockoraStrings.current
    var selectedSubTab by remember(initialSubTab) { mutableIntStateOf(initialSubTab) }
    var searchQuery by remember { mutableStateOf("") }
    var showArchived by remember { mutableStateOf(false) }

    var editingProduct by remember { mutableStateOf<Product?>(null) }
    var inspectingProduct by remember { mutableStateOf<Product?>(null) }
    var showProductDialog by remember { mutableStateOf(false) }
    var qrPreviewProduct by remember { mutableStateOf<Product?>(null) }
    var editingCategory by remember { mutableStateOf<Category?>(null) }
    var showCategoryDialog by remember { mutableStateOf(false) }
    var editingWarehouse by remember { mutableStateOf<Warehouse?>(null) }
    var showWarehouseDialog by remember { mutableStateOf(false) }
    var showTransferDialog by remember { mutableStateOf(false) }
    var receivingTransfer by remember { mutableStateOf<StockTransfer?>(null) }

    val subTabs = buildList {
        add(0 to strings.products)
        add(1 to strings.categories)
        add(2 to strings.warehouses)
        add(3 to strings.transfers)
        if (company.enableQrTracking) add(4 to strings.qrHub)
    }

    Scaffold(
        floatingActionButton = {
            if (selectedSubTab in 0..3) {
                FloatingActionButton(
                    onClick = {
                        when (selectedSubTab) {
                            0 -> {
                                editingProduct = null
                                showProductDialog = true
                            }
                            1 -> {
                                editingCategory = null
                                showCategoryDialog = true
                            }
                            2 -> {
                                editingWarehouse = null
                                showWarehouseDialog = true
                            }
                            3 -> showTransferDialog = true
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("inventory_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add inventory record")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Segment Selector Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                subTabs.forEach { (idx, label) ->
                    FilterChip(
                        selected = selectedSubTab == idx,
                        onClick = { selectedSubTab = idx },
                        label = { Text(label) }
                    )
                }
            }

            when (selectedSubTab) {
                0 -> {
                    // Products Tab
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(strings.searchPlaceholder) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = showArchived,
                            onClick = { showArchived = !showArchived },
                            label = { Text(if (showArchived) "Archived" else "Active") }
                        )
                    }

                    val filtered = remember(state.products, searchQuery, showArchived) {
                        state.products.filter { p ->
                            p.archived == showArchived && (
                                searchQuery.isBlank() ||
                                    p.name.contains(searchQuery, ignoreCase = true) ||
                                    p.sku.contains(searchQuery, ignoreCase = true) ||
                                    p.categoryName.contains(searchQuery, ignoreCase = true) ||
                                    (p.barcode?.contains(searchQuery, ignoreCase = true) == true)
                                )
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (filtered.isEmpty()) {
                            item {
                                StockoraEmptyState(
                                    icon = Icons.Default.Inventory2,
                                    title = strings.emptyStateTitle,
                                    subtitle = "Add products with custom SKUs, stock models, and reorder thresholds.",
                                    actionLabel = strings.addProduct,
                                    onAction = {
                                        editingProduct = null
                                        showProductDialog = true
                                    }
                                )
                            }
                        } else {
                            items(filtered, key = { it.id }) { product ->
                                ProductMasterCard(
                                    product = product,
                                    company = company,
                                    onInspect = { inspectingProduct = product },
                                    onEdit = {
                                        editingProduct = product
                                        showProductDialog = true
                                    },
                                    onShowQr = { qrPreviewProduct = product },
                                    onToggleArchive = { viewModel.toggleArchiveProduct(product) }
                                )
                            }
                        }
                        item { Spacer(Modifier.height(72.dp)) }
                    }
                }

                1 -> {
                    // Categories Tab
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (state.categories.isEmpty()) {
                            item {
                                StockoraEmptyState(
                                    icon = Icons.Default.Category,
                                    title = "No Categories Yet",
                                    subtitle = "Organize products into categories and subcategories.",
                                    actionLabel = strings.addCategory,
                                    onAction = { showCategoryDialog = true }
                                )
                            }
                        } else {
                            items(state.categories, key = { it.id }) { cat ->
                                val itemCount = state.products.count { it.categoryId == cat.id && !it.archived }
                                val parentName = state.categories.firstOrNull { it.id == cat.parentCategoryId }?.name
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
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (parentName != null) "$parentName › ${cat.name}" else cat.name,
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                            Text(
                                                text = "${cat.description ?: "Category folder"} · $itemCount active products",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Row {
                                            IconButton(onClick = {
                                                editingCategory = cat
                                                showCategoryDialog = true
                                            }) {
                                                Icon(Icons.Default.Edit, contentDescription = "Edit category")
                                            }
                                            IconButton(onClick = { viewModel.deleteCategory(cat) }) {
                                                Icon(
                                                    Icons.Default.Delete,
                                                    contentDescription = "Delete category",
                                                    tint = MaterialTheme.colorScheme.error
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

                2 -> {
                    // Warehouses & Branches Tab
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (state.warehouses.isEmpty()) {
                            item {
                                StockoraEmptyState(
                                    icon = Icons.Default.Warehouse,
                                    title = "No Locations Configured",
                                    subtitle = "Add warehouses, branches, retail stores, or delivery vehicles.",
                                    actionLabel = strings.addWarehouse,
                                    onAction = {
                                        editingWarehouse = null
                                        showWarehouseDialog = true
                                    }
                                )
                            }
                        } else {
                            items(state.warehouses, key = { it.id }) { wh ->
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.clickable {
                                        editingWarehouse = wh
                                        showWarehouseDialog = true
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(wh.name, style = MaterialTheme.typography.titleMedium)
                                                StatusPill(wh.locationType, MaterialTheme.colorScheme.primary)
                                            }
                                            Text(
                                                text = "Code: ${wh.code} · ${wh.racksInfo ?: "Standard bin layout"}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (!wh.address.isNullOrBlank()) {
                                                Text(
                                                    text = wh.address,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            StatusPill(
                                                label = if (wh.active) "ACTIVE" else "INACTIVE",
                                                color = if (wh.active) StockoraEmerald else StockoraAmber
                                            )
                                            IconButton(onClick = {
                                                editingWarehouse = wh
                                                showWarehouseDialog = true
                                            }) {
                                                Icon(Icons.Default.Edit, contentDescription = "Edit location")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(72.dp)) }
                    }
                }

                3 -> {
                    // Smart Stock Transfers Tab
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (state.transfers.isEmpty()) {
                            item {
                                StockoraEmptyState(
                                    icon = Icons.Default.SwapHoriz,
                                    title = "No Stock Transfers Yet",
                                    subtitle = "Move inventory safely across warehouses, branches, stores, and vehicles.",
                                    actionLabel = strings.createTransfer,
                                    onAction = { showTransferDialog = true }
                                )
                            }
                        } else {
                            items(state.transfers, key = { it.id }) { trf ->
                                val canReceive = trf.status in listOf(
                                    TransferStatus.PENDING.name,
                                    TransferStatus.IN_TRANSIT.name,
                                    TransferStatus.PARTIAL_RECEIVED.name
                                )
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = trf.transferNumber,
                                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            StatusPill(
                                                label = trf.status,
                                                color = when (trf.status) {
                                                    TransferStatus.RECEIVED.name -> StockoraEmerald
                                                    TransferStatus.PARTIAL_RECEIVED.name -> StockoraAmber
                                                    TransferStatus.CANCELLED.name -> StockoraCrimson
                                                    else -> StockoraSkyAccent
                                                }
                                            )
                                        }
                                        Text(trf.productName, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "${trf.fromWarehouseName}  →  ${trf.toWarehouseName}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Sent: ${FormatUtils.formatQuantity(trf.sentQuantity)} · Recv: ${FormatUtils.formatQuantity(trf.receivedQuantity)} · Diff: ${FormatUtils.formatQuantity(trf.differenceQuantity)}",
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                            if (canReceive) {
                                                Button(
                                                    onClick = { receivingTransfer = trf },
                                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                                ) {
                                                    Text("Confirm Receive")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(72.dp)) }
                    }
                }

                4 -> {
                    // QR & Barcode Verification + Multi-Scan Batch Hub
                    QrBatchVerificationHub(
                        products = state.products.filter { !it.archived },
                        onProcessBatch = { items, delta, note ->
                            viewModel.batchAdjustByQr(items, delta, note)
                        }
                    )
                }
            }
        }
    }

    if (showProductDialog) {
        ProductEditorDialog(
            company = company,
            existing = editingProduct,
            categories = state.categories,
            customFields = state.customFields.filter { it.entityType == CustomFieldEntity.PRODUCT.name && it.visible },
            onDismiss = { showProductDialog = false },
            onSave = { name, sku, barcode, catId, catName, model, unit, pPrice, sPrice, tax, stock, empty, min, max, reorder, batch, serial, expiry, cfMap, img ->
                viewModel.saveProduct(
                    editingProduct?.id, name, sku, barcode, catId, catName, model, unit,
                    pPrice, sPrice, tax, stock, empty, min, max, reorder, batch, serial, expiry, cfMap, img
                )
                showProductDialog = false
            }
        )
    }

    if (qrPreviewProduct != null) {
        val prod = qrPreviewProduct!!
        AlertDialog(
            onDismissRequest = { qrPreviewProduct = null },
            title = { Text("${prod.name} · Digital Label") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DeterministicQrCanvas(
                        code = prod.qrCode ?: prod.sku,
                        modifier = Modifier.size(170.dp)
                    )
                    Text(
                        text = prod.qrCode ?: "STK:${prod.sku}",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily)
                    )
                    DeterministicBarcodeCanvas(
                        code = prod.barcode ?: prod.sku,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    )
                    Text(
                        text = "SKU: ${prod.sku} · Barcode: ${prod.barcode ?: "N/A"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = { qrPreviewProduct = null }) { Text("Done") }
            }
        )
    }

    if (inspectingProduct != null) {
        val currentProd = state.products.firstOrNull { it.id == inspectingProduct!!.id } ?: inspectingProduct!!
        ProductDetailSheet(
            product = currentProd,
            company = company,
            onDismiss = { inspectingProduct = null },
            onEdit = {
                editingProduct = currentProd
                showProductDialog = true
            },
            onShowQr = { qrPreviewProduct = currentProd },
            onQuickAdjust = { txType, delta, reason ->
                viewModel.quickAdjustStock(currentProd, txType, delta, reason)
            }
        )
    }

    if (showCategoryDialog) {
        CategoryEditorDialog(
            existing = editingCategory,
            allCategories = state.categories,
            onDismiss = { showCategoryDialog = false },
            onSave = { id, name, parentId, desc ->
                viewModel.saveCategory(id, name, parentId, editingCategory?.sortOrder ?: state.categories.size.toLong(), desc)
                showCategoryDialog = false
            }
        )
    }

    if (showWarehouseDialog) {
        WarehouseEditorDialog(
            existing = editingWarehouse,
            onDismiss = { showWarehouseDialog = false },
            onSave = { id, name, code, type, address, racks, active ->
                if (id == null) {
                    viewModel.saveWarehouse(name, code, type, address, racks)
                } else {
                    viewModel.updateWarehouse(id, name, code, type, address, racks, active)
                }
                showWarehouseDialog = false
            }
        )
    }

    if (showTransferDialog) {
        TransferCreateDialog(
            warehouses = state.warehouses,
            products = state.products.filter { !it.archived },
            onDismiss = { showTransferDialog = false },
            onCreate = { fromWh, toWh, prod, qty, notes ->
                viewModel.createTransfer(fromWh, toWh, prod, qty, notes)
                showTransferDialog = false
            }
        )
    }

    if (receivingTransfer != null) {
        val trf = receivingTransfer!!
        var recvQtyText by remember(trf.id) { mutableStateOf(trf.sentQuantity.toInt().toString()) }
        AlertDialog(
            onDismissRequest = { receivingTransfer = null },
            title = { Text("Confirm Transfer ${trf.transferNumber}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${trf.productName} (${trf.fromWarehouseName} → ${trf.toWarehouseName})")
                    Text("Dispatched Quantity: ${FormatUtils.formatQuantity(trf.sentQuantity)}", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = recvQtyText,
                        onValueChange = { recvQtyText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("Actual Received Quantity") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    val parsed = recvQtyText.toDoubleOrNull() ?: 0.0
                    val diff = (trf.sentQuantity - parsed).coerceAtLeast(0.0)
                    if (diff > 0) {
                        Text(
                            text = "Difference reported: ${FormatUtils.formatQuantity(diff)} (Partial Receive)",
                            style = MaterialTheme.typography.bodySmall,
                            color = StockoraAmber
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.receiveTransfer(trf, recvQtyText.toDoubleOrNull() ?: trf.sentQuantity)
                        receivingTransfer = null
                    }
                ) { Text("Confirm Receipt") }
            },
            dismissButton = {
                TextButton(onClick = { receivingTransfer = null }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
private fun ProductMasterCard(
    product: Product,
    company: Company,
    onInspect: () -> Unit,
    onEdit: () -> Unit,
    onShowQr: () -> Unit,
    onToggleArchive: () -> Unit
) {
    val stockColor = when {
        product.currentStock <= 0.0 -> StockoraCrimson
        product.currentStock <= product.minStockLevel -> StockoraAmber
        else -> StockoraEmerald
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.clickable(onClick = onInspect)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Inventory2,
                            contentDescription = product.name,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = product.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${product.sku} · ${product.categoryName} · ${product.stockModel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                StatusPill(
                    label = FormatUtils.formatQuantity(product.currentStock, product.unit),
                    color = stockColor
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Sell: ${FormatUtils.formatCurrency(product.sellingPrice, company.currencySymbol)}  ·  Buy: ${FormatUtils.formatCurrency(product.purchasePrice, company.currencySymbol)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily)
                    )
                    if (company.enableExchangeEngine && (product.stockModel == StockModel.EXCHANGE.name || product.emptyStock > 0)) {
                        Text(
                            text = "Empty Stock: ${FormatUtils.formatQuantity(product.emptyStock, product.unit)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = StockoraTeal
                        )
                    }
                }
                Row {
                    if (company.enableQrTracking) {
                        IconButton(onClick = onShowQr) {
                            Icon(Icons.Default.QrCode2, contentDescription = "View QR and barcode")
                        }
                    }
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit product")
                    }
                    IconButton(onClick = onToggleArchive) {
                        Icon(
                            imageVector = if (product.archived) Icons.Default.Unarchive else Icons.Default.Archive,
                            contentDescription = if (product.archived) "Restore product" else "Archive product"
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProductEditorDialog(
    company: Company,
    existing: Product?,
    categories: List<Category>,
    customFields: List<CustomFieldDef>,
    onDismiss: () -> Unit,
    onSave: (
        name: String, sku: String, barcode: String?, catId: String?, catName: String,
        model: StockModel, unit: String, pPrice: Double, sPrice: Double, tax: Double,
        stock: Double, empty: Double, min: Double, max: Double, reorder: Double,
        batch: String?, serial: String?, expiry: String?, cfMap: Map<String, String>, img: String?
    ) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var sku by remember { mutableStateOf(existing?.sku.orEmpty()) }
    var barcode by remember { mutableStateOf(existing?.barcode.orEmpty()) }
    var selectedCatId by remember { mutableStateOf(existing?.categoryId) }
    var selectedCatName by remember { mutableStateOf(existing?.categoryName ?: "General") }
    var stockModel by remember { mutableStateOf(safeEnum(existing?.stockModel, StockModel.QUANTITY)) }
    var unit by remember { mutableStateOf(existing?.unit ?: "pcs") }
    var purchasePrice by remember { mutableStateOf(existing?.purchasePrice?.toString() ?: "0") }
    var sellingPrice by remember { mutableStateOf(existing?.sellingPrice?.toString() ?: "0") }
    var currentStock by remember { mutableStateOf(existing?.currentStock?.toString() ?: "0") }
    var emptyStock by remember { mutableStateOf(existing?.emptyStock?.toString() ?: "0") }
    var minStock by remember { mutableStateOf(existing?.minStockLevel?.toString() ?: "5") }
    var batchNumber by remember { mutableStateOf(existing?.batchNumber.orEmpty()) }
    var serialNumber by remember { mutableStateOf(existing?.serialNumber.orEmpty()) }
    var expiryDate by remember { mutableStateOf(existing?.expiryDateIso.orEmpty()) }
    var imageUri by remember { mutableStateOf(existing?.imageUri) }
    var customValues by remember { mutableStateOf(existing?.customFieldValues.orEmpty()) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) imageUri = uri.toString() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Product" else "Edit Product") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (imageUri == null) "Product Photo" else "Change Photo")
                    }
                    if (imageUri != null) {
                        AsyncImage(
                            model = imageUri,
                            contentDescription = "Selected product photo",
                            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)),
                            contentScale = ContentScale.Crop
                        )
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Product Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sku,
                        onValueChange = { sku = it.uppercase() },
                        label = { Text("SKU Code") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = unit,
                        onValueChange = { unit = it },
                        label = { Text("Unit") },
                        singleLine = true,
                        modifier = Modifier.weight(0.7f)
                    )
                }
                OutlinedTextField(
                    value = barcode,
                    onValueChange = { barcode = it },
                    label = { Text("Barcode / EAN (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (categories.isNotEmpty()) {
                    Text("Category", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        categories.forEach { cat ->
                            FilterChip(
                                selected = selectedCatId == cat.id,
                                onClick = {
                                    selectedCatId = cat.id
                                    selectedCatName = cat.name
                                },
                                label = { Text(cat.name) }
                            )
                        }
                    }
                }

                Text("Stock Model", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StockModel.entries.forEach { model ->
                        FilterChip(
                            selected = stockModel == model,
                            onClick = { stockModel = model },
                            label = { Text(model.label) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = purchasePrice,
                        onValueChange = { purchasePrice = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Buy Price") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = sellingPrice,
                        onValueChange = { sellingPrice = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Sell Price") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = currentStock,
                        onValueChange = { currentStock = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Current Stock") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minStock,
                        onValueChange = { minStock = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Min Alert") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (company.enableExchangeEngine || stockModel == StockModel.EXCHANGE) {
                    OutlinedTextField(
                        value = emptyStock,
                        onValueChange = { emptyStock = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Opening Empty Stock") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (stockModel == StockModel.BATCH) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = batchNumber,
                            onValueChange = { batchNumber = it },
                            label = { Text("Batch / Lot #") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = expiryDate,
                            onValueChange = { expiryDate = it },
                            label = { Text("Expiry YYYY-MM-DD") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                if (stockModel == StockModel.SERIAL) {
                    OutlinedTextField(
                        value = serialNumber,
                        onValueChange = { serialNumber = it },
                        label = { Text("Serial Number") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Dynamic Company Custom Fields rendered automatically
                if (customFields.isNotEmpty()) {
                    Text("Company Custom Fields", style = MaterialTheme.typography.labelLarge)
                    customFields.forEach { cf ->
                        OutlinedTextField(
                            value = customValues[cf.label].orEmpty(),
                            onValueChange = { v -> customValues = customValues + (cf.label to v) },
                            label = { Text("${cf.label}${if (cf.required) " *" else ""}") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.trim().isNotEmpty(),
                onClick = {
                    val minVal = minStock.toDoubleOrNull() ?: 5.0
                    onSave(
                        name, sku, barcode, selectedCatId, selectedCatName, stockModel, unit,
                        purchasePrice.toDoubleOrNull() ?: 0.0,
                        sellingPrice.toDoubleOrNull() ?: 0.0,
                        company.taxRatePercent,
                        currentStock.toDoubleOrNull() ?: 0.0,
                        emptyStock.toDoubleOrNull() ?: 0.0,
                        minVal,
                        minVal * 20,
                        minVal * 2,
                        batchNumber, serialNumber, expiryDate, customValues, imageUri
                    )
                }
            ) { Text("Save Product") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun TransferCreateDialog(
    warehouses: List<Warehouse>,
    products: List<Product>,
    onDismiss: () -> Unit,
    onCreate: (Warehouse, Warehouse, Product, Double, String?) -> Unit
) {
    var fromWh by remember { mutableStateOf(warehouses.firstOrNull()) }
    var toWh by remember { mutableStateOf(warehouses.getOrNull(1)) }
    var selectedProd by remember { mutableStateOf(products.firstOrNull()) }
    var qtyText by remember { mutableStateOf("10") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Stock Transfer") },
        text = {
            if (warehouses.size < 2 || products.isEmpty()) {
                Text("Add at least 2 warehouses/branches and 1 active product to create a stock transfer.")
            } else {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("From Location", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        warehouses.forEach { w ->
                            FilterChip(
                                selected = fromWh?.id == w.id,
                                onClick = { fromWh = w },
                                label = { Text("${w.code} · ${w.name}") }
                            )
                        }
                    }
                    Text("To Location", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        warehouses.forEach { w ->
                            FilterChip(
                                selected = toWh?.id == w.id,
                                onClick = { toWh = w },
                                label = { Text("${w.code} · ${w.name}") }
                            )
                        }
                    }
                    Text("Product", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        products.forEach { p ->
                            FilterChip(
                                selected = selectedProd?.id == p.id,
                                onClick = { selectedProd = p },
                                label = { Text(p.name) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Quantity to Dispatch *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Dispatch Note / Vehicle #") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = fromWh != null && toWh != null && fromWh!!.id != toWh!!.id && selectedProd != null && (qtyText.toDoubleOrNull() ?: 0.0) > 0,
                onClick = {
                    onCreate(fromWh!!, toWh!!, selectedProd!!, qtyText.toDoubleOrNull() ?: 1.0, notes)
                }
            ) { Text("Dispatch Transfer") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun QrBatchVerificationHub(
    products: List<Product>,
    onProcessBatch: (List<Product>, Double, String) -> Unit
) {
    var codeInput by remember { mutableStateOf("") }
    var batchQueue by remember { mutableStateOf<List<Product>>(emptyList()) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var deltaText by remember { mutableStateOf("1") }
    var isAddMode by remember { mutableStateOf(true) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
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
                    Text("QR & Barcode Batch Verifier", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Enter or scan product SKU, Barcode, or QR code. Duplicate scans are automatically detected before one-save batch processing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = codeInput,
                            onValueChange = { codeInput = it },
                            label = { Text("SKU / QR / Barcode") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val q = codeInput.trim()
                                val match = products.firstOrNull {
                                    it.sku.equals(q, ignoreCase = true) ||
                                        it.qrCode.equals(q, ignoreCase = true) ||
                                        it.barcode.equals(q, ignoreCase = true)
                                }
                                when {
                                    match == null -> feedback = "No product found for code '$q'."
                                    batchQueue.any { it.id == match.id } -> feedback = "Duplicate scan blocked: ${match.sku} is already in batch queue."
                                    else -> {
                                        batchQueue = batchQueue + match
                                        codeInput = ""
                                        feedback = "Verified & added ${match.name} (${match.sku})."
                                    }
                                }
                            }
                        ) { Text("Verify") }
                    }
                    if (feedback != null) {
                        Text(
                            text = feedback!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (feedback!!.startsWith("Verified")) StockoraEmerald else StockoraAmber
                        )
                    }

                    // Quick tap chips from existing catalog for rapid verification
                    if (products.isNotEmpty()) {
                        Text("Quick Tap Catalog Items to Queue:", style = MaterialTheme.typography.labelMedium)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            products.take(10).forEach { prod ->
                                val alreadyQueued = batchQueue.any { it.id == prod.id }
                                FilterChip(
                                    selected = alreadyQueued,
                                    onClick = {
                                        if (alreadyQueued) {
                                            feedback = "Duplicate scan detected for ${prod.sku}."
                                        } else {
                                            batchQueue = batchQueue + prod
                                            feedback = "Verified ${prod.sku} into batch queue."
                                        }
                                    },
                                    label = { Text(prod.sku) }
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(selected = isAddMode, onClick = { isAddMode = true }, label = { Text("Receive (+)") })
                        FilterChip(selected = !isAddMode, onClick = { isAddMode = false }, label = { Text("Issue (-)") })
                        OutlinedTextField(
                            value = deltaText,
                            onValueChange = { deltaText = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("Qty / Item") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Button(
                        enabled = batchQueue.isNotEmpty(),
                        onClick = {
                            val mag = (deltaText.toDoubleOrNull() ?: 1.0).coerceAtLeast(0.1)
                            val signedDelta = if (isAddMode) mag else -mag
                            onProcessBatch(batchQueue, signedDelta, "QR Multi-Scan One-Save Batch")
                            batchQueue = emptyList()
                            feedback = "Batch saved to cloud inventory."
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("One-Save Batch (${batchQueue.size} verified items)")
                    }
                }
            }
        }

        items(batchQueue, key = { it.id }) { prod ->
            Card(
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(prod.name, style = MaterialTheme.typography.titleSmall)
                        Text("${prod.sku} · Stock: ${FormatUtils.formatQuantity(prod.currentStock, prod.unit)}", style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { batchQueue = batchQueue.filterNot { it.id == prod.id } }) {
                        Text("Remove")
                    }
                }
            }
        }
    }
}
