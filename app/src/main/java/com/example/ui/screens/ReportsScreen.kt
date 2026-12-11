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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.date.DateUtils
import com.example.core.decimal.DecimalMath
import com.example.data.local.entity.AccountEntity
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

@Composable
fun ReportsScreen(
    state: BravoUiState,
    onRefreshTrialBalance: () -> Unit,
    onExportCsv: () -> Unit,
    onOpenAccountStatement: (AccountEntity) -> Unit,
    onDismissStatement: () -> Unit
) {
    val tb = state.trialBalance
    val currency = state.activeCompany?.baseCurrencyCode ?: "SAR"

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "ميزان المراجعة الفوري (Trial Balance)",
                subtitle = tb?.let {
                    "الفترة: ${DateUtils.formatDate(it.fromDate)} إلى ${DateUtils.formatDate(it.toDate)}"
                } ?: "جاري التحميل...",
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = onRefreshTrialBalance) {
                            Icon(Icons.Default.Refresh, contentDescription = "تحديث")
                        }
                        Button(
                            onClick = onExportCsv,
                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("CSV")
                        }
                    }
                }
            )
        }

        if (tb != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (tb.isBalanced) BalancedGreenContainer else CrimsonContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (tb.isBalanced) "تطابق ميزان المراجعة ✓" else "اختلال في ميزان المراجعة!",
                                fontWeight = FontWeight.Bold,
                                color = if (tb.isBalanced) BalancedGreen else CrimsonAccent
                            )
                            StatusPill(
                                label = "${tb.rows.size} حساب نشط",
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentColor = NavyPrimary
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("إجمالي مدين الختام:", style = MaterialTheme.typography.bodySmall)
                            MonoAmountText(tb.totalClosingDebit, tb.baseCurrencyCode, color = NavyPrimary)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("إجمالي دائن الختام:", style = MaterialTheme.typography.bodySmall)
                            MonoAmountText(tb.totalClosingCredit, tb.baseCurrencyCode, color = CrimsonAccent)
                        }
                    }
                }
            }

            if (tb.rows.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "لا توجد قيود مرحلة بعد لعرض ميزان المراجعة. قم بترحيل قيد يومية أولاً.",
                            modifier = Modifier.padding(18.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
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
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Text(
                                        row.account.code,
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = NavyPrimary
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(row.account.nameAr, fontWeight = FontWeight.SemiBold)
                                }
                                StatusPill(row.account.accountType.labelAr, NavyContainer, NavyPrimary)
                            }
                            Spacer(Modifier.height(6.dp))
                            HorizontalDivider()
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text("حركة المدين", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    MonoAmountText(row.periodDebit, currency, fontSize = 13.sp, color = NavyPrimary)
                                }
                                Column {
                                    Text("حركة الدائن", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    MonoAmountText(row.periodCredit, currency, fontSize = 13.sp, color = CrimsonAccent)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("الرصيد الختامي", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (DecimalMath.isPositive(row.closingDebit)) {
                                        MonoAmountText(row.closingDebit, currency, fontSize = 13.sp, color = BalancedGreen)
                                    } else {
                                        MonoAmountText(row.closingCredit, currency, fontSize = 13.sp, color = CrimsonAccent)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Future-Ready Modules Section
        item {
            Spacer(Modifier.height(8.dp))
            SectionHeader(
                title = "البنية الجاهزة للتقارير والذكاء الاصطناعي",
                subtitle = "واجهات معمولة وفق عقود Domain معزولة للمرحلة التالية"
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FutureCapabilityCard(
                    title = "تقارير PDF المحاسبية الرسمية",
                    subtitle = "جاهز للتكامل عبر ReportExportGateway (PDF Renderer)",
                    icon = Icons.Default.PictureAsPdf
                )
                FutureCapabilityCard(
                    title = "ملفات Excel (XLSX) التفاعلية",
                    subtitle = "تم تفعيل تصدير واستيراد شجرة الحسابات بصيغة Excel XLSX، وتصدير ميزان المراجعة CSV",
                    icon = Icons.Default.TableChart
                )
                FutureCapabilityCard(
                    title = "مستشار براڤو الذكي (AI Financial Advisor)",
                    subtitle = "جاهز للربط مع AiFinancialAdvisorGateway لتحليل الميزان واكتشاف الشذوذ",
                    icon = Icons.Default.AutoAwesome
                )
            }
        }
    }

    state.statementAccount?.let { acc ->
        AlertDialog(
            onDismissRequest = onDismissStatement,
            title = { Text("كشف حساب: ${acc.code} - ${acc.nameAr}", fontWeight = FontWeight.Bold) },
            text = {
                if (state.accountStatementLines.isEmpty()) {
                    Text("لا توجد حركات مرحلة على هذا الحساب")
                } else {
                    LazyColumn(
                        modifier = Modifier.height(300.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(state.accountStatementLines) { line ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        line.description.ifBlank { "حركة قيد #${line.journalEntryId}" },
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (DecimalMath.isPositive(line.debitBase)) {
                                        MonoAmountText(line.debitBase, currency, color = NavyPrimary, fontSize = 12.sp)
                                    } else {
                                        MonoAmountText(line.creditBase, currency, color = CrimsonAccent, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissStatement) { Text("إغلاق") }
            }
        )
    }
}

@Composable
private fun FutureCapabilityCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = NavyPrimary)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            StatusPill("بنية جاهزة", NavyContainer, NavyPrimary)
        }
    }
}
