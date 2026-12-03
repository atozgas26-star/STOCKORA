package com.example.util

import com.example.data.BusinessTransaction
import com.example.data.Company
import com.example.data.PaymentMode
import com.example.data.Product
import com.example.data.TransactionLineDraft
import com.example.data.TxStatus
import com.example.data.TxType
import java.math.BigDecimal
import java.math.RoundingMode

data class TransactionTotals(
    val subtotal: Double,
    val discountAmount: Double,
    val taxableBase: Double,
    val taxAmount: Double,
    val deliveryCharge: Double,
    val grandTotal: Double,
    val paidAmount: Double,
    val balanceDue: Double
)

data class CashbookSummary(
    val cashIn: Double,
    val bankIn: Double,
    val cashOut: Double,
    val bankOut: Double,
    val totalInflow: Double,
    val totalOutflow: Double,
    val netCashflow: Double,
    val grossSales: Double,
    val totalPurchases: Double,
    val totalExpenses: Double,
    val totalTaxCollected: Double,
    val netOperatingProfit: Double
)

data class SubscriptionQuotaStatus(
    val isSuspended: Boolean,
    val isExpired: Boolean,
    val productsAtLimit: Boolean,
    val usersAtLimit: Boolean,
    val warehousesAtLimit: Boolean
)

/**
 * Exact BigDecimal financial, inventory policy, and SaaS quota calculations.
 * Prevents binary floating-point drift on invoices, tax, cashbook, and P&L ledgers.
 */
object FinancialCalculator {

    private val HUNDRED = BigDecimal("100")

    fun roundMoney(value: BigDecimal): Double =
        value.setScale(2, RoundingMode.HALF_UP).toDouble()

    fun bd(value: Double): BigDecimal =
        BigDecimal.valueOf(if (value.isFinite()) value else 0.0)

