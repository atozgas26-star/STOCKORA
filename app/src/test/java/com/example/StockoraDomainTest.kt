package com.example

import androidx.compose.ui.unit.LayoutDirection
import com.example.data.BusinessTransaction
import com.example.data.BusinessType
import com.example.data.Company
import com.example.data.PaymentMode
import com.example.data.PlanTier
import com.example.data.Product
import com.example.data.StockModel
import com.example.data.TransactionLineDraft
import com.example.data.TxStatus
import com.example.data.TxType
import com.example.data.safeEnum
import com.example.localization.stringsForLanguage
import com.example.ui.theme.StockoraSapphire
import com.example.ui.theme.parseHexColorOrDefault
import com.example.util.FinancialCalculator
import com.example.util.FormatUtils
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date
import java.util.concurrent.TimeUnit

class StockoraDomainTest {

    @Test
    fun rtlLanguagesSwitchLayoutDirectionCorrectly() {
        assertEquals(LayoutDirection.Ltr, stringsForLanguage("en").layoutDirection)
        assertEquals(LayoutDirection.Rtl, stringsForLanguage("ar").layoutDirection)
        assertEquals(LayoutDirection.Rtl, stringsForLanguage("ps").layoutDirection)
        assertEquals(LayoutDirection.Ltr, stringsForLanguage("ml").layoutDirection)
        assertEquals(LayoutDirection.Ltr, stringsForLanguage("ta").layoutDirection)
        assertEquals(LayoutDirection.Ltr, stringsForLanguage("hi").layoutDirection)
    }

    @Test
    fun currencyAndCsvExportPreserveTenantFormatting() {
        val company = Company(
            name = "Gulf Energy Co.",
            businessType = BusinessType.LPG_GAS.name,
            currencyCode = "AED",
            currencySymbol = "AED "
        )
        val product = Product(
            name = "11kg Cylinder",
            sku = "LPG-11",
            categoryName = "Gas",
            stockModel = StockModel.EXCHANGE.name,
            unit = "cyl",
            purchasePrice = 15.0,
            sellingPrice = 22.5,
            currentStock = 100.0,
            emptyStock = 24.0
        )
        assertEquals("AED 1,250.50", FormatUtils.formatCurrency(1250.5, "AED ", "AED"))
        val csv = FormatUtils.buildCsvReport(company, listOf(product), emptyList())
        assertTrue(csv.contains("Gulf Energy Co."))
        assertTrue(csv.contains("LPG-11"))
        assertTrue(csv.contains("1500.00"))
    }

    @Test
    fun chronologicalBucketsAggregateRealDatesAndExcludeCancelled() {
        val now = 1_750_000_000_000L
        val recentSale = BusinessTransaction(
            txNumber = "INV-001",
            txType = TxType.SALE.name,
            status = TxStatus.COMPLETED.name,
            totalAmount = 500.0,
            createdAt = Timestamp(Date(now - TimeUnit.DAYS.toMillis(1)))
        )
        val olderPurchase = BusinessTransaction(
            txNumber = "PO-001",
            txType = TxType.PURCHASE.name,
            status = TxStatus.COMPLETED.name,
            totalAmount = 320.0,
            createdAt = Timestamp(Date(now - TimeUnit.DAYS.toMillis(20)))
        )
        val cancelledSale = BusinessTransaction(
            txNumber = "INV-002",
            txType = TxType.SALE.name,
            status = TxStatus.CANCELLED.name,
            totalAmount = 999.0,
            createdAt = Timestamp(Date(now - TimeUnit.DAYS.toMillis(2)))
        )

        val series = FormatUtils.computeChronologicalBuckets(
            transactions = listOf(recentSale, olderPurchase, cancelledSale),
            rangeDays = 30,
            nowMillis = now
        )
        assertEquals(4, series.labels.size)
        assertEquals(500.0, series.sales.sum(), 0.001)
        assertEquals(320.0, series.purchases.sum(), 0.001)
        assertEquals(500.0, series.sales.last(), 0.001)
    }

