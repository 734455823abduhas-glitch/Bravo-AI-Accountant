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
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PrecisionManufacturing
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import com.example.ui.components.BravoEmptyStateCard
import com.example.ui.components.BravoFullScreenScaffold
import com.example.ui.components.BravoSearchField
import com.example.ui.components.HubModuleCard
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
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.BravoUiState
import com.example.ui.viewmodel.ReportKind

@Composable
fun ReportsHubScreen(
    state: BravoUiState,
    onRefreshAllReports: () -> Unit,
    onOpenReport: (ReportKind) -> Unit,
    onOpenAiAdvisor: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val q = searchQuery.trim()
    val filteredReports = remember(q) {
        if (q.isEmpty()) ReportKind.entries else ReportKind.entries.filter { it.titleAr.contains(q, true) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            SectionHeader(
                title = "التقارير المالية والذكاء التحليلي",
                subtitle = "15 تقريراً مالياً وإدارياً قابلاً للعرض والطباعة والتصدير PDF و Excel",
                trailing = {
                    IconButton(onClick = onRefreshAllReports) {
                        Icon(Icons.Default.Refresh, contentDescription = "تحديث التقارير")
                    }
                }
            )
        }

        item {
            BravoSearchField(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                placeholder = "ابحث عن تقرير (ميزان المراجعة، قائمة الدخل، أعمار الديون...)"
            )
        }

        item {
            HubModuleCard(
                title = "المستشار المالي الذكي وفاحص الملفات",
                subtitle = "تحليل السيولة والربحية وكشف القيود الشاذة وفحص ملفات PDF و Excel محلياً",
                badge = if (state.aiAnalysis != null) "${state.aiAnalysis.insights.size} تنبيه" else "محلي",
                icon = Icons.Default.AutoAwesome,
                accentColor = CrimsonAccent,
                onClick = onOpenAiAdvisor,
                testTag = "ai_advisor_tab"
            )
        }

        item {
            SectionHeader(title = "التقارير المالية والتشغيلية (${filteredReports.size})")
        }

        items(filteredReports, key = { it.name }) { kind ->
            val icon = when (kind) {
                ReportKind.TRIAL_BALANCE, ReportKind.INCOME_STATEMENT, ReportKind.BALANCE_SHEET,
                ReportKind.CASH_FLOW, ReportKind.EQUITY_CHANGES -> Icons.Default.Assessment
                ReportKind.MONTHLY_PNL -> Icons.Default.TrendingUp
                ReportKind.SALES_PURCHASES -> Icons.Default.ReceiptLong
                ReportKind.CUSTOMER_AGING, ReportKind.SUPPLIER_AGING -> Icons.Default.Groups
                ReportKind.INVENTORY_VALUATION -> Icons.Default.Inventory2
                ReportKind.TREASURY_STATUS -> Icons.Default.AccountBalanceWallet
                ReportKind.BRANCH_PNL, ReportKind.COST_CENTER_PNL -> Icons.Default.AccountBalance
                ReportKind.MANUFACTURING -> Icons.Default.PrecisionManufacturing
                ReportKind.FIXED_ASSETS -> Icons.Default.Business
            }
            val accent = when (kind) {
                ReportKind.TRIAL_BALANCE, ReportKind.BALANCE_SHEET -> NavyPrimary
                ReportKind.INCOME_STATEMENT, ReportKind.MONTHLY_PNL, ReportKind.TREASURY_STATUS -> BalancedGreen
                ReportKind.CUSTOMER_AGING, ReportKind.SUPPLIER_AGING -> CrimsonAccent
                else -> WarningAmber
            }
            val badge = when (kind) {
                ReportKind.TRIAL_BALANCE -> "${state.trialBalance?.rows?.size ?: 0} حساب"
                ReportKind.CUSTOMER_AGING -> "${state.reportsBundle.customerAging.size} عميل"
                ReportKind.SUPPLIER_AGING -> "${state.reportsBundle.supplierAging.size} مورد"
                ReportKind.TREASURY_STATUS -> "${state.treasuryAccounts.size} حساب"
                ReportKind.FIXED_ASSETS -> "${state.fixedAssets.size} أصل"
                ReportKind.MANUFACTURING -> "${state.productionOrders.size} أمر"
                else -> "تقرير كامل"
            }
            HubModuleCard(
                title = kind.titleAr,
                subtitle = "عرض التفاصيل كاملة مع التصدير PDF / XLSX والطباعة",
                badge = badge,
                icon = icon,
                accentColor = accent,
                onClick = { onOpenReport(kind) },
                testTag = "open_report_${kind.name.lowercase()}"
            )
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
fun ReportViewerScreen(
    state: BravoUiState,
    kind: ReportKind,
    onBack: () -> Unit,
    onRefreshAllReports: () -> Unit,
    onExportPdf: (ReportKind) -> Unit,
    onExportXlsx: (ReportKind) -> Unit,
    onPrintReport: (ReportKind) -> Unit,
    onSharePdf: (ReportKind) -> Unit,
    onExportCsv: () -> Unit,
    onOpenAccountStatement: (AccountEntity) -> Unit
) {
    val company = state.activeCompany
    val currency = company?.baseCurrencyCode ?: "SAR"
    val tb = state.trialBalance
    val tableData = remember(kind, company, tb, state.reportsBundle) {
        company?.let { ReportTableBuilder.build(kind, it, tb, state.reportsBundle) }
    }

    BravoFullScreenScaffold(
        title = kind.titleAr,
        subtitle = tableData?.subtitleAr ?: "جاري تحديث التقرير...",
        onBack = onBack,
        actions = {
            IconButton(onClick = onRefreshAllReports) {
                Icon(Icons.Default.Refresh, contentDescription = "تحديث")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Button(
                            onClick = { onExportPdf(kind) },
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
                            onClick = { onExportXlsx(kind) },
                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                            modifier = Modifier.testTag("export_xlsx_btn")
                        ) {
                            Icon(Icons.Default.TableChart, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Excel XLSX")
                        }
                    }
                    item {
                        OutlinedButton(onClick = { onPrintReport(kind) }, modifier = Modifier.testTag("print_report_btn")) {
                            Icon(Icons.Default.Print, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("طباعة")
                        }
                    }
                    item {
                        OutlinedButton(onClick = { onSharePdf(kind) }, modifier = Modifier.testTag("share_report_btn")) {
                            Icon(Icons.Default.Share, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("مشاركة")
                        }
                    }
                    if (kind == ReportKind.TRIAL_BALANCE) {
                        item {
                            OutlinedButton(onClick = onExportCsv) { Text("CSV") }
                        }
                    }
                }
            }

            if (kind == ReportKind.TRIAL_BALANCE && tb != null) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = if (tb.isBalanced) BalancedGreenContainer else CrimsonContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                if (tb.rows.isEmpty()) {
                    item {
                        BravoEmptyStateCard(
                            icon = Icons.Default.Assessment,
                            title = "لا توجد حركات مرحلة في ميزان المراجعة",
                            subtitle = "قم بترحيل قيود يومية أو فواتير لتظهر الأرصدة هنا"
                        )
                    }
                } else {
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
                                    StatusPill(row.account.accountType.labelAr, NavyContainer, NavyPrimary, compact = true)
                                }
                                Spacer(Modifier.height(6.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column {
                                        Text("مدين الفترة", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        MonoAmountText(row.periodDebit, currency, fontSize = 12.sp, color = NavyPrimary)
                                    }
                                    Column {
                                        Text("دائن الفترة", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        MonoAmountText(row.periodCredit, currency, fontSize = 12.sp, color = CrimsonAccent)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("الرصيد الختامي", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        val closeBal = if (DecimalMath.isPositive(row.closingDebit)) row.closingDebit else row.closingCredit
                                        MonoAmountText(closeBal, currency, fontSize = 12.sp, color = BalancedGreen)
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (tableData != null) {
                if (tableData.rows.isEmpty()) {
                    item {
                        BravoEmptyStateCard(
                            icon = Icons.Default.Assessment,
                            title = "لا توجد بيانات مرحلة لهذا التقرير",
                            subtitle = "تُحتسب التقارير تلقائياً من العمليات والقيود المرحلة خلال الفترة"
                        )
                    }
                } else {
                    items(tableData.rows.indices.toList()) { idx ->
                        val r = tableData.rows[idx]
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            shape = RoundedCornerShape(12.dp),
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
                                Column(modifier = Modifier.padding(14.dp)) {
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

@Composable
fun AccountStatementScreen(
    state: BravoUiState,
    accountId: Long,
    onBack: () -> Unit
) {
    val account = remember(state.accounts, state.statementAccount, accountId) {
        state.statementAccount?.takeIf { it.id == accountId } ?: state.accounts.firstOrNull { it.id == accountId }
    }
    val detailed = state.detailedAccountStatement?.takeIf { it.account.id == accountId }
    val currency = state.activeCompany?.baseCurrencyCode ?: "SAR"

    BravoFullScreenScaffold(
        title = account?.let { "كشف حساب: ${it.nameAr}" } ?: "كشف حساب تفصيلي",
        subtitle = account?.let { "${it.code} • ${it.accountType.labelAr}" },
        onBack = onBack
    ) { innerPadding ->
        if (account == null) {
            Column(Modifier.fillMaxSize().padding(innerPadding).padding(16.dp)) {
                Text("تعذر العثور على الحساب المطلوب", color = MaterialTheme.colorScheme.error)
            }
            return@BravoFullScreenScaffold
        }

        val lines = detailed?.lines.orEmpty()
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${account.code} - ${account.nameAr}", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        HorizontalDivider()
                        if (detailed != null) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column {
                                    Text("الرصيد الافتتاحي", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    MonoAmountText(detailed.openingBalanceBase, currency, color = NavyPrimary)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("الرصيد الختامي", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    MonoAmountText(detailed.closingBalanceBase, currency, color = BalancedGreen)
                                }
                            }
                        }
                    }
                }
            }

            item { SectionHeader(title = "الحركات المرحلة (${lines.size})") }

            if (lines.isEmpty()) {
                item {
                    BravoEmptyStateCard(
                        icon = Icons.Default.ReceiptLong,
                        title = "لا توجد حركات مرحلة على هذا الحساب",
                        subtitle = "لم تُرحّل قيود على الحساب خلال الفترة الحالية"
                    )
                }
            } else {
                items(lines) { l ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${l.entryNumber} • ${DateUtils.formatDate(l.date)}", fontFamily = MonoFontFamily, style = MaterialTheme.typography.labelSmall)
                                Text("الرصيد: ${DecimalMath.formatMoney(l.runningBalanceBase, 2, currency)}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = BalancedGreen)
                            }
                            Text(l.description, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("مدين: ${l.debitBase.toPlainString()}", color = NavyPrimary, style = MaterialTheme.typography.labelMedium)
                                Text("دائن: ${l.creditBase.toPlainString()}", color = CrimsonAccent, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AiAdvisorScreen(
    state: BravoUiState,
    onBack: () -> Unit,
    onRunAiAudit: () -> Unit,
    onCreateDraftFromSuggestion: (SuggestedDraftVoucher) -> Unit,
    onPickFileToInspect: () -> Unit
) {
    BravoFullScreenScaffold(
        title = "المستشار المالي الذكي",
        subtitle = "التدقيق الذكي وفحص ملفات PDF و Excel محلياً",
        onBack = onBack
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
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
    }
}
