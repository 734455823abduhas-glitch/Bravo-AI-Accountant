package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.decimal.DecimalMath
import com.example.ui.components.HubModuleCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.BalancedGreen
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.BravoUiState

@Composable
fun OperationsHubScreen(
    state: BravoUiState,
    onOpenInvoices: () -> Unit,
    onOpenNewInvoice: () -> Unit,
    onOpenVouchers: () -> Unit,
    onOpenNewVoucher: () -> Unit,
    onOpenTreasury: () -> Unit,
    onOpenParties: () -> Unit,
    onOpenNewParty: () -> Unit,
    onOpenTaxes: () -> Unit
) {
    val ccy = state.activeCompany?.baseCurrencyCode ?: "SAR"
    val totalTreasury = remember(state.reportsBundle.treasuryStatus) {
        DecimalMath.sum(state.reportsBundle.treasuryStatus.map { it.glBalanceBase })
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "العمليات التجارية والخزينة",
                subtitle = "افتح أي وحدة في شاشة كاملة مستقلة أو ابدأ عملية جديدة مباشرة"
            )
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onOpenNewInvoice,
                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                    modifier = Modifier.weight(1f).testTag("new_invoice_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("فاتورة جديدة")
                }
                Button(
                    onClick = onOpenNewVoucher,
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAccent),
                    modifier = Modifier.weight(1f).testTag("new_voucher_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("سند مالي")
                }
            }
        }

        item {
            HubModuleCard(
                title = "فواتير البيع والشراء والمرتجعات",
                subtitle = "إصدار وترحيل الفواتير واحتساب الضرائب والخصم وتحديث المخزون والأستاذ",
                badge = "${state.invoices.size} فاتورة",
                icon = Icons.Default.ReceiptLong,
                accentColor = NavyPrimary,
                onClick = onOpenInvoices,
                testTag = "hub_invoices_card"
            )
        }

        item {
            HubModuleCard(
                title = "سندات القبض والصرف والتحويلات",
                subtitle = "تحصيل العملاء، صرف الموردين والمصروفات، والمطابقة البنكية",
                badge = "${state.vouchers.size} سند",
                icon = Icons.Default.Payments,
                accentColor = CrimsonAccent,
                onClick = onOpenVouchers,
                testTag = "hub_vouchers_card"
            )
        }

        item {
            HubModuleCard(
                title = "الخزينة والصناديق والحسابات البنكية",
                subtitle = "السيولة الحالية: ${DecimalMath.formatMoney(totalTreasury, 2, ccy)}",
                badge = "${state.treasuryAccounts.size} حساب",
                icon = Icons.Default.AccountBalanceWallet,
                accentColor = BalancedGreen,
                onClick = onOpenTreasury,
                testTag = "hub_treasury_card"
            )
        }

        item {
            HubModuleCard(
                title = "دليل العملاء والموردين (FIFO)",
                subtitle = "إدارة الحدود الائتمانية، مهل السداد، وكشف أعمار الديون",
                badge = "${state.parties.size} طرف",
                icon = Icons.Default.Groups,
                accentColor = WarningAmber,
                onClick = onOpenParties,
                testTag = "hub_parties_card"
            )
        }

        item {
            HubModuleCard(
                title = "الضرائب وضريبة القيمة المضافة",
                subtitle = "تعريف معدلات الضريبة وربطها التلقائي ببنود الفواتير",
                badge = "${state.taxes.size} ضريبة",
                icon = Icons.Default.Percent,
                accentColor = NavyPrimary,
                onClick = onOpenTaxes,
                testTag = "hub_taxes_card"
            )
        }

        item {
            OutlinedButton(
                onClick = onOpenNewParty,
                modifier = Modifier.fillMaxWidth().testTag("new_party_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("إضافة عميل أو مورد جديد")
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}