    @Test
    fun brandedTextReceiptIncludesCompanyAndBalances() {
        val company = Company(
            name = "Apex Hardware",
            currencyCode = "USD",
            currencySymbol = "$",
            taxName = "Sales Tax"
        )
        val tx = BusinessTransaction(
            txNumber = "INV-88412",
            txType = TxType.SALE.name,
            status = TxStatus.COMPLETED.name,
            partyName = "Metro Builders",
            itemsSummary = "Hammer × 4",
            subtotal = 80.0,
            taxAmount = 8.0,
            totalAmount = 88.0,
            paidAmount = 50.0,
            balanceDue = 38.0,
            paymentMode = "PARTIAL",
            currencyCode = "USD"
        )
        val receipt = FormatUtils.buildTextReceipt(company, tx)
        assertTrue(receipt.contains("APEX HARDWARE"))
        assertTrue(receipt.contains("INV-88412"))
        assertTrue(receipt.contains("Metro Builders"))
        assertTrue(receipt.contains("$88.00"))
        assertTrue(receipt.contains("$38.00"))
    }

    @Test
    fun bigDecimalTransactionTotalsPreventFloatingPointDrift() {
        val p1 = Product(id = "p1", name = "Item A", sku = "A1", sellingPrice = 19.99)
        val p2 = Product(id = "p2", name = "Item B", sku = "B1", sellingPrice = 0.10)
        val p3 = Product(id = "p3", name = "Item C", sku = "C1", sellingPrice = 0.20)
        val lines = listOf(
            TransactionLineDraft(p1, quantity = 3.0, unitPrice = 19.99),
            TransactionLineDraft(p2, quantity = 1.0, unitPrice = 0.10),
            TransactionLineDraft(p3, quantity = 1.0, unitPrice = 0.20)
        )
        // Subtotal = 59.97 + 0.30 = 60.27; discount = 0.27 => taxable = 60.00; 5% tax = 3.00; delivery = 5.00 => 68.00
        val exclusive = FinancialCalculator.calculateTransactionTotals(
            lines = lines,
            discountAmount = 0.27,
            deliveryCharge = 5.0,
            taxRatePercent = 5.0,
            taxInclusive = false,
            paymentMode = PaymentMode.PARTIAL,
            paidAmountInput = 40.0
        )
        assertEquals(60.27, exclusive.subtotal, 0.0001)
        assertEquals(3.00, exclusive.taxAmount, 0.0001)
        assertEquals(68.00, exclusive.grandTotal, 0.0001)
        assertEquals(40.00, exclusive.paidAmount, 0.0001)
        assertEquals(28.00, exclusive.balanceDue, 0.0001)

        // Tax-inclusive check: taxable = 105.00 @ 5% => tax = 5.00, grandTotal = 105.00
        val inclusive = FinancialCalculator.calculateTransactionTotals(
            lines = listOf(TransactionLineDraft(p1, quantity = 1.0, unitPrice = 105.0)),
            discountAmount = 0.0,
            deliveryCharge = 0.0,
            taxRatePercent = 5.0,
            taxInclusive = true,
            paymentMode = PaymentMode.CASH,
            paidAmountInput = 0.0
        )
        assertEquals(5.00, inclusive.taxAmount, 0.0001)
        assertEquals(105.00, inclusive.grandTotal, 0.0001)
        assertEquals(105.00, inclusive.paidAmount, 0.0001)
        assertEquals(0.00, inclusive.balanceDue, 0.0001)
    }

