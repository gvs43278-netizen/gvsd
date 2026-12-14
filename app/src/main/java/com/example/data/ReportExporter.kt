package com.example.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.domain.Account
import com.example.domain.AccountingEngine
import com.example.domain.LedgerTransaction
import com.example.domain.LoanRecord
import com.example.domain.LoanRepayment
import com.example.domain.MoneyUtils
import com.example.domain.Partner
import com.example.domain.PartnerSettlementSnapshot
import com.example.domain.PendingTransaction
import com.example.domain.ReportCategory
import com.example.domain.TxType
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

data class ReportRow(
    val col1: String,
    val col2: String,
    val col3: String,
    val col4: String
)

data class GeneratedReportData(
    val title: String,
    val subtitle: String,
    val headers: List<String>,
    val rows: List<ReportRow>,
    val footerSummary: String
)

data class LedgerStatementRow(
    val dateDmy: String,
    val methodLabel: String,
    val methodCategory: String,
    val txTypeLabel: String,
    val isOutgoing: Boolean,
    val amountFormatted: String,
    val note: String
)

data class LedgerStatementData(
    val title: String,
    val subtitle: String,
    val summaryBoxes: List<Triple<String, String, String>>,
    val rows: List<LedgerStatementRow>,
    val footerSummary: String
)

data class TransactionReceiptData(
    val receiptNumber: String,
    val businessName: String = "Business Manager Pro",
    val headerTag: String = "RECEIPT",
    val partyLabel: String,
    val partyName: String,
    val phone: String = "",
    val transactionTypeLabel: String,
    val dateTimeText: String,
    val referenceId: String,
    val paymentMethodLabel: String,
    val methodCategory: String,
    val amountFormatted: String,
    val extraLines: List<Pair<String, String>> = emptyList(),
    val note: String = "",
    val stampText: String = "PAID",
    val isCancelled: Boolean = false,
    val footerNote: String = "এটি একটি ইলেকট্রনিক রিসিট • Business Manager Pro"
)

object ReportExporter {

