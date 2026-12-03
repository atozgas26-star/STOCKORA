package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.data.BusinessTransaction
import com.example.data.Company
import com.example.data.Product
import com.example.data.TxStatus
import com.example.data.TxType
import com.google.firebase.Timestamp
import java.io.File
import java.io.FileOutputStream
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class TimeBucketSeries(
    val labels: List<String>,
    val sales: List<Double>,
    val purchases: List<Double>
)

object FormatUtils {
    fun formatCurrency(amount: Double, symbol: String, code: String = ""): String {
        val nf = NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
        val sign = if (amount < 0) "-" else ""
        val formatted = nf.format(abs(amount))
        return if (symbol.isNotBlank()) "$sign$symbol$formatted" else "$sign$code $formatted"
    }

    fun formatQuantity(qty: Double, unit: String = ""): String {
        val text = if (qty % 1.0 == 0.0) qty.toLong().toString() else String.format(Locale.US, "%.2f", qty)
        return if (unit.isNotBlank()) "$text $unit" else text
    }

    fun formatTimestamp(timestamp: Timestamp?, pattern: String = "dd MMM yyyy, HH:mm"): String {
        val date = timestamp?.toDate() ?: Date()
        return try {
            SimpleDateFormat(pattern, Locale.getDefault()).format(date)
        } catch (_: Exception) {
            SimpleDateFormat("dd MMM yyyy", Locale.US).format(date)
        }
    }

    fun computeChronologicalBuckets(
        transactions: List<BusinessTransaction>,
        rangeDays: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): TimeBucketSeries {
        val activeTx = transactions.filter { it.status != TxStatus.CANCELLED.name }
        val bucketCount = 4
        val effectiveDays = when {
            rangeDays == 1 -> 1
            rangeDays in 2..14 -> rangeDays
            rangeDays > 14 -> rangeDays
            else -> 30
        }
        val totalSpanMs = TimeUnit.DAYS.toMillis(effectiveDays.toLong()).coerceAtLeast(TimeUnit.HOURS.toMillis(4))
        val bucketSpanMs = totalSpanMs / bucketCount
        val startMs = nowMillis - totalSpanMs

        val sales = MutableList(bucketCount) { 0.0 }
        val purchases = MutableList(bucketCount) { 0.0 }
        val labels = when (rangeDays) {
            1 -> listOf("00-06", "06-12", "12-18", "18-24")
            7 -> listOf("D1-2", "D3-4", "D5-6", "Today")
            30 -> listOf("Wk 1", "Wk 2", "Wk 3", "Wk 4")
            else -> listOf("P1", "P2", "P3", "Recent")
        }

        activeTx.forEach { tx ->
            val ts = tx.createdAt?.toDate()?.time ?: nowMillis
            val rawIndex = ((ts - startMs).coerceAtLeast(0L) / bucketSpanMs).toInt()
            val idx = rawIndex.coerceIn(0, bucketCount - 1)
            when (tx.txType) {
                TxType.SALE.name, TxType.EXCHANGE.name -> sales[idx] += tx.totalAmount
                TxType.PURCHASE.name -> purchases[idx] += tx.totalAmount
            }
        }
        return TimeBucketSeries(labels = labels, sales = sales, purchases = purchases)
    }

