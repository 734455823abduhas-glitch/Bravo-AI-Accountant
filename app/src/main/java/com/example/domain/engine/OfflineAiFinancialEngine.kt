package com.example.domain.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import com.example.core.date.DateUtils
import com.example.core.decimal.DecimalMath
import com.example.data.local.BravoAccountingDatabase
import com.example.data.local.enums.AccountClassification
import com.example.data.local.enums.DocumentType
import com.example.data.local.enums.EntryStatus
import com.example.data.local.enums.EntryType
import com.example.domain.future.AiFinancialAdvisorGateway
import com.example.domain.future.AiInsightSummary
import kotlinx.coroutines.flow.first
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.StringReader
import java.math.BigDecimal
import java.math.RoundingMode
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream
import kotlin.math.sqrt

data class SuggestedDraftVoucher(
    val id: String,
    val titleAr: String,
    val rationaleAr: String,
    val description: String,
    val lines: List<JournalLineInput>
)

data class FinancialHealthAnalysis(
    val currentRatio: BigDecimal,
    val workingCapitalBase: BigDecimal,
    val grossMarginPercent: BigDecimal,
    val netMarginPercent: BigDecimal,
    val insights: List<AiInsightSummary>,
    val suggestedDrafts: List<SuggestedDraftVoucher>,
    val futureCloudProviderNote: String
)

data class InspectedFileSummary(
    val fileName: String,
    val fileKind: String,
    val pageOrRowCount: Int,
    val previewHeaders: List<String>,
    val previewRows: List<List<String>>,
    val numericTotalsAr: String,
    val extractedHighlights: List<String>
)

/**
 * Offline-First Financial Intelligence & Anomaly Auditor + Local Excel/PDF Document Reader.
 * Strictly prohibits auto-posting: AI suggestions create explicit DRAFT vouchers only upon authorized user confirmation.
 */
