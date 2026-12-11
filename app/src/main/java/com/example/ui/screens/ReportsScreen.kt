package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.date.DateUtils
import com.example.core.decimal.DecimalMath
import com.example.data.local.entity.AccountEntity
import com.example.domain.engine.ReportTableBuilder
import com.example.domain.engine.SuggestedDraftVoucher
import com.example.ui.components.MonoAmountText
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.BalancedGreen
import com.example.ui.theme.BalancedGreenContainer
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NavyContainer
import com.example.ui.theme.NavyPrimary
import com.example.ui.viewmodel.BravoUiState
import com.example.ui.viewmodel.ReportKind

@Composable
fun ReportsScreen(
    state: BravoUiState,
    onRefreshAllReports: () -> Unit,
    onExportPdf: (ReportKind) -> Unit,
    onExportXlsx: (ReportKind) -> Unit,
    onPrintReport: (ReportKind) -> Unit,
    onSharePdf: (ReportKind) -> Unit,
    onExportCsv: () -> Unit,
    onOpenAccountStatement: (AccountEntity) -> Unit,
    onDismissStatement: () -> Unit,
    onRunAiAudit: () -> Unit,
    onCreateDraftFromSuggestion: (SuggestedDraftVoucher) -> Unit,
    onPickFileToInspect: () -> Unit
) {
    var showAiMode by remember { mutableStateOf(false) }
    var selectedReport by remember { mutableStateOf(ReportKind.TRIAL_BALANCE) }

    val company = state.activeCompany
    val currency = company?.baseCurrencyCode ?: "SAR"
    val tb = state.trialBalance
    val tableData = remember(selectedReport, company, tb, state.reportsBundle) {
        company?.let { ReportTableBuilder.build(selectedReport, it, tb, state.reportsBundle) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            SegmentedButton(
                selected = !showAiMode,
                onClick = { showAiMode = false },
                shape = SegmentedButtonDefaults.itemShape(0, 2)
            ) { Text("التقارير الـ 15 والتصدير") }
            SegmentedButton(
                selected = showAiMode,
                onClick = { showAiMode = true },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
                modifier = Modifier.testTag("ai_advisor_tab")
            ) { Text("المستشار الذكي والملفات") }
        }

        if (showAiMode) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    AiAdvisorSection(
                        state = state,
                        onRunAiAudit = onRunAiAudit,
                        onCreateDraftFromSuggestion = onCreateDraftFromSuggestion,
                        onPickFileToInspect = onPickFileToInspect
                    )
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(ReportKind.entries) { kind ->
                    FilterChip(
                        selected = selectedReport == kind,
                        onClick = { selectedReport = kind },
                        label = { Text(kind.titleAr) }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    SectionHeader(
                        title = selectedReport.titleAr,
                        subtitle = tableData?.subtitleAr ?: "جاري التحديث...",
                        trailing = {
                            OutlinedButton(onClick = onRefreshAllReports) {
                                Icon(Icons.Default.Refresh, contentDescription = "تحديث")
                            }
                        }
                    )
                }

                // Real RTL PDF / XLSX / Print / Share Toolbar
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            Button(
                                onClick = { onExportPdf(selectedReport) },
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonAccent),
                                modifier = Modifier.testTag("export_pdf_btn")
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("حفظ PDF")
                            }
                        }
                        item {
                            Button(
                                onClick = { onExportXlsx(selectedReport) },
                                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                                modifier = Modifier.testTag("export_xlsx_btn")
                            ) {
                                Icon(Icons.Default.TableChart, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Excel XLSX")
                            }
                        }
                        item {
                            OutlinedButton(onClick = { onPrintReport(selectedReport) }, modifier = Modifier.testTag("print_report_btn")) {
                                Icon(Icons.Default.Print, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("طباعة")
                            }
                        }
                        item {
                            OutlinedButton(onClick = { onSharePdf(selectedReport) }, modifier = Modifier.testTag("share_report_btn")) {
                                Icon(Icons.Default.Share, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("مشاركة")
                            }
                        }
                        if (selectedReport == ReportKind.TRIAL_BALANCE) {
                            item {
                                OutlinedButton(onClick = onExportCsv) { Text("CSV") }
                            }
                        }
                    }
                }

                // Special Interactive View for Trial Balance (Clickable to Account Statement)
                if (selectedReport == ReportKind.TRIAL_BALANCE && tb != null) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = if (tb.isBalanced) BalancedGreenContainer else CrimsonContainer),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(if (tb.isBalanced) "تطابق ميزان المراجعة ✓" else "اختلال في الميزان!", fontWeight = FontWeight.Bold, color = if (tb.isBalanced) BalancedGreen else CrimsonAccent)
                                    StatusPill("${tb.rows.size} حساب", MaterialTheme.colorScheme.surface, NavyPrimary)
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("ختام مدين / دائن:", style = MaterialTheme.typography.bodySmall)
                                    MonoAmountText(tb.totalClosingDebit, tb.baseCurrencyCode, color = NavyPrimary)
                                }
                            }
                        }
                    }
                    items(tb.rows, key = { it.account.id }) { row ->
                        Card(
                            onClick = { onOpenAccountStatement(row.account) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("${row.account.code} - ${row.account.nameAr}", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    StatusPill(row.account.accountType.labelAr, NavyContainer, NavyPrimary)
                                }
                                Spacer(Modifier.height(4.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    MonoAmountText(row.periodDebit, currency, fontSize = 12.sp, color = NavyPrimary)
                                    MonoAmountText(row.periodCredit, currency, fontSize = 12.sp, color = CrimsonAccent)
                                    val closeBal = if (DecimalMath.isPositive(row.closingDebit)) row.closingDebit else row.closingCredit
                                    MonoAmountText(closeBal, currency, fontSize = 12.sp, color = BalancedGreen)
                                }
                            }
                        }
                    }
                } else if (tableData != null) {
                    if (tableData.rows.isEmpty()) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    "لا توجد بيانات مرحلة لهذا التقرير خلال الفترة المحددة.",
                                    modifier = Modifier.padding(18.dp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(tableData.rows.indices.toList()) { idx ->
                            val r = tableData.rows[idx]
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    tableData.headers.forEachIndexed { colIdx, hdr ->
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(hdr, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(r.getOrNull(colIdx).orEmpty(), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                        if (tableData.footerTotals.isNotEmpty()) {
                            item {
                                Card(colors = CardDefaults.cardColors(containerColor = BalancedGreenContainer), modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(tableData.footerTotals.filter { it.isNotBlank() }.joinToString("  •  "), fontWeight = FontWeight.Bold, color = BalancedGreen)
                                    }
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }

    state.statementAccount?.let { acc ->
        val detailed = state.detailedAccountStatement
        AlertDialog(
            onDismissRequest = onDismissStatement,
            title = { Text("كشف حساب تفصيلي: ${acc.code} - ${acc.nameAr}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    detailed?.let { st ->
                        Text(
                            "الرصيد الافتتاحي: ${DecimalMath.formatMoney(st.openingBalanceBase, 2, currency)} • الختامي: ${DecimalMath.formatMoney(st.closingBalanceBase, 2, currency)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = NavyPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    HorizontalDivider()
                    val lines = detailed?.lines.orEmpty()
                    if (lines.isEmpty()) {
                        Text("لا توجد حركات مرحلة على هذا الحساب خلال الفترة")
                    } else {
                        LazyColumn(modifier = Modifier.height(280.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(lines) { l ->
                                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant), modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("${l.entryNumber} • ${DateUtils.formatDate(l.date)}", fontFamily = MonoFontFamily, style = MaterialTheme.typography.labelSmall)
                                            Text("رصيد: ${DecimalMath.formatMoney(l.runningBalanceBase, 2, currency)}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                        }
                                        Text(l.description, style = MaterialTheme.typography.bodySmall)
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("مدين: ${l.debitBase.toPlainString()}", color = NavyPrimary, style = MaterialTheme.typography.labelSmall)
                                            Text("دائن: ${l.creditBase.toPlainString()}", color = CrimsonAccent, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = onDismissStatement) { Text("إغلاق") } }
        )
    }
}
