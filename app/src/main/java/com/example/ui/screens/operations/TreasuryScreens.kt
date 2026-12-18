package com.example.ui.screens.operations

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.date.DateUtils
import com.example.core.decimal.DecimalMath
import com.example.data.local.enums.AccountType
import com.example.data.local.enums.TreasuryType
import com.example.ui.components.BravoEmptyStateCard
import com.example.ui.components.BravoFullScreenScaffold
import com.example.ui.components.BravoSearchField
import com.example.ui.components.MonoAmountText
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.BalancedGreen
import com.example.ui.theme.BalancedGreenContainer
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NavyContainer
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PureWhite
import com.example.ui.viewmodel.BravoUiState

@Composable
fun TreasuryScreen(
    state: BravoUiState,
    onBack: () -> Unit,
    onOpenNewTreasury: () -> Unit,
    onOpenNewVoucher: () -> Unit,
    onOpenTreasuryDetail: (Long) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf<TreasuryType?>(null) }

    val ccy = state.activeCompany?.baseCurrencyCode ?: "SAR"
    val totalLiquidity = remember(state.reportsBundle.treasuryStatus) {
        DecimalMath.sum(state.reportsBundle.treasuryStatus.map { it.glBalanceBase })
    }
    val filtered = remember(state.treasuryAccounts, searchQuery, typeFilter) {
        val byType = if (typeFilter == null) state.treasuryAccounts else state.treasuryAccounts.filter { it.treasuryType == typeFilter }
        val q = searchQuery.trim()
        if (q.isEmpty()) byType else byType.filter { it.code.contains(q, ignoreCase = true) || it.nameAr.contains(q, ignoreCase = true) }
    }

    BravoFullScreenScaffold(
        title = "الخزينة والبنوك",
        subtitle = "${state.treasuryAccounts.size} حساب • السيولة المتاحة: ${DecimalMath.formatMoney(totalLiquidity, 2, ccy)}",
        onBack = onBack,
        actions = {
            IconButton(onClick = onOpenNewVoucher) {
                Icon(Icons.Default.Payments, contentDescription = "سند مالي")
            }
            IconButton(onClick = onOpenNewTreasury) {
                Icon(Icons.Default.Add, contentDescription = "إضافة صندوق أو بنك")
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onOpenNewTreasury, containerColor = NavyPrimary, contentColor = PureWhite) {
                Icon(Icons.Default.Add, contentDescription = "إضافة صندوق/بنك")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = NavyPrimary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("إجمالي السيولة النقدية والبنكية", style = MaterialTheme.typography.labelMedium, color = PureWhite.copy(alpha = 0.8f))
                            MonoAmountText(totalLiquidity, ccy, color = PureWhite, fontSize = 20.sp)
                        }
                        Button(onClick = onOpenNewVoucher, colors = ButtonDefaults.buttonColors(containerColor = CrimsonAccent, contentColor = PureWhite)) {
                            Icon(Icons.Default.Payments, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("سند مالي")
                        }
                    }
                }
            }

            item {
                BravoSearchField(query = searchQuery, onQueryChange = { searchQuery = it }, placeholder = "بحث برمز أو اسم الصندوق/البنك...")
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = typeFilter == null, onClick = { typeFilter = null }, label = { Text("الكل (${state.treasuryAccounts.size})") })
                    TreasuryType.entries.forEach { t ->
                        val cnt = state.treasuryAccounts.count { it.treasuryType == t }
                        FilterChip(selected = typeFilter == t, onClick = { typeFilter = t }, label = { Text("${t.labelAr} ($cnt)") })
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    BravoEmptyStateCard(
                        icon = Icons.Default.AccountBalance,
                        title = "لا توجد صناديق أو حسابات بنكية مطابقة",
                        subtitle = "اضغط على (+) لربط صندوق نقدي أو حساب بنكي بالأستاذ العام"
                    )
                }
            } else {
                items(filtered, key = { "tr_${it.id}" }) { tr ->
                    val row = state.reportsBundle.treasuryStatus.firstOrNull { it.treasury.id == tr.id }
                    Card(
                        onClick = { onOpenTreasuryDetail(tr.id) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${tr.code} - ${tr.nameAr}", fontWeight = FontWeight.Bold)
                                Text("${tr.treasuryType.labelAr} • ${tr.currencyCode}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                (tr.iban?.takeIf { it.isNotBlank() } ?: tr.bankAccountNo?.takeIf { it.isNotBlank() })?.let {
                                    Text("IBAN: $it", fontFamily = MonoFontFamily, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            MonoAmountText(row?.glBalanceBase ?: DecimalMath.ZERO, ccy, color = BalancedGreen, fontSize = 15.sp)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TreasuryFormScreen(
    state: BravoUiState,
    onBack: () -> Unit,
    onConfirm: (String, String, TreasuryType, Long, String, String?) -> Unit
) {
    val assetAccounts = remember(state.accounts) { state.accounts.filter { it.isPostable && it.isActive && it.accountType == AccountType.ASSET } }
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var tType by remember { mutableStateOf(TreasuryType.CASHBOX) }
    var tExp by remember { mutableStateOf(false) }
    var selAcc by remember { mutableStateOf(assetAccounts.firstOrNull()) }
    var accExp by remember { mutableStateOf(false) }
    var iban by remember { mutableStateOf("") }

    BravoFullScreenScaffold(
        title = "إضافة صندوق / حساب بنكي",
        subtitle = "ربط خزينة جديدة بحساب الأستاذ العام",
        onBack = onBack,
        bottomBar = {
            Surface(tonalElevation = 3.dp, shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("إلغاء") }
                    Button(
                        onClick = { selAcc?.let { onConfirm(code, name, tType, it.id, state.activeCompany?.baseCurrencyCode ?: "SAR", iban) } },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = PureWhite),
                        modifier = Modifier.weight(1.4f)
                    ) { Text("حفظ الخزينة", fontWeight = FontWeight.Bold) }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("الرمز") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("الاسم العربي") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            ExposedDropdownMenuBox(expanded = tExp, onExpandedChange = { tExp = !tExp }) {
                OutlinedTextField(value = tType.labelAr, onValueChange = {}, readOnly = true, label = { Text("النوع") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(tExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                ExposedDropdownMenu(expanded = tExp, onDismissRequest = { tExp = false }) {
                    TreasuryType.entries.forEach { t -> DropdownMenuItem(text = { Text(t.labelAr) }, onClick = { tType = t; tExp = false }) }
                }
            }
            ExposedDropdownMenuBox(expanded = accExp, onExpandedChange = { accExp = !accExp }) {
                OutlinedTextField(value = selAcc?.let { "${it.code} - ${it.nameAr}" } ?: "اختر حساب الأستاذ", onValueChange = {}, readOnly = true, label = { Text("الحساب المحاسبي") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(accExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                ExposedDropdownMenu(expanded = accExp, onDismissRequest = { accExp = false }) {
                    assetAccounts.forEach { a -> DropdownMenuItem(text = { Text("${a.code} - ${a.nameAr}") }, onClick = { selAcc = a; accExp = false }) }
                }
            }
            OutlinedTextField(value = iban, onValueChange = { iban = it }, label = { Text("رقم الحساب / IBAN (اختياري)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun TreasuryDetailScreen(
    state: BravoUiState,
    treasuryId: Long,
    onBack: () -> Unit,
    onToggleReconcile: (Long, Boolean) -> Unit,
    onOpenNewVoucher: () -> Unit
) {
    val treasury = remember(state.treasuryAccounts, treasuryId) { state.treasuryAccounts.firstOrNull { it.id == treasuryId } }
    val statusRow = remember(state.reportsBundle.treasuryStatus, treasuryId) {
        state.reportsBundle.treasuryStatus.firstOrNull { it.treasury.id == treasuryId }
    }
    val glAccount = remember(state.accounts, treasury) { state.accounts.firstOrNull { it.id == treasury?.glAccountId } }
    val relatedVouchers = remember(state.vouchers, treasuryId) {
        state.vouchers.filter { it.treasuryAccountId == treasuryId || it.targetTreasuryAccountId == treasuryId }
    }
    val ccy = state.activeCompany?.baseCurrencyCode ?: "SAR"

    BravoFullScreenScaffold(
        title = treasury?.nameAr ?: "تفاصيل الخزينة",
        subtitle = treasury?.let { "${it.code} • ${it.treasuryType.labelAr}" },
        onBack = onBack,
        actions = {
            IconButton(onClick = onOpenNewVoucher) {
                Icon(Icons.Default.Add, contentDescription = "سند مالي جديد")
            }
        }
    ) { innerPadding ->
        if (treasury == null) {
            Column(Modifier.fillMaxSize().padding(innerPadding).padding(16.dp)) {
                Text("تعذر العثور على الصندوق أو البنك", color = MaterialTheme.colorScheme.error)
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
                            Text("${treasury.code} - ${treasury.nameAr}", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            StatusPill(treasury.treasuryType.labelAr, NavyContainer, NavyPrimary)
                        }
                        MonoAmountText(statusRow?.glBalanceBase ?: DecimalMath.ZERO, ccy, color = BalancedGreen, fontSize = 20.sp)
                        HorizontalDivider()
                        Text("الحساب المحاسبي: ${glAccount?.let { "${it.code} - ${it.nameAr}" } ?: "#${treasury.glAccountId}"}", style = MaterialTheme.typography.bodySmall)
                        Text("العملة: ${treasury.currencyCode}", style = MaterialTheme.typography.bodySmall)
                        (treasury.iban?.takeIf { it.isNotBlank() } ?: treasury.bankAccountNo?.takeIf { it.isNotBlank() })?.let {
                            Text("IBAN / رقم الحساب: $it", style = MaterialTheme.typography.bodySmall, fontFamily = MonoFontFamily)
                        }
                    }
                }
            }

            item {
                SectionHeader(title = "حركات الخزينة والمطابقة (${relatedVouchers.size})")
            }

            items(relatedVouchers, key = { it.id }) { v ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${v.voucherNumber} • ${v.voucherType.labelAr}", fontWeight = FontWeight.Bold)
                            Text("${DateUtils.formatDate(v.voucherDate)} • ${v.description}", style = MaterialTheme.typography.bodySmall)
                            MonoAmountText(v.amountBase, ccy, fontSize = 13.sp)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Switch(checked = v.isBankReconciled, onCheckedChange = { onToggleReconcile(v.id, it) })
                            Text(if (v.isBankReconciled) "مطابق ✓" else "بانتظار", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}
