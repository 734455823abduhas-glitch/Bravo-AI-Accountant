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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PrecisionManufacturing
import androidx.compose.material.icons.filled.Schema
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
import com.example.core.date.DateUtils
import com.example.core.decimal.DecimalMath
import com.example.data.local.enums.ItemType
import com.example.data.local.enums.ProductionStatus
import com.example.domain.engine.BomLineInput
import com.example.ui.components.BravoEmptyStateCard
import com.example.ui.components.BravoFullScreenScaffold
import com.example.ui.components.BravoSearchField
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

private enum class MfgSection(val labelAr: String) {
    ORDERS("أوامر التصنيع"),
    BOMS("قوائم المواد (BOM)")
}

@Composable
fun ManufacturingScreen(
    state: BravoUiState,
    onBack: () -> Unit,
    onOpenNewBom: () -> Unit,
    onOpenNewOrder: () -> Unit,
    onOpenOrderDetail: (Long) -> Unit,
    onReleaseOrder: (Long) -> Unit,
    onOpenCompleteOrder: (Long) -> Unit
) {
    var section by remember { mutableStateOf(MfgSection.ORDERS) }
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<ProductionStatus?>(null) }

    val ccy = state.activeCompany?.baseCurrencyCode ?: "SAR"
    val itemMap = remember(state.items) { state.items.associateBy { it.id } }
    val q = searchQuery.trim()

    val filteredOrders = remember(state.productionOrders, statusFilter, q, itemMap) {
        val byStatus = if (statusFilter == null) state.productionOrders else state.productionOrders.filter { it.status == statusFilter }
        if (q.isEmpty()) byStatus
        else byStatus.filter { ord ->
            val finName = itemMap[ord.finishedItemId]?.nameAr.orEmpty()
            ord.orderNumber.contains(q, true) || finName.contains(q, true) || ord.notes.contains(q, true)
        }
    }
    val filteredBoms = remember(state.boms, q, itemMap) {
        if (q.isEmpty()) state.boms
        else state.boms.filter { b ->
            val finName = itemMap[b.header.finishedItemId]?.nameAr.orEmpty()
            b.header.code.contains(q, true) || b.header.nameAr.contains(q, true) || finName.contains(q, true)
        }
    }

    BravoFullScreenScaffold(
        title = "التصنيع والإنتاج (WIP / BOM)",
        subtitle = "${state.productionOrders.size} أمر إنتاج • ${state.boms.size} قائمة مواد",
        onBack = onBack,
        actions = {
            IconButton(onClick = onOpenNewBom) {
                Icon(Icons.Default.Schema, contentDescription = "قائمة مواد جديدة")
            }
            IconButton(onClick = onOpenNewOrder) {
                Icon(Icons.Default.Add, contentDescription = "أمر تصنيع جديد")
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = if (section == MfgSection.BOMS) onOpenNewBom else onOpenNewOrder,
                containerColor = NavyPrimary,
                contentColor = PureWhite
            ) {
                Icon(Icons.Default.Add, contentDescription = "إضافة")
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
                placeholder = "بحث برقم الأمر أو المنتج أو وصفة التصنيع..."
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MfgSection.entries.forEach { sec ->
                    val cnt = if (sec == MfgSection.ORDERS) state.productionOrders.size else state.boms.size
                    FilterChip(
                        selected = section == sec,
                        onClick = { section = sec },
                        label = { Text("${sec.labelAr} ($cnt)") }
                    )
                }
            }

            if (section == MfgSection.ORDERS) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(selected = statusFilter == null, onClick = { statusFilter = null }, label = { Text("الكل") })
                    ProductionStatus.entries.forEach { st ->
                        FilterChip(selected = statusFilter == st, onClick = { statusFilter = st }, label = { Text(st.labelAr) })
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (section == MfgSection.ORDERS) {
                    if (filteredOrders.isEmpty()) {
                        item {
                            BravoEmptyStateCard(
                                icon = Icons.Default.PrecisionManufacturing,
                                title = "لا توجد أوامر تصنيع",
                                subtitle = "عرّف قائمة مواد (BOM) ثم أنشئ أمر تصنيع لمتابعة التشغيل والهالك"
                            )
                        }
                    } else {
                        items(filteredOrders, key = { "po_${it.id}" }) { ord ->
                            val finName = itemMap[ord.finishedItemId]?.nameAr ?: "منتج"
                            val pillColors = when (ord.status) {
                                ProductionStatus.DRAFT -> WarningAmberContainer to WarningAmber
                                ProductionStatus.RELEASED -> NavyContainer to NavyPrimary
                                ProductionStatus.COMPLETED -> BalancedGreenContainer to BalancedGreen
                                ProductionStatus.CANCELLED -> CrimsonContainer to CrimsonAccent
                            }
                            Card(
                                onClick = { onOpenOrderDetail(ord.id) },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("${ord.orderNumber} • $finName", fontWeight = FontWeight.Bold)
                                        StatusPill(ord.status.labelAr, pillColors.first, pillColors.second, compact = true)
                                    }
                                    Text(
                                        "مخطط: ${ord.plannedQty.toPlainString()} • إنتاج فعلي: ${ord.actualGoodQty.toPlainString()} • هالك: ${ord.scrapQty.toPlainString()}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        "إجمالي التكلفة: ${DecimalMath.formatMoney(ord.totalCostBase, 2, ccy)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = NavyPrimary
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (ord.status == ProductionStatus.DRAFT) {
                                            Button(onClick = { onReleaseOrder(ord.id) }, colors = ButtonDefaults.buttonColors(containerColor = CrimsonAccent)) {
                                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("إطلاق وصرف خامات")
                                            }
                                        } else if (ord.status == ProductionStatus.RELEASED) {
                                            Button(onClick = { onOpenCompleteOrder(ord.id) }, colors = ButtonDefaults.buttonColors(containerColor = BalancedGreen)) {
                                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("إتمام واستلام التام")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (filteredBoms.isEmpty()) {
                        item {
                            BravoEmptyStateCard(
                                icon = Icons.Default.Schema,
                                title = "لا توجد قوائم مواد (BOM)",
                                subtitle = "اضغط على أيقونة الإضافة لتعريف وصفة تصنيع ومكوناتها"
                            )
                        }
                    } else {
                        items(filteredBoms, key = { "bom_${it.header.id}" }) { bom ->
                            val finName = itemMap[bom.header.finishedItemId]?.nameAr ?: "منتج"
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("${bom.header.code} - ${bom.header.nameAr}", fontWeight = FontWeight.Bold)
                                        StatusPill("${bom.lines.size} خامات", NavyContainer, NavyPrimary, compact = true)
                                    }
                                    Text(
                                        "المنتج التام: $finName • حجم الدفعة: ${bom.header.standardBatchQty.toPlainString()} • تشغيل: ${DecimalMath.formatMoney(bom.header.standardOverheadBase, 2, ccy)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class BomDraftLine(val rawItemId: Long, val qty: String = "1", val scrap: String = "0")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BomFormScreen(
    state: BravoUiState,
    onBack: () -> Unit,
    onConfirm: (code: String, name: String, finishedItemId: Long, batchQty: String, overhead: String, lines: List<BomLineInput>) -> Unit
) {
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var finItem by remember { mutableStateOf(state.items.firstOrNull { it.itemType == ItemType.FINISHED_GOOD } ?: state.items.firstOrNull()) }
    var fExp by remember { mutableStateOf(false) }
    var batchQty by remember { mutableStateOf("1") }
    var overhead by remember { mutableStateOf("0") }
    val lines = remember { mutableStateListOf(BomDraftLine(state.items.firstOrNull { it.itemType == ItemType.RAW_MATERIAL }?.id ?: state.items.firstOrNull()?.id ?: 0L)) }

    BravoFullScreenScaffold(
        title = "إنشاء قائمة مواد (BOM)",
        subtitle = "تحديد المنتج التام والخامات المطلوبة والهالك المعياري",
        onBack = onBack,
        bottomBar = {
            Surface(tonalElevation = 3.dp, shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("إلغاء") }
                    Button(
                        onClick = {
                            finItem?.let {
                                onConfirm(code, name, it.id, batchQty, overhead, lines.map { l -> BomLineInput(l.rawItemId, DecimalMath.parseOrZero(l.qty), DecimalMath.parseOrZero(l.scrap)) })
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = PureWhite),
                        modifier = Modifier.weight(1.4f)
                    ) { Text("حفظ قائمة المواد", fontWeight = FontWeight.Bold) }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("رمز BOM") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم الوصفة") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            ExposedDropdownMenuBox(expanded = fExp, onExpandedChange = { fExp = !fExp }) {
                OutlinedTextField(value = finItem?.nameAr ?: "", onValueChange = {}, readOnly = true, label = { Text("المنتج التام") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(fExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                ExposedDropdownMenu(expanded = fExp, onDismissRequest = { fExp = false }) {
                    state.items.forEach { i -> DropdownMenuItem(text = { Text("${i.sku} - ${i.nameAr}") }, onClick = { finItem = i; fExp = false }) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = batchQty, onValueChange = { batchQty = it }, label = { Text("حجم الدفعة") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = overhead, onValueChange = { overhead = it }, label = { Text("تكاليف تشغيل مباشرة") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
            }
            HorizontalDivider()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("المواد الخام المطلوبة (${lines.size})", fontWeight = FontWeight.Bold)
                TextButton(onClick = { state.items.firstOrNull()?.let { lines.add(BomDraftLine(it.id)) } }) { Text("+ إضافة مادة خام") }
            }
            lines.forEachIndexed { idx, row ->
                var rExp by remember { mutableStateOf(false) }
                val rawObj = state.items.firstOrNull { it.id == row.rawItemId }
                Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("مادة خام #${idx + 1}", fontWeight = FontWeight.SemiBold)
                            if (lines.size > 1) {
                                IconButton(onClick = { lines.removeAt(idx) }) { Icon(Icons.Default.Delete, contentDescription = "حذف", tint = CrimsonAccent) }
                            }
                        }
                        ExposedDropdownMenuBox(expanded = rExp, onExpandedChange = { rExp = !rExp }) {
                            OutlinedTextField(value = rawObj?.nameAr ?: "", onValueChange = {}, readOnly = true, label = { Text("الخامة") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(rExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                            ExposedDropdownMenu(expanded = rExp, onDismissRequest = { rExp = false }) {
                                state.items.forEach { itObj -> DropdownMenuItem(text = { Text("${itObj.sku} - ${itObj.nameAr}") }, onClick = { lines[idx] = row.copy(rawItemId = itObj.id); rExp = false }) }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = row.qty, onValueChange = { lines[idx] = row.copy(qty = it) }, label = { Text("الكمية") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = row.scrap, onValueChange = { lines[idx] = row.copy(scrap = it) }, label = { Text("نسبة هالك %") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductionOrderFormScreen(
    state: BravoUiState,
    onBack: () -> Unit,
    onConfirm: (bomId: Long, rawWhId: Long, finWhId: Long, costCenterId: Long?, qty: String, notes: String) -> Unit
) {
    var bom by remember { mutableStateOf(state.boms.firstOrNull()) }
    var bExp by remember { mutableStateOf(false) }
    var rawWh by remember { mutableStateOf(state.warehouses.lastOrNull()) }
    var rwExp by remember { mutableStateOf(false) }
    var finWh by remember { mutableStateOf(state.warehouses.firstOrNull()) }
    var fwExp by remember { mutableStateOf(false) }
    var costCenter by remember { mutableStateOf(state.costCenters.firstOrNull()) }
    var ccExp by remember { mutableStateOf(false) }
    var qty by remember { mutableStateOf("10") }
    var notes by remember { mutableStateOf("") }

    BravoFullScreenScaffold(
        title = "أمر تصنيع جديد",
        subtitle = "تخطيط الكمية والمستودعات ومركز التكلفة",
        onBack = onBack,
        bottomBar = {
            Surface(tonalElevation = 3.dp, shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("إلغاء") }
                    Button(
                        onClick = { if (bom != null && rawWh != null && finWh != null) onConfirm(bom!!.header.id, rawWh!!.id, finWh!!.id, costCenter?.id, qty, notes) },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = PureWhite),
                        modifier = Modifier.weight(1.4f)
                    ) { Text("إنشاء أمر التصنيع", fontWeight = FontWeight.Bold) }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ExposedDropdownMenuBox(expanded = bExp, onExpandedChange = { bExp = !bExp }) {
                OutlinedTextField(value = bom?.header?.nameAr ?: "اختر BOM", onValueChange = {}, readOnly = true, label = { Text("قائمة المواد (BOM)") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(bExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                ExposedDropdownMenu(expanded = bExp, onDismissRequest = { bExp = false }) {
                    state.boms.forEach { b -> DropdownMenuItem(text = { Text("${b.header.code} - ${b.header.nameAr}") }, onClick = { bom = b; bExp = false }) }
                }
            }
            ExposedDropdownMenuBox(expanded = rwExp, onExpandedChange = { rwExp = !rwExp }) {
                OutlinedTextField(value = rawWh?.nameAr ?: "", onValueChange = {}, readOnly = true, label = { Text("مستودع صرف الخامات") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(rwExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                ExposedDropdownMenu(expanded = rwExp, onDismissRequest = { rwExp = false }) {
                    state.warehouses.forEach { w -> DropdownMenuItem(text = { Text(w.nameAr) }, onClick = { rawWh = w; rwExp = false }) }
                }
            }
            ExposedDropdownMenuBox(expanded = fwExp, onExpandedChange = { fwExp = !fwExp }) {
                OutlinedTextField(value = finWh?.nameAr ?: "", onValueChange = {}, readOnly = true, label = { Text("مستودع استلام المنتج التام") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(fwExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                ExposedDropdownMenu(expanded = fwExp, onDismissRequest = { fwExp = false }) {
                    state.warehouses.forEach { w -> DropdownMenuItem(text = { Text(w.nameAr) }, onClick = { finWh = w; fwExp = false }) }
                }
            }
            ExposedDropdownMenuBox(expanded = ccExp, onExpandedChange = { ccExp = !ccExp }) {
                OutlinedTextField(value = costCenter?.nameAr ?: "بدون مركز تكلفة", onValueChange = {}, readOnly = true, label = { Text("مركز التكلفة") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(ccExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                ExposedDropdownMenu(expanded = ccExp, onDismissRequest = { ccExp = false }) {
                    DropdownMenuItem(text = { Text("بدون") }, onClick = { costCenter = null; ccExp = false })
                    state.costCenters.forEach { cc -> DropdownMenuItem(text = { Text(cc.nameAr) }, onClick = { costCenter = cc; ccExp = false }) }
                }
            }
            OutlinedTextField(value = qty, onValueChange = { qty = it }, label = { Text("الكمية المخططة") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("ملاحظات التشغيل") }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun CompleteProductionScreen(
    state: BravoUiState,
    orderId: Long,
    onBack: () -> Unit,
    onConfirm: (orderId: Long, goodQty: String, scrapQty: String, overhead: String?) -> Unit
) {
    val order = remember(state.productionOrders, orderId) { state.productionOrders.firstOrNull { it.id == orderId } }
    var goodQty by remember(order) { mutableStateOf(order?.plannedQty?.toPlainString() ?: "10") }
    var scrapQty by remember { mutableStateOf("0") }
    var overhead by remember { mutableStateOf("") }

    BravoFullScreenScaffold(
        title = "إتمام الإنتاج واستلام التام",
        subtitle = order?.orderNumber,
        onBack = onBack,
        bottomBar = {
            Surface(tonalElevation = 3.dp, shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("إلغاء") }
                    Button(
                        onClick = { onConfirm(orderId, goodQty, scrapQty, overhead.takeIf { it.isNotBlank() }) },
                        colors = ButtonDefaults.buttonColors(containerColor = BalancedGreen, contentColor = PureWhite),
                        modifier = Modifier.weight(1.4f)
                    ) { Text("إتمام وترحيل للأستاذ", fontWeight = FontWeight.Bold) }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (order != null) {
                Card(colors = CardDefaults.cardColors(containerColor = NavyContainer.copy(alpha = 0.4f)), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("أمر التصنيع: ${order.orderNumber}", fontWeight = FontWeight.Bold)
                        Text("الكمية المخططة: ${order.plannedQty.toPlainString()} • تكلفة الخامات المصروفة: ${order.materialCostBase.toPlainString()}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            OutlinedTextField(value = goodQty, onValueChange = { goodQty = it }, label = { Text("الكمية الجيدة المنتجة") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = scrapQty, onValueChange = { scrapQty = it }, label = { Text("كمية الهالك / الفاقد") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = overhead, onValueChange = { overhead = it }, label = { Text("التكلفة الإضافية الفعلية (اختياري)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun ProductionOrderDetailScreen(
    state: BravoUiState,
    orderId: Long,
    onBack: () -> Unit,
    onReleaseOrder: (Long) -> Unit,
    onOpenCompleteOrder: (Long) -> Unit
) {
    val order = remember(state.productionOrders, orderId) { state.productionOrders.firstOrNull { it.id == orderId } }
    val bom = remember(state.boms, order) { state.boms.firstOrNull { it.header.id == order?.bomId } }
    val itemMap = remember(state.items) { state.items.associateBy { it.id } }
    val whMap = remember(state.warehouses) { state.warehouses.associateBy { it.id } }
    val ccy = state.activeCompany?.baseCurrencyCode ?: "SAR"

    BravoFullScreenScaffold(
        title = order?.orderNumber ?: "تفاصيل أمر التصنيع",
        subtitle = order?.let { "${it.status.labelAr} • ${DateUtils.formatDate(it.orderDate)}" },
        onBack = onBack
    ) { innerPadding ->
        if (order == null) {
            Column(Modifier.fillMaxSize().padding(innerPadding).padding(16.dp)) {
                Text("تعذر العثور على أمر التصنيع", color = MaterialTheme.colorScheme.error)
            }
            return@BravoFullScreenScaffold
        }

        val finName = itemMap[order.finishedItemId]?.nameAr ?: "منتج تام"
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
                            Text(order.orderNumber, fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold, color = NavyPrimary)
                            StatusPill(order.status.labelAr, NavyContainer, NavyPrimary)
                        }
                        Text("المنتج التام: $finName", fontWeight = FontWeight.Bold)
                        HorizontalDivider()
                        Text("مستودع الخامات: ${whMap[order.rawWarehouseId]?.nameAr ?: "-"} • مستودع التام: ${whMap[order.finishedWarehouseId]?.nameAr ?: "-"}", style = MaterialTheme.typography.bodySmall)
                        Text("مخطط: ${order.plannedQty.toPlainString()} • إنتاج جيد: ${order.actualGoodQty.toPlainString()} • هالك: ${order.scrapQty.toPlainString()}", style = MaterialTheme.typography.bodySmall)
                        Text("تكلفة الخامات: ${DecimalMath.formatMoney(order.materialCostBase, 2, ccy)} • التشغيل: ${DecimalMath.formatMoney(order.overheadCostBase, 2, ccy)}", style = MaterialTheme.typography.bodySmall)
                        Text("الإجمالي: ${DecimalMath.formatMoney(order.totalCostBase, 2, ccy)}", fontWeight = FontWeight.Bold, color = BalancedGreen)
                    }
                }
            }

            if (order.status == ProductionStatus.DRAFT || order.status == ProductionStatus.RELEASED) {
                item {
                    if (order.status == ProductionStatus.DRAFT) {
                        Button(
                            onClick = { onReleaseOrder(order.id) },
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonAccent, contentColor = PureWhite),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("إطلاق الأمر وصرف الخامات لحساب التشغيل", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Button(
                            onClick = { onOpenCompleteOrder(order.id) },
                            colors = ButtonDefaults.buttonColors(containerColor = BalancedGreen, contentColor = PureWhite),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("إتمام الإنتاج واستلام المنتج التام", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (bom != null) {
                item { SectionHeader(title = "مكونات قائمة المواد: ${bom.header.nameAr}") }
                items(bom.lines, key = { "bl_${it.id}" }) { bl ->
                    val raw = itemMap[bl.rawItemId]
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(raw?.nameAr ?: "خامة", fontWeight = FontWeight.SemiBold)
                            Text("${bl.quantityPerBatch.toPlainString()} ${raw?.baseUnit ?: ""} (هالك ${bl.scrapAllowancePercent.toPlainString()}%)", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}
