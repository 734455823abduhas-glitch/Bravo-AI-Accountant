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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.date.DateUtils
import com.example.core.decimal.DecimalMath
import com.example.data.local.enums.AccountType
import com.example.data.local.enums.DepreciationMethod
import com.example.data.local.enums.FixedAssetStatus
import com.example.data.local.enums.ItemType
import com.example.data.local.enums.ProductionStatus
import com.example.domain.engine.BomLineInput
import com.example.ui.components.MonoAmountText
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.BalancedGreen
import com.example.ui.theme.BalancedGreenContainer
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.NavyContainer
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import com.example.ui.viewmodel.BravoUiState
import java.math.BigDecimal

private enum class SupplyTab(val labelAr: String) {
    INVENTORY("المستودعات والأصناف"),
    MANUFACTURING("التصنيع و BOM"),
    ASSETS("الأصول الثابتة")
}

@Composable
fun InventoryAndMfgScreen(
    state: BravoUiState,
    onCreateWarehouse: (String, String, Long, Long, () -> Unit) -> Unit,
    onCreateItem: (String, String, ItemType, String, String?, String, String, String, String, () -> Unit) -> Unit,
    onTransferStock: (Long, Long, Long, String, String, () -> Unit) -> Unit,
    onPostAdjustment: (Long, Long, String, String?, String, () -> Unit) -> Unit,
    onCreateBom: (String, String, Long, String, String, List<BomLineInput>, () -> Unit) -> Unit,
    onCreateProductionOrder: (Long, Long, Long, Long?, String, String, () -> Unit) -> Unit,
    onReleaseProductionOrder: (Long) -> Unit,
    onCompleteProductionOrder: (Long, String, String, String?, () -> Unit) -> Unit,
    onRegisterAsset: (String, String, String, String, String, Int, DepreciationMethod, String, Long?, Boolean, Long?, () -> Unit) -> Unit,
    onRunDepreciation: (String, () -> Unit) -> Unit,
    onDisposeAsset: (Long, String, Long?, () -> Unit) -> Unit
) {
    var activeTab by remember { mutableStateOf(SupplyTab.INVENTORY) }
    var showWhDlg by remember { mutableStateOf(false) }
    var showItemDlg by remember { mutableStateOf(false) }
    var showTransferDlg by remember { mutableStateOf(false) }
    var showAdjustDlg by remember { mutableStateOf(false) }
    var showBomDlg by remember { mutableStateOf(false) }
    var showProdDlg by remember { mutableStateOf(false) }
    var completeOrderId by remember { mutableStateOf<Long?>(null) }
    var showAssetDlg by remember { mutableStateOf(false) }
    var showDepDlg by remember { mutableStateOf(false) }
    var disposeAssetId by remember { mutableStateOf<Long?>(null) }

    val ccy = state.activeCompany?.baseCurrencyCode ?: "SAR"
    val whMap = remember(state.warehouses) { state.warehouses.associateBy { it.id } }
    val itemMap = remember(state.items) { state.items.associateBy { it.id } }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(SupplyTab.entries) { tab ->
                FilterChip(selected = activeTab == tab, onClick = { activeTab = tab }, label = { Text(tab.labelAr) })
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (activeTab) {
                SupplyTab.INVENTORY -> {
                    item {
                        SectionHeader(
                            title = "الأصناف والمستودعات (${state.items.size} صنف)",
                            subtitle = "نظام الجرد المستمر بالمتوسط المرجح (${if (state.companySetting?.allowNegativeStock == true) "السالب مسموح" else "منع الصرف السالب مفعّل"})",
                            trailing = {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    OutlinedButton(onClick = { showWhDlg = true }) { Text("+ مستودع") }
                                    Button(onClick = { showItemDlg = true }, colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)) {
                                        Text("+ صنف")
                                    }
                                }
                            }
                        )
                    }
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { showTransferDlg = true }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.CompareArrows, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("تحويل بين مستودعات")
                            }
                            OutlinedButton(onClick = { showAdjustDlg = true }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.Build, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("تسوية جرد فعلي")
                            }
                        }
                    }
                    items(state.stocks, key = { "st_${it.id}" }) { st ->
                        val item = itemMap[st.itemId]
                        val wh = whMap[st.warehouseId]
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${item?.sku ?: ""} - ${item?.nameAr ?: "صنف"}", fontWeight = FontWeight.Bold)
                                    Text("${wh?.nameAr ?: ""} • ${item?.itemType?.labelAr ?: ""} • متوسط التكلفة: ${st.weightedAvgCostBase.toPlainString()}", style = MaterialTheme.typography.bodySmall)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("${st.quantityOnHand.toPlainString()} ${item?.baseUnit ?: ""}", fontWeight = FontWeight.Bold, color = NavyPrimary)
                                    MonoAmountText(st.totalValueBase, ccy, fontSize = 12.sp, color = BalancedGreen)
                                }
                            }
                        }
                    }
                }

                SupplyTab.MANUFACTURING -> {
                    item {
                        SectionHeader(
                            title = "قوائم المواد وأوامر التصنيع",
                            subtitle = "احتساب المواد الخام والهالك والتشغيل المباشر وترحيلها لحساب تحت التشغيل",
                            trailing = {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(onClick = { showBomDlg = true }) { Text("+ BOM") }
                                    Button(onClick = { showProdDlg = true }, colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)) {
                                        Text("+ أمر إنتاج")
                                    }
                                }
                            }
                        )
                    }
                    items(state.productionOrders, key = { "po_${it.id}" }) { ord ->
                        val finName = itemMap[ord.finishedItemId]?.nameAr ?: "منتج"
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("${ord.orderNumber} • $finName", fontWeight = FontWeight.Bold)
                                    val pillColors = when (ord.status) {
                                        ProductionStatus.DRAFT -> WarningAmberContainer to WarningAmber
                                        ProductionStatus.RELEASED -> NavyContainer to NavyPrimary
                                        ProductionStatus.COMPLETED -> BalancedGreenContainer to BalancedGreen
                                        ProductionStatus.CANCELLED -> CrimsonAccent.copy(alpha = 0.14f) to CrimsonAccent
                                    }
                                    StatusPill(ord.status.labelAr, pillColors.first, pillColors.second)
                                }
                                Text(
                                    "مخطط: ${ord.plannedQty.toPlainString()} • إنتاج فعلي: ${ord.actualGoodQty.toPlainString()} • هالك: ${ord.scrapQty.toPlainString()} • إجمالي التكلفة: ${DecimalMath.formatMoney(ord.totalCostBase, 2, ccy)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (ord.status == ProductionStatus.DRAFT) {
                                        Button(onClick = { onReleaseProductionOrder(ord.id) }, colors = ButtonDefaults.buttonColors(containerColor = CrimsonAccent)) {
                                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                                            Spacer(Modifier.width(4.dp))
                                            Text("إطلاق وصرف خامات")
                                        }
                                    } else if (ord.status == ProductionStatus.RELEASED) {
                                        Button(onClick = { completeOrderId = ord.id }, colors = ButtonDefaults.buttonColors(containerColor = BalancedGreen)) {
                                            Text("إتمام واستلام التام")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                SupplyTab.ASSETS -> {
                    item {
                        SectionHeader(
                            title = "سجل الأصول الثابتة والإهلاك (${state.fixedAssets.size})",
                            trailing = {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(onClick = { showDepDlg = true }) { Text("تشغيل الإهلاك") }
                                    Button(onClick = { showAssetDlg = true }, colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)) {
                                        Icon(Icons.Default.Add, contentDescription = null)
                                        Text("أصل جديد")
                                    }
                                }
                            }
                        )
                    }
                    items(state.fixedAssets, key = { "fa_${it.id}" }) { asset ->
                        val nbv = asset.costBase.subtract(asset.accumulatedDepreciationBase)
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("${asset.assetCode} - ${asset.nameAr}", fontWeight = FontWeight.Bold)
                                    StatusPill(asset.status.labelAr, NavyContainer, NavyPrimary)
                                }
                                Text(
                                    "${asset.depreciationMethod.labelAr} • العمر: ${asset.usefulLifeMonths} شهر • التكلفة: ${DecimalMath.formatMoney(asset.costBase, 2, ccy)} • المجمع: ${DecimalMath.formatMoney(asset.accumulatedDepreciationBase, 2, ccy)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("صافي الدفتري: ${DecimalMath.formatMoney(nbv, 2, ccy)}", fontWeight = FontWeight.Bold, color = BalancedGreen)
                                    if (asset.status != FixedAssetStatus.DISPOSED) {
                                        OutlinedButton(onClick = { disposeAssetId = asset.id }) { Text("بيع / استبعاد") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showWhDlg) {
        AddWarehouseDialog(state, { showWhDlg = false }) { c, n, ia, ca -> onCreateWarehouse(c, n, ia, ca) { showWhDlg = false } }
    }
    if (showItemDlg) {
        AddItemDialog({ showItemDlg = false }) { sku, name, type, u, altU, f, p, c, r ->
            onCreateItem(sku, name, type, u, altU, f, p, c, r) { showItemDlg = false }
        }
    }
    if (showTransferDlg) {
        TransferStockDialog(state, { showTransferDlg = false }) { f, t, i, q, n ->
            onTransferStock(f, t, i, q, n) { showTransferDlg = false }
        }
    }
    if (showAdjustDlg) {
        AdjustStockDialog(state, { showAdjustDlg = false }) { w, i, q, uc, n ->
            onPostAdjustment(w, i, q, uc, n) { showAdjustDlg = false }
        }
    }
    if (showBomDlg) {
        AddBomDialog(state, { showBomDlg = false }) { c, n, f, bq, oh, l ->
            onCreateBom(c, n, f, bq, oh, l) { showBomDlg = false }
        }
    }
    if (showProdDlg) {
        AddProductionOrderDialog(state, { showProdDlg = false }) { bomId, rw, fw, cc, qty, n ->
            onCreateProductionOrder(bomId, rw, fw, cc, qty, n) { showProdDlg = false }
        }
    }
    completeOrderId?.let { oid ->
        CompleteProductionDialog(
            onDismiss = { completeOrderId = null },
            onConfirm = { g, s, o -> onCompleteProductionOrder(oid, g, s, o) { completeOrderId = null } }
        )
    }
    if (showAssetDlg) {
        AddFixedAssetDialog(state, { showAssetDlg = false }) { c, n, cat, cost, sal, life, m, r, cc, postAcq, fAcc ->
            onRegisterAsset(c, n, cat, cost, sal, life, m, r, cc, postAcq, fAcc) { showAssetDlg = false }
        }
    }
    if (showDepDlg) {
        RunDepDialog({ showDepDlg = false }) { pk -> onRunDepreciation(pk) { showDepDlg = false } }
    }
    disposeAssetId?.let { aid ->
        DisposeAssetDialog(state, { disposeAssetId = null }) { pr, accId ->
            onDisposeAsset(aid, pr, accId) { disposeAssetId = null }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddWarehouseDialog(state: BravoUiState, onDismiss: () -> Unit, onConfirm: (String, String, Long, Long) -> Unit) {
    val invAccs = remember(state.accounts) { state.accounts.filter { it.isPostable && it.accountType == AccountType.ASSET } }
    val cogsAccs = remember(state.accounts) { state.accounts.filter { it.isPostable && (it.accountType == AccountType.COST_OF_SALES || it.accountType == AccountType.EXPENSE) } }
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var invAcc by remember { mutableStateOf(invAccs.firstOrNull { it.code.startsWith("1104") } ?: invAccs.firstOrNull()) }
    var cogsAcc by remember { mutableStateOf(cogsAccs.firstOrNull { it.code == "5101" } ?: cogsAccs.firstOrNull()) }
    var iExp by remember { mutableStateOf(false) }
    var cExp by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إضافة مستودع", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("الرمز") }, singleLine = true)
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم المستودع") }, singleLine = true)
                ExposedDropdownMenuBox(expanded = iExp, onExpandedChange = { iExp = !iExp }) {
                    OutlinedTextField(value = invAcc?.let { "${it.code} - ${it.nameAr}" } ?: "", onValueChange = {}, readOnly = true, label = { Text("حساب المخزون") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(iExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                    ExposedDropdownMenu(expanded = iExp, onDismissRequest = { iExp = false }) {
                        invAccs.forEach { a -> DropdownMenuItem(text = { Text("${a.code} - ${a.nameAr}") }, onClick = { invAcc = a; iExp = false }) }
                    }
                }
                ExposedDropdownMenuBox(expanded = cExp, onExpandedChange = { cExp = !cExp }) {
                    OutlinedTextField(value = cogsAcc?.let { "${it.code} - ${it.nameAr}" } ?: "", onValueChange = {}, readOnly = true, label = { Text("حساب التكلفة") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(cExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                    ExposedDropdownMenu(expanded = cExp, onDismissRequest = { cExp = false }) {
                        cogsAccs.forEach { a -> DropdownMenuItem(text = { Text("${a.code} - ${a.nameAr}") }, onClick = { cogsAcc = a; cExp = false }) }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { if (invAcc != null && cogsAcc != null) onConfirm(code, name, invAcc!!.id, cogsAcc!!.id) }) { Text("حفظ") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddItemDialog(onDismiss: () -> Unit, onConfirm: (String, String, ItemType, String, String?, String, String, String, String) -> Unit) {
    var sku by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(ItemType.TRADING_GOOD) }
    var exp by remember { mutableStateOf(false) }
    var unit by remember { mutableStateOf("حبة") }
    var altUnit by remember { mutableStateOf("") }
    var altFactor by remember { mutableStateOf("12") }
    var salePrice by remember { mutableStateOf("100") }
    var stdCost by remember { mutableStateOf("60") }
    var reorder by remember { mutableStateOf("5") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تعريف صنف مخزني / خدمي", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = sku, onValueChange = { sku = it }, label = { Text("رمز SKU") }, singleLine = true)
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم الصنف") }, singleLine = true)
                ExposedDropdownMenuBox(expanded = exp, onExpandedChange = { exp = !exp }) {
                    OutlinedTextField(value = type.labelAr, onValueChange = {}, readOnly = true, label = { Text("النوع") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(exp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                    ExposedDropdownMenu(expanded = exp, onDismissRequest = { exp = false }) {
                        ItemType.entries.forEach { t -> DropdownMenuItem(text = { Text(t.labelAr) }, onClick = { type = t; exp = false }) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text("الوحدة الأساسية") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = altUnit, onValueChange = { altUnit = it }, label = { Text("وحدة بديلة (اختياري)") }, modifier = Modifier.weight(1f))
                }
                if (altUnit.isNotBlank()) {
                    OutlinedTextField(value = altFactor, onValueChange = { altFactor = it }, label = { Text("معامل التحويل") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = salePrice, onValueChange = { salePrice = it }, label = { Text("سعر البيع") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    OutlinedTextField(value = stdCost, onValueChange = { stdCost = it }, label = { Text("التكلفة المبدئية") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = reorder, onValueChange = { reorder = it }, label = { Text("حد إعادة الطلب") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
        },
        confirmButton = { Button(onClick = { onConfirm(sku, name, type, unit, altUnit, altFactor, salePrice, stdCost, reorder) }) { Text("حفظ") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TransferStockDialog(state: BravoUiState, onDismiss: () -> Unit, onConfirm: (Long, Long, Long, String, String) -> Unit) {
    var fromWh by remember { mutableStateOf(state.warehouses.firstOrNull()) }
    var toWh by remember { mutableStateOf(state.warehouses.getOrNull(1) ?: state.warehouses.firstOrNull()) }
    var item by remember { mutableStateOf(state.items.firstOrNull()) }
    var fExp by remember { mutableStateOf(false) }
    var tExp by remember { mutableStateOf(false) }
    var iExp by remember { mutableStateOf(false) }
    var qty by remember { mutableStateOf("1") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تحويل مخزني بين المستودعات", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExposedDropdownMenuBox(expanded = fExp, onExpandedChange = { fExp = !fExp }) {
                    OutlinedTextField(value = fromWh?.nameAr ?: "", onValueChange = {}, readOnly = true, label = { Text("من مستودع") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(fExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                    ExposedDropdownMenu(expanded = fExp, onDismissRequest = { fExp = false }) {
                        state.warehouses.forEach { w -> DropdownMenuItem(text = { Text(w.nameAr) }, onClick = { fromWh = w; fExp = false }) }
                    }
                }
                ExposedDropdownMenuBox(expanded = tExp, onExpandedChange = { tExp = !tExp }) {
                    OutlinedTextField(value = toWh?.nameAr ?: "", onValueChange = {}, readOnly = true, label = { Text("إلى مستودع") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(tExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                    ExposedDropdownMenu(expanded = tExp, onDismissRequest = { tExp = false }) {
                        state.warehouses.forEach { w -> DropdownMenuItem(text = { Text(w.nameAr) }, onClick = { toWh = w; tExp = false }) }
                    }
                }
                ExposedDropdownMenuBox(expanded = iExp, onExpandedChange = { iExp = !iExp }) {
                    OutlinedTextField(value = item?.nameAr ?: "", onValueChange = {}, readOnly = true, label = { Text("الصنف") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(iExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                    ExposedDropdownMenu(expanded = iExp, onDismissRequest = { iExp = false }) {
                        state.items.forEach { i -> DropdownMenuItem(text = { Text(i.nameAr) }, onClick = { item = i; iExp = false }) }
                    }
                }
                OutlinedTextField(value = qty, onValueChange = { qty = it }, label = { Text("الكمية") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("ملاحظات") })
            }
        },
        confirmButton = { Button(onClick = { if (fromWh != null && toWh != null && item != null) onConfirm(fromWh!!.id, toWh!!.id, item!!.id, qty, notes) }) { Text("تنفيذ التحويل") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdjustStockDialog(state: BravoUiState, onDismiss: () -> Unit, onConfirm: (Long, Long, String, String?, String) -> Unit) {
    var wh by remember { mutableStateOf(state.warehouses.firstOrNull()) }
    var item by remember { mutableStateOf(state.items.firstOrNull()) }
    var wExp by remember { mutableStateOf(false) }
    var iExp by remember { mutableStateOf(false) }
    var countedQty by remember { mutableStateOf("0") }
    var unitCost by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تسوية جرد مخزني فعلي", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExposedDropdownMenuBox(expanded = wExp, onExpandedChange = { wExp = !wExp }) {
                    OutlinedTextField(value = wh?.nameAr ?: "", onValueChange = {}, readOnly = true, label = { Text("المستودع") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(wExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                    ExposedDropdownMenu(expanded = wExp, onDismissRequest = { wExp = false }) {
                        state.warehouses.forEach { w -> DropdownMenuItem(text = { Text(w.nameAr) }, onClick = { wh = w; wExp = false }) }
                    }
                }
                ExposedDropdownMenuBox(expanded = iExp, onExpandedChange = { iExp = !iExp }) {
                    OutlinedTextField(value = item?.nameAr ?: "", onValueChange = {}, readOnly = true, label = { Text("الصنف") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(iExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                    ExposedDropdownMenu(expanded = iExp, onDismissRequest = { iExp = false }) {
                        state.items.forEach { i -> DropdownMenuItem(text = { Text(i.nameAr) }, onClick = { item = i; iExp = false }) }
                    }
                }
                OutlinedTextField(value = countedQty, onValueChange = { countedQty = it }, label = { Text("الكمية الفعلية بالجرد") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(value = unitCost, onValueChange = { unitCost = it }, label = { Text("تكلفة الوحدة للزيادة (اختياري)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("سبب التسوية") })
            }
        },
        confirmButton = { Button(onClick = { if (wh != null && item != null) onConfirm(wh!!.id, item!!.id, countedQty, unitCost, notes) }) { Text("ترحيل التسوية") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

private data class BomDraftLine(val rawItemId: Long, val qty: String = "1", val scrap: String = "0")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddBomDialog(state: BravoUiState, onDismiss: () -> Unit, onConfirm: (String, String, Long, String, String, List<BomLineInput>) -> Unit) {
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var finItem by remember { mutableStateOf(state.items.firstOrNull { it.itemType == ItemType.FINISHED_GOOD } ?: state.items.firstOrNull()) }
    var fExp by remember { mutableStateOf(false) }
    var batchQty by remember { mutableStateOf("1") }
    var overhead by remember { mutableStateOf("0") }
    val lines = remember { mutableStateListOf(BomDraftLine(state.items.firstOrNull { it.itemType == ItemType.RAW_MATERIAL }?.id ?: state.items.firstOrNull()?.id ?: 0L)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إنشاء قائمة مواد (BOM)", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("رمز BOM") }, singleLine = true)
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم الوصفة") }, singleLine = true)
                ExposedDropdownMenuBox(expanded = fExp, onExpandedChange = { fExp = !fExp }) {
                    OutlinedTextField(value = finItem?.nameAr ?: "", onValueChange = {}, readOnly = true, label = { Text("المنتج التام") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(fExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                    ExposedDropdownMenu(expanded = fExp, onDismissRequest = { fExp = false }) {
                        state.items.forEach { i -> DropdownMenuItem(text = { Text(i.nameAr) }, onClick = { finItem = i; fExp = false }) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = batchQty, onValueChange = { batchQty = it }, label = { Text("حجم الدفعة") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    OutlinedTextField(value = overhead, onValueChange = { overhead = it }, label = { Text("تكاليف تشغيل") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                }
                HorizontalDivider()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("المواد الخام المطلوبة", fontWeight = FontWeight.Bold)
                    TextButton(onClick = { state.items.firstOrNull()?.let { lines.add(BomDraftLine(it.id)) } }) { Text("+ مادة") }
                }
                lines.forEachIndexed { idx, row ->
                    var rExp by remember { mutableStateOf(false) }
                    val rawObj = state.items.firstOrNull { it.id == row.rawItemId }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        ExposedDropdownMenuBox(expanded = rExp, onExpandedChange = { rExp = !rExp }, modifier = Modifier.weight(1.4f)) {
                            OutlinedTextField(value = rawObj?.nameAr ?: "", onValueChange = {}, readOnly = true, label = { Text("خامة") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(rExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                            ExposedDropdownMenu(expanded = rExp, onDismissRequest = { rExp = false }) {
                                state.items.forEach { itObj -> DropdownMenuItem(text = { Text(itObj.nameAr) }, onClick = { lines[idx] = row.copy(rawItemId = itObj.id); rExp = false }) }
                            }
                        }
                        OutlinedTextField(value = row.qty, onValueChange = { lines[idx] = row.copy(qty = it) }, label = { Text("كمية") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(0.7f))
                        if (lines.size > 1) {
                            IconButton(onClick = { lines.removeAt(idx) }) { Icon(Icons.Default.Delete, contentDescription = null, tint = CrimsonAccent) }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                finItem?.let {
                    onConfirm(code, name, it.id, batchQty, overhead, lines.map { l -> BomLineInput(l.rawItemId, DecimalMath.parseOrZero(l.qty), DecimalMath.parseOrZero(l.scrap)) })
                }
            }) { Text("حفظ BOM") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddProductionOrderDialog(state: BravoUiState, onDismiss: () -> Unit, onConfirm: (Long, Long, Long, Long?, String, String) -> Unit) {
    var bom by remember { mutableStateOf(state.boms.firstOrNull()) }
    var bExp by remember { mutableStateOf(false) }
    var rawWh by remember { mutableStateOf(state.warehouses.lastOrNull()) }
    var rwExp by remember { mutableStateOf(false) }
    var finWh by remember { mutableStateOf(state.warehouses.firstOrNull()) }
    var fwExp by remember { mutableStateOf(false) }
    var qty by remember { mutableStateOf("10") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("أمر تصنيع جديد", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExposedDropdownMenuBox(expanded = bExp, onExpandedChange = { bExp = !bExp }) {
                    OutlinedTextField(value = bom?.header?.nameAr ?: "اختر BOM", onValueChange = {}, readOnly = true, label = { Text("قائمة المواد") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(bExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                    ExposedDropdownMenu(expanded = bExp, onDismissRequest = { bExp = false }) {
                        state.boms.forEach { b -> DropdownMenuItem(text = { Text(b.header.nameAr) }, onClick = { bom = b; bExp = false }) }
                    }
                }
                ExposedDropdownMenuBox(expanded = rwExp, onExpandedChange = { rwExp = !rwExp }) {
                    OutlinedTextField(value = rawWh?.nameAr ?: "", onValueChange = {}, readOnly = true, label = { Text("مستودع الخامات") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(rwExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                    ExposedDropdownMenu(expanded = rwExp, onDismissRequest = { rwExp = false }) {
                        state.warehouses.forEach { w -> DropdownMenuItem(text = { Text(w.nameAr) }, onClick = { rawWh = w; rwExp = false }) }
                    }
                }
                ExposedDropdownMenuBox(expanded = fwExp, onExpandedChange = { fwExp = !fwExp }) {
                    OutlinedTextField(value = finWh?.nameAr ?: "", onValueChange = {}, readOnly = true, label = { Text("مستودع التام") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(fwExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                    ExposedDropdownMenu(expanded = fwExp, onDismissRequest = { fwExp = false }) {
                        state.warehouses.forEach { w -> DropdownMenuItem(text = { Text(w.nameAr) }, onClick = { finWh = w; fwExp = false }) }
                    }
                }
                OutlinedTextField(value = qty, onValueChange = { qty = it }, label = { Text("الكمية المخططة") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("ملاحظات") })
            }
        },
        confirmButton = {
            Button(onClick = { if (bom != null && rawWh != null && finWh != null) onConfirm(bom!!.header.id, rawWh!!.id, finWh!!.id, state.costCenters.firstOrNull()?.id, qty, notes) }) { Text("إنشاء") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
private fun CompleteProductionDialog(onDismiss: () -> Unit, onConfirm: (String, String, String?) -> Unit) {
    var goodQty by remember { mutableStateOf("10") }
    var scrapQty by remember { mutableStateOf("0") }
    var overhead by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إتمام الإنتاج واستلام التام", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = goodQty, onValueChange = { goodQty = it }, label = { Text("الكمية الجيدة المنتجة") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(value = scrapQty, onValueChange = { scrapQty = it }, label = { Text("كمية الهالك / الفاقد") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(value = overhead, onValueChange = { overhead = it }, label = { Text("التكلفة الإضافية الفعلية (اختياري)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
        },
        confirmButton = { Button(onClick = { onConfirm(goodQty, scrapQty, overhead) }) { Text("إتمام وترحيل") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddFixedAssetDialog(
    state: BravoUiState,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, String, String, Int, DepreciationMethod, String, Long?, Boolean, Long?) -> Unit
) {
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("معدات وأجهزة") }
    var cost by remember { mutableStateOf("12000") }
    var salvage by remember { mutableStateOf("0") }
    var life by remember { mutableStateOf("36") }
    var method by remember { mutableStateOf(DepreciationMethod.STRAIGHT_LINE) }
    var mExp by remember { mutableStateOf(false) }
    var declRate by remember { mutableStateOf("20.00") }
    var postAcq by remember { mutableStateOf(true) }
    val bankAcc = state.accounts.firstOrNull { it.code == "110201" || it.code == "110101" }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تسجيل أصل ثابت جديد", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("رمز الأصل (مثل FA-01)") }, singleLine = true)
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم الأصل") }, singleLine = true)
                OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("التصنيف") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = cost, onValueChange = { cost = it }, label = { Text("التكلفة") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    OutlinedTextField(value = salvage, onValueChange = { salvage = it }, label = { Text("الخردة") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = life, onValueChange = { life = it }, label = { Text("العمر الإنتاجي (بالأشهر)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                ExposedDropdownMenuBox(expanded = mExp, onExpandedChange = { mExp = !mExp }) {
                    OutlinedTextField(value = method.labelAr, onValueChange = {}, readOnly = true, label = { Text("طريقة الإهلاك") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(mExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                    ExposedDropdownMenu(expanded = mExp, onDismissRequest = { mExp = false }) {
                        DepreciationMethod.entries.forEach { dm -> DropdownMenuItem(text = { Text(dm.labelAr) }, onClick = { method = dm; mExp = false }) }
                    }
                }
                if (method == DepreciationMethod.DECLINING_BALANCE) {
                    OutlinedTextField(value = declRate, onValueChange = { declRate = it }, label = { Text("نسبة الإهلاك المتناقص % سنوياً") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = postAcq, onCheckedChange = { postAcq = it })
                    Text("إثبات قيد الشراء في الأستاذ العام تلقائياً", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(code, name, category, cost, salvage, life.toIntOrNull() ?: 12, method, declRate, state.costCenters.firstOrNull()?.id, postAcq, bankAcc?.id) }) { Text("حفظ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
private fun RunDepDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val defaultKey = remember {
        val ym = DateUtils.formatDate(System.currentTimeMillis()).take(7)
        ym
    }
    var periodKey by remember { mutableStateOf(defaultKey) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تشغيل قيد الإهلاك الشهري", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("يمنع النظام تكرار إهلاك نفس الأصل في نفس الفترة ويقوم بترحيل قيد مجمع آلي.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(value = periodKey, onValueChange = { periodKey = it }, label = { Text("رمز الفترة (YYYY-MM)") }, singleLine = true)
            }
        },
        confirmButton = { Button(onClick = { onConfirm(periodKey) }) { Text("تشغيل وترحيل") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
private fun DisposeAssetDialog(state: BravoUiState, onDismiss: () -> Unit, onConfirm: (String, Long?) -> Unit) {
    var proceeds by remember { mutableStateOf("0") }
    val bankAcc = state.accounts.firstOrNull { it.code == "110201" || it.code == "110101" }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("بيع / استبعاد الأصل الثابت", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("سيتم إقفال التكلفة ومجمع الإهلاك وإثبات أرباح أو خسائر الاستبعاد في الأستاذ العام تلقائياً.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(value = proceeds, onValueChange = { proceeds = it }, label = { Text("قيمة البيع / التعويض") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
        },
        confirmButton = { Button(onClick = { onConfirm(proceeds, bankAcc?.id) }, colors = ButtonDefaults.buttonColors(containerColor = CrimsonAccent)) { Text("اعتماد الاستبعاد") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}
