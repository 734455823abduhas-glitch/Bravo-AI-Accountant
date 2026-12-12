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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.date.DateUtils
import com.example.core.decimal.DecimalMath
import com.example.data.local.enums.AccountType
import com.example.data.local.enums.InvoiceType
import com.example.data.local.enums.PartyType
import com.example.data.local.enums.PaymentMethod
import com.example.data.local.enums.TreasuryType
import com.example.data.local.enums.VoucherType
import com.example.domain.engine.InvoiceLineInput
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
import com.example.ui.viewmodel.BravoUiState
import java.math.BigDecimal

private enum class OpsTab(val labelAr: String) {
    INVOICES("الفواتير والضرائب"),
    TREASURY("الصناديق والسندات"),
    PARTIES("العملاء والموردون")
}

@Composable
fun OperationsScreen(
    state: BravoUiState,
    onCreateInvoice: (InvoiceType, PaymentMethod, Long?, Long, Long?, Long?, String, String, String, List<InvoiceLineInput>, () -> Unit) -> Unit,
    onCreateTax: (String, String, String, () -> Unit) -> Unit,
    onCreateTreasury: (String, String, TreasuryType, Long, String, String?, () -> Unit) -> Unit,
    onCreateVoucher: (VoucherType, Long, Long?, Long?, Long?, Long?, String, String, String, () -> Unit) -> Unit,
    onToggleReconcile: (Long, Boolean) -> Unit,
    onCreateParty: (String, String, PartyType, String?, String?, String, Int, () -> Unit) -> Unit
) {
    var activeTab by remember { mutableStateOf(OpsTab.INVOICES) }
    var showInvoiceDlg by remember { mutableStateOf(false) }
    var showTaxDlg by remember { mutableStateOf(false) }
    var showTreasuryDlg by remember { mutableStateOf(false) }
    var showVoucherDlg by remember { mutableStateOf(false) }
    var showPartyDlg by remember { mutableStateOf(false) }

    val ccy = state.activeCompany?.baseCurrencyCode ?: "SAR"
    val partyMap = remember(state.parties) { state.parties.associateBy { it.id } }
    val treasuryMap = remember(state.treasuryAccounts) { state.treasuryAccounts.associateBy { it.id } }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(OpsTab.entries) { tab ->
                FilterChip(
                    selected = activeTab == tab,
                    onClick = { activeTab = tab },
                    label = { Text(tab.labelAr) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (activeTab) {
                OpsTab.INVOICES -> {
                    item {
                        SectionHeader(
                            title = "فواتير المبيعات والمشتريات والمرتجعات (${state.invoices.size})",
                            subtitle = "ترحيل آلي مع احتساب الضريبة والخصم ومتوسط التكلفة",
                            trailing = {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(onClick = { showTaxDlg = true }) { Text("الضرائب") }
                                    Button(
                                        onClick = { showInvoiceDlg = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                                        modifier = Modifier.testTag("new_invoice_btn")
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("فاتورة")
                                    }
                                }
                            }
                        )
                    }
                    items(state.invoices, key = { "inv_${it.invoice.id}" }) { invWithLines ->
                        val inv = invWithLines.invoice
                        val partyName = inv.partyId?.let { partyMap[it]?.nameAr } ?: "نقدي / عام"
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("${inv.invoiceNumber} • ${inv.invoiceType.labelAr}", fontWeight = FontWeight.Bold, color = NavyPrimary)
                                    StatusPill(inv.paymentMethod.labelAr, NavyContainer, NavyPrimary)
                                }
                                Text("$partyName • ${DateUtils.formatDate(inv.invoiceDate)} • ${invWithLines.lines.size} بنود", style = MaterialTheme.typography.bodySmall)
                                HorizontalDivider()
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("الإجمالي (شامل الضريبة ${inv.taxForeign.toPlainString()}):", style = MaterialTheme.typography.labelSmall)
                                    MonoAmountText(inv.totalBase, ccy, fontSize = 14.sp)
                                }
                            }
                        }
                    }
                }

                OpsTab.TREASURY -> {
                    item {
                        SectionHeader(
                            title = "الصناديق والحسابات البنكية (${state.treasuryAccounts.size})",
                            trailing = {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(onClick = { showTreasuryDlg = true }) { Text("+ صندوق/بنك") }
                                    Button(
                                        onClick = { showVoucherDlg = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonAccent),
                                        modifier = Modifier.testTag("new_voucher_btn")
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("سند مالي")
                                    }
                                }
                            }
                        )
                    }
                    items(state.treasuryAccounts, key = { "tr_${it.id}" }) { tr ->
                        val row = state.reportsBundle.treasuryStatus.firstOrNull { it.treasury.id == tr.id }
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column {
                                    Text("${tr.code} - ${tr.nameAr}", fontWeight = FontWeight.Bold)
                                    Text("${tr.treasuryType.labelAr} • ${tr.currencyCode}", style = MaterialTheme.typography.bodySmall)
                                }
                                MonoAmountText(row?.glBalanceBase ?: DecimalMath.ZERO, ccy, color = BalancedGreen)
                            }
                        }
                    }
                    item {
                        SectionHeader(title = "السندات المالية والمطابقة البنكية (${state.vouchers.size})")
                    }
                    items(state.vouchers, key = { "v_${it.id}" }) { v ->
                        val trName = treasuryMap[v.treasuryAccountId]?.nameAr ?: ""
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${v.voucherNumber} • ${v.voucherType.labelAr}", fontWeight = FontWeight.Bold)
                                    Text("$trName • ${v.description}", style = MaterialTheme.typography.bodySmall)
                                    MonoAmountText(v.amountBase, ccy, fontSize = 13.sp, color = NavyPrimary)
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Switch(
                                        checked = v.isBankReconciled,
                                        onCheckedChange = { onToggleReconcile(v.id, it) }
                                    )
                                    Text(if (v.isBankReconciled) "مطابق ✓" else "بانتظار", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }

                OpsTab.PARTIES -> {
                    item {
                        SectionHeader(
                            title = "دليل العملاء والموردين (${state.parties.size})",
                            subtitle = "تحديد الحد الائتماني وشروط السداد وربط الأستاذ العام",
                            trailing = {
                                Button(
                                    onClick = { showPartyDlg = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                                    modifier = Modifier.testTag("new_party_btn")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("طرف جديد")
                                }
                            }
                        )
                    }
                    items(state.parties, key = { "p_${it.id}" }) { p ->
                        val aging = (state.reportsBundle.customerAging + state.reportsBundle.supplierAging).firstOrNull { it.party.id == p.id }
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("${p.code} - ${p.nameAr}", fontWeight = FontWeight.Bold)
                                    StatusPill(p.partyType.labelAr, NavyContainer, NavyPrimary)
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
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showPartyDlg) {
        AddPartyDialog(
            onDismiss = { showPartyDlg = false },
            onConfirm = { code, name, type, phone, tax, limit, terms ->
                onCreateParty(code, name, type, phone, tax, limit, terms) { showPartyDlg = false }
            }
        )
    }
    if (showTaxDlg) {
        AddTaxDialog(
            onDismiss = { showTaxDlg = false },
            onConfirm = { code, name, rate -> onCreateTax(code, name, rate) { showTaxDlg = false } }
        )
    }
    if (showTreasuryDlg) {
        AddTreasuryDialog(
            state = state,
            onDismiss = { showTreasuryDlg = false },
            onConfirm = { code, name, type, accId, ccyCode, iban ->
                onCreateTreasury(code, name, type, accId, ccyCode, iban) { showTreasuryDlg = false }
            }
        )
    }
    if (showVoucherDlg) {
        AddVoucherDialog(
            state = state,
            onDismiss = { showVoucherDlg = false },
            onConfirm = { vType, trId, targetTrId, partyId, counterId, ccId, ccyCode, amt, desc ->
                onCreateVoucher(vType, trId, targetTrId, partyId, counterId, ccId, ccyCode, amt, desc) { showVoucherDlg = false }
            }
        )
    }
    if (showInvoiceDlg) {
        AddInvoiceDialog(
            state = state,
            onDismiss = { showInvoiceDlg = false },
            onConfirm = { invType, payMethod, partyId, whId, trId, ccId, ccyCode, disc, notes, lines ->
                onCreateInvoice(invType, payMethod, partyId, whId, trId, ccId, ccyCode, disc, notes, lines) { showInvoiceDlg = false }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddPartyDialog(
    onDismiss: () -> Unit,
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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إضافة عميل / مورد", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("الرمز (مثل CUST-01)") }, singleLine = true)
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("الاسم العربي") }, singleLine = true)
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
                OutlinedTextField(value = creditLimit, onValueChange = { creditLimit = it }, label = { Text("الحد الائتماني") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                OutlinedTextField(value = terms, onValueChange = { terms = it }, label = { Text("مدة الائتمان (أيام)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("الهاتف (اختياري)") }, singleLine = true)
                OutlinedTextField(value = tax, onValueChange = { tax = it }, label = { Text("الرقم الضريبي (اختياري)") }, singleLine = true)
            }
        },
        confirmButton = { Button(onClick = { onConfirm(code, name, type, phone, tax, creditLimit, terms.toIntOrNull() ?: 30) }) { Text("حفظ") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
private fun AddTaxDialog(onDismiss: () -> Unit, onConfirm: (String, String, String) -> Unit) {
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var rate by remember { mutableStateOf("15.00") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تعريف ضريبة جديدة", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("رمز الضريبة (مثل VAT-5)") }, singleLine = true)
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم الضريبة") }, singleLine = true)
                OutlinedTextField(value = rate, onValueChange = { rate = it }, label = { Text("النسبة %") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
            }
        },
        confirmButton = { Button(onClick = { onConfirm(code, name, rate) }) { Text("حفظ") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddTreasuryDialog(
    state: BravoUiState,
    onDismiss: () -> Unit,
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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إضافة صندوق / حساب بنكي", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("الرمز") }, singleLine = true)
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("الاسم العربي") }, singleLine = true)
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
                OutlinedTextField(value = iban, onValueChange = { iban = it }, label = { Text("رقم الحساب / IBAN (اختياري)") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(onClick = { selAcc?.let { onConfirm(code, name, tType, it.id, state.activeCompany?.baseCurrencyCode ?: "SAR", iban) } }) { Text("حفظ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddVoucherDialog(
    state: BravoUiState,
    onDismiss: () -> Unit,
    onConfirm: (VoucherType, Long, Long?, Long?, Long?, Long?, String, String, String) -> Unit
) {
    val postables = remember(state.accounts) { state.accounts.filter { it.isPostable && it.isActive } }
    var vType by remember { mutableStateOf(VoucherType.RECEIPT) }
    var vtExp by remember { mutableStateOf(false) }
    var treasury by remember { mutableStateOf(state.treasuryAccounts.firstOrNull()) }
    var trExp by remember { mutableStateOf(false) }
    var targetTreasury by remember { mutableStateOf(state.treasuryAccounts.getOrNull(1)) }
    var ttrExp by remember { mutableStateOf(false) }
    var party by remember { mutableStateOf<com.example.data.local.entity.PartyEntity?>(null) }
    var pExp by remember { mutableStateOf(false) }
    var counterAcc by remember { mutableStateOf<com.example.data.local.entity.AccountEntity?>(null) }
    var caExp by remember { mutableStateOf(false) }
    var costCenter by remember { mutableStateOf<com.example.data.local.entity.CostCenterEntity?>(null) }
    var ccExp by remember { mutableStateOf(false) }
    var amount by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إصدار سند مالي (قبض / صرف / تحويل)", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text("المبلغ") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("البيان / الوصف") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(onClick = {
                treasury?.let {
                    onConfirm(vType, it.id, targetTreasury?.id, party?.id, counterAcc?.id, costCenter?.id, it.currencyCode, amount, desc)
                }
            }) { Text("ترحيل السند") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

private data class InvLineDraft(
    val itemId: Long,
    val qty: String = "1",
    val price: String = "100",
    val discPct: String = "0",
    val taxId: Long? = null,
    val useAlt: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddInvoiceDialog(
    state: BravoUiState,
    onDismiss: () -> Unit,
    onConfirm: (InvoiceType, PaymentMethod, Long?, Long, Long?, Long?, String, String, String, List<InvoiceLineInput>) -> Unit
) {
    var invType by remember { mutableStateOf(InvoiceType.SALES) }
    var itExp by remember { mutableStateOf(false) }
    var payMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    var pmExp by remember { mutableStateOf(false) }
    var party by remember { mutableStateOf(state.parties.firstOrNull()) }
    var pExp by remember { mutableStateOf(false) }
    var warehouse by remember { mutableStateOf(state.warehouses.firstOrNull()) }
    var whExp by remember { mutableStateOf(false) }
    var treasury by remember { mutableStateOf(state.treasuryAccounts.firstOrNull()) }
    var trExp by remember { mutableStateOf(false) }
    var costCenter by remember { mutableStateOf<com.example.data.local.entity.CostCenterEntity?>(null) }
    var ccExp by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("") }
    var discount by remember { mutableStateOf("0") }
    val defaultTax = state.taxes.firstOrNull { it.isDefault } ?: state.taxes.firstOrNull()
    val lines = remember {
        mutableStateListOf(
            InvLineDraft(
                itemId = state.items.firstOrNull()?.id ?: 0L,
                price = (state.items.firstOrNull()?.salePriceBase ?: BigDecimal("100")).toPlainString(),
                taxId = defaultTax?.id
            )
        )
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxWidth().padding(14.dp)) {
            Column(modifier = Modifier.padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("إنشاء وترحيل فاتورة", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = NavyPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExposedDropdownMenuBox(expanded = itExp, onExpandedChange = { itExp = !itExp }, modifier = Modifier.weight(1f)) {
                        OutlinedTextField(value = invType.labelAr, onValueChange = {}, readOnly = true, label = { Text("النوع") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(itExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                        ExposedDropdownMenu(expanded = itExp, onDismissRequest = { itExp = false }) {
                            InvoiceType.entries.forEach { t -> DropdownMenuItem(text = { Text(t.labelAr) }, onClick = { invType = t; itExp = false }) }
                        }
                    }
                    ExposedDropdownMenuBox(expanded = pmExp, onExpandedChange = { pmExp = !pmExp }, modifier = Modifier.weight(1f)) {
                        OutlinedTextField(value = payMethod.labelAr, onValueChange = {}, readOnly = true, label = { Text("الدفع") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(pmExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                        ExposedDropdownMenu(expanded = pmExp, onDismissRequest = { pmExp = false }) {
                            PaymentMethod.entries.forEach { m -> DropdownMenuItem(text = { Text(m.labelAr) }, onClick = { payMethod = m; pmExp = false }) }
                        }
                    }
                }
                ExposedDropdownMenuBox(expanded = pExp, onExpandedChange = { pExp = !pExp }) {
                    OutlinedTextField(value = party?.nameAr ?: "بدون طرف (نقدي عام)", onValueChange = {}, readOnly = true, label = { Text("العميل / المورد") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(pExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                    ExposedDropdownMenu(expanded = pExp, onDismissRequest = { pExp = false }) {
                        DropdownMenuItem(text = { Text("نقدي عام") }, onClick = { party = null; pExp = false })
                        state.parties.forEach { p -> DropdownMenuItem(text = { Text("${p.nameAr} (${p.partyType.labelAr})") }, onClick = { party = p; pExp = false }) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExposedDropdownMenuBox(expanded = whExp, onExpandedChange = { whExp = !whExp }, modifier = Modifier.weight(1f)) {
                        OutlinedTextField(value = warehouse?.nameAr ?: "اختر مستودعاً", onValueChange = {}, readOnly = true, label = { Text("المستودع") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(whExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                        ExposedDropdownMenu(expanded = whExp, onDismissRequest = { whExp = false }) {
                            state.warehouses.forEach { w -> DropdownMenuItem(text = { Text(w.nameAr) }, onClick = { warehouse = w; whExp = false }) }
                        }
                    }
                    if (payMethod != PaymentMethod.CREDIT) {
                        ExposedDropdownMenuBox(expanded = trExp, onExpandedChange = { trExp = !trExp }, modifier = Modifier.weight(1f)) {
                            OutlinedTextField(value = treasury?.nameAr ?: "اختر صندوق / بنك", onValueChange = {}, readOnly = true, label = { Text("الصندوق/البنك") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(trExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                            ExposedDropdownMenu(expanded = trExp, onDismissRequest = { trExp = false }) {
                                state.treasuryAccounts.forEach { tr -> DropdownMenuItem(text = { Text(tr.nameAr) }, onClick = { treasury = tr; trExp = false }) }
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = discount, onValueChange = { discount = it }, label = { Text("خصم عام") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    ExposedDropdownMenuBox(expanded = ccExp, onExpandedChange = { ccExp = !ccExp }, modifier = Modifier.weight(1f)) {
                        OutlinedTextField(value = costCenter?.nameAr ?: "بدون مركز", onValueChange = {}, readOnly = true, label = { Text("مركز التكلفة") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(ccExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                        ExposedDropdownMenu(expanded = ccExp, onDismissRequest = { ccExp = false }) {
                            DropdownMenuItem(text = { Text("بدون") }, onClick = { costCenter = null; ccExp = false })
                            state.costCenters.forEach { cc -> DropdownMenuItem(text = { Text(cc.nameAr) }, onClick = { costCenter = cc; ccExp = false }) }
                        }
                    }
                }
                HorizontalDivider()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("بنود الفاتورة", fontWeight = FontWeight.Bold)
                    TextButton(onClick = {
                        state.items.firstOrNull()?.let { lines.add(InvLineDraft(it.id, "1", it.salePriceBase.toPlainString(), "0", defaultTax?.id)) }
                    }) { Text("+ إضافة صنف") }
                }
                lines.forEachIndexed { idx, row ->
                    var itemExp by remember { mutableStateOf(false) }
                    val itemObj = state.items.firstOrNull { it.id == row.itemId }
                    Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("بند #${idx + 1}", fontWeight = FontWeight.SemiBold)
                                if (lines.size > 1) {
                                    IconButton(onClick = { lines.removeAt(idx) }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Default.Delete, contentDescription = "حذف", tint = CrimsonAccent)
                                    }
                                }
                            }
                            ExposedDropdownMenuBox(expanded = itemExp, onExpandedChange = { itemExp = !itemExp }) {
                                OutlinedTextField(value = itemObj?.nameAr ?: "اختر صنفاً", onValueChange = {}, readOnly = true, label = { Text("الصنف") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(itemExp) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                                ExposedDropdownMenu(expanded = itemExp, onDismissRequest = { itemExp = false }) {
                                    state.items.forEach { itObj ->
                                        DropdownMenuItem(
                                            text = { Text("${itObj.sku} - ${itObj.nameAr} (${itObj.baseUnit})") },
                                            onClick = {
                                                val defPrice = if (invType == InvoiceType.PURCHASE || invType == InvoiceType.PURCHASE_RETURN) itObj.standardCostBase else itObj.salePriceBase
                                                lines[idx] = row.copy(itemId = itObj.id, price = defPrice.toPlainString())
                                                itemExp = false
                                            }
                                        )
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(value = row.qty, onValueChange = { lines[idx] = row.copy(qty = it) }, label = { Text("الكمية") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                                OutlinedTextField(value = row.price, onValueChange = { lines[idx] = row.copy(price = it) }, label = { Text("السعر") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                                OutlinedTextField(value = row.discPct, onValueChange = { lines[idx] = row.copy(discPct = it) }, label = { Text("خصم %") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(0.8f))
                            }
                        }
                    }
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("ملاحظات") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("إلغاء") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            warehouse?.let { wh ->
                                val inputs = lines.map {
                                    InvoiceLineInput(
                                        itemId = it.itemId,
                                        useAltUnit = it.useAlt,
                                        quantity = DecimalMath.parseOrZero(it.qty),
                                        unitPriceForeign = DecimalMath.parseOrZero(it.price),
                                        discountPercent = DecimalMath.parseOrZero(it.discPct),
                                        taxId = it.taxId
                                    )
                                }
                                onConfirm(invType, payMethod, party?.id, wh.id, treasury?.id, costCenter?.id, state.activeCompany?.baseCurrencyCode ?: "SAR", discount, notes, inputs)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("اعتماد وترحيل")
                    }
                }
            }
        }
    }
}