    fun calculateTransactionTotals(
        lines: List<TransactionLineDraft>,
        discountAmount: Double,
        deliveryCharge: Double,
        taxRatePercent: Double,
        taxInclusive: Boolean,
        paymentMode: PaymentMode,
        paidAmountInput: Double
    ): TransactionTotals {
        val subtotalBd = lines.fold(BigDecimal.ZERO) { acc, line ->
            val qty = bd(line.quantity).max(BigDecimal.ZERO)
            val price = bd(line.unitPrice).max(BigDecimal.ZERO)
            acc.add(qty.multiply(price))
        }.setScale(2, RoundingMode.HALF_UP)

        val discountBd = bd(discountAmount).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP)
        val deliveryBd = bd(deliveryCharge).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP)
        val taxableBd = subtotalBd.subtract(discountBd).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP)
        val rateBd = bd(taxRatePercent).max(BigDecimal.ZERO).min(HUNDRED)

        val taxBd = if (rateBd.compareTo(BigDecimal.ZERO) == 0 || taxableBd.compareTo(BigDecimal.ZERO) == 0) {
            BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
        } else if (taxInclusive) {
            val divisor = BigDecimal.ONE.add(rateBd.divide(HUNDRED, 6, RoundingMode.HALF_UP))
            val preTax = taxableBd.divide(divisor, 2, RoundingMode.HALF_UP)
            taxableBd.subtract(preTax).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP)
        } else {
            taxableBd.multiply(rateBd).divide(HUNDRED, 2, RoundingMode.HALF_UP)
        }

        val grandTotalBd = if (taxInclusive) {
            taxableBd.add(deliveryBd)
        } else {
            taxableBd.add(taxBd).add(deliveryBd)
        }.max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP)

        val paidBd = when (paymentMode) {
            PaymentMode.CASH, PaymentMode.BANK -> grandTotalBd
            PaymentMode.CREDIT, PaymentMode.NONE -> BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
            PaymentMode.PARTIAL -> bd(paidAmountInput)
                .max(BigDecimal.ZERO)
                .min(grandTotalBd)
                .setScale(2, RoundingMode.HALF_UP)
        }

        val balanceBd = grandTotalBd.subtract(paidBd).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP)

        return TransactionTotals(
            subtotal = subtotalBd.toDouble(),
            discountAmount = discountBd.toDouble(),
            taxableBase = taxableBd.toDouble(),
            taxAmount = taxBd.toDouble(),
            deliveryCharge = deliveryBd.toDouble(),
            grandTotal = grandTotalBd.toDouble(),
            paidAmount = paidBd.toDouble(),
            balanceDue = balanceBd.toDouble()
        )
    }

    fun calculateCashbookSummary(transactions: List<BusinessTransaction>): CashbookSummary {
        var cashIn = BigDecimal.ZERO
        var bankIn = BigDecimal.ZERO
        var cashOut = BigDecimal.ZERO
        var bankOut = BigDecimal.ZERO
        var grossSales = BigDecimal.ZERO
        var totalPurchases = BigDecimal.ZERO
        var totalExpenses = BigDecimal.ZERO
        var totalTax = BigDecimal.ZERO

        transactions
            .filter { it.status != TxStatus.CANCELLED.name }
            .forEach { tx ->
                val totalBd = bd(tx.totalAmount).max(BigDecimal.ZERO)
                val paidBd = bd(tx.paidAmount).max(BigDecimal.ZERO)
                val taxBd = bd(tx.taxAmount).max(BigDecimal.ZERO)

                when (tx.txType) {
                    TxType.SALE.name, TxType.EXCHANGE.name -> {
                        grossSales = grossSales.add(totalBd)
                        totalTax = totalTax.add(taxBd)
                        if (tx.paymentMode == PaymentMode.BANK.name) {
                            bankIn = bankIn.add(paidBd)
                        } else if (tx.paymentMode == PaymentMode.CASH.name || tx.paymentMode == PaymentMode.PARTIAL.name) {
                            cashIn = cashIn.add(paidBd)
                        }
                    }

                    TxType.PAYMENT_IN.name -> {
                        if (tx.paymentMode == PaymentMode.BANK.name) {
                            bankIn = bankIn.add(totalBd)
                        } else {
                            cashIn = cashIn.add(totalBd)
                        }
                    }

                    TxType.PURCHASE.name -> {
                        totalPurchases = totalPurchases.add(totalBd)
                        if (tx.paymentMode == PaymentMode.BANK.name) {
                            bankOut = bankOut.add(paidBd)
                        } else if (tx.paymentMode == PaymentMode.CASH.name || tx.paymentMode == PaymentMode.PARTIAL.name) {
                            cashOut = cashOut.add(paidBd)
                        }
                    }

                    TxType.PAYMENT_OUT.name -> {
                        if (tx.paymentMode == PaymentMode.BANK.name) {
                            bankOut = bankOut.add(totalBd)
                        } else {
                            cashOut = cashOut.add(totalBd)
                        }
                    }

                    TxType.EXPENSE.name -> {
                        totalExpenses = totalExpenses.add(totalBd)
                        if (tx.paymentMode == PaymentMode.BANK.name) {
                            bankOut = bankOut.add(totalBd)
                        } else {
                            cashOut = cashOut.add(totalBd)
                        }
                    }
                }
            }

        val totalInflow = cashIn.add(bankIn)
        val totalOutflow = cashOut.add(bankOut)
        val netCashflow = totalInflow.subtract(totalOutflow)
        val netOperatingProfit = grossSales.subtract(totalPurchases).subtract(totalExpenses)

        return CashbookSummary(
            cashIn = roundMoney(cashIn),
            bankIn = roundMoney(bankIn),
            cashOut = roundMoney(cashOut),
            bankOut = roundMoney(bankOut),
            totalInflow = roundMoney(totalInflow),
            totalOutflow = roundMoney(totalOutflow),
            netCashflow = roundMoney(netCashflow),
            grossSales = roundMoney(grossSales),
            totalPurchases = roundMoney(totalPurchases),
            totalExpenses = roundMoney(totalExpenses),
            totalTaxCollected = roundMoney(totalTax),
            netOperatingProfit = roundMoney(netOperatingProfit)
        )
    }

    /**
     * Validates a stock quantity delta against the tenant's negative-stock policy.
     * Throws IllegalStateException when deduction would go below zero and negative stock is disabled.
     */
    fun validateStockMutation(
        productName: String,
        currentStock: Double,
        delta: Double,
        allowNegativeStock: Boolean
    ): Double {
        val next = bd(currentStock).add(bd(delta)).setScale(3, RoundingMode.HALF_UP).toDouble()
        if (!allowNegativeStock && delta < 0.0 && next < 0.0) {
            throw IllegalStateException(
                "Insufficient stock for $productName (available: $currentStock, requested deduction: ${-delta}). Enable 'Allow Negative Stock' in Company Settings to override."
            )
        }
        return next
    }

    fun evaluateSubscriptionQuota(
        company: Company,
        currentProducts: Int,
        currentUsers: Int,
        currentWarehouses: Int
    ): SubscriptionQuotaStatus {
        return SubscriptionQuotaStatus(
            isSuspended = company.subscriptionStatus.equals("SUSPENDED", ignoreCase = true),
            isExpired = company.subscriptionStatus.equals("EXPIRED", ignoreCase = true),
            productsAtLimit = currentProducts >= company.maxProducts.coerceAtLeast(1L),
            usersAtLimit = currentUsers >= company.maxUsers.coerceAtLeast(1L),
            warehousesAtLimit = currentWarehouses >= company.maxWarehouses.coerceAtLeast(1L)
        )
    }

    fun matchProductByCode(products: List<Product>, rawCode: String): Product? {
        val query = rawCode.trim()
        if (query.isEmpty()) return null
        return products.firstOrNull { p ->
            !p.archived && (
                p.sku.equals(query, ignoreCase = true) ||
                    p.qrCode.equals(query, ignoreCase = true) ||
                    p.barcode.equals(query, ignoreCase = true)
                )
        }
    }
}