    fun buildTextReceipt(company: Company, tx: BusinessTransaction): String = buildString {
        appendLine("========================================")
        appendLine(company.name.uppercase())
        if (!company.address.isNullOrBlank()) appendLine(company.address)
        if (!company.phone.isNullOrBlank()) appendLine("Tel: ${company.phone}")
        if (!company.registrationNumber.isNullOrBlank()) appendLine("Reg: ${company.registrationNumber}")
        appendLine("----------------------------------------")
        appendLine("Document: ${tx.txNumber} (${tx.txType})")
        appendLine("Status:   ${tx.status}")
        appendLine("Date:     ${formatTimestamp(tx.createdAt)}")
        appendLine("Party:    ${tx.partyName ?: "Walk-in"}")
        if (!tx.warehouseName.isNullOrBlank()) appendLine("Location: ${tx.warehouseName}")
        appendLine("----------------------------------------")
        appendLine("Items:    ${tx.itemsSummary}")
        appendLine("Qty:      ${formatQuantity(tx.totalQuantity)}")
        if (tx.returnedEmptyQty > 0) appendLine("Returned Empties: ${formatQuantity(tx.returnedEmptyQty)}")
        appendLine("----------------------------------------")
        appendLine("Subtotal: ${formatCurrency(tx.subtotal, company.currencySymbol, tx.currencyCode)}")
        if (tx.discountAmount > 0) appendLine("Discount: -${formatCurrency(tx.discountAmount, company.currencySymbol)}")
        if (tx.taxAmount > 0) appendLine("${company.taxName ?: "Tax"}:      ${formatCurrency(tx.taxAmount, company.currencySymbol)}")
        if (tx.deliveryCharge > 0) appendLine("Delivery: ${formatCurrency(tx.deliveryCharge, company.currencySymbol)}")
        appendLine("TOTAL:    ${formatCurrency(tx.totalAmount, company.currencySymbol, tx.currencyCode)}")
        appendLine("Paid:     ${formatCurrency(tx.paidAmount, company.currencySymbol)} (${tx.paymentMode})")
        if (tx.balanceDue > 0) appendLine("Balance:  ${formatCurrency(tx.balanceDue, company.currencySymbol)}")
        if (!tx.notes.isNullOrBlank()) {
            appendLine("----------------------------------------")
            appendLine("Notes: ${tx.notes}")
        }
        appendLine("========================================")
        appendLine("Powered by Stockora Business Platform")
    }

    fun buildCsvReport(
        company: Company,
        products: List<Product>,
        transactions: List<BusinessTransaction>
    ): String = buildString {
        appendLine("STOCKORA BUSINESS REPORT")
        appendLine("Company,${escapeCsv(company.name)}")
        appendLine("Business Type,${company.businessType}")
        appendLine("Currency,${company.currencyCode}")
        appendLine()
        appendLine("=== INVENTORY SNAPSHOT ===")
        appendLine("SKU,Product Name,Category,Stock Model,Current Stock,Empty Stock,Unit,Purchase Price,Selling Price,Valuation")
        products.forEach { p ->
            val valuation = p.currentStock * p.purchasePrice
            appendLine(
                listOf(
                    escapeCsv(p.sku),
                    escapeCsv(p.name),
                    escapeCsv(p.categoryName),
                    p.stockModel,
                    p.currentStock.toString(),
                    p.emptyStock.toString(),
                    escapeCsv(p.unit),
                    String.format(Locale.US, "%.2f", p.purchasePrice),
                    String.format(Locale.US, "%.2f", p.sellingPrice),
                    String.format(Locale.US, "%.2f", valuation)
                ).joinToString(",")
            )
        }
        appendLine()
        appendLine("=== TRANSACTIONS LEDGER ===")
        appendLine("Number,Type,Status,Party,Summary,Qty,Total,Paid,Balance Due,Date")
        transactions.forEach { tx ->
            appendLine(
                listOf(
                    escapeCsv(tx.txNumber),
                    tx.txType,
                    tx.status,
                    escapeCsv(tx.partyName.orEmpty()),
                    escapeCsv(tx.itemsSummary),
                    tx.totalQuantity.toString(),
                    String.format(Locale.US, "%.2f", tx.totalAmount),
                    String.format(Locale.US, "%.2f", tx.paidAmount),
                    String.format(Locale.US, "%.2f", tx.balanceDue),
                    escapeCsv(formatTimestamp(tx.createdAt))
                ).joinToString(",")
            )
        }
    }