class OfflineAiFinancialEngine(
    private val db: BravoAccountingDatabase,
    private val accountingEngine: AccountingEngine,
    private val reportsEngine: ReportsEngine
) : AiFinancialAdvisorGateway {

    override suspend fun analyzeTrialBalance(report: TrialBalanceReport): Result<List<AiInsightSummary>> = runCatching {
        val list = ArrayList<AiInsightSummary>()
        if (!report.isBalanced) {
            list.add(
                AiInsightSummary(
                    titleAr = "تنبيه حرج: عدم توازن ميزان المراجعة",
                    summaryAr = "إجمالي المدين الختامي (${DecimalMath.formatMoney(report.totalClosingDebit)}) لا يطابق الدائن (${DecimalMath.formatMoney(report.totalClosingCredit)}).",
                    severity = "CRITICAL"
                )
            )
        } else {
            list.add(
                AiInsightSummary(
                    titleAr = "ميزان المراجعة متوازن بالكامل",
                    summaryAr = "مجموع الأرصدة الختامية متطابق عند ${DecimalMath.formatMoney(report.totalClosingDebit)} ${report.baseCurrencyCode}.",
                    severity = "OK"
                )
            )
        }
        list
    }

    suspend fun runFullFinancialAudit(
        companyId: Long,
        fromDate: Long,
        toDate: Long
    ): FinancialHealthAnalysis {
        val accounts = db.accountDao().getAccountsForCompany(companyId)
        val entries = db.journalDao().observeEntriesWithLines(companyId).first()
        val pnl = reportsEngine.generateIncomeStatement(companyId, fromDate, toDate)
        val bs = reportsEngine.generateBalanceSheet(companyId, toDate)
        val invReport = reportsEngine.generateInventoryValuationReport(companyId)
        val custAging = reportsEngine.computeCustomerAging(companyId, toDate)
        val settings = db.inventoryDao().getCompanySetting(companyId)

        val currentAssets = DecimalMath.sum(
            bs.assetRows.filter {
                it.account.classification in setOf(
                    AccountClassification.CURRENT_ASSET,
                    AccountClassification.CASH_ON_HAND,
                    AccountClassification.BANK_ACCOUNT,
                    AccountClassification.ACCOUNTS_RECEIVABLE,
                    AccountClassification.INVENTORY
                )
            }.map { it.balanceBase }
        )
        val currentLiabilities = DecimalMath.sum(
            bs.liabilityRows.filter {
                it.account.classification in setOf(
                    AccountClassification.CURRENT_LIABILITY,
                    AccountClassification.ACCOUNTS_PAYABLE,
                    AccountClassification.SHORT_TERM_LOAN
                )
            }.map { it.balanceBase }
        )
        val currentRatio = if (DecimalMath.isPositive(currentLiabilities)) {
            currentAssets.divide(currentLiabilities, 2, RoundingMode.HALF_UP)
        } else {
            if (DecimalMath.isPositive(currentAssets)) BigDecimal("99.00") else BigDecimal.ZERO.setScale(2)
        }
        val workingCapital = currentAssets.subtract(currentLiabilities)

        val hundred = BigDecimal("100")
        val grossMargin = if (DecimalMath.isPositive(pnl.totalRevenue)) {
            pnl.grossProfit.multiply(hundred).divide(pnl.totalRevenue, 2, RoundingMode.HALF_UP)
        } else DecimalMath.ZERO
        val netMargin = if (DecimalMath.isPositive(pnl.totalRevenue)) {
            pnl.netIncome.multiply(hundred).divide(pnl.totalRevenue, 2, RoundingMode.HALF_UP)
        } else DecimalMath.ZERO

        val insights = ArrayList<AiInsightSummary>()
        val suggestions = ArrayList<SuggestedDraftVoucher>()

        // 1. Profitability & Margins
        if (DecimalMath.isPositive(pnl.totalRevenue)) {
            val status = when {
                DecimalMath.isNegative(pnl.netIncome) -> "CRITICAL"
                netMargin < BigDecimal("10") -> "WARNING"
                else -> "OK"
            }
            insights.add(
                AiInsightSummary(
                    titleAr = "تحليل الربحية والهوامش",
                    summaryAr = "هامش مجمل الربح ${grossMargin.toPlainString()}% وصافي الهامش ${netMargin.toPlainString()}% بصافي نتيجة ${DecimalMath.formatMoney(pnl.netIncome)}.",
                    severity = status
                )
            )
        } else {
            insights.add(
                AiInsightSummary(
                    titleAr = "لا توجد إيرادات مرحلة بعد",
                    summaryAr = "أضف فواتير مبيعات أو قيود إيراد للحصول على تحليل نسبي لهوامش الربحية.",
                    severity = "INFO"
                )
            )
        }

        // 2. Liquidity & Working Capital
        val liqSeverity = when {
            DecimalMath.isNegative(workingCapital) -> "CRITICAL"
            currentRatio < BigDecimal("1.20") && DecimalMath.isPositive(currentLiabilities) -> "WARNING"
            else -> "OK"
        }
        insights.add(
            AiInsightSummary(
                titleAr = "مؤشر السيولة ورأس المال العامل",
                summaryAr = "نسبة التداول ${currentRatio.toPlainString()}x، وصافي رأس المال العامل ${DecimalMath.formatMoney(workingCapital)}.",
                severity = liqSeverity
            )
        )

        // 3. Statistical Anomaly Detection on Posted Journal Amounts (Mean + 2*StdDev)
        val postedEntries = entries.filter { it.entry.status == EntryStatus.POSTED }
        val amounts = postedEntries.map { it.entry.totalDebitBase.toPlainString().toDoubleOrNull() ?: 0.0 }
        if (amounts.size >= 4) {
            val mean = amounts.average()
            val variance = amounts.sumOf { (it - mean) * (it - mean) } / (amounts.size - 1)
            val std = sqrt(variance)
            val threshold = mean + 2.0 * std
            val outliers = postedEntries.filter {
                (it.entry.totalDebitBase.toPlainString().toDoubleOrNull() ?: 0.0) > threshold && std > 0.0
            }
            if (outliers.isNotEmpty()) {
                insights.add(
                    AiInsightSummary(
                        titleAr = "اكتشاف قيود ذات قيم شاذة إحصائياً (${outliers.size})",
                        summaryAr = "رصد المحرك قيوداً تتجاوز الانحراف المعياري المعتاد مثل القيد ${outliers.first().entry.entryNumber} بمبلغ ${DecimalMath.formatMoney(outliers.first().entry.totalDebitBase)}؛ يوصى بمراجعتها.",
                        severity = "WARNING"
                    )
                )
            }
        }

        // Duplicate same-amount same-day voucher detection
        val dupGroup = postedEntries.groupBy { "${DateUtils.formatDate(it.entry.entryDate)}_${it.entry.totalDebitBase}" }
            .filter { it.value.size > 1 }
        if (dupGroup.isNotEmpty()) {
            val firstPair = dupGroup.values.first()
            insights.add(
                AiInsightSummary(
                    titleAr = "تنبيه احتمال تكرار قيود في نفس اليوم",
                    summaryAr = "يوجد قيدان بنفس التاريخ والمبلغ (${firstPair[0].entry.entryNumber} و ${firstPair[1].entry.entryNumber}) بقيمة ${DecimalMath.formatMoney(firstPair[0].entry.totalDebitBase)}.",
                    severity = "WARNING"
                )
            )
        }

        // 4. Debt Aging > 60 Days + Suggest Provision Draft
        val overdueTotal = DecimalMath.sum(custAging.map { it.bucket61To90.add(it.bucketOver90) })
        if (DecimalMath.isPositive(overdueTotal)) {
            insights.add(
                AiInsightSummary(
                    titleAr = "مخاطر تحصيل ذمم متأخرة (+60 يوم)",
                    summaryAr = "إجمالي مديونيات العملاء المتأخرة أكثر من 60 يوماً يبلغ ${DecimalMath.formatMoney(overdueTotal)}.",
                    severity = "WARNING"
                )
            )
            val provisionAmt = DecimalMath.scaleAmount(overdueTotal.multiply(BigDecimal("0.05")), 2)
            val expAcc = accounts.firstOrNull { it.code == "5101" }
            val arAcc = accounts.firstOrNull { it.code == "110301" }
            if (expAcc != null && arAcc != null && DecimalMath.isPositive(provisionAmt)) {
                suggestions.add(
                    SuggestedDraftVoucher(
                        id = "SUG-PROV-${custAging.size}",
                        titleAr = "اقتراح قيد مسودة: مخصص ديون مشكوك فيها (5%)",
                        rationaleAr = "بناءً على تجاوز ذمم متأخرة (+60 يوم) بمبلغ ${DecimalMath.formatMoney(overdueTotal)}؛ يُنشأ كمسودة للمراجعة ولا يُرحل آلياً.",
                        description = "قيد تسوية مقترح (مسودة) لتكوين مخصص 5% للذمم المتأخرة",
                        lines = listOf(
                            JournalLineInput(expAcc.id, null, "SAR", null, provisionAmt, DecimalMath.ZERO, "مصروف مخصص ديون مشكوك فيها"),
                            JournalLineInput(arAcc.id, null, "SAR", null, DecimalMath.ZERO, provisionAmt, "تسوية ذمم عملاء متأخرة")
                        )
                    )
                )
            }
        }

        // 5. Inventory Variance / Reorder Alerts
        val lowStock = invReport.rows.filter {
            DecimalMath.isPositive(it.item.reorderLevel) && it.stock.quantityOnHand <= it.item.reorderLevel
        }
        if (lowStock.isNotEmpty()) {
            insights.add(
                AiInsightSummary(
                    titleAr = "أصناف وصلت لحد إعادة الطلب (${lowStock.size})",
                    summaryAr = "مثل: ${lowStock.first().item.nameAr} في ${lowStock.first().warehouse.nameAr} (الرصيد: ${lowStock.first().stock.quantityOnHand.toPlainString()}).",
                    severity = "WARNING"
                )
            )
        }
        val invDiff = invReport.glInventoryBalanceBase.subtract(invReport.totalSubledgerValueBase).abs()
        if (invDiff > BigDecimal("0.50")) {
            insights.add(
                AiInsightSummary(
                    titleAr = "فرق مطابقة بين الأستاذ العام وبطاقة المخزون",
                    summaryAr = "الفرق ${DecimalMath.formatMoney(invDiff)} بين حسابات المخزون في الأستاذ العام والقيمة المجمعة بالمستودعات.",
                    severity = "WARNING"
                )
            )
            val invAcc = accounts.firstOrNull { it.code == "110401" }
            val varAcc = accounts.firstOrNull { it.code == "5204" }
            if (invAcc != null && varAcc != null) {
                val glHigher = invReport.glInventoryBalanceBase > invReport.totalSubledgerValueBase
                val amt = DecimalMath.scaleAmount(invDiff, 2)
                suggestions.add(
                    SuggestedDraftVoucher(
                        id = "SUG-INV-REC",
                        titleAr = "اقتراح قيد مسودة: تسوية مطابقة المخزون",
                        rationaleAr = "لمطابقة الأستاذ العام مع تقييم المستودعات الفعلي (بقيمة ${DecimalMath.formatMoney(amt)}).",
                        description = "مسودة تسوية مطابقة مخزنية مقترحة من المستشار الذكي",
                        lines = if (glHigher) {
                            listOf(
                                JournalLineInput(varAcc.id, null, "SAR", null, amt, DecimalMath.ZERO, "تسوية فروق مطابقة مخزون"),
                                JournalLineInput(invAcc.id, null, "SAR", null, DecimalMath.ZERO, amt, "تعديل رصيد المخزون الدفتري")
                            )
                        } else {
                            listOf(
                                JournalLineInput(invAcc.id, null, "SAR", null, amt, DecimalMath.ZERO, "تعديل رصيد المخزون الدفتري"),
                                JournalLineInput(varAcc.id, null, "SAR", null, DecimalMath.ZERO, amt, "تسوية فروق مطابقة مخزون")
                            )
                        }
                    )
                )
            }
        }

        // 6. Unreconciled Bank Vouchers
        val bankIssues = reportsEngine.generateTreasuryStatusReport(companyId).sumOf { it.unreconciledCount }
        if (bankIssues > 0) {
            insights.add(
                AiInsightSummary(
                    titleAr = "حركات بنكية/خزينة بانتظار المطابقة ($bankIssues)",
                    summaryAr = "توجد $bankIssues سندات لم تُؤكَّد مطابقتها في شاشة المطابقة البنكية.",
                    severity = "INFO"
                )
            )
        }

        val cloudNote = settings?.aiCloudEndpointHint?.ifBlank { null }
            ?: "التحليل الحالي يعمل 100% محلياً دون إنترنت. لربط نموذج سحابي (Gemini / Firebase AI Logic) مستقبلاً يلزم صلاحية INTERNET وتهيئة مفتاح API في لوحة Secrets."

        return FinancialHealthAnalysis(
            currentRatio = currentRatio,
            workingCapitalBase = workingCapital,
            grossMarginPercent = grossMargin,
            netMarginPercent = netMargin,
            insights = insights,
            suggestedDrafts = suggestions,
            futureCloudProviderNote = cloudNote
        )
    }

    /**
     * AI may ONLY create a DRAFT voucher when explicitly invoked by an authorized user.
     */
    suspend fun createDraftFromSuggestion(
        companyId: Long,
        branchId: Long,
        currencyCode: String,
        suggestion: SuggestedDraftVoucher,
        userId: Long
    ) = accountingEngine.createJournalEntry(
        CreateJournalCommand(
            companyId = companyId,
            branchId = branchId,
            entryDate = System.currentTimeMillis(),
            entryType = EntryType.ADJUSTMENT,
            documentType = DocumentType.JOURNAL_VOUCHER,
            currencyCode = currencyCode,
            description = suggestion.description,
            lines = suggestion.lines,
            userId = userId,
            postImmediately = false // NEVER auto-post!
        )
    )
}

