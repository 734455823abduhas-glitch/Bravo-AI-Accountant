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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Groups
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.date.DateUtils
import com.example.core.decimal.DecimalMath
import com.example.data.local.enums.PartyType
import com.example.ui.components.BravoEmptyStateCard
import com.example.ui.components.BravoFullScreenScaffold
import com.example.ui.components.BravoSearchField
import com.example.ui.components.MonoAmountText
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.NavyContainer
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PureWhite
import com.example.ui.viewmodel.BravoUiState

@Composable
fun PartiesScreen(
    state: BravoUiState,
    onBack: () -> Unit,
    onOpenNewParty: () -> Unit,
    onOpenPartyDetail: (Long) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf<PartyType?>(null) }

    val ccy = state.activeCompany?.baseCurrencyCode ?: "SAR"
    val allAging = remember(state.reportsBundle) {
        (state.reportsBundle.customerAging + state.reportsBundle.supplierAging).associateBy { it.party.id }
    }
    val filtered = remember(state.parties, searchQuery, typeFilter) {
        val byType = if (typeFilter == null) state.parties else state.parties.filter { it.partyType == typeFilter }
        val q = searchQuery.trim()
        if (q.isEmpty()) byType
        else byType.filter {
            it.code.contains(q, ignoreCase = true) ||
                it.nameAr.contains(q, ignoreCase = true) ||
                (it.phone?.contains(q, ignoreCase = true) == true) ||
                (it.taxNumber?.contains(q, ignoreCase = true) == true)
        }
    }

    BravoFullScreenScaffold(
        title = "العملاء والموردين",
        subtitle = "${state.parties.size} طرف • إدارة الائتمان وأعمار الديون",
        onBack = onBack,
        actions = {
            IconButton(
                onClick = onOpenNewParty,
                modifier = Modifier.testTag("new_party_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = "إضافة طرف")
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onOpenNewParty, containerColor = NavyPrimary, contentColor = PureWhite) {
                Icon(Icons.Default.Add, contentDescription = "إضافة عميل أو مورد")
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
                placeholder = "بحث بالاسم أو الرمز أو الهاتف أو الرقم الضريبي..."
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = typeFilter == null, onClick = { typeFilter = null }, label = { Text("الكل (${state.parties.size})") })
                PartyType.entries.forEach { t ->
                    val cnt = state.parties.count { it.partyType == t }
                    FilterChip(selected = typeFilter == t, onClick = { typeFilter = t }, label = { Text("${t.labelAr} ($cnt)") })
                }
            }

            if (filtered.isEmpty()) {
                BravoEmptyStateCard(
                    icon = Icons.Default.Groups,
                    title = "لا يوجد عملاء أو موردون مطابقون",
                    subtitle = "اضغط على (+) لتسجيل عميل أو مورد وربطه بحساب الأستاذ العام"
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 96.dp)) {
                    items(filtered, key = { "p_${it.id}" }) { p ->
                        val aging = allAging[p.id]
                        Card(
                            onClick = { onOpenPartyDetail(p.id) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("${p.code} - ${p.nameAr}", fontWeight = FontWeight.Bold)
                                    StatusPill(p.partyType.labelAr, NavyContainer, NavyPrimary, compact = true)
                                }
                                Text(
                                    "حد الائتمان: ${DecimalMath.formatMoney(p.creditLimit, 2, ccy)} • مهلة السداد: ${p.paymentTermsDays} يوم",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                aging?.let {
                                    Text(
                                        "مستحق غير مسدد (FIFO): ${DecimalMath.formatMoney(it.totalOutstandingBase, 2, ccy)} (${it.openInvoicesCount} فواتير)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CrimsonAccent,
                                        fontWeight = FontWeight.Bold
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
fun PartyFormScreen(
    onBack: () -> Unit,
    onConfirm: (String, String, PartyType, String?, String?, String, Int) -> Unit
) {
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var tax by remember { mutableStateOf("") }
    var creditLimit by remember { mutableStateOf("50000") }
    var terms by remember { mutableStateOf("30") }
    var type by remember { mutableStateOf(PartyType.CUSTOMER) }
    var expanded by remember { mutableStateOf(false) }

    BravoFullScreenScaffold(
        title = "إضافة عميل / مورد",
        subtitle = "تعريف بيانات التاجر والائتمان",
        onBack = onBack,
        bottomBar = {
            Surface(tonalElevation = 3.dp, shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("إلغاء") }
                    Button(
                        onClick = { onConfirm(code, name, type, phone, tax, creditLimit, terms.toIntOrNull() ?: 30) },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = PureWhite),
                        modifier = Modifier.weight(1.4f)
                    ) { Text("حفظ البيانات", fontWeight = FontWeight.Bold) }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("الرمز (مثل CUST-01)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("الاسم العربي") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
                OutlinedTextField(
                    value = type.labelAr, onValueChange = {}, readOnly = true, label = { Text("النوع") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                )
                ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    PartyType.entries.forEach { t -> DropdownMenuItem(text = { Text(t.labelAr) }, onClick = { type = t; expanded = false }) }
                }
            }
            OutlinedTextField(value = creditLimit, onValueChange = { creditLimit = it }, label = { Text("الحد الائتماني") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = terms, onValueChange = { terms = it }, label = { Text("مدة الائتمان (أيام)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("الهاتف (اختياري)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = tax, onValueChange = { tax = it }, label = { Text("الرقم الضريبي (اختياري)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun PartyDetailScreen(
    state: BravoUiState,
    partyId: Long,
    onBack: () -> Unit,
    onOpenNewInvoice: () -> Unit,
    onOpenNewVoucher: () -> Unit,
    onOpenInvoiceDetail: (Long) -> Unit
) {
    val party = remember(state.parties, partyId) { state.parties.firstOrNull { it.id == partyId } }
    val aging = remember(state.reportsBundle, partyId) {
        (state.reportsBundle.customerAging + state.reportsBundle.supplierAging).firstOrNull { it.party.id == partyId }
    }
    val partyInvoices = remember(state.invoices, partyId) { state.invoices.filter { it.invoice.partyId == partyId } }
    val partyVouchers = remember(state.vouchers, partyId) { state.vouchers.filter { it.partyId == partyId } }
    val ccy = state.activeCompany?.baseCurrencyCode ?: "SAR"

    BravoFullScreenScaffold(
        title = party?.nameAr ?: "ملف الطرف",
        subtitle = party?.let { "${it.code} • ${it.partyType.labelAr}" },
        onBack = onBack
    ) { innerPadding ->
        if (party == null) {
            Column(Modifier.fillMaxSize().padding(innerPadding).padding(16.dp)) {
                Text("تعذر العثور على العميل/المورد المطلوب", color = MaterialTheme.colorScheme.error)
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
                            Text("${party.code} - ${party.nameAr}", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            StatusPill(party.partyType.labelAr, NavyContainer, NavyPrimary)
                        }
                        HorizontalDivider()
                        Text("الحد الائتماني: ${DecimalMath.formatMoney(party.creditLimit, 2, ccy)} • شروط السداد: ${party.paymentTermsDays} يوم", style = MaterialTheme.typography.bodySmall)
                        party.phone?.takeIf { it.isNotBlank() }?.let { Text("الهاتف: $it", style = MaterialTheme.typography.bodySmall) }
                        party.taxNumber?.takeIf { it.isNotBlank() }?.let { Text("الرقم الضريبي: $it", style = MaterialTheme.typography.bodySmall) }
                        aging?.let { ag ->
                            HorizontalDivider()
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("الرصيد المستحق (FIFO)", fontWeight = FontWeight.Bold, color = CrimsonAccent)
                                MonoAmountText(ag.totalOutstandingBase, ccy, color = CrimsonAccent, fontSize = 16.sp)
                            }
                            Text(
                                "0-30 يوم: ${ag.bucket0To30.toPlainString()} • 31-60: ${ag.bucket31To60.toPlainString()} • 61-90: ${ag.bucket61To90.toPlainString()} • +90: ${ag.bucketOver90.toPlainString()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onOpenNewInvoice, colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary), modifier = Modifier.weight(1f)) {
                        Text("فاتورة جديدة")
                    }
                    OutlinedButton(onClick = onOpenNewVoucher, modifier = Modifier.weight(1f)) {
                        Text("سند قبض / صرف")
                    }
                }
            }

            item { SectionHeader(title = "فواتير الطرف (${partyInvoices.size})") }
            items(partyInvoices, key = { "pi_${it.invoice.id}" }) { inv ->
                Card(
                    onClick = { onOpenInvoiceDetail(inv.invoice.id) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("${inv.invoice.invoiceNumber} • ${inv.invoice.invoiceType.labelAr}", fontWeight = FontWeight.Bold)
                            Text(DateUtils.formatDate(inv.invoice.invoiceDate), style = MaterialTheme.typography.bodySmall)
                        }
                        MonoAmountText(inv.invoice.totalBase, ccy)
                    }
                }
            }

            item { SectionHeader(title = "سندات الطرف (${partyVouchers.size})") }
            items(partyVouchers, key = { "pv_${it.id}" }) { v ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("${v.voucherNumber} • ${v.voucherType.labelAr}", fontWeight = FontWeight.Bold)
                            Text(DateUtils.formatDate(v.voucherDate), style = MaterialTheme.typography.bodySmall)
                        }
                        MonoAmountText(v.amountBase, ccy)
                    }
                }
            }
        }
    }
}
