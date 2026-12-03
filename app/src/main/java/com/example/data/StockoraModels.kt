package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

// ==================== ENUMS (PLATFORM-INDEPENDENT CONTRACTS) ====================

enum class BusinessType(val label: String, val defaultUnit: String, val suggestExchange: Boolean) {
    LPG_GAS("LPG & Industrial Gas", "cyl", true),
    WHOLESALE("Wholesale Trading", "box", false),
    RETAIL("Retail Shop", "pcs", false),
    SUPERMARKET("Supermarket / Grocery", "pcs", false),
    WAREHOUSE("Warehouse & Logistics", "pallet", false),
    DISTRIBUTION("Distribution Company", "case", true),
    MANUFACTURING("Manufacturing", "kg", false),
    HARDWARE("Hardware Store", "pcs", false),
    AUTO_PARTS("Automotive Parts", "pcs", false),
    MEDICAL_SUPPLY("Medical & Pharma Supply", "pack", false),
    GENERAL("General Inventory Business", "pcs", false)
}

enum class StockModel(val label: String) {
    QUANTITY("Quantity-Based"),
    UNIT("Unit-Based"),
    WEIGHT("Weight-Based (kg/g)"),
    VOLUME("Volume-Based (L/mL)"),
    SERIAL("Serial-Controlled"),
    BATCH("Batch / Lot & Expiry"),
    EXCHANGE("Full / Empty Exchange")
}

enum class LocationType(val label: String) {
    WAREHOUSE("Warehouse"),
    BRANCH("Branch"),
    STORE("Retail Store"),
    VEHICLE("Delivery Vehicle")
}

enum class PartyType(val label: String) {
    CUSTOMER("Customer"),
    SUPPLIER("Supplier")
}

enum class TxType(val label: String) {
    SALE("Sale"),
    PURCHASE("Purchase"),
    EXCHANGE("Exchange"),
    ADJUSTMENT("Adjustment"),
    RETURN_IN("Customer Return"),
    RETURN_OUT("Supplier Return"),
    DAMAGE("Stock Damage"),
    LOSS("Stock Loss"),
    PAYMENT_IN("Payment Received"),
    PAYMENT_OUT("Supplier Payment"),
    EXPENSE("Business Expense")
}

enum class PaymentMode(val label: String) {
    CASH("Cash"),
    CREDIT("Credit"),
    PARTIAL("Partial"),
    BANK("Bank / Card"),
    NONE("N/A")
}

enum class TxStatus(val label: String) {
    COMPLETED("Completed"),
    PENDING_APPROVAL("Pending Approval"),
    CANCELLED("Cancelled")
}

enum class TransferStatus(val label: String) {
    PENDING("Pending"),
    IN_TRANSIT("In Transit"),
    PARTIAL_RECEIVED("Partial Received"),
    RECEIVED("Received"),
    CANCELLED("Cancelled")
}

enum class MemberRole(val label: String, val defaultPermissions: List<String>) {
    OWNER(
        "Company Owner",
        listOf(
            "VIEW_INVENTORY", "EDIT_INVENTORY", "CREATE_SALES", "CREATE_PURCHASES",
            "APPROVE_TRANSFERS", "VIEW_FINANCE", "VIEW_REPORTS", "MANAGE_SETTINGS", "MANAGE_USERS"
        )
    ),
    ADMIN(
        "Company Admin",
        listOf(
            "VIEW_INVENTORY", "EDIT_INVENTORY", "CREATE_SALES", "CREATE_PURCHASES",
            "APPROVE_TRANSFERS", "VIEW_FINANCE", "VIEW_REPORTS", "MANAGE_SETTINGS", "MANAGE_USERS"
        )
    ),
    MANAGER(
        "Manager",
        listOf(
            "VIEW_INVENTORY", "EDIT_INVENTORY", "CREATE_SALES", "CREATE_PURCHASES",
            "APPROVE_TRANSFERS", "VIEW_REPORTS"
        )
    ),
    STAFF(
        "Staff",
        listOf("VIEW_INVENTORY", "CREATE_SALES")
    ),
    CUSTOM(
        "Custom Role",
        listOf("VIEW_INVENTORY")
    )
}