object FinancialFileInspector {

    fun inspectUri(context: Context, uri: Uri, displayName: String): InspectedFileSummary {
        val lower = displayName.lowercase()
        return when {
            lower.endsWith(".pdf") -> inspectPdfUri(context, uri, displayName)
            else -> {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw AccountingException.ValidationError("تعذر قراءة الملف المختار")
                inspectTabularBytes(bytes, displayName)
            }
        }
    }

    fun inspectTabularBytes(bytes: ByteArray, fileName: String): InspectedFileSummary {
        val isZip = bytes.size >= 2 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()
        val rows = if (isZip) parseXlsxAllRows(bytes) else parseCsvRows(String(bytes, StandardCharsets.UTF_8))
        val headers = rows.firstOrNull().orEmpty()
        val dataRows = rows.drop(1)

        var numericCount = 0
        var numericSum = BigDecimal.ZERO
        for (row in dataRows) {
            for (cell in row) {
                val num = cell.trim().replace(",", "").toBigDecimalOrNull()
                if (num != null) {
                    numericCount++
                    numericSum = numericSum.add(num)
                }
            }
        }
        val highlights = ArrayList<String>()
        highlights.add("تمت قراءة ${dataRows.size} صف بيانات و ${headers.size} عمود محلياً دون إنترنت.")
        if (numericCount > 0) {
            highlights.add("تم رصد $numericCount خلية رقمية بإجمالي حسابي ${DecimalMath.formatMoney(numericSum)}.")
        }
        return InspectedFileSummary(
            fileName = fileName,
            fileKind = if (isZip) "ملف إكسل (XLSX)" else "ملف جدول (CSV)",
            pageOrRowCount = dataRows.size,
            previewHeaders = headers,
            previewRows = dataRows.take(25),
            numericTotalsAr = "${DecimalMath.formatMoney(numericSum)} ($numericCount أرقام)",
            extractedHighlights = highlights
        )
    }

