package com.example.domain.future

import com.example.core.date.DateUtils
import com.example.core.decimal.DecimalMath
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
        throw UnsupportedOperationException("سيتم تفعيل محرك تصدير PDF المتقدم في المرحلة التالية")
    }

    override suspend fun exportTrialBalanceXlsxBytes(report: TrialBalanceReport): ByteArray {
        return exportTrialBalanceCsv(report).toByteArray(Charsets.UTF_8)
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
