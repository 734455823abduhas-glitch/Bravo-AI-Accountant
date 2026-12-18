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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Calculate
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
import com.example.data.local.enums.DepreciationMethod
import com.example.data.local.enums.FixedAssetStatus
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
import com.example.ui.viewmodel.BravoUiState

@Composable
fun FixedAssetsScreen(
    state: BravoUiState,
    onBack: () -> Unit,
    onOpenNewAsset: () -> Unit,
    onOpenRunDepreciation: () -> Unit,
    onOpenDisposeAsset: (Long) -> Unit,
    onOpenAssetDetail: (Long) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<FixedAssetStatus?>(null) }

    val ccy = state.activeCompany?.baseCurrencyCode ?: "SAR"
    val totalNbv = remember(state.fixedAssets) {
        DecimalMath.sum(state.fixedAssets.map { it.costBase.subtract(it.accumulatedDepreciationBase) })
    }
    val filtered = remember(state.fixedAssets, searchQuery, statusFilter) {
        val byStatus = if (statusFilter == null) state.fixedAssets else state.fixedAssets.filter { it.status == statusFilter }
        val q = searchQuery.trim()
        if (q.isEmpty()) byStatus else byStatus.filter {
            it.assetCode.contains(q, true) || it.nameAr.contains(q, true) || it.categoryNameAr.contains(q, true)
        }
    }

    BravoFullScreenScaffold(
        title = "سجل الأصول الثابتة",
        subtitle = "${state.fixedAssets.size} أصل • صافي القيمة الدفترية: ${DecimalMath.formatMoney(totalNbv, 2, ccy)}",
        onBack = onBack,
        actions = {
            IconButton(onClick = onOpenRunDepreciation) {
                Icon(Icons.Default.Calculate, contentDescription = "تشغيل الإهلاك")
            }
            IconButton(onClick = onOpenNewAsset) {
                Icon(Icons.Default.Add, contentDescription = "تسجيل أصل")
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onOpenNewAsset, containerColor = NavyPrimary, contentColor = PureWhite) {
                Icon(Icons.Default.Add, contentDescription = "أصل ثابت جديد")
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
                placeholder = "بحث برمز الأصل أو الاسم أو التصنيف..."
            )

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(selected = statusFilter == null, onClick = { statusFilter = null }, label = { Text("الكل (${state.fixedAssets.size})") })
                FixedAssetStatus.entries.forEach { st ->
                    val cnt = state.fixedAssets.count { it.status == st }
                    FilterChip(selected = statusFilter == st, onClick = { statusFilter = st }, label = { Text("${st.labelAr} ($cnt)") })
                }
            }

            Button(
                onClick = onOpenRunDepreciation,
                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = PureWhite),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Calculate, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("تشغيل قيد الإهلاك الشهري (${state.depreciationRuns.size} سجل)", fontWeight = FontWeight.Bold)
            }

            if (filtered.isEmpty()) {
                BravoEmptyStateCard(
                    icon = Icons.Default.Business,
                    title = "لا توجد أصول ثابتة مطابقة",
                    subtitle = "اضغط على (+) لتسجيل أصل جديد واحتساب إهلاكه الشهري"
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { "fa_${it.id}" }) { asset ->
                        val nbv = asset.costBase.subtract(asset.accumulatedDepreciationBase)
                        val isDisposed = asset.status == FixedAssetStatus.DISPOSED
                        Card(
                            onClick = { onOpenAssetDetail(asset.id) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("${asset.assetCode} - ${asset.nameAr}", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    StatusPill(
                                        label = asset.status.labelAr,
                                        containerColor = if (isDisposed) CrimsonContainer else NavyContainer,
                                        contentColor = if (isDisposed) CrimsonAccent else NavyPrimary,
                                        compact = true
                                    )
                                }
                                Text(
                                    "${asset.categoryNameAr} • ${asset.depreciationMethod.labelAr} • العمر: ${asset.usefulLifeMonths} شهر",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "التكلفة: ${DecimalMath.formatMoney(asset.costBase, 2, ccy)} • مجمع الإهلاك: ${DecimalMath.formatMoney(asset.accumulatedDepreciationBase, 2, ccy)}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                                HorizontalDivider()
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("صافي الدفتري: ", style = MaterialTheme.typography.labelMedium)
                                        MonoAmountText(nbv, ccy, fontSize = 14.sp, color = BalancedGreen)
                                    }
                                    if (!isDisposed) {
                                        OutlinedButton(onClick = { onOpenDisposeAsset(asset.id) }) { Text("بيع / استبعاد") }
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
fun FixedAssetFormScreen(
    state: BravoUiState,
    onBack: () -> Unit,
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
    var costCenter by remember { mutableStateOf(state.costCenters.firstOrNull()) }
    var ccExp by remember { mutableStateOf(false) }
    var postAcq by remember { mutableStateOf(true) }
    val bankAcc = state.accounts.firstOrNull { it.code == "110201" || it.code == "110101" }

    BravoFullScreenScaffold(
        title = "تسجيل أصل ثابت جديد",
        subtitle = "تحديد التكلفة وطريقة الإهلاك والقيد الآلي",
        onBack = onBack,
        bottomBar = {
            Surface(tonalElevation = 3.dp, shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("إلغاء") }
                    Button(
                        onClick = { onConfirm(code, name, category, cost, salvage, life.toIntOrNull() ?: 12, method, declRate, costCenter?.id, postAcq, bankAcc?.id) },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = PureWhite),
                        modifier = Modifier.weight(1.4f)
                    ) { Text("حفظ الأصل", fontWeight = FontWeight.Bold) }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("رمز الأصل (مثل FA-01)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم الأصل") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("التصنيف") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = cost, onValueChange = { cost = it }, label = { Text("التكلفة") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = salvage, onValueChange = { salvage = it }, label = { Text("قيمة الخردة") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(value = life, onValueChange = { life = it }, label = { Text("العمر الإنتاجي (بالأشهر)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
            ExposedDropdownMenuBox(expanded = mExp, onExpandedChange = { mExp = !mExp }) {
                OutlinedTextField(value = method.labelAr, onValueChange = {}, readOnly = true, label = { Text("طريقة الإهلاك") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(mExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                ExposedDropdownMenu(expanded = mExp, onDismissRequest = { mExp = false }) {
                    DepreciationMethod.entries.forEach { dm -> DropdownMenuItem(text = { Text(dm.labelAr) }, onClick = { method = dm; mExp = false }) }
                }
            }
            if (method == DepreciationMethod.DECLINING_BALANCE) {
                OutlinedTextField(value = declRate, onValueChange = { declRate = it }, label = { Text("نسبة الإهلاك المتناقص % سنوياً") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            ExposedDropdownMenuBox(expanded = ccExp, onExpandedChange = { ccExp = !ccExp }) {
                OutlinedTextField(value = costCenter?.nameAr ?: "بدون مركز تكلفة", onValueChange = {}, readOnly = true, label = { Text("مركز التكلفة") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(ccExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                ExposedDropdownMenu(expanded = ccExp, onDismissRequest = { ccExp = false }) {
                    DropdownMenuItem(text = { Text("بدون") }, onClick = { costCenter = null; ccExp = false })
                    state.costCenters.forEach { cc -> DropdownMenuItem(text = { Text(cc.nameAr) }, onClick = { costCenter = cc; ccExp = false }) }
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline), modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = postAcq, onCheckedChange = { postAcq = it })
                    Text("إثبات قيد الشراء في الأستاذ العام تلقائياً", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
fun RunDepreciationScreen(
    state: BravoUiState,
    onBack: () -> Unit,
    onConfirm: (periodKey: String) -> Unit
) {
    var periodKey by remember { mutableStateOf(DateUtils.formatDate(System.currentTimeMillis()).take(7)) }
    val ccy = state.activeCompany?.baseCurrencyCode ?: "SAR"

    BravoFullScreenScaffold(
        title = "تشغيل قيد الإهلاك الشهري",
        subtitle = "يمنع النظام تكرار الإهلاك لنفس الأصل في نفس الفترة",
        onBack = onBack,
        bottomBar = {
            Surface(tonalElevation = 3.dp, shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("إلغاء") }
                    Button(
                        onClick = { onConfirm(periodKey) },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = PureWhite),
                        modifier = Modifier.weight(1.4f)
                    ) { Text("تشغيل وترحيل الإهلاك", fontWeight = FontWeight.Bold) }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = NavyContainer.copy(alpha = 0.4f)), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "يقوم المحرك باحتساب الإهلاك لكافة الأصول النشطة حتى الفترة المحددة وترحيل قيد مجمع آلي من مصروف الإهلاك إلى مجمع الإهلاك.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
            item {
                OutlinedTextField(
                    value = periodKey,
                    onValueChange = { periodKey = it },
                    label = { Text("رمز الفترة (YYYY-MM)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item { SectionHeader(title = "سجل تشغيلات الإهلاك السابقة (${state.depreciationRuns.size})") }
            items(state.depreciationRuns, key = { "dr_${it.id}" }) { run ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("فترة: ${run.periodKey}", fontWeight = FontWeight.Bold)
                            Text("قيد #${run.journalEntryId}", style = MaterialTheme.typography.bodySmall)
                        }
                        MonoAmountText(run.depreciationAmountBase, ccy, color = BalancedGreen)
                    }
                }
            }
        }
    }
}

@Composable
fun DisposeAssetScreen(
    state: BravoUiState,
    assetId: Long,
    onBack: () -> Unit,
    onConfirm: (assetId: Long, proceeds: String, bankAccId: Long?) -> Unit
) {
    val asset = remember(state.fixedAssets, assetId) { state.fixedAssets.firstOrNull { it.id == assetId } }
    var proceeds by remember { mutableStateOf("0") }
    val bankAcc = state.accounts.firstOrNull { it.code == "110201" || it.code == "110101" }
    val ccy = state.activeCompany?.baseCurrencyCode ?: "SAR"

    BravoFullScreenScaffold(
        title = "بيع / استبعاد الأصل الثابت",
        subtitle = asset?.let { "${it.assetCode} - ${it.nameAr}" },
        onBack = onBack,
        bottomBar = {
            Surface(tonalElevation = 3.dp, shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("إلغاء") }
                    Button(
                        onClick = { onConfirm(assetId, proceeds, bankAcc?.id) },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonAccent, contentColor = PureWhite),
                        modifier = Modifier.weight(1.4f)
                    ) { Text("اعتماد الاستبعاد", fontWeight = FontWeight.Bold) }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (asset != null) {
                val nbv = asset.costBase.subtract(asset.accumulatedDepreciationBase)
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${asset.assetCode} - ${asset.nameAr}", fontWeight = FontWeight.Bold)
                        Text("التكلفة: ${DecimalMath.formatMoney(asset.costBase, 2, ccy)} • مجمع الإهلاك: ${DecimalMath.formatMoney(asset.accumulatedDepreciationBase, 2, ccy)}", style = MaterialTheme.typography.bodySmall)
                        Text("صافي القيمة الدفترية الحالية: ${DecimalMath.formatMoney(nbv, 2, ccy)}", fontWeight = FontWeight.Bold, color = NavyPrimary)
                    }
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = CrimsonContainer.copy(alpha = 0.4f)), modifier = Modifier.fillMaxWidth()) {
                Text(
                    "سيتم إقفال التكلفة ومجمع الإهلاك وإثبات أرباح أو خسائر الاستبعاد في الأستاذ العام تلقائياً.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(14.dp)
                )
            }
            OutlinedTextField(
                value = proceeds,
                onValueChange = { proceeds = it },
                label = { Text("قيمة البيع / التعويض (0 للتكهين)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun FixedAssetDetailScreen(
    state: BravoUiState,
    assetId: Long,
    onBack: () -> Unit,
    onOpenDisposeAsset: (Long) -> Unit,
    onOpenRunDepreciation: () -> Unit
) {
    val asset = remember(state.fixedAssets, assetId) { state.fixedAssets.firstOrNull { it.id == assetId } }
    val runs = remember(state.depreciationRuns, assetId) { state.depreciationRuns.filter { it.assetId == assetId } }
    val ccy = state.activeCompany?.baseCurrencyCode ?: "SAR"

    BravoFullScreenScaffold(
        title = asset?.nameAr ?: "بطاقة أصل ثابت",
        subtitle = asset?.let { "${it.assetCode} • ${it.categoryNameAr}" },
        onBack = onBack
    ) { innerPadding ->
        if (asset == null) {
            Column(Modifier.fillMaxSize().padding(innerPadding).padding(16.dp)) {
                Text("تعذر العثور على الأصل الثابت المطلوب", color = MaterialTheme.colorScheme.error)
            }
            return@BravoFullScreenScaffold
        }

        val nbv = asset.costBase.subtract(asset.accumulatedDepreciationBase)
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
                            Text(asset.assetCode, fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold, color = NavyPrimary)
                            StatusPill(asset.status.labelAr, NavyContainer, NavyPrimary)
                        }
                        Text(asset.nameAr, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        HorizontalDivider()
                        Text("التصنيف: ${asset.categoryNameAr} • الطريقة: ${asset.depreciationMethod.labelAr}", style = MaterialTheme.typography.bodySmall)
                        Text("تاريخ الاستحواذ: ${DateUtils.formatDate(asset.acquisitionDate)} • العمر الإنتاجي: ${asset.usefulLifeMonths} شهر", style = MaterialTheme.typography.bodySmall)
                        Text("التكلفة: ${DecimalMath.formatMoney(asset.costBase, 2, ccy)} • الخردة: ${DecimalMath.formatMoney(asset.salvageValueBase, 2, ccy)}", style = MaterialTheme.typography.bodySmall)
                        Text("مجمع الإهلاك: ${DecimalMath.formatMoney(asset.accumulatedDepreciationBase, 2, ccy)}", style = MaterialTheme.typography.bodySmall, color = CrimsonAccent)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("صافي القيمة الدفترية", fontWeight = FontWeight.Bold)
                            MonoAmountText(nbv, ccy, fontSize = 16.sp, color = BalancedGreen)
                        }
                    }
                }
            }

            if (asset.status != FixedAssetStatus.DISPOSED) {
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onOpenRunDepreciation, colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary), modifier = Modifier.weight(1f)) {
                            Text("تشغيل الإهلاك")
                        }
                        OutlinedButton(onClick = { onOpenDisposeAsset(asset.id) }, colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonAccent), border = BorderStroke(1.dp, CrimsonAccent), modifier = Modifier.weight(1f)) {
                            Text("بيع / استبعاد")
                        }
                    }
                }
            }

            item { SectionHeader(title = "سجل الإهلاكات المرحلة للأصل (${runs.size})") }
            items(runs, key = { "far_${it.id}" }) { r ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("فترة ${r.periodKey} • قيد #${r.journalEntryId}", fontWeight = FontWeight.SemiBold)
                        MonoAmountText(r.depreciationAmountBase, ccy, color = BalancedGreen)
                    }
                }
            }
        }
    }
}
