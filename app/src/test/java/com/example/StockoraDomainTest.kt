package com.example

import androidx.compose.ui.unit.LayoutDirection
import com.example.data.BusinessTransaction
import com.example.data.BusinessType
import com.example.data.Company
import com.example.data.PlanTier
import com.example.data.Product
import com.example.data.StockModel
import com.example.data.TxStatus
import com.example.data.TxType
import com.example.data.safeEnum
import com.example.localization.stringsForLanguage
import com.example.ui.theme.StockoraSapphire
import com.example.ui.theme.parseHexColorOrDefault
import com.example.util.FormatUtils
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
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
    fun safeEnumAndHexColorFallbacksNeverCrash() {
        assertEquals(StockModel.QUANTITY, safeEnum("UNKNOWN_FUTURE_MODEL", StockModel.QUANTITY))
        assertEquals(PlanTier.ENTERPRISE, safeEnum("enterprise", PlanTier.FREE))
        assertEquals(StockoraSapphire, parseHexColorOrDefault("not-a-color", StockoraSapphire))
    }
}
