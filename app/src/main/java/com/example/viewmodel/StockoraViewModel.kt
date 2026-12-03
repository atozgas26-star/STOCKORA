package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AlertNotification
import com.example.data.AuditLog
import com.example.data.BusinessTransaction
import com.example.data.BusinessType
import com.example.data.Category
import com.example.data.Company
import com.example.data.CustomFieldDef
import com.example.data.CustomFieldEntity
import com.example.data.CustomFieldType
import com.example.data.DefaultDashboardWidgets
import com.example.data.LocationType
import com.example.data.MemberRole
import com.example.data.Party
import com.example.data.PartyType
import com.example.data.PaymentMode
import com.example.data.PlanTier
import com.example.data.Product
import com.example.data.StockModel
import com.example.data.StockTransfer
import com.example.data.StockoraRepository
import com.example.data.TeamMember
import com.example.data.TransactionLineDraft
import com.example.data.TxStatus
import com.example.data.TxType
import com.example.data.UserProfile
import com.example.data.Warehouse
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

data class DashboardMetrics(
    val totalProducts: Int = 0,
    val totalStock: Double = 0.0,
    val emptyStock: Double = 0.0,
    val lowStockCount: Int = 0,
    val outOfStockCount: Int = 0,
    val todaySales: Double = 0.0,
    val monthlySales: Double = 0.0,
    val todayPurchases: Double = 0.0,
    val totalReceivables: Double = 0.0,
    val totalPayables: Double = 0.0,
    val customerCount: Int = 0,
    val supplierCount: Int = 0,
    val warehouseCount: Int = 0,
    val pendingApprovals: Int = 0,
    val inventoryValuation: Double = 0.0,
    val unreadNotifications: Int = 0
)