    private fun inspectPdfUri(context: Context, uri: Uri, fileName: String): InspectedFileSummary {
        var pageCount = 0
        context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                pageCount = renderer.pageCount
            }
        }
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
        val extracted = extractReadablePdfStrings(rawBytes)
        val highlights = ArrayList<String>()
        highlights.add("تم فحص ملف PDF محلياً: عدد الصفحات $pageCount، الحجم ${(rawBytes.size / 1024).coerceAtLeast(1)} ك.ب.")
        if (extracted.isNotEmpty()) {
            highlights.add("نصوص مستخرجة للمعاينة (${extracted.size} سطر).")
        } else {
            highlights.add("ملف PDF منسق أو مصور (جاهز للمعاينة بالصفحات أو الربط المستقبلي بمزود OCR سحابي).")
        }
        return InspectedFileSummary(
            fileName = fileName,
            fileKind = "مستند PDF",
            pageOrRowCount = pageCount,
            previewHeaders = listOf("مقتطف نصي من المستند"),
            previewRows = extracted.take(20).map { listOf(it) },
            numericTotalsAr = "$pageCount صفحات",
            extractedHighlights = highlights
        )
    }

    private fun extractReadablePdfStrings(bytes: ByteArray): List<String> {
        val text = String(bytes, Charsets.ISO_8859_1)
        val regex = Regex("\\(([^()]{3,80})\\)")
        return regex.findAll(text)
            .map { it.groupValues[1].trim() }
            .filter { s -> s.any { it.isLetterOrDigit() } && !s.startsWith("Identity") && !s.contains("Adobe") }
            .distinct()
            .take(30)
            .toList()
    }

    private fun parseXlsxAllRows(bytes: ByteArray): List<List<String>> {
        val entries = HashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) entries[entry.name] = zis.readBytes()
                entry = zis.nextEntry
            }
        }
        val sharedStrings = entries["xl/sharedStrings.xml"]?.let {
            val out = ArrayList<String>()
            val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
            parser.setInput(StringReader(String(it, StandardCharsets.UTF_8)))
            var inside = false
            val sb = StringBuilder()
            var ev = parser.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                when (ev) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name.substringAfterLast(':')
                        if (tag == "si") { inside = true; sb.setLength(0) }
                        else if (inside && tag == "t") sb.append(parser.nextText())
                    }
                    XmlPullParser.END_TAG -> if (parser.name.substringAfterLast(':') == "si") {
                        out.add(sb.toString()); inside = false
                    }
                }
                ev = parser.next()
            }
            out
        } ?: emptyList()

        val sheetName = entries.keys.filter { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }.minOrNull()
            ?: return emptyList()
        val sheetXml = String(entries[sheetName]!!, StandardCharsets.UTF_8)

        val rows = ArrayList<List<String>>()
        val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
        parser.setInput(StringReader(sheetXml))
        var currentRow: MutableList<String>? = null
        var colIdx = 0
        var cType = ""
        val buf = StringBuilder()
        var inCell = false
        var ev = parser.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> when (parser.name.substringAfterLast(':')) {
                    "row" -> { currentRow = ArrayList(); colIdx = 0 }
                    "c" -> {
                        inCell = true; buf.setLength(0)
                        cType = parser.getAttributeValue(null, "t").orEmpty()
                        val ref = parser.getAttributeValue(null, "r")
                        colIdx = if (!ref.isNullOrBlank()) refToColIndex(ref) else (currentRow?.size ?: 0)
                    }
                    "v", "t" -> if (inCell) buf.append(parser.nextText())
                }
                XmlPullParser.END_TAG -> when (parser.name.substringAfterLast(':')) {
                    "c" -> {
                        val row = currentRow
                        if (row != null) {
                            while (row.size <= colIdx) row.add("")
                            val rawVal = buf.toString()
                            row[colIdx] = if (cType == "s") rawVal.toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty() else rawVal
                        }
                        inCell = false
                    }
                    "row" -> {
                        currentRow?.let { if (it.any { cell -> cell.isNotBlank() }) rows.add(it) }
                        currentRow = null
                    }
                }
            }
            ev = parser.next()
        }
        return rows
    }

    private fun refToColIndex(ref: String): Int {
        var idx = 0
        for (ch in ref) {
            if (ch in 'A'..'Z' || ch in 'a'..'z') idx = idx * 26 + (ch.uppercaseChar() - 'A' + 1) else break
        }
        return (idx - 1).coerceAtLeast(0)
    }

    private fun parseCsvRows(raw: String): List<List<String>> =
        raw.removePrefix("\uFEFF").lines().filter { it.isNotBlank() }.map { line ->
            val out = ArrayList<String>()
            val sb = StringBuilder()
            var inQ = false
            var i = 0
            while (i < line.length) {
                val c = line[i]
                if (c == '"') {
                    if (inQ && i + 1 < line.length && line[i + 1] == '"') { sb.append('"'); i++ }
                    else inQ = !inQ
                } else if (c == ',' && !inQ) {
                    out.add(sb.toString()); sb.setLength(0)
                } else sb.append(c)
                i++
            }
            out.add(sb.toString())
            out
        }

    fun renderFirstPdfPagePreview(context: Context, uri: Uri): Bitmap? = runCatching {
        context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                if (renderer.pageCount <= 0) return null
                renderer.openPage(0).use { page ->
                    val bmp = Bitmap.createBitmap(page.width.coerceAtMost(900), page.height.coerceAtMost(1200), Bitmap.Config.ARGB_8888)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                }
            }
        }
    }.getOrNull()
}
