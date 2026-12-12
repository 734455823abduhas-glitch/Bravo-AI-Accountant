package com.example.ui.screens.operations

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Payments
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.date.DateUtils
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.CostCenterEntity
import com.example.data.local.entity.PartyEntity
import com.example.data.local.enums.VoucherType
import com.example.ui.components.BravoEmptyStateCard
import com.example.ui.components.BravoFullScreenScaffold
import com.example.ui.components.BravoSearchField
import com.example.ui.components.MonoAmountText
import com.example.ui.components.StatusPill
import com.example.ui.theme.BalancedGreen
import com.example.ui.theme.BalancedGreenContainer
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.DarkInteractiveBlue
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NavyContainer
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PureWhite
import com.example.ui.theme.WarningAmberContainer
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.BravoUiState

@Composable
fun VouchersScreen(
    state: BravoUiState,
    onBack: () -> Unit,
    onOpenNewVoucher: () -> Unit,
    onOpenVoucherDetail: (Long) -> Unit,
    onToggleReconcile: (Long, Boolean) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf<VoucherType?>(null) }

    val ccy = state.activeCompany?.baseCurrencyCode ?: "SAR"
    val treasuryMap = remember(state.treasuryAccounts) { state.treasuryAccounts.associateBy { it.id } }
    val partyMap = remember(state.parties) { state.parties.associateBy { it.id } }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    val filtered = remember(state.vouchers, searchQuery, typeFilter, treasuryMap, partyMap) {
        val byType = if (typeFilter == null) state.vouchers else state.vouchers.filter { it.voucherType == typeFilter }
        val q = searchQuery.trim()
        if (q.isEmpty()) byType
        else byType.filter { v ->
            v.voucherNumber.contains(q, ignoreCase = true) ||
                v.description.contains(q, ignoreCase = true) ||
                (treasuryMap[v.treasuryAccountId]?.nameAr?.contains(q, ignoreCase = true) == true) ||
                (v.partyId?.let { partyMap[it]?.nameAr }?.contains(q, ignoreCase = true) == true)
        }
    }

    BravoFullScreenScaffold(
        title = "سندات القبض والصرف",
        subtitle = "${state.vouchers.size} سند • مطابقة بنكية وأستاذ عام",
        onBack = onBack,
        actions = {
            IconButton(
                onClick = onOpenNewVoucher,
                modifier = Modifier.testTag("new_voucher_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = "سند جديد")
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onOpenNewVoucher,
                containerColor = CrimsonAccent,
                contentColor = PureWhite
            ) {
                Icon(Icons.Default.Add, contentDescription = "إصدار سند مالي")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BravoSearchField(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                placeholder = "بحث برقم السند أو البيان أو الصندوق/الطرف..."
            )

            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = typeFilter == null,
                    onClick = { typeFilter = null },
                    label = { Text("الكل (${state.vouchers.size})") }
                )
                VoucherType.entries.forEach { t ->
                    val cnt = state.vouchers.count { it.voucherType == t }
                    FilterChip(
                        selected = typeFilter == t,
                        onClick = { typeFilter = t },
                        label = { Text("${t.labelAr} ($cnt)") }
                    )
                }
            }

            if (filtered.isEmpty()) {
                BravoEmptyStateCard(
                    icon = Icons.Default.Payments,
                    title = "لا توجد سندات مالية مطابقة",
                    subtitle = "اضغط على (+) لإصدار سند قبض أو صرف أو تحويل خزينة"
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 96.dp)) {
                    items(filtered, key = { "v_${it.id}" }) { v ->
                        val trName = treasuryMap[v.treasuryAccountId]?.nameAr ?: ""
                        Card(
                            onClick = { onOpenVoucherDetail(v.id) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("${v.voucherNumber} • ${v.voucherType.labelAr}", fontWeight = FontWeight.Bold, color = if (isDark) DarkInteractiveBlue else NavyPrimary)
                                    Text("$trName • ${DateUtils.formatDate(v.voucherDate)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(v.description, style = MaterialTheme.typography.bodySmall)
                                    MonoAmountText(v.amountBase, ccy, fontSize = 14.sp)
                                }
                                Spacer(Modifier.width(8.dp))
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Switch(checked = v.isBankReconciled, onCheckedChange = { onToggleReconcile(v.id, it) })
                                    StatusPill(
                                        label = if (v.isBankReconciled) "مطابق ✓" else "بانتظار",
                                        containerColor = if (v.isBankReconciled) BalancedGreenContainer else WarningAmberContainer,
                                        contentColor = if (v.isBankReconciled) BalancedGreen else WarningAmber,
                                        compact = true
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoucherComposerScreen(
    state: BravoUiState,
    onBack: () -> Unit,
    onConfirm: (VoucherType, Long, Long?, Long?, Long?, Long?, String, String, String) -> Unit
) {
    val postables = remember(state.accounts) { state.accounts.filter { it.isPostable && it.isActive } }
    var vType by remember { mutableStateOf(VoucherType.RECEIPT) }
    var vtExp by remember { mutableStateOf(false) }
    var treasury by remember { mutableStateOf(state.treasuryAccounts.firstOrNull()) }
    var trExp by remember { mutableStateOf(false) }
    var targetTreasury by remember { mutableStateOf(state.treasuryAccounts.getOrNull(1)) }
    var ttrExp by remember { mutableStateOf(false) }
    var party by remember { mutableStateOf<PartyEntity?>(null) }
    var pExp by remember { mutableStateOf(false) }
    var counterAcc by remember { mutableStateOf<AccountEntity?>(null) }
    var caExp by remember { mutableStateOf(false) }
    var costCenter by remember { mutableStateOf<CostCenterEntity?>(null) }
    var ccExp by remember { mutableStateOf(false) }
    var amount by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }

    BravoFullScreenScaffold(
        title = "إصدار سند مالي",
        subtitle = "${vType.labelAr} • ترحيل فوري للأستاذ العام",
        onBack = onBack,
        bottomBar = {
            Surface(tonalElevation = 3.dp, shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("إلغاء") }
                    Button(
                        onClick = {
                            treasury?.let {
                                onConfirm(vType, it.id, targetTreasury?.id, party?.id, counterAcc?.id, costCenter?.id, it.currencyCode, amount, desc)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonAccent, contentColor = PureWhite),
                        modifier = Modifier.weight(1.4f)
                    ) { Text("ترحيل السند", fontWeight = FontWeight.Bold) }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ExposedDropdownMenuBox(expanded = vtExp, onExpandedChange = { vtExp = !vtExp }) {
                OutlinedTextField(value = vType.labelAr, onValueChange = {}, readOnly = true, label = { Text("نوع السند") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(vtExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                ExposedDropdownMenu(expanded = vtExp, onDismissRequest = { vtExp = false }) {
                    VoucherType.entries.forEach { t -> DropdownMenuItem(text = { Text(t.labelAr) }, onClick = { vType = t; vtExp = false }) }
                }
            }
            ExposedDropdownMenuBox(expanded = trExp, onExpandedChange = { trExp = !trExp }) {
                OutlinedTextField(value = treasury?.nameAr ?: "اختر الخزينة", onValueChange = {}, readOnly = true, label = { Text("الخزينة / البنك") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(trExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                ExposedDropdownMenu(expanded = trExp, onDismissRequest = { trExp = false }) {
                    state.treasuryAccounts.forEach { tr -> DropdownMenuItem(text = { Text(tr.nameAr) }, onClick = { treasury = tr; trExp = false }) }
                }
            }
            if (vType == VoucherType.TRANSFER) {
                ExposedDropdownMenuBox(expanded = ttrExp, onExpandedChange = { ttrExp = !ttrExp }) {
                    OutlinedTextField(value = targetTreasury?.nameAr ?: "اختر المحول إليه", onValueChange = {}, readOnly = true, label = { Text("إلى الصندوق / البنك") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(ttrExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                    ExposedDropdownMenu(expanded = ttrExp, onDismissRequest = { ttrExp = false }) {
                        state.treasuryAccounts.forEach { tr -> DropdownMenuItem(text = { Text(tr.nameAr) }, onClick = { targetTreasury = tr; ttrExp = false }) }
                    }
                }
            } else {
                ExposedDropdownMenuBox(expanded = pExp, onExpandedChange = { pExp = !pExp }) {
                    OutlinedTextField(value = party?.nameAr ?: "بدون عميل/مورد (اختياري)", onValueChange = {}, readOnly = true, label = { Text("العميل / المورد") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(pExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                    ExposedDropdownMenu(expanded = pExp, onDismissRequest = { pExp = false }) {
                        DropdownMenuItem(text = { Text("بدون") }, onClick = { party = null; pExp = false })
                        state.parties.forEach { p -> DropdownMenuItem(text = { Text(p.nameAr) }, onClick = { party = p; pExp = false }) }
                    }
                }
                ExposedDropdownMenuBox(expanded = caExp, onExpandedChange = { caExp = !caExp }) {
                    OutlinedTextField(value = counterAcc?.let { "${it.code} - ${it.nameAr}" } ?: "تلقائي / اختر مصروفاً أو إيراداً", onValueChange = {}, readOnly = true, label = { Text("الحساب المقابل") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(caExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                    ExposedDropdownMenu(expanded = caExp, onDismissRequest = { caExp = false }) {
                        DropdownMenuItem(text = { Text("حساب العميل/المورد التلقائي") }, onClick = { counterAcc = null; caExp = false })
                        postables.forEach { a -> DropdownMenuItem(text = { Text("${a.code} - ${a.nameAr}") }, onClick = { counterAcc = a; caExp = false }) }
                    }
                }
            }
            ExposedDropdownMenuBox(expanded = ccExp, onExpandedChange = { ccExp = !ccExp }) {
                OutlinedTextField(value = costCenter?.nameAr ?: "بدون مركز تكلفة", onValueChange = {}, readOnly = true, label = { Text("مركز التكلفة") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(ccExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                ExposedDropdownMenu(expanded = ccExp, onDismissRequest = { ccExp = false }) {
                    DropdownMenuItem(text = { Text("بدون") }, onClick = { costCenter = null; ccExp = false })
                    state.costCenters.forEach { cc -> DropdownMenuItem(text = { Text(cc.nameAr) }, onClick = { costCenter = cc; ccExp = false }) }
                }
            }
            OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text("المبلغ") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("البيان / الوصف") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun VoucherDetailScreen(
    state: BravoUiState,
    voucherId: Long,
    onBack: () -> Unit,
    onToggleReconcile: (Long, Boolean) -> Unit
) {
    val voucher = remember(state.vouchers, voucherId) { state.vouchers.firstOrNull { it.id == voucherId } }
    val treasuryMap = remember(state.treasuryAccounts) { state.treasuryAccounts.associateBy { it.id } }
    val partyMap = remember(state.parties) { state.parties.associateBy { it.id } }
    val ccy = state.activeCompany?.baseCurrencyCode ?: "SAR"

    BravoFullScreenScaffold(
        title = voucher?.voucherNumber ?: "تفاصيل السند",
        subtitle = voucher?.let { "${it.voucherType.labelAr} • ${DateUtils.formatDate(it.voucherDate)}" },
        onBack = onBack
    ) { innerPadding ->
        if (voucher == null) {
            Column(Modifier.fillMaxSize().padding(innerPadding).padding(16.dp)) {
                Text("تعذر العثور على السند المطلوب", color = MaterialTheme.colorScheme.error)
            }
            return@BravoFullScreenScaffold
        }
        val trName = treasuryMap[voucher.treasuryAccountId]?.nameAr ?: "#${voucher.treasuryAccountId}"
        val targetTr = voucher.targetTreasuryAccountId?.let { treasuryMap[it]?.nameAr }
        val partyName = voucher.partyId?.let { partyMap[it]?.nameAr }

        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(voucher.voucherNumber, fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        StatusPill(voucher.voucherType.labelAr, NavyContainer, NavyPrimary)
                    }
                    MonoAmountText(voucher.amountBase, ccy, fontSize = 20.sp)
                    HorizontalDivider()
                    VoucherInfo("الخزينة / البنك", trName)
                    if (targetTr != null) VoucherInfo("المحول إليه", targetTr)
                    if (partyName != null) VoucherInfo("الطرف", partyName)
                    VoucherInfo("التاريخ", DateUtils.formatDateTime(voucher.voucherDate))
                    VoucherInfo("البيان", voucher.description)
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("المطابقة البنكية", fontWeight = FontWeight.Bold)
                        Text(if (voucher.isBankReconciled) "تمت مطابقة السند مع كشف البنك" else "لم تتم مطابقة السند بعد", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = voucher.isBankReconciled, onCheckedChange = { onToggleReconcile(voucher.id, it) })
                }
            }
        }
    }
}

@Composable
private fun VoucherInfo(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}