data class WorkspaceUiState(
    val loading: Boolean = true,
    val errorMessage: String? = null,
    val userProfile: UserProfile? = null,
    val companies: List<Company> = emptyList(),
    val activeCompany: Company? = null,
    val allPlatformCompanies: List<Company> = emptyList(),
    val products: List<Product> = emptyList(),
    val categories: List<Category> = emptyList(),
    val warehouses: List<Warehouse> = emptyList(),
    val parties: List<Party> = emptyList(),
    val transactions: List<BusinessTransaction> = emptyList(),
    val transfers: List<StockTransfer> = emptyList(),
    val members: List<TeamMember> = emptyList(),
    val customFields: List<CustomFieldDef> = emptyList(),
    val auditLogs: List<AuditLog> = emptyList(),
    val notifications: List<AlertNotification> = emptyList(),
    val metrics: DashboardMetrics = DashboardMetrics(),
    val superAdminMode: Boolean = false,
    val currentMemberRoleLabel: String = "Workspace Member",
    val currentPermissions: Set<String> = emptySet(),
    val isTenantSuspended: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class StockoraViewModel(
    private val repository: StockoraRepository,
    val currentUserId: String,
    val currentUserEmail: String?,
    val currentUserName: String
) : ViewModel() {

    val isPlatformSuperAdmin: Boolean =
        currentUserEmail.equals("atozgas26@gmail.com", ignoreCase = true)

    private val _selectedCompanyOverrideId = MutableStateFlow<String?>(null)
    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _streamError = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(currentUserName, currentUserEmail)
        }
    }

    private fun <T> Flow<T>.safeStream(fallback: T, label: String): Flow<T> = this.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Stream error [$label]", rootError)
        _streamError.value = rootError.localizedMessage ?: "Failed to sync $label"
        emit(fallback)
    }

    private val userProfileFlow: StateFlow<UserProfile?> = repository.observeUserProfile(currentUserId)
        .safeStream(null, "profile")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private val companiesFlow: StateFlow<List<Company>?> = repository.observeUserCompanies(currentUserId)
        .map<List<Company>, List<Company>?> { it }
        .safeStream(emptyList(), "companies")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private val superAdminCompaniesFlow: StateFlow<List<Company>> =
        if (isPlatformSuperAdmin) {
            repository.observeAllCompaniesForSuperAdmin(currentUserId)
                .safeStream(emptyList(), "platform companies")
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
        } else {
            MutableStateFlow(emptyList())
        }

    private val activeCompanyFlow: StateFlow<Company?> = combine(
        companiesFlow,
        userProfileFlow,
        _selectedCompanyOverrideId
    ) { companies, profile, overrideId ->
        val list = companies ?: return@combine null
        val targetId = overrideId ?: profile?.activeCompanyId
        list.firstOrNull { it.id == targetId } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private val tenantCatalogFlow = activeCompanyFlow.flatMapLatest { company ->
        if (company == null) {
            flowOf(Triple(emptyList<Product>(), emptyList<Category>(), emptyList<Warehouse>()))
        } else {
            combine(
                repository.observeProducts(company.id, currentUserId).safeStream(emptyList(), "products"),
                repository.observeCategories(company.id, currentUserId).safeStream(emptyList(), "categories"),
                repository.observeWarehouses(company.id, currentUserId).safeStream(emptyList(), "warehouses")
            ) { products, categories, warehouses -> Triple(products, categories, warehouses) }
        }
    }

    private val tenantTradeFlow = activeCompanyFlow.flatMapLatest { company ->
        if (company == null) {
            flowOf(Triple(emptyList<Party>(), emptyList<BusinessTransaction>(), emptyList<StockTransfer>()))
        } else {
            combine(
                repository.observeParties(company.id, currentUserId).safeStream(emptyList(), "parties"),
                repository.observeTransactions(company.id, currentUserId).safeStream(emptyList(), "transactions"),
                repository.observeTransfers(company.id, currentUserId).safeStream(emptyList(), "transfers")
            ) { parties, transactions, transfers -> Triple(parties, transactions, transfers) }
        }
    }

    private val tenantGovernanceFlow = activeCompanyFlow.flatMapLatest { company ->
        if (company == null) {
            flowOf(GovernanceBundle())
        } else {
            combine(
                repository.observeMembers(company.id, currentUserId).safeStream(emptyList(), "members"),
                repository.observeCustomFields(company.id, currentUserId).safeStream(emptyList(), "customFields"),
                repository.observeAuditLogs(company.id, currentUserId).safeStream(emptyList(), "auditLogs"),
                repository.observeNotifications(company.id, currentUserId).safeStream(emptyList(), "notifications")
            ) { members, customFields, auditLogs, notifications ->
                GovernanceBundle(members, customFields, auditLogs, notifications)
            }
        }
    }

    val uiState: StateFlow<WorkspaceUiState> = combine(
        combine(userProfileFlow, companiesFlow, activeCompanyFlow, superAdminCompaniesFlow) { profile, companies, active, allPlatform ->
            CoreBundle(profile, companies, active, allPlatform)
        },
        tenantCatalogFlow,
        tenantTradeFlow,
        tenantGovernanceFlow,
        _streamError
    ) { core, catalog, trade, gov, err ->
        val (products, categories, warehouses) = catalog
        val (parties, transactions, transfers) = trade
        val activeProducts = products.filter { !it.archived }
        val metrics = computeMetrics(activeProducts, warehouses, parties, transactions, gov.notifications)
        val activeCompany = core.active
        val matchedMember = gov.members.firstOrNull {
            it.memberUid == currentUserId ||
                (!currentUserEmail.isNullOrBlank() && it.email.equals(currentUserEmail, ignoreCase = true))
        }
        val isCompanyOwner = activeCompany?.ownerId == currentUserId
        val isCompanyAdmin = activeCompany != null && currentUserId in activeCompany.adminUids
        val resolvedRoleLabel = when {
            isPlatformSuperAdmin -> "Platform Super Admin"
            isCompanyOwner -> MemberRole.OWNER.label
            isCompanyAdmin -> MemberRole.ADMIN.label
            matchedMember != null -> matchedMember.customRoleName?.takeIf { it.isNotBlank() }
                ?: MemberRole.entries.firstOrNull { it.name == matchedMember.role }?.label
                ?: matchedMember.role
            else -> MemberRole.STAFF.label
        }
        val resolvedPermissions = when {
            isPlatformSuperAdmin || isCompanyOwner || isCompanyAdmin -> MemberRole.OWNER.defaultPermissions.toSet()
            matchedMember != null && matchedMember.active -> matchedMember.permissions.toSet()
            else -> MemberRole.STAFF.defaultPermissions.toSet()
        }
        val suspended = activeCompany?.subscriptionStatus.equals("SUSPENDED", ignoreCase = true) ||
            activeCompany?.subscriptionStatus.equals("EXPIRED", ignoreCase = true)
        WorkspaceUiState(
            loading = core.companies == null,
            errorMessage = err,
            userProfile = core.profile,
            companies = core.companies.orEmpty(),
            activeCompany = activeCompany,
            allPlatformCompanies = core.allPlatform,
            products = products,
            categories = categories,
            warehouses = warehouses,
            parties = parties,
            transactions = transactions,
            transfers = transfers,
            members = gov.members,
            customFields = gov.customFields,
            auditLogs = gov.auditLogs,
            notifications = gov.notifications,
            metrics = metrics,
            superAdminMode = isPlatformSuperAdmin,
            currentMemberRoleLabel = resolvedRoleLabel,
            currentPermissions = resolvedPermissions,
            isTenantSuspended = suspended
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), WorkspaceUiState())

    fun showBanner(message: String) {
        _statusBanner.value = message
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun selectCompany(companyId: String) {
        _selectedCompanyOverrideId.value = companyId
        viewModelScope.launch {
            repository.updateUserPreferences(activeCompanyId = companyId)
        }
    }

    fun updateLanguage(languageCode: String) {
        viewModelScope.launch {
            val res = repository.updateUserPreferences(languageCode = languageCode)
            _statusBanner.value = if (res.isSuccess) "Language updated" else res.exceptionOrNull()?.localizedMessage
        }
    }

    fun updateThemeMode(themeMode: String) {
        viewModelScope.launch {
            repository.updateUserPreferences(themeMode = themeMode)
        }
    }

    fun saveDashboardWidgets(widgets: List<String>, saveAsCompanyDefault: Boolean) {
        viewModelScope.launch {
            val normalized = widgets.ifEmpty { DefaultDashboardWidgets }
            repository.updateUserPreferences(dashboardWidgets = normalized)
            val company = uiState.value.activeCompany
            if (saveAsCompanyDefault && company != null && currentUserId in company.adminUids) {
                repository.updateCompanySettings(
                    companyId = company.id,
                    updates = mapOf("dashboardWidgets" to normalized),
                    auditSummary = "Updated company default dashboard layout (${normalized.size} widgets)",
                    memberUids = company.memberUids
                )
            }
            _statusBanner.value = "Dashboard layout saved"
        }
    }

    fun registerCompany(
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
        includeStarterCatalog: Boolean,
        onComplete: () -> Unit = {}
    ) {
        launchAction("Company workspace created") {
            val res = repository.registerCompany(
                name, businessType, country, currencyCode, currencySymbol, languageDefault,
                taxName, taxRatePercent, taxInclusive, invoicePrefix, primaryColorHex, accentColorHex,
                logoUri, enableQrTracking, enableExchangeEngine, planTier, includeStarterCatalog
            )
            res.onSuccess { newId ->
                _selectedCompanyOverrideId.value = newId
                onComplete()
            }
            res.map { Unit }
        }
    }

    fun updateCompanyBrandingAndConfig(
        updates: Map<String, Any>,
        auditSummary: String
    ) {
        val company = uiState.value.activeCompany ?: return
        launchAction("Company configuration saved") {
            repository.updateCompanySettings(company.id, updates, auditSummary, company.memberUids)
        }
    }

    fun superAdminUpdateCompanyStatus(
        targetCompany: Company,
        newStatus: String,
        newPlan: PlanTier,
        expiryIso: String? = targetCompany.subscriptionExpiryIso
    ) {
        launchAction("Updated ${targetCompany.name} subscription") {
            val updates = mutableMapOf<String, Any>(
                "subscriptionStatus" to newStatus,
                "planTier" to newPlan.name,
                "maxUsers" to newPlan.defaultMaxUsers.toLong(),
                "maxProducts" to newPlan.defaultMaxProducts.toLong(),
                "maxWarehouses" to newPlan.defaultMaxWarehouses.toLong(),
                "maxStorageMb" to newPlan.defaultMaxStorageMb.toLong()
            )
            if (!expiryIso.isNullOrBlank()) {
                updates["subscriptionExpiryIso"] = expiryIso.trim().take(32)
            }
            repository.updateCompanySettings(
                companyId = targetCompany.id,
                updates = updates,
                auditSummary = "Super Admin set status=$newStatus, plan=${newPlan.name}",
                memberUids = targetCompany.memberUids
            )
        }
    }

    fun saveCategory(categoryId: String?, name: String, parentId: String?, sortOrder: Long, description: String?) {
        val company = uiState.value.activeCompany ?: return
        launchAction("Category saved") {
            repository.saveCategory(company, categoryId, name, parentId, sortOrder, description)
        }
    }

    fun deleteCategory(category: Category) {
        val company = uiState.value.activeCompany ?: return
        launchAction("Category deleted") {
            repository.deleteCategoryWithCheck(company, category, uiState.value.products)
        }
    }

    fun saveProduct(
        existingId: String?,
        name: String,
        sku: String,
        barcode: String?,
        categoryId: String?,
        categoryName: String,
        stockModel: StockModel,
        unit: String,
        purchasePrice: Double,
        sellingPrice: Double,
        taxRatePercent: Double,
        currentStock: Double,
        emptyStock: Double,
        minStockLevel: Double,
        maxStockLevel: Double,
        reorderLevel: Double,
        batchNumber: String?,
        serialNumber: String?,
        expiryDateIso: String?,
        customFieldValues: Map<String, String>,
        imageUri: String?
    ) {
        val company = uiState.value.activeCompany ?: return
        launchAction(if (existingId == null) "Product created" else "Product updated") {
            repository.saveProduct(
                company, existingId, name, sku, barcode, categoryId, categoryName,
                stockModel, unit, purchasePrice, sellingPrice, taxRatePercent, currentStock,
                emptyStock, minStockLevel, maxStockLevel, reorderLevel, batchNumber,
                serialNumber, expiryDateIso, customFieldValues, imageUri
            )
        }
    }

    fun toggleArchiveProduct(product: Product) {
        val company = uiState.value.activeCompany ?: return
        launchAction(if (product.archived) "Product restored" else "Product archived") {
            repository.toggleArchiveProduct(company, product)
        }
    }

    fun batchAdjustByQr(products: List<Product>, deltaPerItem: Double, note: String) {
        val company = uiState.value.activeCompany ?: return
        launchAction("QR batch processed (${products.size} items)") {
            repository.batchAdjustStockByQr(company, products, deltaPerItem, note)
        }
    }

    fun saveWarehouse(name: String, code: String, type: LocationType, address: String?, racks: String?) {
        val company = uiState.value.activeCompany ?: return
        launchAction("${type.label} added") {
            repository.saveWarehouse(company, name, code, type, address, racks)
        }
    }

    fun updateWarehouse(
        warehouseId: String,
        name: String,
        code: String,
        type: LocationType,
        address: String?,
        racks: String?,
        active: Boolean
    ) {
        val company = uiState.value.activeCompany ?: return
        launchAction("${type.label} updated") {
            repository.updateWarehouse(company, warehouseId, name, code, type, address, racks, active)
        }
    }

    fun quickAdjustStock(product: Product, txType: TxType, signedDelta: Double, reason: String) {
        val company = uiState.value.activeCompany ?: return
        launchAction("Stock updated for ${product.name}") {
            repository.quickAdjustProductStock(company, product, txType, signedDelta, reason)
        }
    }

    fun saveParty(
        partyType: PartyType,
        name: String,
        phone: String?,
        email: String?,
        address: String?,
        taxId: String?,
        creditLimit: Double
    ) {
        val company = uiState.value.activeCompany ?: return
        launchAction("${partyType.label} saved") {
            repository.saveParty(company, partyType, name, phone, email, address, taxId, creditLimit)
        }
    }

    fun recordTransaction(
        txType: TxType,
        paymentMode: PaymentMode,
        party: Party?,
        warehouse: Warehouse?,
        lines: List<TransactionLineDraft>,
        discount: Double,
        delivery: Double,
        paidAmount: Double,
        notes: String?,
        requireApproval: Boolean = false
    ) {
        val company = uiState.value.activeCompany ?: return
        val bannerMsg = if (requireApproval) "${txType.label} submitted for approval" else "${txType.label} recorded and stock synced"
        launchAction(bannerMsg) {
            repository.recordBusinessTransaction(
                company, txType, paymentMode, party, warehouse, lines, discount, delivery, paidAmount, notes, requireApproval
            )
        }
    }

    fun recordPartySettlement(party: Party, amount: Double, paymentMode: PaymentMode, notes: String?) {
        val company = uiState.value.activeCompany ?: return
        launchAction("Settlement recorded for ${party.name}") {
            repository.recordPartySettlement(company, party, amount, paymentMode, notes)
        }
    }

    fun settleEmptyReturns(party: Party, product: Product?, quantity: Double, notes: String?) {
        val company = uiState.value.activeCompany ?: return
        launchAction("Empty return settled for ${party.name}") {
            repository.settleEmptyReturns(company, party, product, quantity, notes)
        }
    }

    fun recordExpense(category: String, description: String, amount: Double, paymentMode: PaymentMode, notes: String?) {
        val company = uiState.value.activeCompany ?: return
        launchAction("Expense logged") {
            repository.recordBusinessExpense(company, category, description, amount, paymentMode, notes)
        }
    }

    fun updateTransactionStatus(tx: BusinessTransaction, newStatus: TxStatus, note: String?) {
        val company = uiState.value.activeCompany ?: return
        launchAction("${tx.txNumber} marked ${newStatus.label}") {
            repository.updateTransactionStatus(company, tx, newStatus, note)
        }
    }

    fun createTransfer(
        fromWh: Warehouse,
        toWh: Warehouse,
        product: Product,
        quantity: Double,
        notes: String?
    ) {
        val company = uiState.value.activeCompany ?: return
        launchAction("Stock transfer dispatched") {
            repository.createStockTransfer(company, fromWh, toWh, product, quantity, notes)
        }
    }

    fun receiveTransfer(transfer: StockTransfer, receivedQty: Double) {
        val company = uiState.value.activeCompany ?: return
        launchAction("Stock transfer receiving confirmed") {
            repository.receiveStockTransfer(company, transfer, receivedQty)
        }
    }

    fun addTeamMember(
        displayName: String,
        email: String,
        role: MemberRole,
        customRoleName: String?,
        permissions: List<String>
    ) {
        val company = uiState.value.activeCompany ?: return
        launchAction("Team member added") {
            repository.addTeamMember(company, displayName, email, role, customRoleName, permissions)
        }
    }

    fun updateTeamMember(
        memberId: String,
        displayName: String,
        role: MemberRole,
        customRoleName: String?,
        permissions: List<String>,
        active: Boolean
    ) {
        val company = uiState.value.activeCompany ?: return
        launchAction("Team member updated") {
            repository.updateTeamMember(company, memberId, displayName, role, customRoleName, permissions, active)
        }
    }

    fun deleteTeamMember(member: TeamMember) {
        val company = uiState.value.activeCompany ?: return
        launchAction("Team member removed") {
            repository.deleteTeamMember(company, member)
        }
    }

    fun addCustomField(
        entityType: CustomFieldEntity,
        label: String,
        fieldType: CustomFieldType,
        optionsCsv: String,
        required: Boolean
    ) {
        val company = uiState.value.activeCompany ?: return
        launchAction("Custom field created") {
            repository.addCustomField(company, entityType, label, fieldType, optionsCsv, required)
        }
    }

    fun toggleCustomFieldVisibility(field: CustomFieldDef) {
        val company = uiState.value.activeCompany ?: return
        launchAction("Custom field visibility updated") {
            repository.toggleCustomFieldVisibility(company, field)
        }
    }

    fun deleteCustomField(field: CustomFieldDef) {
        val company = uiState.value.activeCompany ?: return
        launchAction("Custom field deleted") {
            repository.deleteCustomField(company, field)
        }
    }

    fun markNotificationRead(notificationId: String) {
        val company = uiState.value.activeCompany ?: return
        viewModelScope.launch {
            repository.markNotificationRead(company.id, notificationId)
        }
    }

    private fun launchAction(successMessage: String, block: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            _busy.value = true
            try {
                val result = block()
                _statusBanner.value = if (result.isSuccess) {
                    successMessage
                } else {
                    result.exceptionOrNull()?.localizedMessage ?: "Operation failed"
                }
            } finally {
                _busy.value = false
            }
        }
    }

    private fun computeMetrics(
        products: List<Product>,
        warehouses: List<Warehouse>,
        parties: List<Party>,
        transactions: List<BusinessTransaction>,
        notifications: List<AlertNotification>
    ): DashboardMetrics {
        val nowCal = Calendar.getInstance()
        val startOfDay = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val startOfMonth = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val _now = nowCal.timeInMillis

        var todaySales = 0.0
        var monthlySales = 0.0
        var todayPurchases = 0.0
        var pendingApprovals = 0

        transactions.forEach { tx ->
            if (tx.status == TxStatus.PENDING_APPROVAL.name) pendingApprovals++
            val tsMs = tx.createdAt?.toDate()?.time ?: _now
            if (tx.txType == TxType.SALE.name || tx.txType == TxType.EXCHANGE.name) {
                if (tsMs >= startOfMonth) monthlySales += tx.totalAmount
                if (tsMs >= startOfDay) todaySales += tx.totalAmount
            } else if (tx.txType == TxType.PURCHASE.name && tsMs >= startOfDay) {
                todayPurchases += tx.totalAmount
            }
        }

        val customers = parties.filter { it.partyType == PartyType.CUSTOMER.name }
        val suppliers = parties.filter { it.partyType == PartyType.SUPPLIER.name }

        return DashboardMetrics(
            totalProducts = products.size,
            totalStock = products.sumOf { it.currentStock },
            emptyStock = products.sumOf { it.emptyStock },
            lowStockCount = products.count { it.currentStock > 0.0 && it.currentStock <= it.minStockLevel },
            outOfStockCount = products.count { it.currentStock <= 0.0 },
            todaySales = todaySales,
            monthlySales = monthlySales,
            todayPurchases = todayPurchases,
            totalReceivables = customers.sumOf { it.balance.coerceAtLeast(0.0) },
            totalPayables = suppliers.sumOf { it.balance.coerceAtLeast(0.0) },
            customerCount = customers.size,
            supplierCount = suppliers.size,
            warehouseCount = warehouses.count { it.active },
            pendingApprovals = pendingApprovals,
            inventoryValuation = products.sumOf { it.currentStock * it.purchasePrice },
            unreadNotifications = notifications.count { !it.read }
        )
    }

    private data class CoreBundle(
        val profile: UserProfile?,
        val companies: List<Company>?,
        val active: Company?,
        val allPlatform: List<Company>
    )

    private data class GovernanceBundle(
        val members: List<TeamMember> = emptyList(),
        val customFields: List<CustomFieldDef> = emptyList(),
        val auditLogs: List<AuditLog> = emptyList(),
        val notifications: List<AlertNotification> = emptyList()
    )

    private companion object {
        const val TAG = "StockoraVM"
    }
}