    fun buildReportData(
        category: ReportCategory,
        accounts: List<Account>,
        partners: List<Partner>,
        transactions: List<LedgerTransaction>,
        pendingTransactions: List<PendingTransaction>,
        loans: List<LoanRecord>,
        nowMillis: Long = System.currentTimeMillis()
    ): GeneratedReportData {
        val activeTxs = transactions.filter { !it.reversed }
        val accountMap = accounts.associateBy { it.id }

        return when (category) {
            ReportCategory.DAILY,
            ReportCategory.WEEKLY,
            ReportCategory.MONTHLY,
            ReportCategory.YEARLY -> {
                val startMillis = when (category) {
                    ReportCategory.DAILY -> MoneyUtils.startOfTodayMillis(nowMillis)
                    ReportCategory.WEEKLY -> MoneyUtils.startOfWeekMillis(nowMillis)
                    ReportCategory.MONTHLY -> MoneyUtils.startOfMonthMillis(nowMillis)
                    else -> MoneyUtils.startOfYearMillis(nowMillis)
                }
                val filtered = activeTxs.filter { it.businessDateMillis >= startMillis }
                val commIn = filtered.sumOf { it.commissionIncomePaisa }
                val exp = filtered.sumOf { it.commissionExpensePaisa + it.expenseAmountPaisa }
                val net = commIn - exp
                GeneratedReportData(
                    title = "${category.titleBn} - Business Manager Pro",
                    subtitle = "প্রস্তুতের তারিখ: ${MoneyUtils.formatDateTimeBn(nowMillis)} | মোট এন্ট্রি: ${MoneyUtils.toBengaliDigits(filtered.size.toString())}",
                    headers = listOf("তারিখ", "বিবরণ", "গ্রহণ / প্রদান", "কমিশন / খরচ"),
                    rows = filtered.map { tx ->
                        ReportRow(
                            col1 = MoneyUtils.formatDateBn(tx.businessDateMillis),
                            col2 = tx.title,
                            col3 = "${MoneyUtils.formatBdt(tx.receiveAmountPaisa)} / ${MoneyUtils.formatBdt(tx.payAmountPaisa)}",
                            col4 = "আয়: ${MoneyUtils.formatBdt(tx.commissionIncomePaisa)} | খরচ: ${MoneyUtils.formatBdt(tx.expenseAmountPaisa + tx.commissionExpensePaisa)}"
                        )
                    },
                    footerSummary = "মোট কমিশন আয়: ${MoneyUtils.formatBdt(commIn)} | মোট খরচ: ${MoneyUtils.formatBdt(exp)} | নিট লাভ/ক্ষতি: ${MoneyUtils.formatBdt(net)}"
                )
            }

            ReportCategory.ACCOUNT_WISE -> {
                val total = accounts.sumOf { it.balancePaisa }
                GeneratedReportData(
                    title = "অ্যাকাউন্টভিত্তিক রিপোর্ট - Business Manager Pro",
                    subtitle = "মোট ১১টি অ্যাকাউন্ট | তারিখ: ${MoneyUtils.formatDateTimeBn(nowMillis)}",
                    headers = listOf("অ্যাকাউন্ট", "ধরন", "শেষ ৪ ডিজিট", "বর্তমান ব্যালেন্স"),
                    rows = accounts.map { acc ->
                        ReportRow(
                            col1 = acc.name,
                            col2 = acc.category,
                            col3 = acc.lastFourDigits.ifBlank { "-" },
                            col4 = MoneyUtils.formatBdt(acc.balancePaisa)
                        )
                    },
                    footerSummary = "সর্বমোট অ্যাকাউন্ট ব্যালেন্স: ${MoneyUtils.formatBdt(total)}"
                )
            }

            ReportCategory.EMPLOYEE_WISE -> {
                val grouped = activeTxs.groupBy { it.submittedByName.ifBlank { it.submittedByUid } }
                GeneratedReportData(
                    title = "কর্মচারীভিত্তিক রিপোর্ট - Business Manager Pro",
                    subtitle = "তারিখ: ${MoneyUtils.formatDateTimeBn(nowMillis)}",
                    headers = listOf("কর্মচারী", "মোট লেনদেন", "মোট পরিমাণ", "কমিশন আয়"),
                    rows = grouped.map { (name, list) ->
                        val vol = list.sumOf { maxOf(it.receiveAmountPaisa, it.payAmountPaisa) }
                        val comm = list.sumOf { it.commissionIncomePaisa }
                        ReportRow(
                            col1 = name,
                            col2 = MoneyUtils.toBengaliDigits(list.size.toString()),
                            col3 = MoneyUtils.formatBdt(vol),
                            col4 = MoneyUtils.formatBdt(comm)
                        )
                    },
                    footerSummary = "মোট অবদানকারী: ${MoneyUtils.toBengaliDigits(grouped.size.toString())}"
                )
            }

            ReportCategory.COMMISSION -> {
                val commTxs = activeTxs.filter { it.commissionIncomePaisa > 0L || it.commissionExpensePaisa > 0L }
                val totalIn = commTxs.sumOf { it.commissionIncomePaisa }
                val totalOut = commTxs.sumOf { it.commissionExpensePaisa }
                GeneratedReportData(
                    title = "কমিশন রিপোর্ট - Business Manager Pro",
                    subtitle = "তারিখ: ${MoneyUtils.formatDateTimeBn(nowMillis)}",
                    headers = listOf("তারিখ", "ধরন ও বিবরণ", "কমিশন আয়", "পার্টনারকে দেওয়া কমিশন"),
                    rows = commTxs.map { tx ->
                        ReportRow(
                            col1 = MoneyUtils.formatDateBn(tx.businessDateMillis),
                            col2 = tx.title,
                            col3 = MoneyUtils.formatBdt(tx.commissionIncomePaisa),
                            col4 = MoneyUtils.formatBdt(tx.commissionExpensePaisa)
                        )
                    },
                    footerSummary = "মোট কমিশন আয়: ${MoneyUtils.formatBdt(totalIn)} | পার্টনারকে দেওয়া কমিশন: ${MoneyUtils.formatBdt(totalOut)}"
                )
            }

            ReportCategory.PARTNER -> {
                GeneratedReportData(
                    title = "পার্টনার রিপোর্ট - Business Manager Pro",
                    subtitle = "তারিখ: ${MoneyUtils.formatDateTimeBn(nowMillis)}",
                    headers = listOf("পার্টনার", "পাঠানো হয়েছে", "গ্রহণ করা হয়েছে", "নিট পাওনা ও কমিশন"),
                    rows = partners.map { p ->
                        ReportRow(
                            col1 = p.name,
                            col2 = MoneyUtils.formatBdt(p.totalSentPaisa),
                            col3 = MoneyUtils.formatBdt(p.totalReceivedPaisa),
                            col4 = "নিট: ${MoneyUtils.formatBdt(p.netBalancePaisa)} | কমিশন: ${MoneyUtils.formatBdt(p.totalCommissionExpensePaisa)}"
                        )
                    },
                    footerSummary = "মোট পার্টনারকে দেওয়া কমিশন: ${MoneyUtils.formatBdt(partners.sumOf { it.totalCommissionExpensePaisa })}"
                )
            }

            ReportCategory.LOAN -> {
                val activeOrPaidLoans = loans.filter { it.status != "CANCELLED" }
                val payableRem = activeOrPaidLoans.filter { it.direction == "PAYABLE" }.sumOf { it.totalRemainingPaisa }
                val receivableRem = activeOrPaidLoans.filter { it.direction == "RECEIVABLE" }.sumOf { it.totalRemainingPaisa }
                GeneratedReportData(
                    title = "ঋণ ও দেনা-পাওনা রিপোর্ট - Business Manager Pro",
                    subtitle = "তারিখ: ${MoneyUtils.formatDateTimeBn(nowMillis)}",
                    headers = listOf("ব্যক্তি ও ধরন", "আসল ও সুদ", "পরিশোধিত", "বাকি ও অবস্থা"),
                    rows = loans.map { l ->
                        val dirLabel = if (l.direction == "PAYABLE") "ধার নিয়েছি" else "ধার দিয়েছি"
                        val statusLabel = when {
                            l.status == "CANCELLED" -> "বাতিল (Cancelled)"
                            l.isOverdue(nowMillis) -> "মেয়াদোত্তীর্ণ (Overdue)"
                            l.status == "PAID" -> "পরিশোধিত (Settled)"
                            else -> l.status
                        }
                        val remText = if (l.status == "CANCELLED") "৳০" else MoneyUtils.formatBdt(l.totalRemainingPaisa)
                        ReportRow(
                            col1 = "${l.personName} ($dirLabel)",
                            col2 = "আসল ${MoneyUtils.formatBdt(l.principalPaisa)} + সুদ ${MoneyUtils.formatBdt(l.interestPaisa)}",
                            col3 = "আসল ${MoneyUtils.formatBdt(l.paidPrincipalPaisa)} + সুদ ${MoneyUtils.formatBdt(l.paidInterestPaisa)}",
                            col4 = "$remText ($statusLabel)"
                        )
                    },
                    footerSummary = "বাকি দেনা (Payable): ${MoneyUtils.formatBdt(payableRem)} | বাকি পাওনা (Receivable): ${MoneyUtils.formatBdt(receivableRem)}"
                )
            }

            ReportCategory.EXPENSE -> {
                val expTxs = activeTxs.filter { it.expenseAmountPaisa > 0L }
                val total = expTxs.sumOf { it.expenseAmountPaisa }
                GeneratedReportData(
                    title = "খরচ রিপোর্ট - Business Manager Pro",
                    subtitle = "তারিখ: ${MoneyUtils.formatDateTimeBn(nowMillis)}",
                    headers = listOf("তারিখ", "খরচের খাত", "অ্যাকাউন্ট", "পরিমাণ"),
                    rows = expTxs.map { tx ->
                        ReportRow(
                            col1 = MoneyUtils.formatDateBn(tx.businessDateMillis),
                            col2 = tx.title,
                            col3 = accountMap[tx.payAccountId]?.name ?: tx.payAccountId,
                            col4 = MoneyUtils.formatBdt(tx.expenseAmountPaisa)
                        )
                    },
                    footerSummary = "মোট দোকান খরচ: ${MoneyUtils.formatBdt(total)}"
                )
            }

            ReportCategory.PROFIT_LOSS -> {
                val summary = AccountingEngine.computeDashboardSummary(accounts, transactions, nowMillis)
                GeneratedReportData(
                    title = "লাভ-ক্ষতি রিপোর্ট - Business Manager Pro",
                    subtitle = "তারিখ: ${MoneyUtils.formatDateTimeBn(nowMillis)}",
                    headers = listOf("হিসাবের খাত", "ধরন", "মন্তব্য", "পরিমাণ"),
                    rows = listOf(
                        ReportRow("মোট মূলধন (Capital)", "মূলধন", "লাভ-ক্ষতিতে গণনা নয়", MoneyUtils.formatBdt(summary.totalCapitalPaisa)),
                        ReportRow("কমিশন আয়", "আয়", "গ্রাহক, রিচার্জ ও বিল কমিশন", MoneyUtils.formatBdt(summary.totalCommissionIncomePaisa)),
                        ReportRow("পার্টনারকে দেওয়া কমিশন", "কমিশন", "পার্টনার লেনদেন কমিশন", MoneyUtils.formatBdt(summary.totalPartnerCommissionExpensePaisa)),
                        ReportRow("দোকান খরচ", "ব্যয়", "ভাড়া, বিদ্যুৎ, WiFi ও অন্যান্য", MoneyUtils.formatBdt(summary.totalShopExpensePaisa)),
                        ReportRow("নিট লাভ / ক্ষতি", "ফলাফল", "আয় - পার্টনার কমিশন - দোকান খরচ", MoneyUtils.formatBdt(summary.netProfitLossPaisa)),
                        ReportRow("ঋণের সুদ আয়", "আলাদা হিসাব", "ধার দেওয়া ঋণের সুদ", MoneyUtils.formatBdt(summary.interestIncomePaisa)),
                        ReportRow("ঋণের সুদ ব্যয়", "আলাদা হিসাব", "ধার নেওয়া ঋণের সুদ", MoneyUtils.formatBdt(summary.interestExpensePaisa))
                    ),
                    footerSummary = "নিট লাভ/ক্ষতি: ${MoneyUtils.formatBdt(summary.netProfitLossPaisa)}"
                )
            }

            ReportCategory.PENDING -> {
                GeneratedReportData(
                    title = "Pending লেনদেন রিপোর্ট - Business Manager Pro",
                    subtitle = "তারিখ: ${MoneyUtils.formatDateTimeBn(nowMillis)}",
                    headers = listOf("তারিখ", "বিবরণ", "জমাদানকারী", "অবস্থা ও পরিমাণ"),
                    rows = pendingTransactions.map { p ->
                        val amt = maxOf(p.receiveAmountPaisa, p.payAmountPaisa)
                        ReportRow(
                            col1 = MoneyUtils.formatDateBn(p.businessDateMillis),
                            col2 = p.title,
                            col3 = p.submittedByName,
                            col4 = "${p.status} (${MoneyUtils.formatBdt(amt)})"
                        )
                    },
                    footerSummary = "মোট Pending: ${MoneyUtils.toBengaliDigits(pendingTransactions.count { it.status == "PENDING" }.toString())}"
                )
            }
        }
    }

    fun writeCsv(report: GeneratedReportData, outputStream: OutputStream) {
        outputStream.bufferedWriter(Charsets.UTF_8).use { writer ->
            // UTF-8 BOM for Microsoft Excel Bengali compatibility
            writer.write("\uFEFF")
            writer.write("\"${escapeCsv(report.title)}\"\n")
            writer.write("\"${escapeCsv(report.subtitle)}\"\n\n")
            writer.write(report.headers.joinToString(",") { "\"${escapeCsv(it)}\"" } + "\n")
            for (row in report.rows) {
                writer.write(
                    listOf(row.col1, row.col2, row.col3, row.col4)
                        .joinToString(",") { "\"${escapeCsv(it)}\"" } + "\n"
                )
            }
            writer.write("\n\"${escapeCsv(report.footerSummary)}\"\n")
        }
    }

    private fun escapeCsv(s: String): String = s.replace("\"", "\"\"")

