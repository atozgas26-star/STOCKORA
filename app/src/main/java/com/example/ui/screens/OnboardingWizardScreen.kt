package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.BusinessType
import com.example.data.GlobalCountryPresets
import com.example.data.PlanTier
import com.example.localization.StockoraLanguages
import com.example.ui.theme.BrandPalettePresets
import com.example.ui.theme.parseHexColorOrDefault

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingWizardScreen(
    isBusy: Boolean,
    allowCancel: Boolean,
    onCancel: () -> Unit,
    onCreateCompany: (
        name: String,
        businessType: BusinessType,
        country: String,
        currencyCode: String,
        currencySymbol: String,
        languageDefault: String,
        taxName: String,
        taxRatePercent: Double,
        taxInclusive: Boolean,
        invoicePrefix: String,
        primaryColorHex: String,
        accentColorHex: String,
        logoUri: String?,
        enableQrTracking: Boolean,
        enableExchangeEngine: Boolean,
        planTier: PlanTier,
        includeStarterCatalog: Boolean
    ) -> Unit
) {
    if (allowCancel) {
        BackHandler { onCancel() }
    }

    var step by remember { mutableIntStateOf(1) }
    var companyName by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(BusinessType.WHOLESALE) }
    var selectedCountry by remember { mutableStateOf(GlobalCountryPresets.first()) }
    var customCurrencyCode by remember { mutableStateOf(selectedCountry.currencyCode) }
    var customCurrencySymbol by remember { mutableStateOf(selectedCountry.currencySymbol) }

    var languageDefault by remember { mutableStateOf("en") }
    var taxName by remember { mutableStateOf(selectedCountry.defaultTaxName) }
    var taxRateText by remember { mutableStateOf(selectedCountry.defaultTaxRate.toString()) }
    var taxInclusive by remember { mutableStateOf(false) }
    var invoicePrefix by remember { mutableStateOf("STK") }
    var enableQr by remember { mutableStateOf(true) }
    var enableExchange by remember { mutableStateOf(false) }

    var selectedPalette by remember { mutableStateOf(BrandPalettePresets.first()) }
    var logoUri by remember { mutableStateOf<String?>(null) }
    var selectedPlan by remember { mutableStateOf(PlanTier.PRO) }
    var includeStarterCatalog by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    // Zero-permission Google Play Policy compliant Photo Picker
    val logoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            logoUri = uri.toString()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (allowCancel || step > 1) {
                    IconButton(
                        onClick = {
                            if (step > 1) step-- else onCancel()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Register Company Workspace",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "Step $step of 3 · Independent Multi-Tenant Setup",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            LinearProgressIndicator(
                progress = { step / 3f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
            )

            when (step) {
                1 -> {
                    OutlinedTextField(
                        value = companyName,
                        onValueChange = {
                            companyName = it
                            validationError = null
                        },
                        label = { Text("Company Name *") },
                        placeholder = { Text("e.g., Apex Industrial Supply Co.") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_company_name_input")
                    )

                    Text("Business Industry / Model", style = MaterialTheme.typography.titleSmall)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        BusinessType.entries.forEach { type ->
                            FilterChip(
                                selected = selectedType == type,
                                onClick = {
                                    selectedType = type
                                    enableExchange = type.suggestExchange
                                },
                                label = { Text(type.label) }
                            )
                        }
                    }

                    Text("Country & Currency", style = MaterialTheme.typography.titleSmall)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        GlobalCountryPresets.forEach { preset ->
                            FilterChip(
                                selected = selectedCountry.country == preset.country,
                                onClick = {
                                    selectedCountry = preset
                                    customCurrencyCode = preset.currencyCode
                                    customCurrencySymbol = preset.currencySymbol
                                    taxName = preset.defaultTaxName
                                    taxRateText = preset.defaultTaxRate.toString()
                                },
                                label = { Text("${preset.country} (${preset.currencyCode})") }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = customCurrencyCode,
                            onValueChange = { customCurrencyCode = it.uppercase().take(6) },
                            label = { Text("Currency Code") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = customCurrencySymbol,
                            onValueChange = { customCurrencySymbol = it.take(6) },
                            label = { Text("Symbol") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                2 -> {
                    Text("Default Workspace Language", style = MaterialTheme.typography.titleSmall)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        StockoraLanguages.forEach { lang ->
                            FilterChip(
                                selected = languageDefault == lang.code,
                                onClick = { languageDefault = lang.code },
                                label = { Text("${lang.nativeName}${if (lang.isRtl) " (RTL)" else ""}") }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = taxName,
                            onValueChange = { taxName = it.take(20) },
                            label = { Text("Tax / VAT Name") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = taxRateText,
                            onValueChange = { taxRateText = it.filter { ch -> ch.isDigit() || ch == '.' }.take(6) },
                            label = { Text("Rate (%)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = invoicePrefix,
                        onValueChange = { invoicePrefix = it.uppercase().take(10) },
                        label = { Text("Invoice Number Prefix") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ToggleConfigRow(
                                title = "Tax-Inclusive Pricing",
                                subtitle = "Product prices already include $taxName",
                                checked = taxInclusive,
                                onCheckedChange = { taxInclusive = it }
                            )
                            ToggleConfigRow(
                                title = "Enable QR & Barcode Tracking",
                                subtitle = "Generate unique QR codes and batch-verify inventory",
                                checked = enableQr,
                                onCheckedChange = { enableQr = it }
                            )
                            ToggleConfigRow(
                                title = "Enable Smart Exchange Engine",
                                subtitle = "Track outgoing full items & customer empty returns",
                                checked = enableExchange,
                                onCheckedChange = { enableExchange = it }
                            )
                        }
                    }
                }

                3 -> {
                    Text("Company Brand Palette", style = MaterialTheme.typography.titleSmall)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BrandPalettePresets.forEach { preset ->
                            val isSelected = selectedPalette.first == preset.first
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier.clickable { selectedPalette = preset }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(parseHexColorOrDefault(preset.second, Color.Blue))
                                    )
                                    Text(preset.first, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }

                    // Company Logo via Android Photo Picker
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (logoUri != null) {
                                    AsyncImage(
                                        model = logoUri,
                                        contentDescription = "Selected company logo",
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(12.dp)),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AddPhotoAlternate,
                                            contentDescription = "Upload logo",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Column {
                                    Text("Company Logo (Optional)", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Zero-permission Android Photo Picker",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    logoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                            ) {
                                Text(if (logoUri == null) "Pick Logo" else "Change")
                            }
                        }
                    }

                    Text("Select SaaS Subscription Plan", style = MaterialTheme.typography.titleSmall)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PlanTier.entries.forEach { plan ->
                            val selected = selectedPlan == plan
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    else MaterialTheme.colorScheme.surface
                                ),
                                border = BorderStroke(
                                    if (selected) 2.dp else 1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedPlan = plan }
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
                                            text = "${plan.label} · ${if (plan.priceMonthlyUsd == 0) "Free" else "$${plan.priceMonthlyUsd}/mo (14-day trial)"}",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                        )
                                        Text(
                                            text = plan.highlights.joinToString(" · "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = "Selected plan",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Explicit Opt-in Starter Catalog Checkbox (defaults to false per prompt directive)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { includeStarterCatalog = !includeStarterCatalog }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = includeStarterCatalog,
                            onCheckedChange = { includeStarterCatalog = it }
                        )
                        Spacer(Modifier.width(6.dp))
                        Column {
                            Text(
                                "Load optional industry starter catalog",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                "Leave unchecked to start with a clean empty inventory.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (validationError != null) {
                Text(
                    text = validationError ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (step > 1) {
                    OutlinedButton(
                        onClick = { step-- },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                    ) {
                        Text("Previous")
                    }
                }
                Button(
                    onClick = {
                        if (step == 1) {
                            if (companyName.trim().length < 2) {
                                validationError = "Please enter a company name (at least 2 characters)."
                            } else {
                                validationError = null
                                step = 2
                            }
                        } else if (step == 2) {
                            step = 3
                        } else {
                            onCreateCompany(
                                companyName.trim(),
                                selectedType,
                                selectedCountry.country,
                                customCurrencyCode.ifBlank { "USD" },
                                customCurrencySymbol.ifBlank { "$" },
                                languageDefault,
                                taxName.ifBlank { "VAT" },
                                taxRateText.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 0.0,
                                taxInclusive,
                                invoicePrefix.ifBlank { "INV" },
                                selectedPalette.second,
                                selectedPalette.third,
                                logoUri,
                                enableQr,
                                enableExchange,
                                selectedPlan,
                                includeStarterCatalog
                            )
                        }
                    },
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("onboarding_next_submit_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text(if (step < 3) "Continue" else "Launch Workspace")
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleConfigRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