enum class CustomFieldEntity(val label: String) {
    PRODUCT("Product"),
    CUSTOMER("Customer"),
    SUPPLIER("Supplier"),
    TRANSACTION("Transaction")
}

enum class CustomFieldType(val label: String) {
    TEXT("Text"),
    NUMBER("Number"),
    DATE("Date"),
    DROPDOWN("Dropdown"),
    MULTI_SELECT("Multi-Select"),
    CHECKBOX("Checkbox")
}

enum class PlanTier(
    val label: String,
    val defaultMaxUsers: Int,
    val defaultMaxProducts: Int,
    val defaultMaxWarehouses: Int,
    val defaultMaxStorageMb: Int,
    val highlights: List<String>
) {
    FREE_TRIAL(
        "Free Trial",
        3,
        150,
        1,
        250,
        listOf("Up to 3 users", "Up to 150 products", "1 warehouse", "Core reports & trial access")
    ),
    BASIC(
        "Basic",
        8,
        1000,
        3,
        1024,
        listOf("Up to 8 users", "1,000 products", "3 locations", "QR labels & CSV/PDF export")
    ),
    STANDARD(
        "Standard",
        20,
        5000,
        10,
        5120,
        listOf("Up to 20 users", "5,000 products", "10 locations", "Brand theming & full finance")
    ),
    PROFESSIONAL(
        "Professional",
        75,
        25000,
        30,
        20480,
        listOf("Multi-branch & vehicles", "Smart Exchange Engine", "Custom RBAC & fields", "Approval workflows")
    ),
    ENTERPRISE(
        "Enterprise",
        500,
        500000,
        250,
        102400,
        listOf("Custom global scale", "Dedicated SLA", "Multi-tenant governance", "Enterprise compliance")
    );

    companion object {
        fun fromRaw(raw: String?): PlanTier = when (raw?.trim()?.uppercase()) {
            "FREE_TRIAL", "FREE" -> FREE_TRIAL
            "BASIC" -> BASIC
            "STANDARD", "PRO" -> STANDARD
            "PROFESSIONAL", "BUSINESS" -> PROFESSIONAL
            "ENTERPRISE" -> ENTERPRISE
            else -> FREE_TRIAL
        }
    }
}

enum class DashboardWidgetKey(val label: String) {
    TOTAL_PRODUCTS("Total Products"),
    TOTAL_STOCK("Total Stock"),
    EMPTY_STOCK("Empty Stock"),
    LOW_STOCK("Low Stock Alerts"),
    OUT_OF_STOCK("Out of Stock"),
    TODAY_SALES("Today's Sales"),
    MONTHLY_SALES("Monthly Sales"),
    TODAY_PURCHASES("Today's Purchases"),
    RECEIVABLES("Receivables"),
    PAYABLES("Payables"),
    CUSTOMERS("Customers"),
    SUPPLIERS("Suppliers"),
    WAREHOUSES("Warehouses & Branches"),
    INVENTORY_VALUE("Stock Valuation"),
    PENDING_APPROVALS("Pending Approvals")
}

val DefaultDashboardWidgets = listOf(
    DashboardWidgetKey.TOTAL_PRODUCTS.name,
    DashboardWidgetKey.TOTAL_STOCK.name,
    DashboardWidgetKey.TODAY_SALES.name,
    DashboardWidgetKey.MONTHLY_SALES.name,
    DashboardWidgetKey.LOW_STOCK.name,
    DashboardWidgetKey.INVENTORY_VALUE.name,
    DashboardWidgetKey.RECEIVABLES.name,
    DashboardWidgetKey.WAREHOUSES.name
)

val AllModulePermissions = listOf(
    "VIEW_INVENTORY",
    "EDIT_INVENTORY",
    "CREATE_SALES",
    "CREATE_PURCHASES",
    "APPROVE_TRANSFERS",
    "VIEW_FINANCE",
    "VIEW_REPORTS",
    "MANAGE_SETTINGS",
    "MANAGE_USERS"
)

