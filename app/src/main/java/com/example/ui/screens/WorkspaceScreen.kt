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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AllModulePermissions
import com.example.data.Company
import com.example.data.CustomFieldEntity
import com.example.data.CustomFieldType
import com.example.data.MemberRole
import com.example.data.PlanTier
import com.example.data.TeamMember
import com.example.data.safeEnum
import com.example.localization.LocalStockoraStrings
import com.example.localization.StockoraLanguages
import com.example.ui.components.StatusPill
import com.example.ui.components.StockoraSectionHeader
import com.example.ui.theme.BrandPalettePresets
import com.example.ui.theme.StockoraAmber
import com.example.ui.theme.StockoraCrimson
import com.example.ui.theme.StockoraEmerald
import com.example.ui.theme.parseHexColorOrDefault
import com.example.viewmodel.StockoraViewModel
import com.example.viewmodel.WorkspaceUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkspaceScreen(
    state: WorkspaceUiState,
    company: Company,
    viewModel: StockoraViewModel,
    onRegisterNewCompany: () -> Unit,
    onSignOut: () -> Unit
) {
    val strings = LocalStockoraStrings.current
    val isAdmin = viewModel.currentUserId in company.adminUids || viewModel.isPlatformSuperAdmin

    var showAddMemberDialog by remember { mutableStateOf(false) }
    var editingMember by remember { mutableStateOf<TeamMember?>(null) }
    var showAddCustomFieldDialog by remember { mutableStateOf(false) }
    var showCompanyEditDialog by remember { mutableStateOf(false) }
    var showSuperAdminDialog by remember { mutableStateOf(false) }

    val logoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null && isAdmin) {
            viewModel.updateCompanyBrandingAndConfig(
                updates = mapOf("logoUri" to uri.toString()),
                auditSummary = "Updated company logo via Photo Picker"
            )
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Multi-Company Workspace Switcher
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Apartment, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(strings.switchCompany, style = MaterialTheme.typography.titleMedium)
                        }
                        TextButton(onClick = onRegisterNewCompany, modifier = Modifier.testTag("register_new_company_btn")) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("New Tenant")
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.companies.forEach { tenant ->
                            FilterChip(
                                selected = tenant.id == company.id,
                                onClick = { viewModel.selectCompany(tenant.id) },
                                label = { Text("${tenant.name} (${tenant.currencyCode})") }
                            )
                        }
                    }
                }
            }
        }

        // 2. Company Customization Engine (Identity, Brand Palette, Theme, Modules)
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.ColorLens, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(strings.brandingAppearance, style = MaterialTheme.typography.titleMedium)
                        }
                        if (isAdmin) {
                            TextButton(onClick = { showCompanyEditDialog = true }) { Text("Edit Config") }
                        }
                    }

                    // Theme Mode Switcher
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val currentTheme = state.userProfile?.themeMode ?: "LIGHT"
                        listOf("LIGHT" to "Light", "DARK" to "Dark", "SYSTEM" to "System").forEach { (mode, label) ->
                            FilterChip(
                                selected = currentTheme == mode,
                                onClick = { viewModel.updateThemeMode(mode) },
                                label = { Text(label) }
                            )
                        }
                    }

                    if (isAdmin) {
                        Text("Tenant Brand Palette", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            BrandPalettePresets.forEach { preset ->
                                val selected = company.primaryColorHex.equals(preset.second, ignoreCase = true)
                                Card(
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(
                                        if (selected) 2.dp else 1.dp,
                                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier.clickable {
                                        viewModel.updateCompanyBrandingAndConfig(
                                            updates = mapOf(
                                                "primaryColorHex" to preset.second,
                                                "accentColorHex" to preset.third
                                            ),
                                            auditSummary = "Changed company palette to ${preset.first}"
                                        )
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            Modifier.size(16.dp).clip(CircleShape)
                                                .background(parseHexColorOrDefault(preset.second, Color.Blue))
                                        )
                                        Text(preset.first, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                logoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                        ) {
                            Text("Update Company Logo (Photo Picker)")
                        }

                        // Modular Feature Toggles
                        ModuleToggleRow(
                            title = "QR & Barcode Engine",
                            checked = company.enableQrTracking,
                            onCheckedChange = {
                                viewModel.updateCompanyBrandingAndConfig(
                                    mapOf("enableQrTracking" to it),
                                    "Set QR tracking enabled=$it"
                                )
                            }
                        )
                        ModuleToggleRow(
                            title = "Smart Exchange Engine (Full / Empty)",
                            checked = company.enableExchangeEngine,
                            onCheckedChange = {
                                viewModel.updateCompanyBrandingAndConfig(
                                    mapOf("enableExchangeEngine" to it),
                                    "Set Smart Exchange Engine enabled=$it"
                                )
                            }
                        )
                        ModuleToggleRow(
                            title = "Allow Negative Stock Deductions",
                            checked = company.allowNegativeStock,
                            onCheckedChange = {
                                viewModel.updateCompanyBrandingAndConfig(
                                    mapOf("allowNegativeStock" to it),
                                    "Set allowNegativeStock=$it"
                                )
                            }
                        )
                    }
                }
            }
        }

        // 3. Multi-Language & RTL Switcher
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
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(strings.languageRegion, style = MaterialTheme.typography.titleMedium)
                    }
                    val currentLang = state.userProfile?.languageCode ?: company.languageDefault
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StockoraLanguages.forEach { lang ->
                            FilterChip(
                                selected = currentLang == lang.code,
                                onClick = { viewModel.updateLanguage(lang.code) },
                                label = { Text("${lang.nativeName}${if (lang.isRtl) " · RTL" else ""}") }
                            )
                        }
                    }
                }
            }
        }

        // 4. Custom Fields Engine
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("${strings.customFields} (${state.customFields.size})", style = MaterialTheme.typography.titleMedium)
                        }
                        if (isAdmin) {
                            TextButton(onClick = { showAddCustomFieldDialog = true }) { Text("+ Add Field") }
                        }
                    }
                    if (state.customFields.isEmpty()) {
                        Text(
                            "Create custom Text, Number, Date, Dropdown, or Checkbox fields for your products and records.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        state.customFields.forEach { cf ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${cf.label} (${cf.entityType})", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "${cf.fieldType}${if (cf.required) " · Required" else ""}${if (!cf.visible) " · Hidden" else ""}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (isAdmin) {
                                        IconButton(onClick = { viewModel.toggleCustomFieldVisibility(cf) }) {
                                            Icon(
                                                imageVector = if (cf.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                                contentDescription = "Toggle custom field visibility"
                                            )
                                        }
                                        IconButton(onClick = { viewModel.deleteCustomField(cf) }) {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = "Delete custom field",
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    } else {
                                        StatusPill(cf.fieldType, MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Team & Flexible RBAC Roles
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("${strings.teamRoles} (${state.members.size})", style = MaterialTheme.typography.titleMedium)
                        }
                        if (isAdmin) {
                            TextButton(onClick = { showAddMemberDialog = true }) { Text("+ Add User") }
                        }
                    }
                    state.members.forEach { member ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (member.active) member.displayName else "${member.displayName} (Inactive)",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    "${member.email} · ${member.permissions.size} permissions",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                StatusPill(
                                    label = member.customRoleName ?: member.role,
                                    color = if (member.role == MemberRole.OWNER.name || member.role == MemberRole.ADMIN.name) StockoraEmerald else MaterialTheme.colorScheme.primary
                                )
                                if (isAdmin && member.role != MemberRole.OWNER.name) {
                                    IconButton(onClick = { editingMember = member }) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit team member")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 6. Subscription & SaaS Plan Limits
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.WorkspacePremium, contentDescription = null, tint = StockoraAmber)
                            Text(strings.subscriptionPlan, style = MaterialTheme.typography.titleMedium)
                        }
                        StatusPill("${company.planTier} · ${company.subscriptionStatus}", StockoraEmerald)
                    }

                    val activeTier = PlanTier.fromRaw(company.planTier)
                    QuotaBar("Products", state.products.size, company.maxProducts.toInt())
                    QuotaBar("Team Members", state.members.size, company.maxUsers.toInt())
                    QuotaBar("Warehouses", state.warehouses.size, company.maxWarehouses.toInt())
                    Text(
                        text = "Storage Allocation: ${company.maxStorageMb} MB" +
                            if (!company.subscriptionExpiryIso.isNullOrBlank()) " · Renewal/Expiry: ${company.subscriptionExpiryIso}" else " · Custom Commercial Terms",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (isAdmin && !state.isTenantSuspended) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PlanTier.entries.forEach { tier ->
                                FilterChip(
                                    selected = activeTier == tier,
                                    onClick = {
                                        viewModel.updateCompanyBrandingAndConfig(
                                            updates = mapOf(
                                                "planTier" to tier.name,
                                                "maxUsers" to tier.defaultMaxUsers.toLong(),
                                                "maxProducts" to tier.defaultMaxProducts.toLong(),
                                                "maxWarehouses" to tier.defaultMaxWarehouses.toLong(),
                                                "maxStorageMb" to tier.defaultMaxStorageMb.toLong()
                                            ),
                                            auditSummary = "Switched plan tier to ${tier.label}"
                                        )
                                    },
                                    label = { Text(tier.label) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 7. Alerts & Notifications Preview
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
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("${strings.notifications} (${state.metrics.unreadNotifications} unread)", style = MaterialTheme.typography.titleMedium)
                    }
                    if (state.notifications.isEmpty()) {
                        Text(
                            "All clear — low stock, transfer, and security alerts appear here automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        state.notifications.take(5).forEach { notif ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { if (!notif.read) viewModel.markNotificationRead(notif.id) }
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        notif.title,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = if (notif.read) FontWeight.Normal else FontWeight.Bold
                                        )
                                    )
                                    Text(notif.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (!notif.read) {
                                    StatusPill("NEW", StockoraAmber)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 8. SaaS Super Admin Portal (Visible only to verified Platform Super Admin)
        if (viewModel.isPlatformSuperAdmin) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)),
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(strings.superAdminPortal, style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            "Verified Platform Super Admin · ${state.allPlatformCompanies.size} registered tenant companies.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Button(onClick = { showSuperAdminDialog = true }) {
                            Text("Open Global Tenant Governance")
                        }
                    }
                }
            }
        }

        // 9. Sign Out
        item {
            OutlinedButton(
                onClick = onSignOut,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = StockoraCrimson),
                border = BorderStroke(1.dp, StockoraCrimson.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(strings.signOut)
            }
        }
    }

    if (showCompanyEditDialog) {
        var name by remember { mutableStateOf(company.name) }
        var currencyCode by remember { mutableStateOf(company.currencyCode) }
        var currencySymbol by remember { mutableStateOf(company.currencySymbol) }
        var taxName by remember { mutableStateOf(company.taxName ?: "VAT") }
        var taxRate by remember { mutableStateOf(company.taxRatePercent.toString()) }
        var invoicePrefix by remember { mutableStateOf(company.invoicePrefix ?: "INV") }
        var address by remember { mutableStateOf(company.address.orEmpty()) }
        var phone by remember { mutableStateOf(company.phone.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showCompanyEditDialog = false },
            title = { Text(strings.companySettings) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Company Name") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = currencyCode, onValueChange = { currencyCode = it.uppercase() }, label = { Text("Currency") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = currencySymbol, onValueChange = { currencySymbol = it }, label = { Text("Symbol") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = taxName, onValueChange = { taxName = it }, label = { Text("Tax Name") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = taxRate, onValueChange = { taxRate = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Tax %") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = invoicePrefix, onValueChange = { invoicePrefix = it.uppercase() }, label = { Text("Invoice Prefix") }, singleLine = true)
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone") }, singleLine = true)
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Address") })
                }
            },
            confirmButton = {
                Button(
                    enabled = name.trim().length >= 2,
                    onClick = {
                        viewModel.updateCompanyBrandingAndConfig(
                            updates = mapOf(
                                "name" to name.trim().take(120),
                                "currencyCode" to currencyCode.ifBlank { "USD" }.take(8),
                                "currencySymbol" to currencySymbol.ifBlank { "$" }.take(8),
                                "taxName" to taxName.ifBlank { "VAT" }.take(32),
                                "taxRatePercent" to (taxRate.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 0.0),
                                "invoicePrefix" to invoicePrefix.ifBlank { "INV" }.take(16),
                                "phone" to phone.trim().take(40),
                                "address" to address.trim().take(300)
                            ),
                            auditSummary = "Updated company identity & tax settings"
                        )
                        showCompanyEditDialog = false
                    }
                ) { Text(strings.saveChanges) }
            },
            dismissButton = {
                TextButton(onClick = { showCompanyEditDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    if (showAddCustomFieldDialog) {
        var label by remember { mutableStateOf("") }
        var entity by remember { mutableStateOf(CustomFieldEntity.PRODUCT) }
        var fieldType by remember { mutableStateOf(CustomFieldType.TEXT) }
        var optionsCsv by remember { mutableStateOf("") }
        var required by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showAddCustomFieldDialog = false },
            title = { Text("Add Custom Field") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Field Label *") }, singleLine = true)
                    Text("Target Entity", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CustomFieldEntity.entries.forEach { e ->
                            FilterChip(selected = entity == e, onClick = { entity = e }, label = { Text(e.label) })
                        }
                    }
                    Text("Field Type", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CustomFieldType.entries.forEach { t ->
                            FilterChip(selected = fieldType == t, onClick = { fieldType = t }, label = { Text(t.label) })
                        }
                    }
                    if (fieldType == CustomFieldType.DROPDOWN || fieldType == CustomFieldType.MULTI_SELECT) {
                        OutlinedTextField(
                            value = optionsCsv,
                            onValueChange = { optionsCsv = it },
                            label = { Text("Options (comma-separated)") }
                        )
                    }
                    ModuleToggleRow("Required Field", required) { required = it }
                }
            },
            confirmButton = {
                Button(
                    enabled = label.trim().isNotEmpty(),
                    onClick = {
                        viewModel.addCustomField(entity, label, fieldType, optionsCsv, required)
                        showAddCustomFieldDialog = false
                    }
                ) { Text("Create Field") }
            },
            dismissButton = {
                TextButton(onClick = { showAddCustomFieldDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    if (showAddMemberDialog) {
        var name by remember { mutableStateOf("") }
        var email by remember { mutableStateOf("") }
        var role by remember { mutableStateOf(MemberRole.MANAGER) }
        var customRoleName by remember { mutableStateOf("") }
        var selectedPerms by remember { mutableStateOf(role.defaultPermissions.toSet()) }
        AlertDialog(
            onDismissRequest = { showAddMemberDialog = false },
            title = { Text("Add Team Member & Role") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name *") }, singleLine = true)
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email *") }, singleLine = true)
                    Text("Role (Never grants Platform Super Admin)", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(MemberRole.ADMIN, MemberRole.MANAGER, MemberRole.STAFF, MemberRole.CUSTOM).forEach { r ->
                            FilterChip(
                                selected = role == r,
                                onClick = {
                                    role = r
                                    selectedPerms = r.defaultPermissions.toSet()
                                },
                                label = { Text(r.label) }
                            )
                        }
                    }
                    if (role == MemberRole.CUSTOM) {
                        OutlinedTextField(value = customRoleName, onValueChange = { customRoleName = it }, label = { Text("Custom Role Title") }, singleLine = true)
                    }
                    Text("Module Permissions", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AllModulePermissions.forEach { perm ->
                            val hasPerm = perm in selectedPerms
                            FilterChip(
                                selected = hasPerm,
                                onClick = { selectedPerms = if (hasPerm) selectedPerms - perm else selectedPerms + perm },
                                label = { Text(perm.replace("_", " ")) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = name.trim().isNotEmpty() && email.contains("@"),
                    onClick = {
                        viewModel.addTeamMember(name, email, role, customRoleName, selectedPerms.toList())
                        showAddMemberDialog = false
                    }
                ) { Text("Assign Role") }
            },
            dismissButton = {
                TextButton(onClick = { showAddMemberDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    if (editingMember != null) {
        val m = editingMember!!
        var name by remember(m.id) { mutableStateOf(m.displayName) }
        var role by remember(m.id) { mutableStateOf(safeEnum(m.role, MemberRole.STAFF)) }
        var customRoleName by remember(m.id) { mutableStateOf(m.customRoleName.orEmpty()) }
        var selectedPerms by remember(m.id) { mutableStateOf(m.permissions.toSet()) }
        var active by remember(m.id) { mutableStateOf(m.active) }
        AlertDialog(
            onDismissRequest = { editingMember = null },
            title = { Text("Edit Role & Permissions") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name") }, singleLine = true)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(MemberRole.ADMIN, MemberRole.MANAGER, MemberRole.STAFF, MemberRole.CUSTOM).forEach { r ->
                            FilterChip(
                                selected = role == r,
                                onClick = {
                                    role = r
                                    selectedPerms = r.defaultPermissions.toSet()
                                },
                                label = { Text(r.label) }
                            )
                        }
                    }
                    if (role == MemberRole.CUSTOM) {
                        OutlinedTextField(value = customRoleName, onValueChange = { customRoleName = it }, label = { Text("Custom Role Title") }, singleLine = true)
                    }
                    Text("Module Permissions", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AllModulePermissions.forEach { perm ->
                            val hasPerm = perm in selectedPerms
                            FilterChip(
                                selected = hasPerm,
                                onClick = { selectedPerms = if (hasPerm) selectedPerms - perm else selectedPerms + perm },
                                label = { Text(perm.replace("_", " ")) }
                            )
                        }
                    }
                    ModuleToggleRow("Account Active", active) { active = it }
                    TextButton(
                        onClick = {
                            viewModel.deleteTeamMember(m)
                            editingMember = null
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = StockoraCrimson)
                    ) {
                        Text("Remove Member from Workspace")
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = name.trim().isNotEmpty(),
                    onClick = {
                        viewModel.updateTeamMember(m.id, name, role, customRoleName, selectedPerms.toList(), active)
                        editingMember = null
                    }
                ) { Text("Update Member") }
            },
            dismissButton = {
                TextButton(onClick = { editingMember = null }) { Text(strings.cancel) }
            }
        )
    }

    if (showSuperAdminDialog) {
        var tenantSearch by remember { mutableStateOf("") }
        val filteredTenants = remember(state.allPlatformCompanies, tenantSearch) {
            if (tenantSearch.isBlank()) state.allPlatformCompanies
            else state.allPlatformCompanies.filter {
                it.name.contains(tenantSearch, ignoreCase = true) ||
                    it.country.contains(tenantSearch, ignoreCase = true) ||
                    it.planTier.contains(tenantSearch, ignoreCase = true)
            }
        }
        val activeCount = state.allPlatformCompanies.count { it.subscriptionStatus == "ACTIVE" || it.subscriptionStatus == "TRIAL" }
        val suspendedCount = state.allPlatformCompanies.count { it.subscriptionStatus == "SUSPENDED" }

        AlertDialog(
            onDismissRequest = { showSuperAdminDialog = false },
            title = { Text("STOCKORA SaaS Super Admin") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Platform Health: Online · $activeCount Active/Trial · $suspendedCount Suspended",
                        style = MaterialTheme.typography.bodySmall,
                        color = StockoraEmerald
                    )
                    OutlinedTextField(
                        value = tenantSearch,
                        onValueChange = { tenantSearch = it },
                        placeholder = { Text("Filter tenants by name, country, plan...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    filteredTenants.forEach { tenant ->
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(tenant.name, style = MaterialTheme.typography.titleSmall)
                                    StatusPill(
                                        tenant.subscriptionStatus,
                                        if (tenant.subscriptionStatus == "SUSPENDED") StockoraCrimson else StockoraEmerald
                                    )
                                }
                                val tenantTier = PlanTier.fromRaw(tenant.planTier)
                                Text(
                                    "${tenant.businessType} · ${tenantTier.label} · ${tenant.country} · ${tenant.maxUsers}u / ${tenant.maxProducts}sku",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    PlanTier.entries.forEach { tier ->
                                        FilterChip(
                                            selected = tenantTier == tier,
                                            onClick = {
                                                viewModel.superAdminUpdateCompanyStatus(
                                                    tenant,
                                                    tenant.subscriptionStatus,
                                                    tier
                                                )
                                            },
                                            label = { Text(tier.label) }
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    val isSuspended = tenant.subscriptionStatus == "SUSPENDED"
                                    OutlinedButton(
                                        onClick = {
                                            viewModel.superAdminUpdateCompanyStatus(
                                                tenant,
                                                if (isSuspended) "ACTIVE" else "SUSPENDED",
                                                tenantTier
                                            )
                                        }
                                    ) {
                                        Text(if (isSuspended) "Reactivate" else "Suspend")
                                    }
                                    if (tenant.subscriptionStatus != "EXPIRED") {
                                        TextButton(
                                            onClick = {
                                                viewModel.superAdminUpdateCompanyStatus(tenant, "EXPIRED", tenantTier)
                                            }
                                        ) { Text("Mark Expired") }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showSuperAdminDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun ModuleToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun QuotaBar(label: String, used: Int, limit: Int) {
    val safeLimit = limit.coerceAtLeast(1)
    val ratio = (used.toFloat() / safeLimit.toFloat()).coerceIn(0f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text("$used / $safeLimit", style = MaterialTheme.typography.labelSmall)
        }
        LinearProgressIndicator(
            progress = { ratio },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp))
        )
    }
}
