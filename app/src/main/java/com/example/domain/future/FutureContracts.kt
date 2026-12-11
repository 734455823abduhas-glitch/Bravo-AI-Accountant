package com.example.domain.future

import com.example.core.date.DateUtils
import com.example.core.decimal.DecimalMath
import com.example.data.local.entity.CompanyEntity
import com.example.domain.engine.ReportExportManager
import com.example.domain.engine.ReportTableData
import com.example.domain.engine.TrialBalanceReport

/**
 * Future-ready contracts for PDF/Excel reporting, cloud offline-first synchronization,
 * and AI financial advisory modules (Phase 2+).
 */
interface ReportExportGateway {
    fun exportTrialBalanceCsv(report: TrialBalanceReport): String
    suspend fun exportTrialBalancePdfBytes(report: TrialBalanceReport): ByteArray
    suspend fun exportTrialBalanceXlsxBytes(report: TrialBalanceReport): ByteArray
}

class DefaultReportExportGateway : ReportExportGateway {
    override fun exportTrialBalanceCsv(report: TrialBalanceReport): String {
        val sb = StringBuilder()
        // UTF-8 BOM for Arabic Excel compatibility
        sb.append('\uFEFF')
        sb.appendLine("كود الحساب,اسم الحساب,رصيد أول مدين,رصيد أول دائن,حركة مدين,حركة دائن,الرصيد الختامي مدين,الرصيد الختامي دائن")
        for (row in report.rows) {
            val safeName = "\"${row.account.nameAr.replace("\"", "\"\"")}\""
            sb.appendLine(
                listOf(
                    row.account.code,
                    safeName,
                    DecimalMath.scaleAmount(row.openingDebit, 2).toPlainString(),
                    DecimalMath.scaleAmount(row.openingCredit, 2).toPlainString(),
                    DecimalMath.scaleAmount(row.periodDebit, 2).toPlainString(),
                    DecimalMath.scaleAmount(row.periodCredit, 2).toPlainString(),
                    DecimalMath.scaleAmount(row.closingDebit, 2).toPlainString(),
                    DecimalMath.scaleAmount(row.closingCredit, 2).toPlainString()
                ).joinToString(",")
            )
        }
        sb.appendLine(
            listOf(
                "الإجمالي",
                "\"${DateUtils.formatDate(report.fromDate)} -> ${DateUtils.formatDate(report.toDate)}\"",
                DecimalMath.scaleAmount(report.totalOpeningDebit, 2).toPlainString(),
                DecimalMath.scaleAmount(report.totalOpeningCredit, 2).toPlainString(),
                DecimalMath.scaleAmount(report.totalPeriodDebit, 2).toPlainString(),
                DecimalMath.scaleAmount(report.totalPeriodCredit, 2).toPlainString(),
                DecimalMath.scaleAmount(report.totalClosingDebit, 2).toPlainString(),
                DecimalMath.scaleAmount(report.totalClosingCredit, 2).toPlainString()
            ).joinToString(",")
        )
        return sb.toString()
    }

    override suspend fun exportTrialBalancePdfBytes(report: TrialBalanceReport): ByteArray {
        return ReportExportManager.generatePdfBytes(toTableData(report))
    }

    override suspend fun exportTrialBalanceXlsxBytes(report: TrialBalanceReport): ByteArray {
        return ReportExportManager.generateXlsxBytes(toTableData(report))
    }

    private fun toTableData(report: TrialBalanceReport): ReportTableData {
        val dummyCompany = CompanyEntity(
            id = report.companyId,
            code = "CMP",
            nameAr = "Bravo AI Accountant",
            nameEn = "Bravo AI Accountant",
            baseCurrencyCode = report.baseCurrencyCode
        )
        return ReportTableData(
            titleAr = "ميزان المراجعة (Trial Balance)",
            subtitleAr = "العملة الأساسية: ${report.baseCurrencyCode}",
            company = dummyCompany,
            fiscalPeriodLabel = "${DateUtils.formatDate(report.fromDate)} - ${DateUtils.formatDate(report.toDate)}",
            headers = listOf("الكود", "الحساب", "أول مدين", "أول دائن", "حركة مدين", "حركة دائن", "ختام مدين", "ختام دائن"),
            rows = report.rows.map { r ->
                listOf(
                    r.account.code,
                    r.account.nameAr,
                    DecimalMath.scaleAmount(r.openingDebit, 2).toPlainString(),
                    DecimalMath.scaleAmount(r.openingCredit, 2).toPlainString(),
                    DecimalMath.scaleAmount(r.periodDebit, 2).toPlainString(),
                    DecimalMath.scaleAmount(r.periodCredit, 2).toPlainString(),
                    DecimalMath.scaleAmount(r.closingDebit, 2).toPlainString(),
                    DecimalMath.scaleAmount(r.closingCredit, 2).toPlainString()
                )
            },
            footerTotals = listOf(
                "الإجمالي",
                "${report.rows.size} حساب",
                DecimalMath.scaleAmount(report.totalOpeningDebit, 2).toPlainString(),
                DecimalMath.scaleAmount(report.totalOpeningCredit, 2).toPlainString(),
                DecimalMath.scaleAmount(report.totalPeriodDebit, 2).toPlainString(),
                DecimalMath.scaleAmount(report.totalPeriodCredit, 2).toPlainString(),
                DecimalMath.scaleAmount(report.totalClosingDebit, 2).toPlainString(),
                DecimalMath.scaleAmount(report.totalClosingCredit, 2).toPlainString()
            )
        )
    }
}

data class SyncResult(
    val uploadedCount: Int,
    val downloadedCount: Int,
    val syncedAt: Long
)

interface CloudSyncGateway {
    suspend fun pushPendingChanges(companyId: Long): Result<SyncResult>
    suspend fun pullRemoteChanges(companyId: Long): Result<SyncResult>
}

data class AiInsightSummary(
    val titleAr: String,
    val summaryAr: String,
    val severity: String
)

interface AiFinancialAdvisorGateway {
    suspend fun analyzeTrialBalance(report: TrialBalanceReport): Result<List<AiInsightSummary>>
}