    fun shareTextReport(context: Context, title: String, content: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, content)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }

    fun sharePdfFile(context: Context, file: File, subject: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, subject))
    }

    fun generateTransactionInvoicePdf(
        context: Context,
        company: Company,
        tx: BusinessTransaction
    ): Result<File> = try {
        val pdfDocument = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = pdfDocument.startPage(pageInfo)
        val canvas = page.canvas

        val headerPaint = Paint().apply {
            textSize = 20f
            isFakeBoldText = true
            color = android.graphics.Color.parseColor("#0B1F3A")
        }
        val accentPaint = Paint().apply {
            textSize = 13f
            isFakeBoldText = true
            color = android.graphics.Color.parseColor("#1D4ED8")
        }
        val bodyPaint = Paint().apply {
            textSize = 11f
            color = android.graphics.Color.parseColor("#0F172A")
        }
        val mutedPaint = Paint().apply {
            textSize = 10f
            color = android.graphics.Color.parseColor("#475569")
        }
        val linePaint = Paint().apply {
            color = android.graphics.Color.parseColor("#CBD5E1")
            strokeWidth = 1f
        }

        var y = 48f
        canvas.drawText(company.name.uppercase(), 36f, y, headerPaint)
        y += 18f
        canvas.drawText(
            listOfNotNull(company.address, company.phone, company.email).joinToString("  |  ").ifBlank { company.country },
            36f,
            y,
            mutedPaint
        )
        y += 22f
        canvas.drawLine(36f, y, 559f, y, linePaint)
        y += 24f

        canvas.drawText("DOCUMENT: ${tx.txNumber} (${tx.txType})", 36f, y, accentPaint)
        y += 18f
        canvas.drawText("Date: ${formatTimestamp(tx.createdAt)}   |   Status: ${tx.status}", 36f, y, bodyPaint)
        y += 16f
        canvas.drawText("Party: ${tx.partyName ?: "Walk-in"}   |   Location: ${tx.warehouseName ?: "Default"}", 36f, y, bodyPaint)
        y += 26f

        canvas.drawText("LINE SUMMARY", 36f, y, accentPaint)
        y += 18f
        tx.itemsSummary.chunked(78).forEach { chunk ->
            canvas.drawText(chunk, 36f, y, bodyPaint)
            y += 15f
        }
        y += 12f
        canvas.drawLine(36f, y, 559f, y, linePaint)
        y += 22f

        canvas.drawText("Subtotal:  ${formatCurrency(tx.subtotal, company.currencySymbol, tx.currencyCode)}", 36f, y, bodyPaint)
        y += 16f
        if (tx.discountAmount > 0) {
            canvas.drawText("Discount:  -${formatCurrency(tx.discountAmount, company.currencySymbol)}", 36f, y, bodyPaint)
            y += 16f
        }
        if (tx.taxAmount > 0) {
            canvas.drawText("${company.taxName ?: "Tax"}:  ${formatCurrency(tx.taxAmount, company.currencySymbol)}", 36f, y, bodyPaint)
            y += 16f
        }
        if (tx.deliveryCharge > 0) {
            canvas.drawText("Delivery:  ${formatCurrency(tx.deliveryCharge, company.currencySymbol)}", 36f, y, bodyPaint)
            y += 16f
        }
        y += 6f
        canvas.drawText("GRAND TOTAL: ${formatCurrency(tx.totalAmount, company.currencySymbol, tx.currencyCode)}", 36f, y, headerPaint)
        y += 22f
        canvas.drawText(
            "Paid: ${formatCurrency(tx.paidAmount, company.currencySymbol)} (${tx.paymentMode})   |   Balance Due: ${formatCurrency(tx.balanceDue, company.currencySymbol)}",
            36f,
            y,
            bodyPaint
        )
        if (!tx.notes.isNullOrBlank()) {
            y += 24f
            canvas.drawText("Notes: ${tx.notes}", 36f, y, mutedPaint)
        }

        canvas.drawText("Generated by Stockora Smart Inventory & Business Platform", 36f, 804f, mutedPaint)
        pdfDocument.finishPage(page)

        val safeNum = tx.txNumber.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val outFile = File(context.cacheDir, "stockora_invoice_${safeNum}.pdf")
        FileOutputStream(outFile).use { pdfDocument.writeTo(it) }
        pdfDocument.close()
        Result.success(outFile)
    } catch (e: Exception) {
        Result.failure(e)
    }

    fun generateLocalPdfSummary(
        context: Context,
        company: Company,
        products: List<Product>,
        transactions: List<BusinessTransaction>
    ): Result<File> = try {
        val pdfDocument = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = pdfDocument.startPage(pageInfo)
        val canvas = page.canvas

        val titlePaint = Paint().apply {
            textSize = 20f
            isFakeBoldText = true
            color = android.graphics.Color.parseColor("#0B1F3A")
        }
        val subtitlePaint = Paint().apply {
            textSize = 11f
            color = android.graphics.Color.parseColor("#475569")
        }
        val sectionPaint = Paint().apply {
            textSize = 13f
            isFakeBoldText = true
            color = android.graphics.Color.parseColor("#1D4ED8")
        }
        val bodyPaint = Paint().apply {
            textSize = 10f
            color = android.graphics.Color.parseColor("#0F172A")
        }

        var y = 48f
        canvas.drawText("${company.name} — STOCKORA REPORT", 36f, y, titlePaint)
        y += 18f
        canvas.drawText(
            "Country: ${company.country}  |  Currency: ${company.currencyCode}  |  Plan: ${company.planTier}",
            36f,
            y,
            subtitlePaint
        )
        y += 28f

        val activeTx = transactions.filter { it.status != TxStatus.CANCELLED.name }
        val totalValuation = products.sumOf { it.currentStock * it.purchasePrice }
        val totalSales = activeTx.filter { it.txType == TxType.SALE.name || it.txType == TxType.EXCHANGE.name }.sumOf { it.totalAmount }
        val totalPurchases = activeTx.filter { it.txType == TxType.PURCHASE.name }.sumOf { it.totalAmount }
        val totalExpenses = activeTx.filter { it.txType == TxType.EXPENSE.name }.sumOf { it.totalAmount }

        canvas.drawText("EXECUTIVE SUMMARY", 36f, y, sectionPaint)
        y += 18f
        canvas.drawText("Total Products: ${products.size}   |   Stock Valuation: ${formatCurrency(totalValuation, company.currencySymbol)}", 36f, y, bodyPaint)
        y += 16f
        canvas.drawText("Sales: ${formatCurrency(totalSales, company.currencySymbol)}   |   Purchases: ${formatCurrency(totalPurchases, company.currencySymbol)}   |   Expenses: ${formatCurrency(totalExpenses, company.currencySymbol)}", 36f, y, bodyPaint)
        y += 28f

        canvas.drawText("TOP INVENTORY ITEMS", 36f, y, sectionPaint)
        y += 18f
        products.take(15).forEach { product ->
            if (y < 520f) {
                canvas.drawText(
                    "${product.sku}  ${product.name.take(28)}  |  Stock: ${formatQuantity(product.currentStock, product.unit)}  |  Price: ${formatCurrency(product.sellingPrice, company.currencySymbol)}",
                    36f,
                    y,
                    bodyPaint
                )
                y += 15f
            }
        }

        y += 16f
        canvas.drawText("RECENT TRANSACTIONS", 36f, y, sectionPaint)
        y += 18f
        activeTx.take(15).forEach { tx ->
            if (y < 800f) {
                canvas.drawText(
                    "${tx.txNumber} [${tx.txType}] ${tx.partyName ?: "Walk-in"}  |  ${formatCurrency(tx.totalAmount, company.currencySymbol)}  (${tx.status})",
                    36f,
                    y,
                    bodyPaint
                )
                y += 15f
            }
        }

        pdfDocument.finishPage(page)
        val outFile = File(context.cacheDir, "stockora_report_${System.currentTimeMillis()}.pdf")
        FileOutputStream(outFile).use { pdfDocument.writeTo(it) }
        pdfDocument.close()
        Result.success(outFile)
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun escapeCsv(raw: String): String {
        val escaped = raw.replace("\"", "\"\"")
        return "\"$escaped\""
    }
}
