package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PrecisionManufacturing
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.date.DateUtils
import com.example.data.local.enums.FiscalStatus
import com.example.ui.components.MonoAmountText
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.BalancedGreen
import com.example.ui.theme.BalancedGreenContainer
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.NavySecondary
import com.example.ui.theme.PureWhite
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import com.example.ui.viewmodel.BravoUiState
import java.math.BigDecimal

@Composable
fun DashboardScreen(
    state: BravoUiState,
    onNavigateToNewJournal: () -> Unit,
    onNavigateToChartOfAccounts: () -> Unit,
    onNavigateToJournals: () -> Unit,
    onNavigateToVouchers: () -> Unit,
    onNavigateToInvoices: () -> Unit,
    onNavigateToParties: () -> Unit,
    onNavigateToInventory: () -> Unit,
    onNavigateToTreasury: () -> Unit,
    onNavigateToManufacturing: () -> Unit,
    onNavigateToFixedAssets: () -> Unit,
    onNavigateToReports: () -> Unit,
    onNavigateToUsers: () -> Unit,
    onNavigateToSettings: () -> Unit
) {
    val currency = state.activeCompany?.baseCurrencyCode ?: "SAR"
    val summary = state.dashboardSummary
    val openPeriodsCount = state.fiscalPeriods.count { it.status == FiscalStatus.OPEN }
    val closedPeriodsCount = state.fiscalPeriods.count { it.status == FiscalStatus.CLOSED }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Executive Hero Banner
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = NavyPrimary),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_bravo_banner_1796920562599),
                        contentDescription = "خلفية براڤو المحاسبية",
                        contentScale = ContentScale.Crop,
                        alpha = 0.35f,
                        modifier = Modifier
                            .matchParentSize()
                            .clip(RoundedCornerShape(18.dp))
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        NavyPrimary.copy(alpha = 0.92f),
                                        NavySecondary.copy(alpha = 0.78f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = state.activeCompany?.nameAr ?: "Bravo AI Accountant",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = PureWhite,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${state.activeBranch?.nameAr ?: "المركز الرئيسي"} • العملة الأساسية: $currency",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PureWhite.copy(alpha = 0.82f)
                                )
                            }
                            StatusPill(
                                label = if (summary.isBooksBalanced) "الدفاتر متزنة ✓" else "خلل توازن!",
                                containerColor = if (summary.isBooksBalanced) BalancedGreenContainer else CrimsonContainer,
                                contentColor = if (summary.isBooksBalanced) BalancedGreen else CrimsonAccent
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            HeroMetricChip(
                                label = "صافي الدخل",
                                amount = summary.netIncome,
                                currency = currency,
                                modifier = Modifier.weight(1f)
                            )
                            HeroMetricChip(
                                label = "إجمالي الأصول",
                                amount = summary.totalAssets,
                                currency = currency,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onNavigateToNewJournal,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CrimsonAccent,
                                    contentColor = PureWhite
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("dashboard_new_journal_btn")
                            ) {
                                Icon(Icons.Default.AddCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("قيد يومي جديد", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onNavigateToReports,
                                border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.5f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = PureWhite),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("dashboard_trial_balance_btn")
                            ) {
                                Icon(Icons.Default.Assessment, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("ميزان المراجعة")
                            }
                        }
                    }
                }
            }
        }

        // Core Accounting Integrity & Engine Status Strip
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = if (summary.isBooksBalanced) Icons.Default.CheckCircle else Icons.Default.Warning,
                            contentDescription = null,
                            tint = if (summary.isBooksBalanced) BalancedGreen else CrimsonAccent
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                "محرك القيد المزدوج الذري (WAL + BigDecimal)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "القيود المرحلة: ${summary.postedEntriesCount} • المسودات: ${summary.draftEntriesCount} • الفترات المفتوحة: $openPeriodsCount / المغلقة: $closedPeriodsCount",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Balance Sheet & Income Statement KPI Grid
        item {
            SectionHeader(
                title = "المؤشرات المالية الفورية",
                subtitle = "محسوبة بدقة عشرية من القيود المرحلة فقط"
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FinancialKpiCard(
                        title = "الأصول",
                        amount = summary.totalAssets,
                        currency = currency,
                        icon = Icons.Default.AccountBalance,
                        accentColor = NavyPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    FinancialKpiCard(
                        title = "الالتزامات",
                        amount = summary.totalLiabilities,
                        currency = currency,
                        icon = Icons.Default.ReceiptLong,
                        accentColor = CrimsonAccent,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FinancialKpiCard(
                        title = "الإيرادات",
                        amount = summary.totalRevenue,
                        currency = currency,
                        icon = Icons.Default.TrendingUp,
                        accentColor = BalancedGreen,
                        modifier = Modifier.weight(1f)
                    )
                    FinancialKpiCard(
                        title = "المصروفات",
                        amount = summary.totalExpense,
                        currency = currency,
                        icon = Icons.Default.Warning,
                        accentColor = WarningAmber,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Complete 12-Module Direct Full-Screen Directory
        item {
            SectionHeader(
                title = "الأنظمة والوحدات المستقلة (12 وحدة)",
                subtitle = "اضغط على أي وحدة لفتحها في شاشة كاملة مستقلة"
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickTile("شجرة الحسابات", "${summary.accountsCount} حساب", Icons.Default.AccountTree, onNavigateToChartOfAccounts, Modifier.weight(1f).testTag("dash_mod_coa"))
                    QuickTile("القيود اليومية", "${state.journalEntries.size} قيد", Icons.Default.ReceiptLong, onNavigateToJournals, Modifier.weight(1f).testTag("dash_mod_journals"))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickTile("سندات القبض والصرف", "${state.vouchers.size} سند", Icons.Default.Payments, onNavigateToVouchers, Modifier.weight(1f).testTag("dash_mod_vouchers"))
                    QuickTile("فواتير البيع والشراء", "${state.invoices.size} فاتورة", Icons.Default.ReceiptLong, onNavigateToInvoices, Modifier.weight(1f).testTag("dash_mod_invoices"))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickTile("العملاء والموردين", "${state.parties.size} طرف", Icons.Default.Groups, onNavigateToParties, Modifier.weight(1f).testTag("dash_mod_parties"))
                    QuickTile("المخزون والمستودعات", "${state.items.size} صنف", Icons.Default.Inventory2, onNavigateToInventory, Modifier.weight(1f).testTag("dash_mod_inventory"))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickTile("الخزينة والبنوك", "${state.treasuryAccounts.size} حساب", Icons.Default.AccountBalanceWallet, onNavigateToTreasury, Modifier.weight(1f).testTag("dash_mod_treasury"))
                    QuickTile("التصنيع والإنتاج", "${state.productionOrders.size} أمر", Icons.Default.PrecisionManufacturing, onNavigateToManufacturing, Modifier.weight(1f).testTag("dash_mod_mfg"))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickTile("الأصول الثابتة", "${state.fixedAssets.size} أصل", Icons.Default.Business, onNavigateToFixedAssets, Modifier.weight(1f).testTag("dash_mod_assets"))
                    QuickTile("التقارير المالية", "15 تقريراً + AI", Icons.Default.Assessment, onNavigateToReports, Modifier.weight(1f).testTag("dash_mod_reports"))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickTile("المستخدمين والصلاحيات", "${state.users.size} مستخدم", Icons.Default.Security, onNavigateToUsers, Modifier.weight(1f).testTag("dash_mod_users"))
                    QuickTile("الإعدادات والنسخ", "${state.companies.size} شركة", Icons.Default.Settings, onNavigateToSettings, Modifier.weight(1f).testTag("dash_mod_settings"))
                }
            }
        }

        // Recent Audit Activity
        item {
            SectionHeader(
                title = "آخر حركات سجل التدقيق",
                subtitle = "سجل غير قابل للتعديل لكافة العمليات المحاسبية"
            )
        }

        val recentLogs = state.auditLogs.take(5)
        if (recentLogs.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "لا توجد حركات تدقيق مسجلة بعد",
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(recentLogs.size) { index ->
                val log = recentLogs[index]
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(log.summaryAr, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                "${log.username} • ${DateUtils.formatDateTime(log.createdAt)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        StatusPill(
                            label = log.action.labelAr,
                            containerColor = WarningAmberContainer.copy(alpha = 0.55f),
                            contentColor = NavyPrimary
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun HeroMetricChip(
    label: String,
    amount: BigDecimal,
    currency: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = PureWhite.copy(alpha = 0.12f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = PureWhite.copy(alpha = 0.8f)
            )
            Spacer(Modifier.height(4.dp))
            MonoAmountText(
                amount = amount,
                currencyCode = currency,
                color = PureWhite,
                fontSize = 15.sp
            )
        }
    }
}

@Composable
private fun FinancialKpiCard(
    title: String,
    amount: BigDecimal,
    currency: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(8.dp))
            MonoAmountText(
                amount = amount,
                currencyCode = currency,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 16.sp
            )
        }
    }
}

@Composable
private fun QuickTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(9.dp).size(20.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
