package com.example.data

import android.content.Context
import com.example.R
import com.example.util.FinancialCalculator
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class StockoraRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        }
        return uid
    }

    private fun currentActorName(): String =
        auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
            ?: auth.currentUser?.email?.substringBefore("@")
            ?: "Stockora User"

    private fun cleanMap(raw: Map<String, Any?>): Map<String, Any> =
        raw.filterValues { it != null }.mapValues { it.value!! }

    // ==================== USER PROFILE ====================

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank()) { "userId required" }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) snap.toObject(UserProfile::class.java, ServerTimestampBehavior.ESTIMATE)
                    else null
                }
                .catch { error ->
                    logStreamErrorIfAuthenticated(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(displayName: String, email: String?): Result<Unit> {
        var docPath = "users/unknown"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid"
            val ref = db.collection("users").document(uid)
            val snap = ref.get().await()
            if (!snap.exists()) {
                val payload = cleanMap(
                    mapOf(
                        "userId" to uid,
                        "displayName" to displayName.trim().ifBlank { "Stockora User" }.take(100),
                        "email" to email?.take(160),
                        "languageCode" to "en",
                        "themeMode" to "LIGHT",
                        "dashboardWidgets" to DefaultDashboardWidgets,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateUserPreferences(
        languageCode: String? = null,
        themeMode: String? = null,
        activeCompanyId: String? = null,
        dashboardWidgets: List<String>? = null
    ): Result<Unit> {
        var docPath = "users/unknown"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid"
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            languageCode?.let { updates["languageCode"] = it }
            themeMode?.let { updates["themeMode"] = it }
            activeCompanyId?.let { updates["activeCompanyId"] = it }
            dashboardWidgets?.let { updates["dashboardWidgets"] = it.take(20) }
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // ==================== MULTI-TENANT COMPANIES ====================

    fun observeUserCompanies(userId: String): Flow<List<Company>> = flow {
        require(userId.isNotBlank()) { "userId required" }
        val path = "companies"
        emitAll(
            db.collection("companies")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Company::class.java, ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfAuthenticated(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeAllCompaniesForSuperAdmin(userId: String): Flow<List<Company>> = flow {
        require(userId.isNotBlank()) { "userId required" }
        val path = "companies"
        emitAll(
            db.collection("companies")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Company::class.java, ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfAuthenticated(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun registerCompany(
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
    ): Result<String> {
        var docPath = "companies"
        return try {
            val uid = requireUserId()
            val trimmedName = name.trim().take(120)
            require(trimmedName.length >= 2) { "Company name must be at least 2 characters" }

            val companyRef = db.collection("companies").document()
            val companyId = companyRef.id
            docPath = companyRef.path
            val members = listOf(uid)

            val defaultWidgets = buildList {
                add(DashboardWidgetKey.TOTAL_PRODUCTS.name)
                add(DashboardWidgetKey.TOTAL_STOCK.name)
                if (enableExchangeEngine) add(DashboardWidgetKey.EMPTY_STOCK.name)
                add(DashboardWidgetKey.TODAY_SALES.name)
                add(DashboardWidgetKey.MONTHLY_SALES.name)
                add(DashboardWidgetKey.LOW_STOCK.name)
                add(DashboardWidgetKey.INVENTORY_VALUE.name)
                add(DashboardWidgetKey.RECEIVABLES.name)
                add(DashboardWidgetKey.WAREHOUSES.name)
            }

            val companyPayload = cleanMap(
                mapOf(
                    "ownerId" to uid,
                    "memberUids" to members,
                    "adminUids" to members,
                    "name" to trimmedName,
                    "businessType" to businessType.name,
                    "industry" to businessType.label,
                    "country" to country.trim().ifBlank { "United States" }.take(80),
                    "currencyCode" to currencyCode.trim().uppercase().ifBlank { "USD" }.take(8),
                    "currencySymbol" to currencySymbol.ifBlank { "$" }.take(8),
                    "timeZone" to "UTC",
                    "dateFormat" to "dd MMM yyyy",
                    "languageDefault" to languageDefault,
                    "taxName" to taxName.trim().ifBlank { "VAT" }.take(32),
                    "taxRatePercent" to taxRatePercent.coerceIn(0.0, 100.0),
                    "taxInclusive" to taxInclusive,
                    "invoicePrefix" to invoicePrefix.trim().uppercase().ifBlank { "INV" }.take(16),
                    "logoUri" to logoUri?.take(500),
                    "primaryColorHex" to primaryColorHex.take(16),
                    "secondaryColorHex" to "#0B1F3A",
                    "accentColorHex" to accentColorHex.take(16),
                    "darkThemeDefault" to false,
                    "enableQrTracking" to enableQrTracking,
                    "enableExchangeEngine" to enableExchangeEngine,
                    "enableFinancialModule" to true,
                    "allowNegativeStock" to false,
                    "planTier" to planTier.name,
                    "subscriptionStatus" to if (planTier == PlanTier.FREE_TRIAL) "TRIAL" else "ACTIVE",
                    "maxUsers" to planTier.defaultMaxUsers.toLong(),
                    "maxProducts" to planTier.defaultMaxProducts.toLong(),
                    "maxWarehouses" to planTier.defaultMaxWarehouses.toLong(),
                    "maxStorageMb" to planTier.defaultMaxStorageMb.toLong(),
                    "dashboardWidgets" to defaultWidgets,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // Step 1: Create company document first so parent gate exists for subcollection writes
            companyRef.set(companyPayload).await()

            // Step 2: Create default warehouse, owner team member, user active pointer, and audit log
            val batch = db.batch()
            val mainWhRef = companyRef.collection("warehouses").document()
            batch.set(
                mainWhRef,
                cleanMap(
                    mapOf(
                        "companyId" to companyId,
                        "memberUids" to members,
                        "name" to "Main Central Warehouse",
                        "code" to "WH-01",
                        "locationType" to LocationType.WAREHOUSE.name,
                        "address" to country,
                        "racksInfo" to "Zone A · Racks 1-10",
                        "active" to true,
                        "createdBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            )

            val ownerMemberRef = companyRef.collection("members").document()
            batch.set(
                ownerMemberRef,
                cleanMap(
                    mapOf(
                        "companyId" to companyId,
                        "memberUids" to members,
                        "memberUid" to uid,
                        "displayName" to currentActorName(),
                        "email" to (auth.currentUser?.email ?: "owner@stockora.app"),
                        "role" to MemberRole.OWNER.name,
                        "permissions" to MemberRole.OWNER.defaultPermissions,
                        "active" to true,
                        "createdBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            )

            val auditRef = companyRef.collection("auditLogs").document()
            batch.set(
                auditRef,
                mapOf(
                    "companyId" to companyId,
                    "memberUids" to members,
                    "actorUid" to uid,
                    "actorName" to currentActorName(),
                    "action" to "COMPANY_REGISTERED",
                    "module" to "WORKSPACE",
                    "summary" to "Registered $trimmedName (${businessType.label}) on ${planTier.label} plan",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            // Optional opt-in starter catalog only when explicitly chosen by the user during onboarding
            if (includeStarterCatalog) {
                val catRef = companyRef.collection("categories").document()
                val starterCatName = when (businessType) {
                    BusinessType.LPG_GAS -> "Gas Cylinders & Valves"
                    BusinessType.MEDICAL_SUPPLY -> "Clinical Consumables"
                    BusinessType.HARDWARE -> "Tools & Fasteners"
                    BusinessType.AUTO_PARTS -> "Engine & Brake Parts"
                    else -> "Core Merchandise"
                }
                batch.set(
                    catRef,
                    cleanMap(
                        mapOf(
                            "companyId" to companyId,
                            "memberUids" to members,
                            "name" to starterCatName,
                            "sortOrder" to 0L,
                            "description" to "Starter category created during onboarding",
                            "createdBy" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                )

                val starterItems = starterProductsFor(businessType, enableExchangeEngine)
                starterItems.forEach { item ->
                    val prodRef = companyRef.collection("products").document()
                    batch.set(
                        prodRef,
                        cleanMap(
                            mapOf(
                                "companyId" to companyId,
                                "memberUids" to members,
                                "name" to item.name,
                                "sku" to item.sku,
                                "barcode" to item.barcode,
                                "qrCode" to "STK:${companyId.take(6)}:${item.sku}",
                                "categoryId" to catRef.id,
                                "categoryName" to starterCatName,
                                "stockModel" to item.stockModel,
                                "unit" to item.unit,
                                "purchasePrice" to item.purchasePrice,
                                "sellingPrice" to item.sellingPrice,
                                "taxRatePercent" to taxRatePercent,
                                "currentStock" to item.stock,
                                "emptyStock" to item.emptyStock,
                                "minStockLevel" to item.minStock,
                                "maxStockLevel" to item.minStock * 20,
                                "reorderLevel" to item.minStock * 2,
                                "archived" to false,
                                "createdBy" to uid,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    )
                }
            }

            batch.commit().await()

            // Set active workspace on user profile
            updateUserPreferences(activeCompanyId = companyId, languageCode = languageDefault)
            Result.success(companyId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateCompanySettings(
        companyId: String,
        updates: Map<String, Any>,
        auditSummary: String,
        memberUids: List<String>
    ): Result<Unit> {
        val docPath = "companies/$companyId"
        return try {
            val uid = requireUserId()
            val payload = updates.toMutableMap().apply {
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("companies").document(companyId).update(payload).await()
            appendAuditLog(companyId, memberUids, "SETTINGS_UPDATED", "WORKSPACE", auditSummary, uid)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // ==================== TENANT REAL-TIME OBSERVERS ====================

    fun observeCategories(companyId: String, uid: String): Flow<List<Category>> =
        observeTenantSubcollection(companyId, "categories", uid, Category::class.java) { list ->
            list.sortedBy { it.sortOrder }
        }

    fun observeProducts(companyId: String, uid: String): Flow<List<Product>> =
        observeTenantSubcollection(companyId, "products", uid, Product::class.java) { list ->
            list.sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
        }

    fun observeWarehouses(companyId: String, uid: String): Flow<List<Warehouse>> =
        observeTenantSubcollection(companyId, "warehouses", uid, Warehouse::class.java) { list ->
            list.sortedBy { it.name.lowercase() }
        }

    fun observeParties(companyId: String, uid: String): Flow<List<Party>> =
        observeTenantSubcollection(companyId, "parties", uid, Party::class.java) { list ->
            list.sortedBy { it.name.lowercase() }
        }

    fun observeTransactions(companyId: String, uid: String): Flow<List<BusinessTransaction>> =
        observeTenantSubcollection(companyId, "transactions", uid, BusinessTransaction::class.java) { list ->
            list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }

    fun observeTransfers(companyId: String, uid: String): Flow<List<StockTransfer>> =
        observeTenantSubcollection(companyId, "transfers", uid, StockTransfer::class.java) { list ->
            list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }

    fun observeMembers(companyId: String, uid: String): Flow<List<TeamMember>> =
        observeTenantSubcollection(companyId, "members", uid, TeamMember::class.java) { list ->
            list.sortedBy { it.displayName.lowercase() }
        }

    fun observeCustomFields(companyId: String, uid: String): Flow<List<CustomFieldDef>> =
        observeTenantSubcollection(companyId, "customFields", uid, CustomFieldDef::class.java) { list ->
            list.sortedBy { it.label.lowercase() }
        }

    fun observeAuditLogs(companyId: String, uid: String): Flow<List<AuditLog>> =
        observeTenantSubcollection(companyId, "auditLogs", uid, AuditLog::class.java) { list ->
            list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }

    fun observeNotifications(companyId: String, uid: String): Flow<List<AlertNotification>> =
        observeTenantSubcollection(companyId, "notifications", uid, AlertNotification::class.java) { list ->
            list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }

    private fun <T> observeTenantSubcollection(
        companyId: String,
        subcollection: String,
        uid: String,
        clazz: Class<T>,
        sort: (List<T>) -> List<T>
    ): Flow<List<T>> = flow {
        require(companyId.isNotBlank() && uid.isNotBlank()) { "companyId and uid are required" }
        val path = "companies/$companyId/$subcollection"
        emitAll(
            db.collection("companies").document(companyId).collection(subcollection)
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap -> sort(snap.toObjects(clazz, ServerTimestampBehavior.ESTIMATE)) }
                .catch { error ->
                    logStreamErrorIfAuthenticated(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    // ==================== CATEGORIES CRUD ====================

    suspend fun saveCategory(
        company: Company,
        categoryId: String?,
        name: String,
        parentCategoryId: String?,
        sortOrder: Long,
        description: String?
    ): Result<Unit> {
        val path = "companies/${company.id}/categories"
        return try {
            val uid = requireUserId()
            val trimmed = name.trim().take(80)
            require(trimmed.isNotEmpty()) { "Category name cannot be empty" }
            val col = db.collection("companies").document(company.id).collection("categories")
            if (categoryId.isNullOrBlank()) {
                val payload = cleanMap(
                    mapOf(
                        "companyId" to company.id,
                        "memberUids" to company.memberUids,
                        "name" to trimmed,
                        "parentCategoryId" to parentCategoryId?.takeIf { it.isNotBlank() },
                        "sortOrder" to sortOrder.coerceIn(0L, 10000L),
                        "description" to description?.trim()?.take(300)?.takeIf { it.isNotBlank() },
                        "createdBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                col.document().set(payload).await()
                appendAuditLog(company.id, company.memberUids, "CATEGORY_CREATED", "CATALOG", "Created category $trimmed", uid)
            } else {
                val updates = mutableMapOf<String, Any>(
                    "name" to trimmed,
                    "sortOrder" to sortOrder.coerceIn(0L, 10000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!description.isNullOrBlank()) updates["description"] = description.trim().take(300)
                if (!parentCategoryId.isNullOrBlank()) updates["parentCategoryId"] = parentCategoryId
                col.document(categoryId).update(updates).await()
                appendAuditLog(company.id, company.memberUids, "CATEGORY_UPDATED", "CATALOG", "Updated category $trimmed", uid)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCategoryWithCheck(company: Company, category: Category, products: List<Product>): Result<Unit> {
        val path = "companies/${company.id}/categories/${category.id}"
        return try {
            val uid = requireUserId()
            val dependentCount = products.count { it.categoryId == category.id && !it.archived }
            if (dependentCount > 0) {
                return Result.failure(
                    IllegalStateException("Cannot delete '${category.name}': $dependentCount active products depend on it.")
                )
            }
            db.collection("companies").document(company.id)
                .collection("categories").document(category.id).delete().await()
            appendAuditLog(company.id, company.memberUids, "CATEGORY_DELETED", "CATALOG", "Deleted category ${category.name}", uid)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // ==================== PRODUCTS CRUD ====================

    suspend fun saveProduct(
        company: Company,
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
    ): Result<Unit> {
        val path = "companies/${company.id}/products"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(140)
            val cleanSku = sku.trim().uppercase().ifBlank { "SKU-${UUID.randomUUID().toString().take(6).uppercase()}" }.take(64)
            require(cleanName.isNotEmpty()) { "Product name is required" }
            val qrCode = "STK:${company.id.take(6)}:$cleanSku"
            val col = db.collection("companies").document(company.id).collection("products")

            if (existingId.isNullOrBlank()) {
                val payload = cleanMap(
                    mapOf(
                        "companyId" to company.id,
                        "memberUids" to company.memberUids,
                        "name" to cleanName,
                        "sku" to cleanSku,
                        "barcode" to barcode?.trim()?.take(80)?.takeIf { it.isNotBlank() },
                        "qrCode" to qrCode,
                        "categoryId" to categoryId?.takeIf { it.isNotBlank() },
                        "categoryName" to categoryName.trim().ifBlank { "General" }.take(80),
                        "stockModel" to stockModel.name,
                        "unit" to unit.trim().ifBlank { "pcs" }.take(24),
                        "purchasePrice" to purchasePrice.coerceAtLeast(0.0),
                        "sellingPrice" to sellingPrice.coerceAtLeast(0.0),
                        "taxRatePercent" to taxRatePercent.coerceIn(0.0, 100.0),
                        "currentStock" to currentStock,
                        "emptyStock" to emptyStock.coerceAtLeast(0.0),
                        "minStockLevel" to minStockLevel.coerceAtLeast(0.0),
                        "maxStockLevel" to maxStockLevel.coerceAtLeast(0.0),
                        "reorderLevel" to reorderLevel.coerceAtLeast(0.0),
                        "batchNumber" to batchNumber?.trim()?.take(64)?.takeIf { it.isNotBlank() },
                        "serialNumber" to serialNumber?.trim()?.take(80)?.takeIf { it.isNotBlank() },
                        "expiryDateIso" to expiryDateIso?.trim()?.take(32)?.takeIf { it.isNotBlank() },
                        "customFieldValues" to customFieldValues.entries.take(25).associate { it.key to it.value },
                        "archived" to false,
                        "imageUri" to imageUri?.take(500)?.takeIf { it.isNotBlank() },
                        "createdBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                col.document().set(payload).await()
                appendAuditLog(company.id, company.memberUids, "PRODUCT_CREATED", "INVENTORY", "Added $cleanName ($cleanSku)", uid)
                if (currentStock <= minStockLevel) {
                    raiseStockAlert(company, cleanName, currentStock, minStockLevel)
                }
            } else {
                val updates = cleanMap(
                    mapOf(
                        "name" to cleanName,
                        "sku" to cleanSku,
                        "barcode" to barcode?.trim()?.take(80),
                        "qrCode" to qrCode,
                        "categoryId" to categoryId,
                        "categoryName" to categoryName.trim().ifBlank { "General" }.take(80),
                        "stockModel" to stockModel.name,
                        "unit" to unit.trim().ifBlank { "pcs" }.take(24),
                        "purchasePrice" to purchasePrice.coerceAtLeast(0.0),
                        "sellingPrice" to sellingPrice.coerceAtLeast(0.0),
                        "taxRatePercent" to taxRatePercent.coerceIn(0.0, 100.0),
                        "currentStock" to currentStock,
                        "emptyStock" to emptyStock.coerceAtLeast(0.0),
                        "minStockLevel" to minStockLevel.coerceAtLeast(0.0),
                        "maxStockLevel" to maxStockLevel.coerceAtLeast(0.0),
                        "reorderLevel" to reorderLevel.coerceAtLeast(0.0),
                        "batchNumber" to batchNumber?.trim()?.take(64),
                        "serialNumber" to serialNumber?.trim()?.take(80),
                        "expiryDateIso" to expiryDateIso?.trim()?.take(32),
                        "customFieldValues" to customFieldValues.entries.take(25).associate { it.key to it.value },
                        "imageUri" to imageUri?.take(500),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                col.document(existingId).update(updates).await()
                appendAuditLog(company.id, company.memberUids, "PRODUCT_UPDATED", "INVENTORY", "Updated $cleanName ($cleanSku)", uid)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleArchiveProduct(company: Company, product: Product): Result<Unit> {
        val path = "companies/${company.id}/products/${product.id}"
        return try {
            val uid = requireUserId()
            val nextState = !product.archived
            db.collection("companies").document(company.id)
                .collection("products").document(product.id)
                .update(mapOf("archived" to nextState, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            val action = if (nextState) "PRODUCT_ARCHIVED" else "PRODUCT_RESTORED"
            appendAuditLog(company.id, company.memberUids, action, "INVENTORY", "${if (nextState) "Archived" else "Restored"} ${product.name}", uid)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun batchAdjustStockByQr(
        company: Company,
        products: List<Product>,
        deltaPerItem: Double,
        note: String
    ): Result<Unit> {
        val path = "companies/${company.id}/products"
        return try {
            val uid = requireUserId()
            require(products.isNotEmpty()) { "Scan or select at least one product" }
            val batch = db.batch()
            val companyRef = db.collection("companies").document(company.id)
            products.forEach { product ->
                val newStock = FinancialCalculator.validateStockMutation(
                    productName = product.name,
                    currentStock = product.currentStock,
                    delta = deltaPerItem,
                    allowNegativeStock = company.allowNegativeStock
                )
                batch.update(
                    companyRef.collection("products").document(product.id),
                    mapOf("currentStock" to newStock, "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            val txRef = companyRef.collection("transactions").document()
            val summary = products.joinToString(", ") { "${it.sku} (${if (deltaPerItem >= 0) "+" else ""}$deltaPerItem)" }.take(1000)
            batch.set(
                txRef,
                cleanMap(
                    mapOf(
                        "companyId" to company.id,
                        "memberUids" to company.memberUids,
                        "txNumber" to "QR-${System.currentTimeMillis().toString().takeLast(6)}",
                        "txType" to TxType.ADJUSTMENT.name,
                        "paymentMode" to PaymentMode.NONE.name,
                        "status" to TxStatus.COMPLETED.name,
                        "itemsSummary" to summary,
                        "lineItemsCount" to products.size.toLong(),
                        "totalQuantity" to (products.size * deltaPerItem),
                        "returnedEmptyQty" to 0.0,
                        "subtotal" to 0.0,
                        "discountAmount" to 0.0,
                        "taxAmount" to 0.0,
                        "deliveryCharge" to 0.0,
                        "totalAmount" to 0.0,
                        "paidAmount" to 0.0,
                        "balanceDue" to 0.0,
                        "currencyCode" to company.currencyCode,
                        "notes" to note.trim().take(500).ifBlank { "QR Batch Stock Operation" },
                        "createdBy" to uid,
                        "createdByName" to currentActorName(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            )
            batch.commit().await()
            appendAuditLog(company.id, company.memberUids, "QR_BATCH_SAVE", "QR_ENGINE", "Batch processed ${products.size} items ($deltaPerItem each)", uid)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // ==================== WAREHOUSES & BRANCHES ====================

    suspend fun saveWarehouse(
        company: Company,
        name: String,
        code: String,
        locationType: LocationType,
        address: String?,
        racksInfo: String?
    ): Result<Unit> {
        val path = "companies/${company.id}/warehouses"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(100)
            val cleanCode = code.trim().uppercase().ifBlank { "LOC-${System.currentTimeMillis().toString().takeLast(3)}" }.take(32)
            require(cleanName.isNotEmpty()) { "Location name is required" }
            val payload = cleanMap(
                mapOf(
                    "companyId" to company.id,
                    "memberUids" to company.memberUids,
                    "name" to cleanName,
                    "code" to cleanCode,
                    "locationType" to locationType.name,
                    "address" to address?.trim()?.take(300)?.takeIf { it.isNotBlank() },
                    "racksInfo" to racksInfo?.trim()?.take(200)?.takeIf { it.isNotBlank() },
                    "active" to true,
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            db.collection("companies").document(company.id)
                .collection("warehouses").document().set(payload).await()
            appendAuditLog(company.id, company.memberUids, "WAREHOUSE_CREATED", "LOCATIONS", "Added ${locationType.label} $cleanName ($cleanCode)", uid)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateWarehouse(
        company: Company,
        warehouseId: String,
        name: String,
        code: String,
        locationType: LocationType,
        address: String?,
        racksInfo: String?,
        active: Boolean
    ): Result<Unit> {
        val path = "companies/${company.id}/warehouses/$warehouseId"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(100)
            val cleanCode = code.trim().uppercase().take(32)
            require(cleanName.isNotEmpty() && cleanCode.isNotEmpty()) { "Location name and code are required" }
            val updates = cleanMap(
                mapOf(
                    "name" to cleanName,
                    "code" to cleanCode,
                    "locationType" to locationType.name,
                    "address" to address?.trim()?.take(300),
                    "racksInfo" to racksInfo?.trim()?.take(200),
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            db.collection("companies").document(company.id)
                .collection("warehouses").document(warehouseId).update(updates).await()
            appendAuditLog(company.id, company.memberUids, "WAREHOUSE_UPDATED", "LOCATIONS", "Updated $cleanName (active=$active)", uid)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun quickAdjustProductStock(
        company: Company,
        product: Product,
        txType: TxType,
        signedDelta: Double,
        reason: String
    ): Result<Unit> {
        val path = "companies/${company.id}/products/${product.id}"
        return try {
            val uid = requireUserId()
            require(signedDelta != 0.0) { "Adjustment quantity cannot be zero" }
            val nextStock = FinancialCalculator.validateStockMutation(
                productName = product.name,
                currentStock = product.currentStock,
                delta = signedDelta,
                allowNegativeStock = company.allowNegativeStock
            )
            val companyRef = db.collection("companies").document(company.id)
            val batch = db.batch()
            batch.update(
                companyRef.collection("products").document(product.id),
                mapOf("currentStock" to nextStock, "updatedAt" to FieldValue.serverTimestamp())
            )
            val txNumber = "ADJ-${System.currentTimeMillis().toString().takeLast(6)}"
            val signText = if (signedDelta >= 0) "+${signedDelta.toInt()}" else "${signedDelta.toInt()}"
            val summary = "${product.name} ($signText ${product.unit}) · ${reason.trim().ifBlank { txType.label }}".take(1000)
            batch.set(
                companyRef.collection("transactions").document(),
                cleanMap(
                    mapOf(
                        "companyId" to company.id,
                        "memberUids" to company.memberUids,
                        "txNumber" to txNumber,
                        "txType" to txType.name,
                        "paymentMode" to PaymentMode.NONE.name,
                        "status" to TxStatus.COMPLETED.name,
                        "itemsSummary" to summary,
                        "lineItemsCount" to 1L,
                        "totalQuantity" to signedDelta,
                        "returnedEmptyQty" to 0.0,
                        "subtotal" to 0.0,
                        "discountAmount" to 0.0,
                        "taxAmount" to 0.0,
                        "deliveryCharge" to 0.0,
                        "totalAmount" to 0.0,
                        "paidAmount" to 0.0,
                        "balanceDue" to 0.0,
                        "currencyCode" to company.currencyCode,
                        "notes" to reason.trim().take(500).takeIf { it.isNotBlank() },
                        "createdBy" to uid,
                        "createdByName" to currentActorName(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            )
            batch.commit().await()
            appendAuditLog(company.id, company.memberUids, "STOCK_${txType.name}", "INVENTORY", "$txNumber · $summary", uid)
            if (signedDelta < 0 && nextStock <= product.minStockLevel) {
                raiseStockAlert(company, product.name, nextStock, product.minStockLevel)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // ==================== PARTIES (CUSTOMERS & SUPPLIERS) ====================

    suspend fun saveParty(
        company: Company,
        partyType: PartyType,
        name: String,
        phone: String?,
        email: String?,
        address: String?,
        taxId: String?,
        creditLimit: Double
    ): Result<Unit> {
        val path = "companies/${company.id}/parties"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(120)
            require(cleanName.isNotEmpty()) { "Name is required" }
            val payload = cleanMap(
                mapOf(
                    "companyId" to company.id,
                    "memberUids" to company.memberUids,
                    "partyType" to partyType.name,
                    "name" to cleanName,
                    "phone" to phone?.trim()?.take(40)?.takeIf { it.isNotBlank() },
                    "email" to email?.trim()?.take(160)?.takeIf { it.isNotBlank() },
                    "address" to address?.trim()?.take(300)?.takeIf { it.isNotBlank() },
                    "taxId" to taxId?.trim()?.take(64)?.takeIf { it.isNotBlank() },
                    "balance" to 0.0,
                    "pendingEmptyReturns" to 0.0,
                    "creditLimit" to creditLimit.coerceAtLeast(0.0),
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            db.collection("companies").document(company.id)
                .collection("parties").document().set(payload).await()
            appendAuditLog(company.id, company.memberUids, "${partyType.name}_CREATED", "PARTIES", "Registered ${partyType.label} $cleanName", uid)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // ==================== MULTI-ITEM ATOMIC TRANSACTIONS ====================

    suspend fun recordBusinessTransaction(
        company: Company,
        txType: TxType,
        paymentMode: PaymentMode,
        party: Party?,
        warehouse: Warehouse?,
        lines: List<TransactionLineDraft>,
        discountAmount: Double,
        deliveryCharge: Double,
        paidAmountInput: Double,
        notes: String?,
        requireApproval: Boolean = false
    ): Result<Unit> {
        val path = "companies/${company.id}/transactions"
        return try {
            val uid = requireUserId()
            require(lines.isNotEmpty()) { "Add at least one product line" }

            val totals = FinancialCalculator.calculateTransactionTotals(
                lines = lines,
                discountAmount = discountAmount,
                deliveryCharge = deliveryCharge,
                taxRatePercent = company.taxRatePercent,
                taxInclusive = company.taxInclusive,
                paymentMode = paymentMode,
                paidAmountInput = paidAmountInput
            )
            val subtotal = totals.subtotal
            val taxAmount = totals.taxAmount
            val grandTotal = totals.grandTotal
            val paidAmount = totals.paidAmount
            val balanceDue = totals.balanceDue
            val totalQty = lines.sumOf { it.quantity }
            val totalReturnedEmpties = lines.sumOf { it.returnedEmptyQty }

            val prefix = when (txType) {
                TxType.SALE -> company.invoicePrefix ?: "INV"
                TxType.PURCHASE -> "PO"
                TxType.EXCHANGE -> "EXC"
                TxType.RETURN_IN -> "RET"
                TxType.RETURN_OUT -> "RTO"
                TxType.DAMAGE -> "DMG"
                TxType.LOSS -> "LSS"
                else -> "TX"
            }
            val txNumber = "$prefix-${System.currentTimeMillis().toString().takeLast(6)}"
            val summary = lines.joinToString(" · ") {
                "${it.product.name} × ${it.quantity.toInt()}" +
                    if (it.returnedEmptyQty > 0) " (Ret ${it.returnedEmptyQty.toInt()} empty)" else ""
            }.take(1000)

            val companyRef = db.collection("companies").document(company.id)
            val batch = db.batch()
            val txRef = companyRef.collection("transactions").document()
            val initialStatus = if (requireApproval) TxStatus.PENDING_APPROVAL.name else TxStatus.COMPLETED.name

            val txPayload = cleanMap(
                mapOf(
                    "companyId" to company.id,
                    "memberUids" to company.memberUids,
                    "txNumber" to txNumber,
                    "txType" to txType.name,
                    "paymentMode" to paymentMode.name,
                    "status" to initialStatus,
                    "partyId" to party?.id,
                    "partyName" to party?.name,
                    "warehouseId" to warehouse?.id,
                    "warehouseName" to warehouse?.name,
                    "itemsSummary" to summary,
                    "lineItemsCount" to lines.size.toLong(),
                    "totalQuantity" to totalQty,
                    "returnedEmptyQty" to totalReturnedEmpties,
                    "subtotal" to subtotal,
                    "discountAmount" to discountAmount.coerceAtLeast(0.0),
                    "taxAmount" to taxAmount.coerceAtLeast(0.0),
                    "deliveryCharge" to deliveryCharge.coerceAtLeast(0.0),
                    "totalAmount" to grandTotal.coerceAtLeast(0.0),
                    "paidAmount" to paidAmount.coerceAtLeast(0.0),
                    "balanceDue" to balanceDue,
                    "currencyCode" to company.currencyCode,
                    "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotBlank() },
                    "createdBy" to uid,
                    "createdByName" to currentActorName(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(txRef, txPayload)

            // Update inventory stock atomically for every line item
            val lowStockTriggers = mutableListOf<Triple<String, Double, Double>>()
            lines.forEach { line ->
                val prodRef = companyRef.collection("products").document(line.product.id)
                val deltaFull = when (txType) {
                    TxType.SALE, TxType.EXCHANGE, TxType.DAMAGE, TxType.LOSS, TxType.RETURN_OUT -> -line.quantity
                    TxType.PURCHASE, TxType.RETURN_IN, TxType.ADJUSTMENT -> line.quantity
                    else -> 0.0
                }
                val deltaEmpty = when (txType) {
                    TxType.SALE, TxType.EXCHANGE -> line.returnedEmptyQty
                    TxType.PURCHASE -> -line.returnedEmptyQty
                    else -> 0.0
                }
                val nextFull = FinancialCalculator.validateStockMutation(
                    productName = line.product.name,
                    currentStock = line.product.currentStock,
                    delta = deltaFull,
                    allowNegativeStock = company.allowNegativeStock
                )
                val nextEmpty = (line.product.emptyStock + deltaEmpty).coerceAtLeast(0.0)
                batch.update(
                    prodRef,
                    mapOf(
                        "currentStock" to nextFull,
                        "emptyStock" to nextEmpty,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (deltaFull < 0 && nextFull <= line.product.minStockLevel) {
                    lowStockTriggers.add(Triple(line.product.name, nextFull, line.product.minStockLevel))
                }
            }

            // Update customer/supplier ledger balance & pending empty returns atomically
            if (party != null) {
                val partyRef = companyRef.collection("parties").document(party.id)
                val nextBalance = party.balance + balanceDue
                val netPendingEmpty = if (company.enableExchangeEngine && (txType == TxType.SALE || txType == TxType.EXCHANGE)) {
                    (party.pendingEmptyReturns + (totalQty - totalReturnedEmpties)).coerceAtLeast(0.0)
                } else {
                    party.pendingEmptyReturns
                }
                batch.update(
                    partyRef,
                    mapOf(
                        "balance" to nextBalance,
                        "pendingEmptyReturns" to netPendingEmpty,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            // Append immutable audit entry
            val auditRef = companyRef.collection("auditLogs").document()
            batch.set(
                auditRef,
                mapOf(
                    "companyId" to company.id,
                    "memberUids" to company.memberUids,
                    "actorUid" to uid,
                    "actorName" to currentActorName(),
                    "action" to "${txType.name}_RECORDED",
                    "module" to "TRANSACTIONS",
                    "summary" to "$txNumber · $summary",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()

            lowStockTriggers.forEach { (prodName, stock, min) ->
                raiseStockAlert(company, prodName, stock, min)
            }
            if (requireApproval) {
                raiseGeneralAlert(
                    company,
                    alertType = "APPROVAL",
                    title = "Approval Needed: $txNumber",
                    message = "${txType.label} for ${party?.name ?: "Walk-in"} submitted by ${currentActorName()}."
                )
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordPartySettlement(
        company: Company,
        party: Party,
        amount: Double,
        paymentMode: PaymentMode,
        notes: String?
    ): Result<Unit> {
        val path = "companies/${company.id}/parties/${party.id}"
        return try {
            val uid = requireUserId()
            require(amount > 0.0) { "Payment amount must be greater than zero" }
            val isCustomer = party.partyType == PartyType.CUSTOMER.name
            val txType = if (isCustomer) TxType.PAYMENT_IN else TxType.PAYMENT_OUT
            val prefix = if (isCustomer) "RCPT" else "PAY"
            val txNumber = "$prefix-${System.currentTimeMillis().toString().takeLast(6)}"
            val nextBalance = (party.balance - amount).coerceAtLeast(0.0)
            val summary = "${if (isCustomer) "Payment received from" else "Payment sent to"} ${party.name} (${paymentMode.label})"

            val companyRef = db.collection("companies").document(company.id)
            val batch = db.batch()
            batch.update(
                companyRef.collection("parties").document(party.id),
                mapOf("balance" to nextBalance, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.set(
                companyRef.collection("transactions").document(),
                cleanMap(
                    mapOf(
                        "companyId" to company.id,
                        "memberUids" to company.memberUids,
                        "txNumber" to txNumber,
                        "txType" to txType.name,
                        "paymentMode" to paymentMode.name,
                        "status" to TxStatus.COMPLETED.name,
                        "partyId" to party.id,
                        "partyName" to party.name,
                        "itemsSummary" to summary.take(1000),
                        "lineItemsCount" to 0L,
                        "totalQuantity" to 0.0,
                        "returnedEmptyQty" to 0.0,
                        "subtotal" to amount,
                        "discountAmount" to 0.0,
                        "taxAmount" to 0.0,
                        "deliveryCharge" to 0.0,
                        "totalAmount" to amount,
                        "paidAmount" to amount,
                        "balanceDue" to 0.0,
                        "currencyCode" to company.currencyCode,
                        "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotBlank() },
                        "createdBy" to uid,
                        "createdByName" to currentActorName(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            )
            batch.commit().await()
            appendAuditLog(company.id, company.memberUids, "${txType.name}_RECORDED", "FINANCE", "$txNumber · $summary", uid)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun settleEmptyReturns(
        company: Company,
        party: Party,
        product: Product?,
        quantity: Double,
        notes: String?
    ): Result<Unit> {
        val path = "companies/${company.id}/parties/${party.id}"
        return try {
            val uid = requireUserId()
            require(quantity > 0.0) { "Return quantity must be greater than zero" }
            val nextPending = (party.pendingEmptyReturns - quantity).coerceAtLeast(0.0)
            val txNumber = "EMP-${System.currentTimeMillis().toString().takeLast(6)}"
            val summary = "Empty return settled: ${quantity.toInt()} ${product?.unit ?: "units"}${if (product != null) " (${product.name})" else ""} from ${party.name}"

            val companyRef = db.collection("companies").document(company.id)
            val batch = db.batch()
            batch.update(
                companyRef.collection("parties").document(party.id),
                mapOf("pendingEmptyReturns" to nextPending, "updatedAt" to FieldValue.serverTimestamp())
            )
            if (product != null) {
                batch.update(
                    companyRef.collection("products").document(product.id),
                    mapOf("emptyStock" to (product.emptyStock + quantity), "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            batch.set(
                companyRef.collection("transactions").document(),
                cleanMap(
                    mapOf(
                        "companyId" to company.id,
                        "memberUids" to company.memberUids,
                        "txNumber" to txNumber,
                        "txType" to TxType.EXCHANGE.name,
                        "paymentMode" to PaymentMode.NONE.name,
                        "status" to TxStatus.COMPLETED.name,
                        "partyId" to party.id,
                        "partyName" to party.name,
                        "itemsSummary" to summary.take(1000),
                        "lineItemsCount" to if (product != null) 1L else 0L,
                        "totalQuantity" to 0.0,
                        "returnedEmptyQty" to quantity,
                        "subtotal" to 0.0,
                        "discountAmount" to 0.0,
                        "taxAmount" to 0.0,
                        "deliveryCharge" to 0.0,
                        "totalAmount" to 0.0,
                        "paidAmount" to 0.0,
                        "balanceDue" to 0.0,
                        "currencyCode" to company.currencyCode,
                        "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotBlank() },
                        "createdBy" to uid,
                        "createdByName" to currentActorName(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            )
            batch.commit().await()
            appendAuditLog(company.id, company.memberUids, "EMPTY_RETURN_SETTLED", "EXCHANGE", "$txNumber · $summary", uid)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun recordBusinessExpense(
        company: Company,
        category: String,
        description: String,
        amount: Double,
        paymentMode: PaymentMode,
        notes: String?
    ): Result<Unit> {
        val path = "companies/${company.id}/transactions"
        return try {
            val uid = requireUserId()
            require(amount > 0.0) { "Expense amount must be greater than zero" }
            val cleanCat = category.trim().ifBlank { "Operating Expense" }.take(60)
            val cleanDesc = description.trim().ifBlank { cleanCat }.take(200)
            val txNumber = "EXP-${System.currentTimeMillis().toString().takeLast(6)}"
            val summary = "$cleanCat · $cleanDesc"
            val payload = cleanMap(
                mapOf(
                    "companyId" to company.id,
                    "memberUids" to company.memberUids,
                    "txNumber" to txNumber,
                    "txType" to TxType.EXPENSE.name,
                    "paymentMode" to paymentMode.name,
                    "status" to TxStatus.COMPLETED.name,
                    "itemsSummary" to summary.take(1000),
                    "lineItemsCount" to 1L,
                    "totalQuantity" to 1.0,
                    "returnedEmptyQty" to 0.0,
                    "subtotal" to amount,
                    "discountAmount" to 0.0,
                    "taxAmount" to 0.0,
                    "deliveryCharge" to 0.0,
                    "totalAmount" to amount,
                    "paidAmount" to amount,
                    "balanceDue" to 0.0,
                    "currencyCode" to company.currencyCode,
                    "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotBlank() },
                    "createdBy" to uid,
                    "createdByName" to currentActorName(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            db.collection("companies").document(company.id)
                .collection("transactions").document().set(payload).await()
            appendAuditLog(company.id, company.memberUids, "EXPENSE_RECORDED", "FINANCE", "$txNumber · $summary", uid)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTransactionStatus(
        company: Company,
        tx: BusinessTransaction,
        newStatus: TxStatus,
        note: String?
    ): Result<Unit> {
        val path = "companies/${company.id}/transactions/${tx.id}"
        return try {
            val uid = requireUserId()
            val updates = mutableMapOf<String, Any>(
                "status" to newStatus.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!note.isNullOrBlank()) updates["notes"] = note.trim().take(500)
            db.collection("companies").document(company.id)
                .collection("transactions").document(tx.id).update(updates).await()
            appendAuditLog(
                company.id,
                company.memberUids,
                "TX_${newStatus.name}",
                "APPROVALS",
                "Marked ${tx.txNumber} as ${newStatus.label}",
                uid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // ==================== SMART STOCK TRANSFERS ====================

    suspend fun createStockTransfer(
        company: Company,
        fromWarehouse: Warehouse,
        toWarehouse: Warehouse,
        product: Product,
        quantity: Double,
        notes: String?
    ): Result<Unit> {
        val path = "companies/${company.id}/transfers"
        return try {
            val uid = requireUserId()
            require(fromWarehouse.id != toWarehouse.id) { "Origin and destination locations must differ" }
            require(quantity > 0.0) { "Transfer quantity must be greater than zero" }
            val trfNum = "TRF-${System.currentTimeMillis().toString().takeLast(6)}"
            val payload = cleanMap(
                mapOf(
                    "companyId" to company.id,
                    "memberUids" to company.memberUids,
                    "transferNumber" to trfNum,
                    "fromWarehouseId" to fromWarehouse.id,
                    "fromWarehouseName" to fromWarehouse.name,
                    "toWarehouseId" to toWarehouse.id,
                    "toWarehouseName" to toWarehouse.name,
                    "productId" to product.id,
                    "productName" to product.name,
                    "sentQuantity" to quantity,
                    "receivedQuantity" to 0.0,
                    "differenceQuantity" to quantity,
                    "status" to TransferStatus.IN_TRANSIT.name,
                    "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotBlank() },
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            db.collection("companies").document(company.id)
                .collection("transfers").document().set(payload).await()
            appendAuditLog(
                company.id,
                company.memberUids,
                "TRANSFER_CREATED",
                "TRANSFERS",
                "$trfNum: ${quantity.toInt()} ${product.unit} ${product.name} (${fromWarehouse.code} → ${toWarehouse.code})",
                uid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun receiveStockTransfer(
        company: Company,
        transfer: StockTransfer,
        receivedQty: Double
    ): Result<Unit> {
        val path = "companies/${company.id}/transfers/${transfer.id}"
        return try {
            val uid = requireUserId()
            require(transfer.status != TransferStatus.RECEIVED.name && transfer.status != TransferStatus.CANCELLED.name) {
                "Transfer already finalized; duplicate receiving prevented."
            }
            val safeReceived = receivedQty.coerceIn(0.0, transfer.sentQuantity)
            val diff = (transfer.sentQuantity - safeReceived).coerceAtLeast(0.0)
            val nextStatus = if (diff == 0.0) TransferStatus.RECEIVED.name else TransferStatus.PARTIAL_RECEIVED.name
            db.collection("companies").document(company.id)
                .collection("transfers").document(transfer.id)
                .update(
                    mapOf(
                        "receivedQuantity" to safeReceived,
                        "differenceQuantity" to diff,
                        "status" to nextStatus,
                        "approvedBy" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            appendAuditLog(
                company.id,
                company.memberUids,
                "TRANSFER_RECEIVED",
                "TRANSFERS",
                "Confirmed ${transfer.transferNumber}: received $safeReceived/${transfer.sentQuantity} (diff $diff)",
                uid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // ==================== TEAM MEMBERS & RBAC ====================

    suspend fun addTeamMember(
        company: Company,
        displayName: String,
        email: String,
        role: MemberRole,
        customRoleName: String?,
        permissions: List<String>
    ): Result<Unit> {
        val path = "companies/${company.id}/members"
        return try {
            val uid = requireUserId()
            require(displayName.trim().isNotEmpty()) { "Member name is required" }
            require(email.trim().length >= 3) { "Valid email is required" }
            val payload = cleanMap(
                mapOf(
                    "companyId" to company.id,
                    "memberUids" to company.memberUids,
                    "displayName" to displayName.trim().take(100),
                    "email" to email.trim().lowercase().take(160),
                    "role" to role.name,
                    "customRoleName" to customRoleName?.trim()?.take(64)?.takeIf { it.isNotBlank() },
                    "permissions" to permissions.take(30),
                    "active" to true,
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            db.collection("companies").document(company.id)
                .collection("members").document().set(payload).await()
            appendAuditLog(
                company.id,
                company.memberUids,
                "MEMBER_ADDED",
                "RBAC",
                "Added ${displayName.trim()} as ${customRoleName?.takeIf { it.isNotBlank() } ?: role.label}",
                uid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTeamMember(
        company: Company,
        memberId: String,
        displayName: String,
        role: MemberRole,
        customRoleName: String?,
        permissions: List<String>,
        active: Boolean
    ): Result<Unit> {
        val path = "companies/${company.id}/members/$memberId"
        return try {
            val uid = requireUserId()
            val updates = cleanMap(
                mapOf(
                    "displayName" to displayName.trim().take(100),
                    "role" to role.name,
                    "customRoleName" to customRoleName?.trim()?.take(64)?.takeIf { it.isNotBlank() },
                    "permissions" to permissions.take(30),
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            db.collection("companies").document(company.id)
                .collection("members").document(memberId).update(updates).await()
            appendAuditLog(company.id, company.memberUids, "MEMBER_UPDATED", "RBAC", "Updated $displayName role=${role.name}, active=$active", uid)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTeamMember(company: Company, member: TeamMember): Result<Unit> {
        val path = "companies/${company.id}/members/${member.id}"
        return try {
            val uid = requireUserId()
            require(member.role != MemberRole.OWNER.name) { "Company owner cannot be removed." }
            db.collection("companies").document(company.id)
                .collection("members").document(member.id).delete().await()
            appendAuditLog(company.id, company.memberUids, "MEMBER_REMOVED", "RBAC", "Removed ${member.displayName}", uid)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // ==================== CUSTOM FIELDS ENGINE ====================

    suspend fun addCustomField(
        company: Company,
        entityType: CustomFieldEntity,
        label: String,
        fieldType: CustomFieldType,
        optionsCsv: String,
        required: Boolean
    ): Result<Unit> {
        val path = "companies/${company.id}/customFields"
        return try {
            val uid = requireUserId()
            val cleanLabel = label.trim().take(64)
            require(cleanLabel.isNotEmpty()) { "Field label is required" }
            val options = optionsCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }.take(20)
            val payload = cleanMap(
                mapOf(
                    "companyId" to company.id,
                    "memberUids" to company.memberUids,
                    "entityType" to entityType.name,
                    "label" to cleanLabel,
                    "fieldType" to fieldType.name,
                    "options" to options,
                    "required" to required,
                    "visible" to true,
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            db.collection("companies").document(company.id)
                .collection("customFields").document().set(payload).await()
            appendAuditLog(company.id, company.memberUids, "CUSTOM_FIELD_CREATED", "CUSTOMIZATION", "Added ${entityType.label} field '$cleanLabel'", uid)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleCustomFieldVisibility(company: Company, field: CustomFieldDef): Result<Unit> {
        val path = "companies/${company.id}/customFields/${field.id}"
        return try {
            val uid = requireUserId()
            val nextVisible = !field.visible
            db.collection("companies").document(company.id)
                .collection("customFields").document(field.id)
                .update(mapOf("visible" to nextVisible, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            appendAuditLog(company.id, company.memberUids, "CUSTOM_FIELD_UPDATED", "CUSTOMIZATION", "Set field '${field.label}' visible=$nextVisible", uid)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCustomField(company: Company, field: CustomFieldDef): Result<Unit> {
        val path = "companies/${company.id}/customFields/${field.id}"
        return try {
            val uid = requireUserId()
            db.collection("companies").document(company.id)
                .collection("customFields").document(field.id).delete().await()
            appendAuditLog(company.id, company.memberUids, "CUSTOM_FIELD_DELETED", "CUSTOMIZATION", "Deleted field '${field.label}'", uid)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // ==================== NOTIFICATIONS & AUDIT LOGS ====================

    suspend fun markNotificationRead(companyId: String, notificationId: String): Result<Unit> {
        val path = "companies/$companyId/notifications/$notificationId"
        return try {
            requireUserId()
            db.collection("companies").document(companyId)
                .collection("notifications").document(notificationId)
                .update(mapOf("read" to true, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun raiseStockAlert(company: Company, productName: String, currentStock: Double, minLevel: Double) {
        val isOut = currentStock <= 0.0
        raiseGeneralAlert(
            company = company,
            alertType = if (isOut) "OUT_OF_STOCK" else "LOW_STOCK",
            title = if (isOut) "Out of Stock: $productName" else "Low Stock Alert: $productName",
            message = "Current stock is ${currentStock.toInt()} (minimum threshold ${minLevel.toInt()})."
        )
    }

    private suspend fun raiseGeneralAlert(company: Company, alertType: String, title: String, message: String) {
        try {
            val payload = mapOf(
                "companyId" to company.id,
                "memberUids" to company.memberUids,
                "alertType" to alertType,
                "title" to title.take(120),
                "message" to message.take(400),
                "read" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("companies").document(company.id)
                .collection("notifications").document().set(payload).await()
        } catch (_: Exception) {
            // Non-blocking secondary alert creation
        }
    }

    private suspend fun appendAuditLog(
        companyId: String,
        memberUids: List<String>,
        action: String,
        module: String,
        summary: String,
        actorUid: String
    ) {
        try {
            db.collection("companies").document(companyId).collection("auditLogs").document().set(
                mapOf(
                    "companyId" to companyId,
                    "memberUids" to memberUids,
                    "actorUid" to actorUid,
                    "actorName" to currentActorName(),
                    "action" to action.take(64),
                    "module" to module.take(64),
                    "summary" to summary.take(400),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (_: Exception) {
            // Audit log write failure does not roll back primary committed mutation
        }
    }

    private fun logStreamErrorIfAuthenticated(
        error: Throwable,
        operationType: OperationType,
        path: String,
        expectedUid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception) ?: return
        if (auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }

    private data class StarterItem(
        val name: String,
        val sku: String,
        val barcode: String,
        val stockModel: String,
        val unit: String,
        val purchasePrice: Double,
        val sellingPrice: Double,
        val stock: Double,
        val emptyStock: Double,
        val minStock: Double
    )

    private fun starterProductsFor(type: BusinessType, exchangeEnabled: Boolean): List<StarterItem> = when (type) {
        BusinessType.LPG_GAS -> listOf(
            StarterItem("11kg Domestic LPG Cylinder", "LPG-11KG", "890100110011", StockModel.EXCHANGE.name, "cyl", 14.0, 21.0, 140.0, 38.0, 25.0),
            StarterItem("22kg Commercial LPG Cylinder", "LPG-22KG", "890100220022", StockModel.EXCHANGE.name, "cyl", 27.0, 39.0, 85.0, 20.0, 15.0),
            StarterItem("44kg Industrial Cylinder", "LPG-44KG", "890100440044", StockModel.EXCHANGE.name, "cyl", 52.0, 74.0, 40.0, 12.0, 10.0),
            StarterItem("High-Pressure Brass Regulator", "REG-HP01", "890100990001", StockModel.SERIAL.name, "pcs", 8.5, 16.0, 62.0, 0.0, 10.0)
        )
        BusinessType.MEDICAL_SUPPLY -> listOf(
            StarterItem("Nitrile Exam Gloves (Box 100)", "MED-GLV100", "890200100100", StockModel.BATCH.name, "box", 6.0, 11.5, 220.0, 0.0, 30.0),
            StarterItem("Digital Infrared Thermometer", "MED-THM02", "890200200200", StockModel.SERIAL.name, "pcs", 18.0, 34.0, 45.0, 0.0, 10.0),
            StarterItem("Antiseptic Hand Rub 500mL", "MED-SAN500", "890200300300", StockModel.VOLUME.name, "btl", 3.2, 6.9, 160.0, 0.0, 25.0)
        )
        else -> listOf(
            StarterItem("Standard Inventory Unit A", "STK-1001", "890300100101", if (exchangeEnabled) StockModel.EXCHANGE.name else StockModel.QUANTITY.name, type.defaultUnit, 12.0, 22.0, 120.0, if (exchangeEnabled) 15.0 else 0.0, 15.0),
            StarterItem("Bulk Commercial Pack B", "STK-1002", "890300100102", StockModel.UNIT.name, type.defaultUnit, 28.0, 45.0, 65.0, 0.0, 12.0),
            StarterItem("Tracked Precision Asset C", "STK-1003", "890300100103", StockModel.SERIAL.name, "pcs", 55.0, 92.0, 24.0, 0.0, 8.0)
        )
    }
}