    @Test
    fun cashbookSummaryComputesInflowsOutflowsAndProfitAccurately() {
        val txs = listOf(
            BusinessTransaction(
                txType = TxType.SALE.name,
                paymentMode = PaymentMode.CASH.name,
                status = TxStatus.COMPLETED.name,
                totalAmount = 500.0,
                paidAmount = 500.0,
                taxAmount = 25.0
            ),
            BusinessTransaction(
                txType = TxType.PAYMENT_IN.name,
                paymentMode = PaymentMode.BANK.name,
                status = TxStatus.COMPLETED.name,
                totalAmount = 200.0,
                paidAmount = 200.0
            ),
            BusinessTransaction(
                txType = TxType.PURCHASE.name,
                paymentMode = PaymentMode.BANK.name,
                status = TxStatus.COMPLETED.name,
                totalAmount = 300.0,
                paidAmount = 300.0
            ),
            BusinessTransaction(
                txType = TxType.EXPENSE.name,
                paymentMode = PaymentMode.CASH.name,
                status = TxStatus.COMPLETED.name,
                totalAmount = 50.0,
                paidAmount = 50.0
            ),
            BusinessTransaction(
                txType = TxType.SALE.name,
                paymentMode = PaymentMode.CASH.name,
                status = TxStatus.CANCELLED.name,
                totalAmount = 9999.0,
                paidAmount = 9999.0
            )
        )
        val summary = FinancialCalculator.calculateCashbookSummary(txs)
        assertEquals(500.0, summary.cashIn, 0.001)
        assertEquals(200.0, summary.bankIn, 0.001)
        assertEquals(50.0, summary.cashOut, 0.001)
        assertEquals(300.0, summary.bankOut, 0.001)
        assertEquals(700.0, summary.totalInflow, 0.001)
        assertEquals(350.0, summary.totalOutflow, 0.001)
        assertEquals(350.0, summary.netCashflow, 0.001)
        assertEquals(150.0, summary.netOperatingProfit, 0.001)
        assertEquals(25.0, summary.totalTaxCollected, 0.001)
    }

    @Test
    fun negativeStockPolicyBlocksOrPermitsDeductionsCorrectly() {
        assertThrows(IllegalStateException::class.java) {
            FinancialCalculator.validateStockMutation(
                productName = "Copper Valve",
                currentStock = 5.0,
                delta = -8.0,
                allowNegativeStock = false
            )
        }
        val allowed = FinancialCalculator.validateStockMutation(
            productName = "Copper Valve",
            currentStock = 5.0,
            delta = -8.0,
            allowNegativeStock = true
        )
        assertEquals(-3.0, allowed, 0.001)
    }

    @Test
    fun subscriptionPlanLegacyMappingAndQuotaEvaluationWork() {
        assertEquals(PlanTier.FREE_TRIAL, PlanTier.fromRaw("FREE"))
        assertEquals(PlanTier.STANDARD, PlanTier.fromRaw("PRO"))
        assertEquals(PlanTier.PROFESSIONAL, PlanTier.fromRaw("BUSINESS"))
        assertEquals(PlanTier.ENTERPRISE, PlanTier.fromRaw("enterprise"))

        val suspendedCompany = Company(
            planTier = PlanTier.BASIC.name,
            subscriptionStatus = "SUSPENDED",
            maxProducts = 100,
            maxUsers = 5,
            maxWarehouses = 2
        )
        val quota = FinancialCalculator.evaluateSubscriptionQuota(
            company = suspendedCompany,
            currentProducts = 100,
            currentUsers = 3,
            currentWarehouses = 2
        )
        assertTrue(quota.isSuspended)
        assertFalse(quota.isExpired)
        assertTrue(quota.productsAtLimit)
        assertFalse(quota.usersAtLimit)
        assertTrue(quota.warehousesAtLimit)
    }

    @Test
    fun qrAndBarcodeLookupMatchesActiveProductsAndSkipsArchived() {
        val active = Product(
            id = "p1",
            name = "Smart Meter",
            sku = "MTR-100",
            barcode = "8901234567890",
            qrCode = "STK:COMP1:MTR-100",
            archived = false
        )
        val archived = Product(
            id = "p2",
            name = "Old Meter",
            sku = "MTR-OLD",
            archived = true
        )
        assertNotNull(FinancialCalculator.matchProductByCode(listOf(active, archived), "mtr-100"))
        assertNotNull(FinancialCalculator.matchProductByCode(listOf(active, archived), "8901234567890"))
        assertNotNull(FinancialCalculator.matchProductByCode(listOf(active, archived), "STK:COMP1:MTR-100"))
        assertNull(FinancialCalculator.matchProductByCode(listOf(active, archived), "MTR-OLD"))
    }

    @Test
    fun safeEnumAndHexColorFallbacksNeverCrash() {
        assertEquals(StockModel.QUANTITY, safeEnum("UNKNOWN_FUTURE_MODEL", StockModel.QUANTITY))
        assertEquals(PlanTier.ENTERPRISE, safeEnum("enterprise", PlanTier.FREE_TRIAL))
        assertEquals(StockoraSapphire, parseHexColorOrDefault("not-a-color", StockoraSapphire))
    }
}
