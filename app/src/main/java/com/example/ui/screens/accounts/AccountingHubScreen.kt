package com.example.ui.screens.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.ui.components.HubModuleCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.BalancedGreen
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.BravoUiState

@Composable
fun AccountingHubScreen(
    state: BravoUiState,
    onOpenChartOfAccounts: () -> Unit,
    onOpenJournals: () -> Unit,
    onOpenOpeningBalances: () -> Unit,
    onOpenAccountLinking: () -> Unit,
    onOpenFxRevaluation: () -> Unit,
    onOpenCoaImport: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "المحاسبة العامة والأستاذ العام",
                subtitle = "شجرة الحسابات والقيود اليومية والأرصدة الافتتاحية وإعادة التقييم"
            )
        }

        item {
            HubModuleCard(
                title = "شجرة الحسابات (COA)",
                subtitle = "عرض هرمي وجدولي، إدارة الحسابات، والتصدير والاستيراد عبر Excel",
                badge = "${state.accounts.size} حساب",
                icon = Icons.Default.AccountTree,
                accentColor = NavyPrimary,
                onClick = onOpenChartOfAccounts,
                testTag = "nav_accounts"
            )
        }

        item {
            HubModuleCard(
                title = "القيود اليومية والتسويات",
                subtitle = "إنشاء وترحيل القيود المزدوجة والقيود العكسية متعددة العملات",
                badge = "${state.journalEntries.size} قيد",
                icon = Icons.Default.ReceiptLong,
                accentColor = CrimsonAccent,
                onClick = onOpenJournals,
                testTag = "nav_journals"
            )
        }

        item {
            HubModuleCard(
                title = "الأرصدة الافتتاحية",
                subtitle = "إدخال مسودات الأرصدة الافتتاحية ومراجعتها واعتماد قيد الافتتاح",
                badge = "${state.openingBalanceBatches.size} دفعة",
                icon = Icons.Default.AccountBalanceWallet,
                accentColor = BalancedGreen,
                onClick = onOpenOpeningBalances,
                testTag = "hub_opening_balances_card"
            )
        }

        item {
            HubModuleCard(
                title = "الربط المحاسبي التلقائي",
                subtitle = "ربط حسابات المبيعات والمشتريات والضرائب والمخزون والصناديق",
                badge = "${state.accountMappings.size} ربط",
                icon = Icons.Default.Link,
                accentColor = WarningAmber,
                onClick = onOpenAccountLinking,
                testTag = "hub_account_linking_card"
            )
        }

        item {
            HubModuleCard(
                title = "إعادة تقييم العملات الأجنبية (FX)",
                subtitle = "توليد قيود فروقات أسعار الصرف لأرصدة الحسابات الأجنبية",
                badge = "${state.exchangeRates.size} سعر",
                icon = Icons.Default.CurrencyExchange,
                accentColor = NavyPrimary,
                onClick = onOpenFxRevaluation,
                testTag = "hub_fx_reval_card"
            )
        }

        item {
            HubModuleCard(
                title = "استيراد شجرة الحسابات (Excel / CSV)",
                subtitle = "تنزيل النموذج القياسي واستيراد دليل الحسابات جماعياً",
                badge = "XLSX / CSV",
                icon = Icons.Default.UploadFile,
                accentColor = BalancedGreen,
                onClick = onOpenCoaImport,
                testTag = "hub_coa_import_card"
            )
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}