    fun createPdfDocument(report: GeneratedReportData): PdfDocument {
        val document = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 36f
        val lineHeight = 20f

        val titlePaint = Paint().apply {
            color = Color.parseColor("#065F46")
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val subtitlePaint = Paint().apply {
            color = Color.DKGRAY
            textSize = 10f
            isAntiAlias = true
        }
        val headerPaint = Paint().apply {
            color = Color.WHITE
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val headerBgPaint = Paint().apply {
            color = Color.parseColor("#065F46")
        }
        val rowPaint = Paint().apply {
            color = Color.BLACK
            textSize = 8.5f
            isAntiAlias = true
        }
        val borderPaint = Paint().apply {
            color = Color.LTGRAY
            strokeWidth = 0.8f
        }

        val colWidths = floatArrayOf(90f, 165f, 130f, 138f)
        val rowsPerPage = 30
        val chunks = if (report.rows.isEmpty()) listOf(emptyList()) else report.rows.chunked(rowsPerPage)

        chunks.forEachIndexed { pageIndex, pageRows ->
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create()
            val page = document.startPage(pageInfo)
            val canvas = page.canvas

            var y = margin + 12f
            canvas.drawText(report.title, margin, y, titlePaint)
            y += 18f
            canvas.drawText(report.subtitle, margin, y, subtitlePaint)
            y += 18f

            // Table Header
            canvas.drawRect(margin, y, pageWidth - margin, y + 24f, headerBgPaint)
            var x = margin + 4f
            report.headers.forEachIndexed { idx, h ->
                canvas.drawText(h.take(24), x, y + 16f, headerPaint)
                x += colWidths.getOrElse(idx) { 120f }
            }
            y += 28f

            for (row in pageRows) {
                var rx = margin + 4f
                listOf(row.col1, row.col2, row.col3, row.col4).forEachIndexed { idx, cell ->
                    canvas.drawText(cell.take(28), rx, y + 12f, rowPaint)
                    rx += colWidths.getOrElse(idx) { 120f }
                }
                y += lineHeight
                canvas.drawLine(margin, y, pageWidth - margin, y, borderPaint)
            }

            if (pageIndex == chunks.lastIndex) {
                y += 20f
                canvas.drawText(report.footerSummary, margin, y, titlePaint.apply { textSize = 11f })
            }

            document.finishPage(page)
        }

        return document
    }

    fun writePdf(report: GeneratedReportData, outputStream: OutputStream) {
        val doc = createPdfDocument(report)
        try {
            doc.writeTo(outputStream)
        } finally {
            doc.close()
        }
    }

    fun printReport(context: Context, report: GeneratedReportData) {
        AppLockGuard.suppressNextLock()
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val jobName = "${report.title} Print"
        printManager.print(
            jobName,
            object : PrintDocumentAdapter() {
                override fun onLayout(
                    oldAttributes: PrintAttributes?,
                    newAttributes: PrintAttributes,
                    cancellationSignal: CancellationSignal?,
                    callback: LayoutResultCallback,
                    extras: Bundle?
                ) {
                    if (cancellationSignal?.isCanceled == true) {
                        callback.onLayoutCancelled()
                        return
                    }
                    val info = PrintDocumentInfo.Builder("business_report.pdf")
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .build()
                    callback.onLayoutFinished(info, true)
                }

                override fun onWrite(
                    pages: Array<out PageRange>?,
                    destination: ParcelFileDescriptor,
                    cancellationSignal: CancellationSignal?,
                    callback: WriteResultCallback
                ) {
                    val doc = createPdfDocument(report)
                    try {
                        FileOutputStream(destination.fileDescriptor).use { out ->
                            doc.writeTo(out)
                        }
                        callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                    } catch (e: Exception) {
                        callback.onWriteFailed(e.message)
                    } finally {
                        doc.close()
                    }
                }
            },
            null
        )
    }

    // --- 5-COLUMN PARTNER & LOAN LEDGER STATEMENTS ---

    fun createLedgerPdfDocument(data: LedgerStatementData): PdfDocument {
        val document = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 32f
        val contentWidth = pageWidth - margin * 2f
        val lineHeight = 20f

        val bannerBgPaint = Paint().apply {
            color = Color.parseColor("#1E293B")
        }
        val bannerTitlePaint = Paint().apply {
            color = Color.WHITE
            textSize = 15f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val bannerSubPaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            textSize = 9.5f
            isAntiAlias = true
        }
        val boxBgPaints = listOf(
            Paint().apply { color = Color.parseColor("#FFF1F2") },
            Paint().apply { color = Color.parseColor("#ECFDF5") },
            Paint().apply { color = Color.parseColor("#EEF2FF") },
            Paint().apply { color = Color.parseColor("#FFFBEB") }
        )
        val boxLabelPaint = Paint().apply {
            color = Color.parseColor("#475569")
            textSize = 8.5f
            isAntiAlias = true
        }
        val boxValuePaint = Paint().apply {
            color = Color.parseColor("#0F172A")
            textSize = 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val tableHeaderBgPaint = Paint().apply {
            color = Color.parseColor("#312E81")
        }
        val tableHeaderPaint = Paint().apply {
            color = Color.WHITE
            textSize = 9f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val rowTextPaint = Paint().apply {
            color = Color.parseColor("#0F172A")
            textSize = 8.5f
            isAntiAlias = true
        }
        val outPaint = Paint().apply {
            color = Color.parseColor("#B91C1C")
            textSize = 8.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val inPaint = Paint().apply {
            color = Color.parseColor("#047857")
            textSize = 8.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val zebraPaint = Paint().apply {
            color = Color.parseColor("#F8FAFC")
        }
        val borderPaint = Paint().apply {
            color = Color.parseColor("#E2E8F0")
            strokeWidth = 0.8f
        }
        val footerPaint = Paint().apply {
            color = Color.parseColor("#1E293B")
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }

        // Columns: তারিখ, মাধ্যম, লেনদেনের ধরন, টাকার পরিমাণ, মন্তব্য
        val colWidths = floatArrayOf(78f, 70f, 108f, 105f, 170f)
        val headers = listOf("তারিখ", "মাধ্যম", "লেনদেনের ধরন", "টাকার পরিমাণ", "মন্তব্য")
        val rowsPerPageFirst = if (data.summaryBoxes.size >= 4) 22 else 26
        val rowsPerPageRest = 31

        val pages = mutableListOf<List<LedgerStatementRow>>()
        if (data.rows.isEmpty()) {
            pages.add(emptyList())
        } else {
            var idx = 0
            while (idx < data.rows.size) {
                val limit = if (pages.isEmpty()) rowsPerPageFirst else rowsPerPageRest
                val end = minOf(idx + limit, data.rows.size)
                pages.add(data.rows.subList(idx, end))
                idx = end
            }
        }

        pages.forEachIndexed { pageIndex, pageRows ->
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create()
            val page = document.startPage(pageInfo)
            val canvas = page.canvas

            var y = margin
            if (pageIndex == 0) {
                // Navy Header Banner
                canvas.drawRoundRect(margin, y, pageWidth - margin, y + 54f, 8f, 8f, bannerBgPaint)
                canvas.drawText(data.title.take(55), margin + 12f, y + 23f, bannerTitlePaint)
                canvas.drawText(data.subtitle.take(75), margin + 12f, y + 41f, bannerSubPaint)
                y += 64f

                // Summary Boxes (supports 3-box row or 4-box 2x2 grid)
                if (data.summaryBoxes.isNotEmpty()) {
                    val gap = 8f
                    if (data.summaryBoxes.size >= 4) {
                        val boxW = (contentWidth - gap) / 2f
                        data.summaryBoxes.take(4).chunked(2).forEachIndexed { rowIdx, pair ->
                            pair.forEachIndexed { colIdx, (lbl, amt, sub) ->
                                val boxIdx = rowIdx * 2 + colIdx
                                val left = margin + colIdx * (boxW + gap)
                                canvas.drawRoundRect(left, y, left + boxW, y + 48f, 6f, 6f, boxBgPaints[boxIdx % boxBgPaints.size])
                                canvas.drawText(lbl.take(26), left + 8f, y + 14f, boxLabelPaint)
                                canvas.drawText(amt.take(20), left + 8f, y + 30f, boxValuePaint)
                                if (sub.isNotBlank()) {
                                    canvas.drawText(sub.take(30), left + 8f, y + 42f, boxLabelPaint)
                                }
                            }
                            y += 54f
                        }
                        y += 4f
                    } else {
                        val count = data.summaryBoxes.size.coerceAtMost(3)
                        val boxW = (contentWidth - gap * (count - 1)) / count
                        for (i in 0 until count) {
                            val (lbl, amt, sub) = data.summaryBoxes[i]
                            val left = margin + i * (boxW + gap)
                            canvas.drawRoundRect(left, y, left + boxW, y + 48f, 6f, 6f, boxBgPaints[i % boxBgPaints.size])
                            canvas.drawText(lbl.take(22), left + 8f, y + 14f, boxLabelPaint)
                            canvas.drawText(amt.take(18), left + 8f, y + 30f, boxValuePaint)
                            if (sub.isNotBlank()) {
                                canvas.drawText(sub.take(24), left + 8f, y + 42f, boxLabelPaint)
                            }
                        }
                        y += 58f
                    }
                }
            } else {
                canvas.drawText("${data.title} (পৃষ্ঠা ${MoneyUtils.toBengaliDigits((pageIndex + 1).toString())})", margin, y + 14f, footerPaint)
                y += 24f
            }

            // 5-Column Table Header
            canvas.drawRect(margin, y, pageWidth - margin, y + 24f, tableHeaderBgPaint)
            var hx = margin + 6f
            headers.forEachIndexed { idx, h ->
                canvas.drawText(h, hx, y + 16f, tableHeaderPaint)
                hx += colWidths[idx]
            }
            y += 24f

            if (pageRows.isEmpty()) {
                canvas.drawText("কোনো লেনদেন পাওয়া যায়নি।", margin + 8f, y + 18f, rowTextPaint)
                y += lineHeight
            } else {
                pageRows.forEachIndexed { rIdx, row ->
                    if (rIdx % 2 == 1) {
                        canvas.drawRect(margin, y, pageWidth - margin, y + lineHeight, zebraPaint)
                    }
                    var rx = margin + 6f
                    canvas.drawText(row.dateDmy.take(12), rx, y + 14f, rowTextPaint)
                    rx += colWidths[0]
                    canvas.drawText(row.methodLabel.take(12), rx, y + 14f, rowTextPaint)
                    rx += colWidths[1]
                    canvas.drawText(row.txTypeLabel.take(18), rx, y + 14f, if (row.isOutgoing) outPaint else inPaint)
                    rx += colWidths[2]
                    canvas.drawText(row.amountFormatted.take(18), rx, y + 14f, if (row.isOutgoing) outPaint else inPaint)
                    rx += colWidths[3]
                    canvas.drawText(row.note.ifBlank { "-" }.take(28), rx, y + 14f, rowTextPaint)

                    y += lineHeight
                    canvas.drawLine(margin, y, pageWidth - margin, y, borderPaint)
                }
            }

            if (pageIndex == pages.lastIndex) {
                y += 18f
                canvas.drawText(data.footerSummary.take(78), margin, y, footerPaint)
            }

            document.finishPage(page)
        }

        return document
    }

    fun writeLedgerPdf(data: LedgerStatementData, outputStream: OutputStream) {
        val doc = createLedgerPdfDocument(data)
        try {
            doc.writeTo(outputStream)
        } finally {
            doc.close()
        }
    }

    fun shareLedgerPdf(
        context: Context,
        data: LedgerStatementData,
        fileBaseName: String = "ledger_statement"
    ): Result<Unit> {
        return try {
            val pdfDir = File(context.cacheDir, "pdfs").apply { mkdirs() }
            val safeName = fileBaseName.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "statement" }
            val outFile = File(pdfDir, "${safeName}_${System.currentTimeMillis()}.pdf")
            FileOutputStream(outFile).use { out ->
                writeLedgerPdf(data, out)
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            AppLockGuard.suppressNextLock()
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, data.title)
                putExtra(Intent.EXTRA_TEXT, "${data.title}\n${data.footerSummary}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "হিসাব বিবরণী শেয়ার করুন"))
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun printLedgerStatement(context: Context, data: LedgerStatementData) {
        AppLockGuard.suppressNextLock()
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        printManager.print(
            "${data.title} Print",
            object : PrintDocumentAdapter() {
                override fun onLayout(
                    oldAttributes: PrintAttributes?,
                    newAttributes: PrintAttributes,
                    cancellationSignal: CancellationSignal?,
                    callback: LayoutResultCallback,
                    extras: Bundle?
                ) {
                    if (cancellationSignal?.isCanceled == true) {
                        callback.onLayoutCancelled()
                        return
                    }
                    val info = PrintDocumentInfo.Builder("ledger_statement.pdf")
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .build()
                    callback.onLayoutFinished(info, true)
                }

                override fun onWrite(
                    pages: Array<out PageRange>?,
                    destination: ParcelFileDescriptor,
                    cancellationSignal: CancellationSignal?,
                    callback: WriteResultCallback
                ) {
                    val doc = createLedgerPdfDocument(data)
                    try {
                        FileOutputStream(destination.fileDescriptor).use { out ->
                            doc.writeTo(out)
                        }
                        callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                    } catch (e: Exception) {
                        callback.onWriteFailed(e.message)
                    } finally {
                        doc.close()
                    }
                }
            },
            null
        )
    }

    // --- UTILITY PAYMENT RECEIPT BUILDERS, PNG IMAGE & PDF EXPORT ---

    fun buildReceiptFromTransaction(
        tx: LedgerTransaction,
        accountMap: Map<String, Account>
    ): TransactionReceiptData {
        val isOpeningBalance = tx.subType == "OPENING_BALANCE"
        val isPartnerCommissionIncome = tx.subType == "PARTNER_MATCHED_COMMISSION"
        val isPartnerSettlementCommission = tx.subType == "PARTNER_SETTLEMENT_COMMISSION"
        val recAcc = accountMap[tx.receiveAccountId]
        val payAcc = accountMap[tx.payAccountId]
        val primaryCategory = when {
            isOpeningBalance -> "OPENING"
            payAcc != null && tx.payAmountPaisa > 0L -> payAcc.category
            recAcc != null && tx.receiveAmountPaisa > 0L -> recAcc.category
            else -> "CASH"
        }

        val paymentMethodLabel = when {
            isOpeningBalance -> "পূর্বের জের (ক্যারি-ফরওয়ার্ড)"
            isPartnerCommissionIncome || isPartnerSettlementCommission -> "পার্টনার নিষ্পত্তি কমিশন"
            tx.type == TxType.INTERNAL_TRANSFER ->
                "${payAcc?.displayName ?: tx.payAccountId} → ${recAcc?.displayName ?: tx.receiveAccountId}"
            tx.receiveAmountPaisa > 0L && tx.payAmountPaisa > 0L ->
                "জমা: ${recAcc?.displayName ?: tx.receiveAccountId} | প্রদান: ${payAcc?.displayName ?: tx.payAccountId}"
            tx.receiveAmountPaisa > 0L ->
                recAcc?.displayName ?: MoneyUtils.methodLabelBn(primaryCategory)
            tx.payAmountPaisa > 0L ->
                payAcc?.displayName ?: MoneyUtils.methodLabelBn(primaryCategory)
            else -> MoneyUtils.methodLabelBn(primaryCategory)
        }

        val partyLabel = when (tx.type) {
            TxType.PARTNER_SEND, TxType.PARTNER_RECEIVE -> "পার্টনার"
            TxType.LOAN_DISBURSE, TxType.LOAN_REPAYMENT ->
                if (tx.subType == "RECEIVABLE") "ঋণগ্রহীতা (পাওনা)" else "ঋণদাতা (দেনা)"
            TxType.SHOP_EXPENSE, TxType.BILL_PAYMENT -> "খাত / প্রাপক"
            TxType.INTERNAL_TRANSFER -> "ট্রান্সফার বিবরণ"
            else -> if (isPartnerCommissionIncome || isPartnerSettlementCommission) "পার্টনার" else "গ্রাহক / পক্ষ"
        }

        val txTypeLabel = when {
            isOpeningBalance && tx.type == TxType.PARTNER_SEND -> "পূর্বের জের (পাওনা)"
            isOpeningBalance && tx.type == TxType.PARTNER_RECEIVE -> "পূর্বের জের (দেনা)"
            isPartnerCommissionIncome -> "পার্টনার নিষ্পত্তি কমিশন আয়"
            isPartnerSettlementCommission -> "পার্টনার নিষ্পত্তি কমিশন"
            tx.type == TxType.PARTNER_SEND -> "পার্টনারকে টাকা প্রদান"
            tx.type == TxType.PARTNER_RECEIVE -> "পার্টনার থেকে গ্রহণ"
            tx.type == TxType.LOAN_DISBURSE ->
                if (tx.subType == "RECEIVABLE") "লোন প্রদান (পাওনা)" else "লোন গ্রহণ (দেনা)"
            tx.type == TxType.LOAN_REPAYMENT ->
                if (tx.subType == "RECEIVABLE") "লোন ফেরত আদায়" else "লোন কিস্তি পরিশোধ"
            else -> AccountingEngine.txTypeLabelBn(tx.type)
        }

        val mainAmount = maxOf(
            tx.receiveAmountPaisa,
            tx.payAmountPaisa,
            tx.expenseAmountPaisa,
            if (isPartnerCommissionIncome) tx.commissionIncomePaisa else 0L,
            if (isPartnerSettlementCommission) tx.commissionExpensePaisa else 0L
        )
        val extra = buildList {
            if (tx.type == TxType.CUSTOMER_TX && tx.receiveAmountPaisa > 0L && tx.payAmountPaisa > 0L) {
                add("গ্রহণ (+)" to MoneyUtils.formatBdtFixedDecimals(tx.receiveAmountPaisa))
                add("প্রদান (-)" to MoneyUtils.formatBdtFixedDecimals(tx.payAmountPaisa))
            }
            if (tx.operatorName.isNotBlank()) {
                add("অপারেটর" to tx.operatorName)
            }
            if (tx.commissionIncomePaisa > 0L) {
                add("সার্ভিস চার্জ / কমিশন" to MoneyUtils.formatBdtFixedDecimals(tx.commissionIncomePaisa))
                if (tx.commissionAccountId.isNotBlank()) {
                    add("কমিশন জমা অ্যাকাউন্ট" to (accountMap[tx.commissionAccountId]?.displayName ?: tx.commissionAccountId))
                }
            }
            if (tx.commissionExpensePaisa > 0L) {
                add("পার্টনার কমিশন" to MoneyUtils.formatBdtFixedDecimals(tx.commissionExpensePaisa))
            }
            if (tx.interestIncomePaisa > 0L) {
                add("সুদ আয়" to MoneyUtils.formatBdtFixedDecimals(tx.interestIncomePaisa))
            }
            if (tx.interestExpensePaisa > 0L) {
                add("সুদ ব্যয়" to MoneyUtils.formatBdtFixedDecimals(tx.interestExpensePaisa))
            }
            if (tx.submittedByName.isNotBlank()) {
                add("প্রস্তুতকারী" to tx.submittedByName)
            }
            if (tx.reversed && tx.reversalReason.isNotBlank()) {
                add("রিভার্সাল কারণ" to tx.reversalReason)
            }
        }

        val stamp = when {
            tx.reversed -> "REVERSED"
            tx.type in setOf(
                TxType.PARTNER_SEND,
                TxType.LOAN_REPAYMENT,
                TxType.BILL_PAYMENT,
                TxType.SHOP_EXPENSE,
                TxType.MOBILE_RECHARGE,
                TxType.CUSTOMER_TX
            ) -> "PAID"
            else -> "RECORDED"
        }

        val refId = tx.externalTxId.ifBlank { tx.id.take(12).uppercase() }.ifBlank { "BMP-TX" }
        val receiptNo = "BMP-${tx.id.takeLast(6).uppercase().ifBlank { "0001" }}"

        return TransactionReceiptData(
            receiptNumber = receiptNo,
            partyLabel = partyLabel,
            partyName = tx.partyName.ifBlank { tx.title },
            phone = tx.phone,
            transactionTypeLabel = txTypeLabel,
            dateTimeText = MoneyUtils.formatDateTimeBn(tx.businessDateMillis),
            referenceId = refId,
            paymentMethodLabel = paymentMethodLabel,
            methodCategory = primaryCategory,
            amountFormatted = MoneyUtils.formatBdtFixedDecimals(mainAmount),
            extraLines = extra,
            note = tx.note,
            stampText = stamp,
            isCancelled = tx.reversed
        )
    }

    fun buildReceiptFromLoan(
        loan: LoanRecord,
        accountMap: Map<String, Account>
    ): TransactionReceiptData {
        val acc = accountMap[loan.accountId]
        val isReceivable = loan.direction == "RECEIVABLE"
        val isCancelled = loan.status == "CANCELLED"
        val totalAmount = loan.principalPaisa + loan.interestPaisa
        val totalPaid = loan.paidPrincipalPaisa + loan.paidInterestPaisa

        val extra = buildList {
            add("আসল (Principal)" to MoneyUtils.formatBdtFixedDecimals(loan.principalPaisa))
            if (loan.interestPaisa > 0L) {
                add("সুদ (Interest)" to MoneyUtils.formatBdtFixedDecimals(loan.interestPaisa))
            }
            add("পরিশোধিত" to MoneyUtils.formatBdtFixedDecimals(totalPaid))
            add("বাকি ব্যালেন্স" to MoneyUtils.formatBdtFixedDecimals(loan.totalRemainingPaisa))
            if (loan.dueDateMillis > 0L) {
                add("পরিশোধের শেষ তারিখ" to MoneyUtils.formatDateBn(loan.dueDateMillis))
            }
        }

        val stamp = when (loan.status) {
            "PAID" -> "PAID"
            "CANCELLED" -> "CANCELLED"
            else -> "RECORDED"
        }

        return TransactionReceiptData(
            receiptNumber = "LN-${loan.id.takeLast(6).uppercase().ifBlank { "0001" }}",
            partyLabel = if (isReceivable) "ঋণগ্রহীতা (পাওনা)" else "ঋণদাতা (দেনা)",
            partyName = loan.personName,
            phone = loan.phone,
            transactionTypeLabel = if (isReceivable) "লোন প্রদান (পাওনা)" else "লোন গ্রহণ (দেনা)",
            dateTimeText = MoneyUtils.formatDateTimeBn(loan.startDateMillis),
            referenceId = "LN-${loan.id.take(10).uppercase()}",
            paymentMethodLabel = acc?.displayName ?: loan.accountId,
            methodCategory = acc?.category ?: "CASH",
            amountFormatted = MoneyUtils.formatBdtFixedDecimals(totalAmount),
            extraLines = extra,
            note = loan.note,
            stampText = stamp,
            isCancelled = isCancelled
        )
    }

    fun buildReceiptFromRepayment(
        loan: LoanRecord,
        repayment: LoanRepayment,
        accountMap: Map<String, Account>
    ): TransactionReceiptData {
        val acc = accountMap[repayment.accountId]
        val isReceivable = loan.direction == "RECEIVABLE"
        val totalRepaid = repayment.principalPaidPaisa + repayment.interestPaidPaisa
        val extra = buildList {
            add("আসল অংশ" to MoneyUtils.formatBdtFixedDecimals(repayment.principalPaidPaisa))
            if (repayment.interestPaidPaisa > 0L) {
                add("সুদ অংশ" to MoneyUtils.formatBdtFixedDecimals(repayment.interestPaidPaisa))
            }
            add("বর্তমান বাকি ব্যালেন্স" to MoneyUtils.formatBdtFixedDecimals(loan.totalRemainingPaisa))
        }
        val ref = repayment.txId.ifBlank { repayment.id }.take(12).uppercase().ifBlank { "REP" }
        return TransactionReceiptData(
            receiptNumber = "REP-${repayment.id.takeLast(6).uppercase().ifBlank { "0001" }}",
            partyLabel = if (isReceivable) "ঋণগ্রহীতা (পাওনা)" else "ঋণদাতা (দেনা)",
            partyName = loan.personName,
            phone = loan.phone,
            transactionTypeLabel = if (isReceivable) "লোন ফেরত কিস্তি (আদায়)" else "লোন কিস্তি পরিশোধ",
            dateTimeText = MoneyUtils.formatDateTimeBn(repayment.repaymentDateMillis),
            referenceId = ref,
            paymentMethodLabel = acc?.displayName ?: repayment.accountId,
            methodCategory = acc?.category ?: "CASH",
            amountFormatted = MoneyUtils.formatBdtFixedDecimals(totalRepaid),
            extraLines = extra,
            note = repayment.note,
            stampText = "PAID",
            isCancelled = false
        )
    }

    private fun renderReceiptToCanvas(
        canvas: Canvas?,
        receipt: TransactionReceiptData
    ): Float {
        val logicalWidth = 540f
        val outerMargin = 28f
        val innerPad = 24f
        val cardLeft = outerMargin
        val cardRight = logicalWidth - outerMargin
        val contentLeft = cardLeft + innerPad
        val contentRight = cardRight - innerPad
        val contentWidth = contentRight - contentLeft

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F1F5F9") }
        val paperPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val paperBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 1.4f
        }
        val brandCirclePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A") }
        val brandMonoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val brandTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val brandSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 8.5f
        }
        val methodPillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#EEF2FF")
        }
        val methodPillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#3730A3")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val receiptTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 18f
            letterSpacing = 0.16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val dashedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 1.3f
            pathEffect = DashPathEffect(floatArrayOf(7f, 5f), 0f)
        }
        val typeLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val amountPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (receipt.isCancelled) Color.parseColor("#B91C1C") else Color.parseColor("#065F46")
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val rowLabelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 10.5f
        }
        val rowValuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 9.2f
        }

        val rows = buildList {
            add(receipt.partyLabel to receipt.partyName)
            if (receipt.phone.isNotBlank()) add("মোবাইল নম্বর" to receipt.phone)
            add("লেনদেনের ধরন" to receipt.transactionTypeLabel)
            add("তারিখ ও সময়" to receipt.dateTimeText)
            add("রেফারেন্স / TrxID" to receipt.referenceId)
            add("মাধ্যম / অ্যাকাউন্ট" to receipt.paymentMethodLabel)
            addAll(receipt.extraLines)
            if (receipt.note.isNotBlank()) add("মন্তব্য" to receipt.note)
        }

        val labelColWidth = (contentWidth * 0.40f).toInt()
        val valueColWidth = (contentWidth * 0.56f).toInt()
        val measuredRows = rows.map { (k, v) ->
            val labelLayout = StaticLayout.Builder
                .obtain(k, 0, k.length, rowLabelPaint, labelColWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .build()
            val valueLayout = StaticLayout.Builder
                .obtain(v, 0, v.length, rowValuePaint, valueColWidth)
                .setAlignment(Layout.Alignment.ALIGN_OPPOSITE)
                .build()
            val rowH = maxOf(labelLayout.height, valueLayout.height).toFloat()
            Triple(labelLayout, valueLayout, rowH)
        }

        val cardTop = outerMargin
        var y = cardTop + innerPad

        // Top Branding Row height
        val headerRowHeight = 36f
        val receiptBadgeHeight = 32f
        val amountBlockHeight = 56f
        val rowsBlockHeight = measuredRows.sumOf { (it.third + 10f).toDouble() }.toFloat()
        val footerBlockHeight = 82f
        val cardBottom = y + headerRowHeight + 14f + receiptBadgeHeight + 16f + amountBlockHeight + 18f + rowsBlockHeight + 14f + footerBlockHeight + innerPad
        val totalHeight = cardBottom + outerMargin

        if (canvas == null) return totalHeight

        // Background & Paper Card
        canvas.drawRect(0f, 0f, logicalWidth, totalHeight, bgPaint)
        canvas.drawRoundRect(cardLeft, cardTop, cardRight, cardBottom, 18f, 18f, paperPaint)
        canvas.drawRoundRect(cardLeft, cardTop, cardRight, cardBottom, 18f, 18f, paperBorderPaint)

        // Header Sides: Business Brand (left) & Method Pill (right)
        canvas.drawCircle(contentLeft + 15f, y + 15f, 15f, brandCirclePaint)
        canvas.drawText("BMP", contentLeft + 15f, y + 19f, brandMonoPaint)
        canvas.drawText(receipt.businessName, contentLeft + 38f, y + 13f, brandTitlePaint)
        canvas.drawText("রিসিট নং: ${receipt.receiptNumber}", contentLeft + 38f, y + 26f, brandSubPaint)

        val methodTag = MoneyUtils.methodLabelBn(receipt.methodCategory).take(12)
        val pillWidth = maxOf(68f, methodPillTextPaint.measureText(methodTag) + 22f)
        canvas.drawRoundRect(contentRight - pillWidth, y + 3f, contentRight, y + 27f, 12f, 12f, methodPillPaint)
        canvas.drawText(methodTag, contentRight - pillWidth / 2f, y + 18.5f, methodPillTextPaint)

        y += headerRowHeight + 10f

        // Centered RECEIPT header
        canvas.drawText(receipt.headerTag, logicalWidth / 2f, y + 16f, receiptTitlePaint)
        y += receiptBadgeHeight

        // Dashed divider 1
        canvas.drawPath(Path().apply { moveTo(contentLeft, y); lineTo(contentRight, y) }, dashedPaint)
        y += 22f

        // Transaction Type + Amount Highlight
        canvas.drawText(receipt.transactionTypeLabel, logicalWidth / 2f, y + 2f, typeLabelPaint)
        y += 30f
        canvas.drawText(receipt.amountFormatted, logicalWidth / 2f, y + 2f, amountPaint)
        y += 24f

        // Dashed divider 2
        canvas.drawPath(Path().apply { moveTo(contentLeft, y); lineTo(contentRight, y) }, dashedPaint)
        y += 16f

        // Two-Column Aligned Rows
        for ((labelLayout, valueLayout, rowH) in measuredRows) {
            canvas.save()
            canvas.translate(contentLeft, y)
            labelLayout.draw(canvas)
            canvas.restore()

            canvas.save()
            canvas.translate(contentRight - valueColWidth, y)
            valueLayout.draw(canvas)
            canvas.restore()

            y += rowH + 10f
        }

        y += 4f
        // Dashed divider 3
        canvas.drawPath(Path().apply { moveTo(contentLeft, y); lineTo(contentRight, y) }, dashedPaint)
        y += 18f

        // Footer Note (left) + Circular Stamp Badge (right)
        val footerWidth = (contentWidth - 88f).toInt()
        val footerText = "${receipt.footerNote}\nরিসিট নং: ${receipt.receiptNumber}"
        val footerLayout = StaticLayout.Builder
            .obtain(footerText, 0, footerText.length, footerPaint, footerWidth)
            .build()
        canvas.save()
        canvas.translate(contentLeft, y + 14f)
        footerLayout.draw(canvas)
        canvas.restore()

        val stampColor = when {
            receipt.isCancelled -> Color.parseColor("#DC2626")
            receipt.stampText == "PAID" -> Color.parseColor("#059669")
            else -> Color.parseColor("#3730A3")
        }
        val stampCx = contentRight - 36f
        val stampCy = y + 34f
        val stampRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stampColor
            style = Paint.Style.STROKE
            strokeWidth = 2.2f
        }
        val stampInnerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stampColor
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val stampTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stampColor
            textSize = if (receipt.stampText.length > 6) 9.5f else 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.08f
        }
        canvas.save()
        canvas.rotate(-12f, stampCx, stampCy)
        canvas.drawCircle(stampCx, stampCy, 30f, stampRingPaint)
        canvas.drawCircle(stampCx, stampCy, 25.5f, stampInnerRingPaint)
        canvas.drawText(receipt.stampText, stampCx, stampCy + 4f, stampTextPaint)
        canvas.restore()

        return totalHeight
    }

    fun createReceiptBitmap(receipt: TransactionReceiptData): Bitmap {
        val logicalWidth = 540f
        val logicalHeight = renderReceiptToCanvas(null, receipt)
        val targetWidth = 1080
        val scale = targetWidth / logicalWidth
        val targetHeight = (logicalHeight * scale).toInt().coerceAtLeast(400)
        val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)
        renderReceiptToCanvas(canvas, receipt)
        return bitmap
    }

