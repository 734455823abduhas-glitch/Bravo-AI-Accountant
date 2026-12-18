package com.example.ui.screens.inventory

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Warehouse
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.data.local.enums.ItemType
import com.example.ui.components.BravoEmptyStateCard
import com.example.ui.components.BravoFullScreenScaffold
import com.example.ui.components.BravoSearchField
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
import com.example.ui.theme.PureWhite
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import com.example.ui.viewmodel.BravoUiState

private enum class InventoryViewTab(val labelAr: String) {
    STOCKS("الأرصدة الحالية"),
    ITEMS("دليل الأصناف"),
    WAREHOUSES("المستودعات"),
    MOVEMENTS("سجل الحركات")
}

@Composable
fun InventoryScreen(
    state: BravoUiState,
    onBack: () -> Unit,
    onOpenNewWarehouse: () -> Unit,
    onOpenNewItem: () -> Unit,
    onOpenTransfer: () -> Unit,
    onOpenAdjustment: () -> Unit,
    onOpenItemDetail: (Long) -> Unit
) {
    var activeTab by remember { mutableStateOf(InventoryViewTab.STOCKS) }
    var searchQuery by remember { mutableStateOf("") }

    val ccy = state.activeCompany?.baseCurrencyCode ?: "SAR"
    val whMap = remember(state.warehouses) { state.warehouses.associateBy { it.id } }
    val itemMap = remember(state.items) { state.items.associateBy { it.id } }
    val totalValuation = remember(state.stocks) { DecimalMath.sum(state.stocks.map { it.totalValueBase }) }

    val q = searchQuery.trim()
    val filteredStocks = remember(state.stocks, q, itemMap, whMap) {
        if (q.isEmpty()) state.stocks
        else state.stocks.filter { st ->
            val it = itemMap[st.itemId]
            val wh = whMap[st.warehouseId]
            (it?.nameAr?.contains(q, true) == true) ||
                (it?.sku?.contains(q, true) == true) ||
                (wh?.nameAr?.contains(q, true) == true)
        }
    }
    val filteredItems = remember(state.items, q) {
        if (q.isEmpty()) state.items
        else state.items.filter { it.sku.contains(q, true) || it.nameAr.contains(q, true) }
    }
    val filteredWarehouses = remember(state.warehouses, q) {
        if (q.isEmpty()) state.warehouses
        else state.warehouses.filter { it.code.contains(q, true) || it.nameAr.contains(q, true) }
    }
    val filteredMovements = remember(state.movements, q, itemMap, whMap) {
        if (q.isEmpty()) state.movements
        else state.movements.filter { mv ->
            val it = itemMap[mv.itemId]
            val wh = whMap[mv.warehouseId]
            (it?.nameAr?.contains(q, true) == true) ||
                (wh?.nameAr?.contains(q, true) == true) ||
                mv.notes.contains(q, true)
        }
    }

    BravoFullScreenScaffold(
        title = "المخزون والمستودعات",
        subtitle = "${state.items.size} صنف • ${state.warehouses.size} مستودع • القيمة: ${DecimalMath.formatMoney(totalValuation, 2, ccy)}",
        onBack = onBack,
        actions = {
            IconButton(onClick = onOpenNewWarehouse) {
                Icon(Icons.Default.AddBusiness, contentDescription = "إضافة مستودع")
            }
            IconButton(onClick = onOpenNewItem) {
                Icon(Icons.Default.Add, contentDescription = "إضافة صنف")
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onOpenNewItem,
                containerColor = NavyPrimary,
                contentColor = PureWhite
            ) {
                Icon(Icons.Default.Add, contentDescription = "إضافة صنف")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BravoSearchField(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                placeholder = "بحث باسم الصنف أو SKU أو المستودع..."
            )

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                InventoryViewTab.entries.forEach { tab ->
                    val count = when (tab) {
                        InventoryViewTab.STOCKS -> state.stocks.size
                        InventoryViewTab.ITEMS -> state.items.size
                        InventoryViewTab.WAREHOUSES -> state.warehouses.size
                        InventoryViewTab.MOVEMENTS -> state.movements.size
                    }
                    FilterChip(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        label = { Text("${tab.labelAr} ($count)") }
                    )
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpenTransfer, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.CompareArrows, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("تحويل بين مستودعات")
                }
                OutlinedButton(onClick = onOpenAdjustment, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("تسوية جرد فعلي")
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "نظام الجرد المستمر (المتوسط المرجح)",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    val negAllowed = state.companySetting?.allowNegativeStock == true
                    StatusPill(
                        label = if (negAllowed) "السالب مسموح" else "منع السالب مفعّل",
                        containerColor = if (negAllowed) WarningAmberContainer else BalancedGreenContainer,
                        contentColor = if (negAllowed) WarningAmber else BalancedGreen,
                        compact = true
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (activeTab) {
                    InventoryViewTab.STOCKS -> {
                        if (filteredStocks.isEmpty()) {
                            item {
                                BravoEmptyStateCard(
                                    icon = Icons.Default.Inventory2,
                                    title = "لا توجد أرصدة مخزنية مطابقة",
                                    subtitle = "أضف أصنافاً ومستودعات أو سجّل فواتير شراء لتظهر الأرصدة هنا"
                                )
                            }
                        } else {
                            items(filteredStocks, key = { "st_${it.id}" }) { st ->
                                val item = itemMap[st.itemId]
                                val wh = whMap[st.warehouseId]
                                val isLow = item != null && st.quantityOnHand <= item.reorderLevel
                                Card(
                                    onClick = { onOpenItemDetail(st.itemId) },
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, if (isLow) WarningAmber else MaterialTheme.colorScheme.outline),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text("${item?.sku ?: ""} - ${item?.nameAr ?: "صنف"}", fontWeight = FontWeight.Bold)
                                            Text(
                                                "${wh?.nameAr ?: ""} • ${item?.itemType?.labelAr ?: ""} • متوسط التكلفة: ${st.weightedAvgCostBase.toPlainString()}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (isLow) {
                                                Text("تحت حد إعادة الطلب (${item?.reorderLevel?.toPlainString()})", style = MaterialTheme.typography.labelSmall, color = WarningAmber, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text("${st.quantityOnHand.toPlainString()} ${item?.baseUnit ?: ""}", fontWeight = FontWeight.Bold, color = NavyPrimary)
                                            MonoAmountText(st.totalValueBase, ccy, fontSize = 12.sp, color = BalancedGreen)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    InventoryViewTab.ITEMS -> {
                        if (filteredItems.isEmpty()) {
                            item {
                                BravoEmptyStateCard(
                                    icon = Icons.Default.Inventory2,
                                    title = "لا توجد أصناف مطابقة",
                                    subtitle = "اضغط على (+) لتعريف صنف مخزني أو خدمي جديد"
                                )
                            }
                        } else {
                            items(filteredItems, key = { "it_${it.id}" }) { item ->
                                val itemQty = state.stocks.filter { it.itemId == item.id }.fold(DecimalMath.ZERO) { acc, s -> acc.add(s.quantityOnHand) }
                                Card(
                                    onClick = { onOpenItemDetail(item.id) },
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text("${item.sku} - ${item.nameAr}", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                            StatusPill(item.itemType.labelAr, NavyContainer, NavyPrimary, compact = true)
                                        }
                                        Text(
                                            "البيع: ${DecimalMath.formatMoney(item.salePriceBase, 2, ccy)} • التكلفة القياسية: ${DecimalMath.formatMoney(item.standardCostBase, 2, ccy)} • المتوفر: ${itemQty.toPlainString()} ${item.baseUnit}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    InventoryViewTab.WAREHOUSES -> {
                        if (filteredWarehouses.isEmpty()) {
                            item {
                                BravoEmptyStateCard(
                                    icon = Icons.Default.Warehouse,
                                    title = "لا توجد مستودعات مطابقة",
                                    subtitle = "أضف مستودعاً جديداً واربطه بحسابات المخزون والتكلفة"
                                )
                            }
                        } else {
                            items(filteredWarehouses, key = { "wh_${it.id}" }) { wh ->
                                val whValue = DecimalMath.sum(state.stocks.filter { it.warehouseId == wh.id }.map { it.totalValueBase })
                                val whCount = state.stocks.count { it.warehouseId == wh.id }
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${wh.code} - ${wh.nameAr}", fontWeight = FontWeight.Bold)
                                            Text("$whCount سطر مخزون", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        MonoAmountText(whValue, ccy, color = BalancedGreen)
                                    }
                                }
                            }
                        }
                    }

                    InventoryViewTab.MOVEMENTS -> {
                        if (filteredMovements.isEmpty()) {
                            item {
                                BravoEmptyStateCard(
                                    icon = Icons.Default.CompareArrows,
                                    title = "لا توجد حركات مخزنية",
                                    subtitle = "تُسجّل الحركات تلقائياً عند الفواتير والتحويلات والتسويات والتصنيع"
                                )
                            }
                        } else {
                            items(filteredMovements, key = { "mv_${it.id}" }) { mv ->
                                val item = itemMap[mv.itemId]
                                val wh = whMap[mv.warehouseId]
                                val isIn = DecimalMath.isPositive(mv.quantityDelta)
                                val qtyInStr = if (isIn) mv.quantityDelta.toPlainString() else "0"
                                val qtyOutStr = if (mv.quantityDelta.signum() < 0) mv.quantityDelta.abs().toPlainString() else "0"
                                Card(
                                    onClick = { onOpenItemDetail(mv.itemId) },
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text("${item?.nameAr ?: "صنف"} • ${wh?.nameAr ?: ""}", fontWeight = FontWeight.Bold)
                                            StatusPill(
                                                label = mv.movementType.labelAr,
                                                containerColor = if (isIn) BalancedGreenContainer else CrimsonContainer,
                                                contentColor = if (isIn) BalancedGreen else CrimsonAccent,
                                                compact = true
                                            )
                                        }
                                        Text(
                                            "${DateUtils.formatDateTime(mv.movementDate)} • وارد: $qtyInStr • صادر: $qtyOutStr • تكلفة الوحدة: ${mv.unitCostBase.toPlainString()}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (mv.notes.isNotBlank()) {
                                            Text(mv.notes, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WarehouseFormScreen(
    state: BravoUiState,
    onBack: () -> Unit,
    onConfirm: (code: String, name: String, invAccountId: Long, cogsAccountId: Long) -> Unit
) {
    val invAccs = remember(state.accounts) { state.accounts.filter { it.isPostable && it.accountType == AccountType.ASSET } }
    val cogsAccs = remember(state.accounts) { state.accounts.filter { it.isPostable && (it.accountType == AccountType.COST_OF_SALES || it.accountType == AccountType.EXPENSE) } }
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var invAcc by remember { mutableStateOf(invAccs.firstOrNull { it.code.startsWith("1104") } ?: invAccs.firstOrNull()) }
    var cogsAcc by remember { mutableStateOf(cogsAccs.firstOrNull { it.code == "5101" } ?: cogsAccs.firstOrNull()) }
    var iExp by remember { mutableStateOf(false) }
    var cExp by remember { mutableStateOf(false) }

    BravoFullScreenScaffold(
        title = "إضافة مستودع جديد",
        subtitle = "ربط المستودع بحسابي المخزون وتكلفة المبيعات",
        onBack = onBack,
        bottomBar = {
            Surface(tonalElevation = 3.dp, shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("إلغاء") }
                    Button(
                        onClick = { if (invAcc != null && cogsAcc != null) onConfirm(code, name, invAcc!!.id, cogsAcc!!.id) },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = PureWhite),
                        modifier = Modifier.weight(1.4f)
                    ) { Text("حفظ المستودع", fontWeight = FontWeight.Bold) }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("رمز المستودع (مثل WH-02)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم المستودع") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            ExposedDropdownMenuBox(expanded = iExp, onExpandedChange = { iExp = !iExp }) {
                OutlinedTextField(
                    value = invAcc?.let { "${it.code} - ${it.nameAr}" } ?: "",
                    onValueChange = {}, readOnly = true, label = { Text("حساب المخزون بالأستاذ العام") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(iExp) },
                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                )
                ExposedDropdownMenu(expanded = iExp, onDismissRequest = { iExp = false }) {
                    invAccs.forEach { a -> DropdownMenuItem(text = { Text("${a.code} - ${a.nameAr}") }, onClick = { invAcc = a; iExp = false }) }
                }
            }
            ExposedDropdownMenuBox(expanded = cExp, onExpandedChange = { cExp = !cExp }) {
                OutlinedTextField(
                    value = cogsAcc?.let { "${it.code} - ${it.nameAr}" } ?: "",
                    onValueChange = {}, readOnly = true, label = { Text("حساب تكلفة المبيعات") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(cExp) },
                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                )
                ExposedDropdownMenu(expanded = cExp, onDismissRequest = { cExp = false }) {
                    cogsAccs.forEach { a -> DropdownMenuItem(text = { Text("${a.code} - ${a.nameAr}") }, onClick = { cogsAcc = a; cExp = false }) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InventoryItemFormScreen(
    onBack: () -> Unit,
    onConfirm: (String, String, ItemType, String, String?, String, String, String, String) -> Unit
) {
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

    BravoFullScreenScaffold(
        title = "تعريف صنف مخزني / خدمي",
        subtitle = "وحدات القياس والتسعير والتكلفة المبدئية",
        onBack = onBack,
        bottomBar = {
            Surface(tonalElevation = 3.dp, shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("إلغاء") }
                    Button(
                        onClick = { onConfirm(sku, name, type, unit, altUnit, altFactor, salePrice, stdCost, reorder) },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = PureWhite),
                        modifier = Modifier.weight(1.4f)
                    ) { Text("حفظ الصنف", fontWeight = FontWeight.Bold) }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(value = sku, onValueChange = { sku = it }, label = { Text("رمز SKU") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم الصنف") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            ExposedDropdownMenuBox(expanded = exp, onExpandedChange = { exp = !exp }) {
                OutlinedTextField(
                    value = type.labelAr, onValueChange = {}, readOnly = true, label = { Text("النوع") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(exp) },
                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                )
                ExposedDropdownMenu(expanded = exp, onDismissRequest = { exp = false }) {
                    ItemType.entries.forEach { t -> DropdownMenuItem(text = { Text(t.labelAr) }, onClick = { type = t; exp = false }) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text("الوحدة الأساسية") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = altUnit, onValueChange = { altUnit = it }, label = { Text("وحدة بديلة (اختياري)") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            if (altUnit.isNotBlank()) {
                OutlinedTextField(
                    value = altFactor, onValueChange = { altFactor = it }, label = { Text("معامل التحويل") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth()
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = salePrice, onValueChange = { salePrice = it }, label = { Text("سعر البيع") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = stdCost, onValueChange = { stdCost = it }, label = { Text("التكلفة المبدئية") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(value = reorder, onValueChange = { reorder = it }, label = { Text("حد إعادة الطلب") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockTransferScreen(
    state: BravoUiState,
    onBack: () -> Unit,
    onConfirm: (fromWhId: Long, toWhId: Long, itemId: Long, qty: String, notes: String) -> Unit
) {
    var fromWh by remember { mutableStateOf(state.warehouses.firstOrNull()) }
    var toWh by remember { mutableStateOf(state.warehouses.getOrNull(1) ?: state.warehouses.firstOrNull()) }
    var item by remember { mutableStateOf(state.items.firstOrNull()) }
    var fExp by remember { mutableStateOf(false) }
    var tExp by remember { mutableStateOf(false) }
    var iExp by remember { mutableStateOf(false) }
    var qty by remember { mutableStateOf("1") }
    var notes by remember { mutableStateOf("") }

    BravoFullScreenScaffold(
        title = "تحويل مخزني بين المستودعات",
        subtitle = "نقل كمية بتكلفتها المرجحة وترحيل قيد التحويل",
        onBack = onBack,
        bottomBar = {
            Surface(tonalElevation = 3.dp, shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("إلغاء") }
                    Button(
                        onClick = { if (fromWh != null && toWh != null && item != null) onConfirm(fromWh!!.id, toWh!!.id, item!!.id, qty, notes) },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = PureWhite),
                        modifier = Modifier.weight(1.4f)
                    ) { Text("تنفيذ التحويل", fontWeight = FontWeight.Bold) }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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
                    state.items.forEach { i -> DropdownMenuItem(text = { Text("${i.sku} - ${i.nameAr}") }, onClick = { item = i; iExp = false }) }
                }
            }
            OutlinedTextField(value = qty, onValueChange = { qty = it }, label = { Text("الكمية") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("ملاحظات التحويل") }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockAdjustmentScreen(
    state: BravoUiState,
    onBack: () -> Unit,
    onConfirm: (whId: Long, itemId: Long, countedQty: String, unitCost: String?, notes: String) -> Unit
) {
    var wh by remember { mutableStateOf(state.warehouses.firstOrNull()) }
    var item by remember { mutableStateOf(state.items.firstOrNull()) }
    var wExp by remember { mutableStateOf(false) }
    var iExp by remember { mutableStateOf(false) }
    var countedQty by remember { mutableStateOf("0") }
    var unitCost by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    val bookStock = remember(state.stocks, wh, item) {
        state.stocks.firstOrNull { it.warehouseId == wh?.id && it.itemId == item?.id }
    }

    BravoFullScreenScaffold(
        title = "تسوية جرد مخزني فعلي",
        subtitle = "احتساب فروقات الجرد وترحيلها تلقائياً للأستاذ",
        onBack = onBack,
        bottomBar = {
            Surface(tonalElevation = 3.dp, shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("إلغاء") }
                    Button(
                        onClick = { if (wh != null && item != null) onConfirm(wh!!.id, item!!.id, countedQty, unitCost, notes) },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = PureWhite),
                        modifier = Modifier.weight(1.4f)
                    ) { Text("ترحيل التسوية", fontWeight = FontWeight.Bold) }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ExposedDropdownMenuBox(expanded = wExp, onExpandedChange = { wExp = !wExp }) {
                OutlinedTextField(value = wh?.nameAr ?: "", onValueChange = {}, readOnly = true, label = { Text("المستودع") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(wExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                ExposedDropdownMenu(expanded = wExp, onDismissRequest = { wExp = false }) {
                    state.warehouses.forEach { w -> DropdownMenuItem(text = { Text(w.nameAr) }, onClick = { wh = w; wExp = false }) }
                }
            }
            ExposedDropdownMenuBox(expanded = iExp, onExpandedChange = { iExp = !iExp }) {
                OutlinedTextField(value = item?.nameAr ?: "", onValueChange = {}, readOnly = true, label = { Text("الصنف") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(iExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                ExposedDropdownMenu(expanded = iExp, onDismissRequest = { iExp = false }) {
                    state.items.forEach { i -> DropdownMenuItem(text = { Text("${i.sku} - ${i.nameAr}") }, onClick = { item = i; iExp = false }) }
                }
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = NavyContainer.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("الرصيد الدفتري الحالي:", fontWeight = FontWeight.SemiBold)
                    Text("${(bookStock?.quantityOnHand ?: DecimalMath.ZERO).toPlainString()} ${item?.baseUnit ?: ""}", fontWeight = FontWeight.Bold, color = NavyPrimary)
                }
            }
            OutlinedTextField(value = countedQty, onValueChange = { countedQty = it }, label = { Text("الكمية الفعلية بالجرد") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = unitCost, onValueChange = { unitCost = it }, label = { Text("تكلفة الوحدة للزيادة (اختياري)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("سبب التسوية") }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun ItemDetailScreen(
    state: BravoUiState,
    itemId: Long,
    onBack: () -> Unit,
    onOpenTransfer: () -> Unit,
    onOpenAdjustment: () -> Unit
) {
    val item = remember(state.items, itemId) { state.items.firstOrNull { it.id == itemId } }
    val itemStocks = remember(state.stocks, itemId) { state.stocks.filter { it.itemId == itemId } }
    val itemMovements = remember(state.movements, itemId) { state.movements.filter { it.itemId == itemId } }
    val whMap = remember(state.warehouses) { state.warehouses.associateBy { it.id } }
    val ccy = state.activeCompany?.baseCurrencyCode ?: "SAR"

    BravoFullScreenScaffold(
        title = item?.nameAr ?: "بطاقة الصنف",
        subtitle = item?.let { "${it.sku} • ${it.itemType.labelAr}" },
        onBack = onBack
    ) { innerPadding ->
        if (item == null) {
            Column(Modifier.fillMaxSize().padding(innerPadding).padding(16.dp)) {
                Text("تعذر العثور على الصنف المطلوب", color = MaterialTheme.colorScheme.error)
            }
            return@BravoFullScreenScaffold
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(item.sku, fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold, color = NavyPrimary)
                            StatusPill(item.itemType.labelAr, NavyContainer, NavyPrimary)
                        }
                        Text(item.nameAr, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        HorizontalDivider()
                        Text("سعر البيع: ${DecimalMath.formatMoney(item.salePriceBase, 2, ccy)} • التكلفة القياسية: ${DecimalMath.formatMoney(item.standardCostBase, 2, ccy)}", style = MaterialTheme.typography.bodySmall)
                        Text(
                            "الوحدة الأساسية: ${item.baseUnit}${item.altUnit?.let { " • البديلة: $it (${item.altUnitFactor.toPlainString()})" } ?: ""} • حد إعادة الطلب: ${item.reorderLevel.toPlainString()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onOpenTransfer, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.CompareArrows, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("تحويل كمية")
                    }
                    Button(onClick = onOpenAdjustment, colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary), modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("تسوية جرد")
                    }
                }
            }

            item { SectionHeader(title = "الأرصدة بالمستودعات (${itemStocks.size})") }
            items(itemStocks, key = { "is_${it.id}" }) { st ->
                val wh = whMap[st.warehouseId]
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(wh?.nameAr ?: "مستودع", fontWeight = FontWeight.Bold)
                            Text("المتوسط المرجح: ${st.weightedAvgCostBase.toPlainString()}", style = MaterialTheme.typography.bodySmall)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${st.quantityOnHand.toPlainString()} ${item.baseUnit}", fontWeight = FontWeight.Bold, color = NavyPrimary)
                            MonoAmountText(st.totalValueBase, ccy, fontSize = 12.sp, color = BalancedGreen)
                        }
                    }
                }
            }

            item { SectionHeader(title = "حركات الصنف (${itemMovements.size})") }
            items(itemMovements, key = { "imv_${it.id}" }) { mv ->
                val wh = whMap[mv.warehouseId]
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${mv.movementType.labelAr} • ${wh?.nameAr ?: ""}", fontWeight = FontWeight.Bold)
                            Text(DateUtils.formatDate(mv.movementDate), style = MaterialTheme.typography.labelSmall)
                        }
                        val qtyInStr = if (DecimalMath.isPositive(mv.quantityDelta)) mv.quantityDelta.toPlainString() else "0"
                        val qtyOutStr = if (mv.quantityDelta.signum() < 0) mv.quantityDelta.abs().toPlainString() else "0"
                        Text("وارد: $qtyInStr • صادر: $qtyOutStr • التكلفة: ${mv.totalCostBase.toPlainString()}", style = MaterialTheme.typography.bodySmall)
                        if (mv.notes.isNotBlank()) Text(mv.notes, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