inline fun <reified T : Enum<T>> safeEnum(raw: String?, fallback: T): T =
    enumValues<T>().firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: fallback

// ==================== FIRESTORE DATA MODELS (NO `is`-PREFIXED BOOLEANS) ====================

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val languageCode: String = "en",
    val themeMode: String = "LIGHT",
    val activeCompanyId: String? = null,
    val dashboardWidgets: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Company(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val adminUids: List<String> = emptyList(),
    val name: String = "",
    val businessType: String = BusinessType.GENERAL.name,
    val industry: String? = null,
    val country: String = "United States",
    val currencyCode: String = "USD",
    val currencySymbol: String = "$",
    val timeZone: String? = "UTC",
    val dateFormat: String? = "dd MMM yyyy",
    val languageDefault: String = "en",
    val taxName: String? = "VAT",
    val taxRatePercent: Double = 0.0,
    val taxInclusive: Boolean = false,
    val invoicePrefix: String? = "INV",
    val address: String? = null,
    val phone: String? = null,
    val email: String? = null,
    val website: String? = null,
    val registrationNumber: String? = null,
    val logoUri: String? = null,
    val primaryColorHex: String? = "#1D4ED8",
    val secondaryColorHex: String? = "#0B1F3A",
    val accentColorHex: String? = "#0284C7",
    val darkThemeDefault: Boolean = false,
    val enableQrTracking: Boolean = true,
    val enableExchangeEngine: Boolean = false,
    val enableFinancialModule: Boolean = true,
    val allowNegativeStock: Boolean = false,
    val planTier: String = PlanTier.FREE_TRIAL.name,
    val subscriptionStatus: String = "TRIAL",
    val subscriptionExpiryIso: String? = null,
    val maxUsers: Long = 20L,
    val maxProducts: Long = 5000L,
    val maxWarehouses: Long = 10L,
    val maxStorageMb: Long = 5120L,
    val dashboardWidgets: List<String> = DefaultDashboardWidgets,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Category(
    @DocumentId val id: String = "",
    val companyId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val parentCategoryId: String? = null,
    val sortOrder: Long = 0L,
    val description: String? = null,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Product(
    @DocumentId val id: String = "",
    val companyId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val sku: String = "",
    val barcode: String? = null,
    val qrCode: String? = null,
    val categoryId: String? = null,
    val categoryName: String = "General",
    val stockModel: String = StockModel.QUANTITY.name,
    val unit: String = "pcs",
    val purchasePrice: Double = 0.0,
    val sellingPrice: Double = 0.0,
    val taxRatePercent: Double = 0.0,
    val currentStock: Double = 0.0,
    val emptyStock: Double = 0.0,
    val minStockLevel: Double = 5.0,
    val maxStockLevel: Double = 500.0,
    val reorderLevel: Double = 10.0,
    val batchNumber: String? = null,
    val serialNumber: String? = null,
    val expiryDateIso: String? = null,
    val customFieldValues: Map<String, String> = emptyMap(),
    val archived: Boolean = false,
    val imageUri: String? = null,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Warehouse(
    @DocumentId val id: String = "",
    val companyId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val code: String = "",
    val locationType: String = LocationType.WAREHOUSE.name,
    val address: String? = null,
    val racksInfo: String? = null,
    val active: Boolean = true,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Party(
    @DocumentId val id: String = "",
    val companyId: String = "",
    val memberUids: List<String> = emptyList(),
    val partyType: String = PartyType.CUSTOMER.name,
    val name: String = "",
    val phone: String? = null,
    val email: String? = null,
    val address: String? = null,
    val taxId: String? = null,
    val balance: Double = 0.0,
    val pendingEmptyReturns: Double = 0.0,
    val creditLimit: Double = 0.0,
    val notes: String? = null,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BusinessTransaction(
    @DocumentId val id: String = "",
    val companyId: String = "",
    val memberUids: List<String> = emptyList(),
    val txNumber: String = "",
    val txType: String = TxType.SALE.name,
    val paymentMode: String = PaymentMode.CASH.name,
    val status: String = TxStatus.COMPLETED.name,
    val partyId: String? = null,
    val partyName: String? = null,
    val warehouseId: String? = null,
    val warehouseName: String? = null,
    val itemsSummary: String = "",
    val lineItemsCount: Long = 1L,
    val totalQuantity: Double = 0.0,
    val returnedEmptyQty: Double = 0.0,
    val subtotal: Double = 0.0,
    val discountAmount: Double = 0.0,
    val taxAmount: Double = 0.0,
    val deliveryCharge: Double = 0.0,
    val totalAmount: Double = 0.0,
    val paidAmount: Double = 0.0,
    val balanceDue: Double = 0.0,
    val currencyCode: String = "USD",
    val notes: String? = null,
    val createdBy: String = "",
    val createdByName: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StockTransfer(
    @DocumentId val id: String = "",
    val companyId: String = "",
    val memberUids: List<String> = emptyList(),
    val transferNumber: String = "",
    val fromWarehouseId: String = "",
    val fromWarehouseName: String = "",
    val toWarehouseId: String = "",
    val toWarehouseName: String = "",
    val productId: String = "",
    val productName: String = "",
    val sentQuantity: Double = 0.0,
    val receivedQuantity: Double = 0.0,
    val differenceQuantity: Double = 0.0,
    val status: String = TransferStatus.IN_TRANSIT.name,
    val notes: String? = null,
    val createdBy: String = "",
    val approvedBy: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TeamMember(
    @DocumentId val id: String = "",
    val companyId: String = "",
    val memberUids: List<String> = emptyList(),
    val memberUid: String? = null,
    val displayName: String = "",
    val email: String = "",
    val role: String = MemberRole.STAFF.name,
    val customRoleName: String? = null,
    val permissions: List<String> = MemberRole.STAFF.defaultPermissions,
    val active: Boolean = true,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CustomFieldDef(
    @DocumentId val id: String = "",
    val companyId: String = "",
    val memberUids: List<String> = emptyList(),
    val entityType: String = CustomFieldEntity.PRODUCT.name,
    val label: String = "",
    val fieldType: String = CustomFieldType.TEXT.name,
    val options: List<String> = emptyList(),
    val required: Boolean = false,
    val visible: Boolean = true,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val companyId: String = "",
    val memberUids: List<String> = emptyList(),
    val actorUid: String = "",
    val actorName: String = "",
    val action: String = "",
    val module: String = "",
    val summary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AlertNotification(
    @DocumentId val id: String = "",
    val companyId: String = "",
    val memberUids: List<String> = emptyList(),
    val alertType: String = "LOW_STOCK",
    val title: String = "",
    val message: String = "",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class TransactionLineDraft(
    val product: Product,
    val quantity: Double,
    val unitPrice: Double,
    val returnedEmptyQty: Double = 0.0
)

data class CountryCurrencyPreset(
    val country: String,
    val currencyCode: String,
    val currencySymbol: String,
    val defaultTaxName: String,
    val defaultTaxRate: Double
)

val GlobalCountryPresets = listOf(
    CountryCurrencyPreset("United States", "USD", "$", "Sales Tax", 0.0),
    CountryCurrencyPreset("United Arab Emirates", "AED", "AED ", "VAT", 5.0),
    CountryCurrencyPreset("Saudi Arabia", "SAR", "SAR ", "VAT", 15.0),
    CountryCurrencyPreset("India", "INR", "₹", "GST", 18.0),
    CountryCurrencyPreset("United Kingdom", "GBP", "£", "VAT", 20.0),
    CountryCurrencyPreset("European Union", "EUR", "€", "VAT", 19.0),
    CountryCurrencyPreset("Qatar", "QAR", "QAR ", "Tax", 0.0),
    CountryCurrencyPreset("Oman", "OMR", "OMR ", "VAT", 5.0),
    CountryCurrencyPreset("Pakistan", "PKR", "Rs ", "GST", 18.0),
    CountryCurrencyPreset("Singapore", "SGD", "S$", "GST", 9.0)
)