    fun writeReceiptImage(
        receipt: TransactionReceiptData,
        outputStream: OutputStream,
        isJpeg: Boolean = false
    ) {
        val bitmap = createReceiptBitmap(receipt)
        try {
            val format = if (isJpeg) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG
            bitmap.compress(format, 96, outputStream)
            outputStream.flush()
        } finally {
            bitmap.recycle()
        }
    }

    fun createReceiptPdfDocument(receipt: TransactionReceiptData): PdfDocument {
        val document = PdfDocument()
        val logicalHeight = renderReceiptToCanvas(null, receipt).toInt().coerceAtLeast(420)
        val pageWidth = 540
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, logicalHeight, 1).create()
        val page = document.startPage(pageInfo)
        renderReceiptToCanvas(page.canvas, receipt)
        document.finishPage(page)
        return document
    }

    fun writeReceiptPdf(receipt: TransactionReceiptData, outputStream: OutputStream) {
        val doc = createReceiptPdfDocument(receipt)
        try {
            doc.writeTo(outputStream)
        } finally {
            doc.close()
        }
    }

    fun shareReceiptImage(
        context: Context,
        receipt: TransactionReceiptData
    ): Result<Unit> {
        return try {
            val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
            val safeRef = receipt.receiptNumber.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "receipt" }
            val outFile = File(dir, "${safeRef}_${System.currentTimeMillis()}.png")
            FileOutputStream(outFile).use { out ->
                writeReceiptImage(receipt, out, isJpeg = false)
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            AppLockGuard.suppressNextLock()
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Receipt - ${receipt.partyName}")
                putExtra(
                    Intent.EXTRA_TEXT,
                    "${receipt.businessName} • ${receipt.transactionTypeLabel}\n${receipt.partyName}: ${receipt.amountFormatted}\nRef: ${receipt.referenceId}"
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "রিসিট শেয়ার করুন"))
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun shareReceiptPdf(
        context: Context,
        receipt: TransactionReceiptData
    ): Result<Unit> {
        return try {
            val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
            val safeRef = receipt.receiptNumber.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "receipt" }
            val outFile = File(dir, "${safeRef}_${System.currentTimeMillis()}.pdf")
            FileOutputStream(outFile).use { out ->
                writeReceiptPdf(receipt, out)
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            AppLockGuard.suppressNextLock()
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Receipt PDF - ${receipt.partyName}")
                putExtra(
                    Intent.EXTRA_TEXT,
                    "${receipt.businessName} • ${receipt.transactionTypeLabel}\n${receipt.partyName}: ${receipt.amountFormatted}\nRef: ${receipt.referenceId}"
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "রিসিট PDF শেয়ার করুন"))
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun printReceipt(context: Context, receipt: TransactionReceiptData) {
        AppLockGuard.suppressNextLock()
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        printManager.print(
            "Receipt ${receipt.receiptNumber}",
            object : PrintDocumentAdapter() {
                override fun onLayout(
                    oldAttributes: PrintAttributes?,
                    newAttributes: PrintAttributes,
                    cancellationSignal: CancellationSignal?,
                    callback: LayoutResultCallback,
                    extras: Bundle?
                ) {
                    if (cancellationSignal?.isCanceled == true) {
                        callback.onLayoutCancelled()
                        return
                    }
                    val info = PrintDocumentInfo.Builder("receipt_${receipt.receiptNumber}.pdf")
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .build()
                    callback.onLayoutFinished(info, true)
                }

                override fun onWrite(
                    pages: Array<out PageRange>?,
                    destination: ParcelFileDescriptor,
                    cancellationSignal: CancellationSignal?,
                    callback: WriteResultCallback
                ) {
                    val doc = createReceiptPdfDocument(receipt)
                    try {
                        FileOutputStream(destination.fileDescriptor).use { out ->
                            doc.writeTo(out)
                        }
                        callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                    } catch (e: Exception) {
                        callback.onWriteFailed(e.message)
                    } finally {
                        doc.close()
                    }
                }
            },
            null
        )
    }

    // --- PARTNER SETTLEMENT RECEIPT PDF ("হিসাব নিষ্পত্তি রিসিপ্ট") ---

    fun createPartnerSettlementPdfDocument(
        snapshot: PartnerSettlementSnapshot,
        accountMap: Map<String, Account>
    ): PdfDocument {
        val document = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 32f
        val contentWidth = pageWidth - margin * 2f
        val lineHeight = 20f

        val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A") }
        val headerTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 14.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val headerSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            textSize = 9.5f
        }
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F8FAFC") }
        val cardBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 8.5f
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#065F46")
            textSize = 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val tableHeaderBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#312E81") }
        val tableHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 9f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val rowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 8.5f
        }
        val outPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B91C1C")
            textSize = 8.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val inPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#047857")
            textSize = 8.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val zebraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F1F5F9") }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E2E8F0")
            strokeWidth = 0.8f
        }
        val dashedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
            pathEffect = DashPathEffect(floatArrayOf(7f, 5f), 0f)
        }

        val m = snapshot.metrics
        val netDirText = when {
            m.netBalancePaisa > 0L -> "পার্টনারের কাছে পাওনা"
            m.netBalancePaisa < 0L -> "পার্টনারকে দেনা"
            else -> "হিসাব সমান"
        }

        val colWidths = floatArrayOf(74f, 68f, 108f, 102f, 179f)
        val headers = listOf("তারিখ", "মাধ্যম", "লেনদেনের ধরন", "টাকার পরিমাণ", "মন্তব্য")

        val rowsPerPageFirst = 20
        val rowsPerPageRest = 30
        val pages = mutableListOf<List<LedgerTransaction>>()
        if (snapshot.transactions.isEmpty()) {
            pages.add(emptyList())
        } else {
            var idx = 0
            while (idx < snapshot.transactions.size) {
                val limit = if (pages.isEmpty()) rowsPerPageFirst else rowsPerPageRest
                val end = minOf(idx + limit, snapshot.transactions.size)
                pages.add(snapshot.transactions.subList(idx, end))
                idx = end
            }
        }

        pages.forEachIndexed { pageIndex, pageTxs ->
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create()
            val page = document.startPage(pageInfo)
            val canvas = page.canvas

            var y = margin
            if (pageIndex == 0) {
                // Dark Navy Banner
                canvas.drawRoundRect(margin, y, pageWidth - margin, y + 60f, 8f, 8f, headerBgPaint)
                canvas.drawText("হিসাব নিষ্পত্তি রিসিপ্ট • ${snapshot.partnerName}", margin + 12f, y + 24f, headerTitlePaint)
                canvas.drawText(
                    "রিসিপ্ট নং: ${snapshot.receiptId} | তারিখ: ${MoneyUtils.formatDateTimeBn(snapshot.settledAtMillis)} | মোট এন্ট্রি: ${MoneyUtils.toBengaliDigits(snapshot.transactions.size.toString())}",
                    margin + 12f,
                    y + 44f,
                    headerSubPaint
                )
                y += 70f

                // 2x2 Summary Cards
                val gap = 8f
                val boxW = (contentWidth - gap) / 2f
                val givenSub = if (m.openingCarryForwardPaisa > 0L) "পূর্বের জেরসহ আসল প্রদত্ত" else "প্রেরণে কোনো কমিশন নেই"
                val boxItems = listOf(
                    Triple("মোট টাকা দিলাম (আসল)", MoneyUtils.formatBdtFixedDecimals(m.totalGivenPaisa), givenSub),
                    Triple("মোট গ্রহণ করলাম (আসল)", MoneyUtils.formatBdtFixedDecimals(m.totalReceivedPaisa), "পার্টনারের পরিশোধ"),
                    Triple("নিষ্পত্তিকৃত টার্নওভার", MoneyUtils.formatBdtFixedDecimals(m.matchedTurnoverPaisa), "কমিশন (৫৳/১০০০৳): ${MoneyUtils.formatBdtFixedDecimals(m.partnerCommissionPaisa)}"),
                    Triple("ক্যারি-ফরওয়ার্ড বাকি", MoneyUtils.formatBdtFixedDecimals(m.unsettledBalancePaisa), "$netDirText • কমিশন ছাড়া")
                )
                boxItems.chunked(2).forEachIndexed { rIdx, pair ->
                    pair.forEachIndexed { cIdx, (lbl, valStr, sub) ->
                        val left = margin + cIdx * (boxW + gap)
                        canvas.drawRoundRect(left, y, left + boxW, y + 50f, 6f, 6f, cardPaint)
                        canvas.drawRoundRect(left, y, left + boxW, y + 50f, 6f, 6f, cardBorderPaint)
                        canvas.drawText(lbl.take(32), left + 8f, y + 14f, labelPaint)
                        canvas.drawText(valStr.take(22), left + 8f, y + 30f, if (rIdx == 1 && cIdx == 0) highlightPaint else valuePaint)
                        canvas.drawText(sub.take(36), left + 8f, y + 43f, labelPaint)
                    }
                    y += 56f
                }

                canvas.drawText(
                    "নিষ্পত্তিকৃত: ${MoneyUtils.formatBdtFixedDecimals(m.matchedTurnoverPaisa)}  |  একক কমিশন: ${MoneyUtils.formatBdtFixedDecimals(m.partnerCommissionPaisa)}  |  বাকি: ${MoneyUtils.formatBdtFixedDecimals(m.unsettledBalancePaisa)}",
                    margin + 4f,
                    y + 10f,
                    valuePaint.apply { textSize = 9.2f }
                )
                y += 20f
            } else {
                canvas.drawText(
                    "হিসাব নিষ্পত্তি রিসিপ্ট • ${snapshot.partnerName} (পৃষ্ঠা ${MoneyUtils.toBengaliDigits((pageIndex + 1).toString())})",
                    margin,
                    y + 14f,
                    valuePaint.apply { textSize = 10f }
                )
                y += 24f
            }

            // Table Header
            canvas.drawRect(margin, y, pageWidth - margin, y + 22f, tableHeaderBgPaint)
            var hx = margin + 6f
            headers.forEachIndexed { idx, h ->
                canvas.drawText(h, hx, y + 15f, tableHeaderPaint)
                hx += colWidths[idx]
            }
            y += 22f

            if (pageTxs.isEmpty()) {
                canvas.drawText("পূর্ববর্তী হিসাব থেকে শূন্য লেনদেন নিষ্পত্তি হয়েছে।", margin + 8f, y + 16f, rowPaint)
                y += lineHeight
            } else {
                pageTxs.forEachIndexed { idx, tx ->
                    if (idx % 2 == 1) {
                        canvas.drawRect(margin, y, pageWidth - margin, y + lineHeight, zebraPaint)
                    }
                    val isOut = tx.type == TxType.PARTNER_SEND
                    val isOpening = tx.subType == "OPENING_BALANCE"
                    val accId = if (isOut) tx.payAccountId else tx.receiveAccountId
                    val methodLabel = if (isOpening) "পূর্বের জের" else MoneyUtils.methodLabelBn(accountMap[accId]?.category ?: "CASH")
                    val typeLabel = when {
                        isOpening && isOutgoingLabel(isOut) -> "পূর্বের জের (পাওনা)"
                        isOpening -> "পূর্বের জের (দেনা)"
                        isOut -> "টাকা দিলাম"
                        else -> "গ্রহণ করলাম"
                    }
                    val amt = if (isOut) tx.payAmountPaisa else tx.receiveAmountPaisa

                    var rx = margin + 6f
                    canvas.drawText(MoneyUtils.formatDateDmy(tx.businessDateMillis).take(12), rx, y + 14f, rowPaint)
                    rx += colWidths[0]
                    canvas.drawText(methodLabel.take(12), rx, y + 14f, rowPaint)
                    rx += colWidths[1]
                    canvas.drawText(typeLabel.take(18), rx, y + 14f, if (isOut) outPaint else inPaint)
                    rx += colWidths[2]
                    canvas.drawText(MoneyUtils.formatBdtFixedDecimals(amt).take(18), rx, y + 14f, if (isOut) outPaint else inPaint)
                    rx += colWidths[3]
                    canvas.drawText(tx.note.ifBlank { "-" }.take(30), rx, y + 14f, rowPaint)

                    y += lineHeight
                    canvas.drawLine(margin, y, pageWidth - margin, y, borderPaint)
                }
            }

            if (pageIndex == pages.lastIndex) {
                y += 14f
                canvas.drawPath(Path().apply { moveTo(margin, y); lineTo(pageWidth - margin, y) }, dashedPaint)
                y += 20f
                val footerStatus = if (m.unsettledBalancePaisa > 0L) {
                    "নিষ্পত্তি সম্পন্ন • ${MoneyUtils.formatBdtFixedDecimals(m.unsettledBalancePaisa)} বাকি কমিশন ছাড়া ক্যারি-ফরওয়ার্ড হয়েছে"
                } else {
                    "পার্টনার হিসাব ক্লিয়ার ও রিসেট সম্পন্ন (ব্যালেন্স ও কমিশন ৳০ করা হয়েছে)"
                }
                canvas.drawText(
                    footerStatus,
                    margin,
                    y,
                    highlightPaint.apply { textSize = 9.8f }
                )
                canvas.drawText(
                    "এটি একটি ইলেকট্রনিক নিষ্পত্তি রিসিপ্ট • Business Manager Pro",
                    margin,
                    y + 18f,
                    labelPaint
                )

                // Circular SETTLED stamp
                val stampColor = Color.parseColor("#059669")
                val cx = pageWidth - margin - 36f
                val cy = y + 6f
                val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = stampColor
                    style = Paint.Style.STROKE
                    strokeWidth = 2f
                }
                val sText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = stampColor
                    textSize = 10f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                canvas.save()
                canvas.rotate(-12f, cx, cy)
                canvas.drawCircle(cx, cy, 26f, ring)
                canvas.drawText("SETTLED", cx, cy + 3.5f, sText)
                canvas.restore()
            }

            document.finishPage(page)
        }

        return document
    }

    private fun isOutgoingLabel(isOut: Boolean): Boolean = isOut

    fun writePartnerSettlementPdf(
        snapshot: PartnerSettlementSnapshot,
        accountMap: Map<String, Account>,
        outputStream: OutputStream
    ) {
        val doc = createPartnerSettlementPdfDocument(snapshot, accountMap)
        try {
            doc.writeTo(outputStream)
        } finally {
            doc.close()
        }
    }

    fun generatePartnerSettlementPdfFile(
        context: Context,
        snapshot: PartnerSettlementSnapshot,
        accountMap: Map<String, Account>
    ): Result<File> {
        return try {
            val dir = File(context.cacheDir, "pdfs").apply { mkdirs() }
            val safeName = snapshot.partnerId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "partner" }
            val safeReceipt = snapshot.receiptId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            val outFile = File(dir, "settlement_${safeName}_${safeReceipt}.pdf")
            FileOutputStream(outFile).use { out ->
                writePartnerSettlementPdf(snapshot, accountMap, out)
            }
            Result.success(outFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun sharePartnerSettlementPdf(
        context: Context,
        snapshot: PartnerSettlementSnapshot,
        accountMap: Map<String, Account>
    ): Result<Unit> {
        return try {
            val outFile = generatePartnerSettlementPdfFile(context, snapshot, accountMap).getOrThrow()
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            AppLockGuard.suppressNextLock()
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "হিসাব নিষ্পত্তি রিসিপ্ট - ${snapshot.partnerName}")
                putExtra(
                    Intent.EXTRA_TEXT,
                    "${snapshot.partnerName} হিসাব নিষ্পত্তি (${snapshot.receiptId})\n" +
                        "নিষ্পত্তিকৃত টার্নওভার: ${MoneyUtils.formatBdtFixedDecimals(snapshot.metrics.matchedTurnoverPaisa)} | " +
                        "একক কমিশন (৫৳/১০০০৳): ${MoneyUtils.formatBdtFixedDecimals(snapshot.metrics.partnerCommissionPaisa)} | " +
                        "ক্যারি-ফরওয়ার্ড বাকি: ${MoneyUtils.formatBdtFixedDecimals(snapshot.metrics.unsettledBalancePaisa)}"
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "নিষ্পত্তি রিসিপ্ট PDF শেয়ার করুন"))
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun printPartnerSettlement(
        context: Context,
        snapshot: PartnerSettlementSnapshot,
        accountMap: Map<String, Account>
    ) {
        AppLockGuard.suppressNextLock()
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        printManager.print(
            "Settlement ${snapshot.receiptId}",
            object : PrintDocumentAdapter() {
                override fun onLayout(
                    oldAttributes: PrintAttributes?,
                    newAttributes: PrintAttributes,
                    cancellationSignal: CancellationSignal?,
                    callback: LayoutResultCallback,
                    extras: Bundle?
                ) {
                    if (cancellationSignal?.isCanceled == true) {
                        callback.onLayoutCancelled()
                        return
                    }
                    val info = PrintDocumentInfo.Builder("settlement_${snapshot.receiptId}.pdf")
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .build()
                    callback.onLayoutFinished(info, true)
                }

                override fun onWrite(
                    pages: Array<out PageRange>?,
                    destination: ParcelFileDescriptor,
                    cancellationSignal: CancellationSignal?,
                    callback: WriteResultCallback
                ) {
                    val doc = createPartnerSettlementPdfDocument(snapshot, accountMap)
                    try {
                        FileOutputStream(destination.fileDescriptor).use { out ->
                            doc.writeTo(out)
                        }
                        callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                    } catch (e: Exception) {
                        callback.onWriteFailed(e.message)
                    } finally {
                        doc.close()
                    }
                }
            },
            null
        )
    }
}
