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
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PrecisionManufacturing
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
import com.example.ui.viewmodel.BravoUiState

@Composable
fun SupplyHubScreen(
    state: BravoUiState,
    onOpenInventory: () -> Unit,
    onOpenStockTransfer: () -> Unit,
    onOpenStockAdjustment: () -> Unit,
    onOpenManufacturing: () -> Unit,
    onOpenFixedAssets: () -> Unit,
    onOpenRunDepreciation: () -> Unit
) {
    val ccy = state.activeCompany?.baseCurrencyCode ?: "SAR"
    val stockVal = remember(state.stocks) { DecimalMath.sum(state.stocks.map { it.totalValueBase }) }
    val assetsNbv = remember(state.fixedAssets) {
        DecimalMath.sum(state.fixedAssets.map { it.costBase.subtract(it.accumulatedDepreciationBase) })
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "المخزون والتصنيع والأصول الثابتة",
                subtitle = "جميع الوحدات تعمل بواجهات كاملة مستقلة مع ترحيل آلي للأستاذ العام"
            )
        }

        item {
            HubModuleCard(
                title = "المخزون والمستودعات",
                subtitle = "إدارة الأصناف والمستودعات والجرد المستمر • القيمة: ${DecimalMath.formatMoney(stockVal, 2, ccy)}",
                badge = "${state.items.size} صنف",
                icon = Icons.Default.Inventory2,
                accentColor = NavyPrimary,
                onClick = onOpenInventory,
                testTag = "hub_inventory_card"
            )
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpenStockTransfer, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.CompareArrows, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("تحويل مخزني")
                }
                OutlinedButton(onClick = onOpenStockAdjustment, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Build, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("تسوية جرد")
                }
            }
        }

        item {
            HubModuleCard(
                title = "التصنيع والإنتاج (BOM / WIP)",
                subtitle = "قوائم المواد، صرف الخامات تحت التشغيل، والهالك واستلام المنتج التام",
                badge = "${state.productionOrders.size} أمر",
                icon = Icons.Default.PrecisionManufacturing,
                accentColor = CrimsonAccent,
                onClick = onOpenManufacturing,
                testTag = "hub_manufacturing_card"
            )
        }

        item {
            HubModuleCard(
                title = "الأصول الثابتة والإهلاك",
                subtitle = "صافي القيمة الدفترية: ${DecimalMath.formatMoney(assetsNbv, 2, ccy)}",
                badge = "${state.fixedAssets.size} أصل",
                icon = Icons.Default.Business,
                accentColor = BalancedGreen,
                onClick = onOpenFixedAssets,
                testTag = "hub_fixed_assets_card"
            )
        }

        item {
            Button(
                onClick = onOpenRunDepreciation,
                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Calculate, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("تشغيل قيد الإهلاك الشهري (${state.depreciationRuns.size} سجل)")
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}
