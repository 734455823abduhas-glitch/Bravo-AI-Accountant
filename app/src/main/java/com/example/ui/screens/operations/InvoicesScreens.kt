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
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.date.DateUtils
import com.example.core.decimal.DecimalMath
import com.example.data.local.enums.InvoiceType
import com.example.ui.components.BravoEmptyStateCard
import com.example.ui.components.BravoFullScreenScaffold
import com.example.ui.components.BravoSearchField
import com.example.ui.components.MonoAmountText
import com.example.ui.components.StatusPill
import com.example.ui.theme.BalancedGreen
import com.example.ui.theme.BalancedGreenContainer
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.DarkInteractiveBlue
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NavyContainer
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PureWhite
import com.example.ui.viewmodel.BravoUiState

@Composable
fun InvoicesScreen(
    state: BravoUiState,
    onBack: () -> Unit,
    onOpenNewInvoice: () -> Unit,
    onOpenInvoiceDetail: (Long) -> Unit,
    onOpenTaxes: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf<InvoiceType?>(null) }

    val ccy = state.activeCompany?.baseCurrencyCode ?: "SAR"
    val partyMap = remember(state.parties) { state.parties.associateBy { it.id } }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    val filteredInvoices = remember(state.invoices, searchQuery, typeFilter, partyMap) {
        val byType = if (typeFilter == null) state.invoices else state.invoices.filter { it.invoice.invoiceType == typeFilter }
        val q = searchQuery.trim()
        if (q.isEmpty()) byType
        else byType.filter { item ->
            val pName = item.invoice.partyId?.let { partyMap[it]?.nameAr }.orEmpty()
            item.invoice.invoiceNumber.contains(q, ignoreCase = true) ||
                pName.contains(q, ignoreCase = true) ||
                item.invoice.notes.contains(q, ignoreCase = true)
        }
    }

    BravoFullScreenScaffold(
        title = "فواتير البيع والشراء",
        subtitle = "${state.invoices.size} فاتورة • ترحيل آلي للمخزون والأستاذ",
        onBack = onBack,
        actions = {
            IconButton(onClick = onOpenTaxes) {
                Icon(Icons.Default.Percent, contentDescription = "الضرائب")
            }
            IconButton(
                onClick = onOpenNewInvoice,
                modifier = Modifier.testTag("new_invoice_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = "فاتورة جديدة")
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onOpenNewInvoice,
                containerColor = NavyPrimary,
                contentColor = PureWhite
            ) {
                Icon(Icons.Default.Add, contentDescription = "إنشاء فاتورة")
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
                placeholder = "بحث برقم الفاتورة أو اسم العميل/المورد..."
            )

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = typeFilter == null,
                    onClick = { typeFilter = null },
                    label = { Text("الكل (${state.invoices.size})") }
                )
                InvoiceType.entries.forEach { t ->
                    val cnt = state.invoices.count { it.invoice.invoiceType == t }
                    FilterChip(
                        selected = typeFilter == t,
                        onClick = { typeFilter = t },
                        label = { Text("${t.labelAr} ($cnt)") }
                    )
                }
            }

            if (filteredInvoices.isEmpty()) {
                BravoEmptyStateCard(
                    icon = Icons.Default.Receipt,
                    title = "لا توجد فواتير مطابقة",
                    subtitle = "اضغط على زر (+) لإنشاء فاتورة بيع أو شراء أو مرتجع"
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 96.dp)
                ) {
                    items(filteredInvoices, key = { "inv_${it.invoice.id}" }) { invWithLines ->
                        val inv = invWithLines.invoice
                        val partyName = inv.partyId?.let { partyMap[it]?.nameAr } ?: "نقدي / عام"
                        Card(
                            onClick = { onOpenInvoiceDetail(inv.id) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "${inv.invoiceNumber} • ${inv.invoiceType.labelAr}",
                                        fontWeight = FontWeight.Bold,
                                        color = if (isDark) DarkInteractiveBlue else NavyPrimary
                                    )
                                    StatusPill(inv.paymentMethod.labelAr, NavyContainer, NavyPrimary, compact = true)
                                }
                                Text("$partyName • ${DateUtils.formatDate(inv.invoiceDate)} • ${invWithLines.lines.size} بنود", style = MaterialTheme.typography.bodySmall)
                                HorizontalDivider()
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("الإجمالي (ضريبة ${inv.taxForeign.toPlainString()}):", style = MaterialTheme.typography.labelSmall)
                                    MonoAmountText(inv.totalBase, ccy, fontSize = 14.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun InvoiceDetailScreen(
    state: BravoUiState,
    invoiceId: Long,
    onBack: () -> Unit
) {
    val invWithLines = remember(state.invoices, invoiceId) {
        state.invoices.firstOrNull { it.invoice.id == invoiceId }
    }
    val partyMap = remember(state.parties) { state.parties.associateBy { it.id } }
    val whMap = remember(state.warehouses) { state.warehouses.associateBy { it.id } }
    val itemMap = remember(state.items) { state.items.associateBy { it.id } }
    val trMap = remember(state.treasuryAccounts) { state.treasuryAccounts.associateBy { it.id } }
    val ccy = state.activeCompany?.baseCurrencyCode ?: "SAR"

    BravoFullScreenScaffold(
        title = invWithLines?.invoice?.invoiceNumber ?: "تفاصيل الفاتورة",
        subtitle = invWithLines?.invoice?.let { "${it.invoiceType.labelAr} • ${DateUtils.formatDate(it.invoiceDate)}" },
        onBack = onBack
    ) { innerPadding ->
        if (invWithLines == null) {
            Column(Modifier.fillMaxSize().padding(innerPadding).padding(16.dp)) {
                Text("تعذر العثور على الفاتورة المطلوبة", color = MaterialTheme.colorScheme.error)
            }
            return@BravoFullScreenScaffold
        }
        val inv = invWithLines.invoice
        val partyName = inv.partyId?.let { partyMap[it]?.nameAr } ?: "نقدي / عام"
        val whName = whMap[inv.warehouseId]?.nameAr ?: "#${inv.warehouseId}"
        val trName = inv.treasuryAccountId?.let { trMap[it]?.nameAr }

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
                            Text(inv.invoiceNumber, fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            StatusPill(inv.invoiceType.labelAr, NavyContainer, NavyPrimary)
                        }
                        HorizontalDivider()
                        InvInfoRow("الطرف", partyName)
                        InvInfoRow("طريقة السداد", inv.paymentMethod.labelAr)
                        InvInfoRow("المستودع", whName)
                        if (trName != null) InvInfoRow("الخزينة / البنك", trName)
                        InvInfoRow("العملة", inv.currencyCode)
                        if (inv.notes.isNotBlank()) InvInfoRow("ملاحظات", inv.notes)
                    }
                }
            }

            item {
                Text("بنود الفاتورة (${invWithLines.lines.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }

            items(invWithLines.lines, key = { it.id }) { line ->
                val itemObj = itemMap[line.itemId]
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(itemObj?.let { "${it.sku} - ${it.nameAr}" } ?: "صنف #${line.itemId}", fontWeight = FontWeight.Bold)
                            MonoAmountText(line.lineTotalForeign, inv.currencyCode, fontSize = 14.sp)
                        }
                        Text(
                            "الكمية: ${line.baseQuantity.toPlainString()} ${itemObj?.baseUnit ?: ""} × السعر: ${line.unitPriceForeign.toPlainString()} • خصم: ${line.discountPercent.toPlainString()}% • ضريبة: ${line.lineTaxForeign.toPlainString()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = BalancedGreenContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("الخصم العام")
                            MonoAmountText(inv.discountForeign, inv.currencyCode)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("الضريبة")
                            MonoAmountText(inv.taxForeign, inv.currencyCode)
                        }
                        HorizontalDivider()
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("صافي الإجمالي", fontWeight = FontWeight.Bold, color = BalancedGreen)
                            MonoAmountText(inv.totalBase, ccy, fontSize = 16.sp, color = BalancedGreen)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InvInfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun TaxesScreen(
    state: BravoUiState,
    onBack: () -> Unit,
    onOpenNewTax: () -> Unit
) {
    BravoFullScreenScaffold(
        title = "إعدادات الضرائب",
        subtitle = "${state.taxes.size} ضريبة معرفة",
        onBack = onBack,
        actions = {
            IconButton(onClick = onOpenNewTax) {
                Icon(Icons.Default.Add, contentDescription = "إضافة ضريبة")
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onOpenNewTax, containerColor = NavyPrimary, contentColor = PureWhite) {
                Icon(Icons.Default.Add, contentDescription = "إضافة ضريبة")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (state.taxes.isEmpty()) {
                item {
                    BravoEmptyStateCard(
                        icon = Icons.Default.Percent,
                        title = "لا توجد ضرائب مسجلة",
                        subtitle = "اضغط على (+) لتعريف ضريبة قيمة مضافة جديدة"
                    )
                }
            } else {
                items(state.taxes, key = { it.id }) { t ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("${t.code} - ${t.nameAr}", fontWeight = FontWeight.Bold)
                                if (t.isDefault) StatusPill("افتراضية", BalancedGreenContainer, BalancedGreen, compact = true)
                            }
                            Text("${t.ratePercent.toPlainString()}%", fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = CrimsonAccent)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TaxFormScreen(
    onBack: () -> Unit,
    onConfirm: (String, String, String) -> Unit
) {
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var rate by remember { mutableStateOf("15.00") }

    BravoFullScreenScaffold(
        title = "تعريف ضريبة جديدة",
        subtitle = "ضريبة القيمة المضافة أو الرسوم",
        onBack = onBack,
        bottomBar = {
            Surface(tonalElevation = 3.dp, shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("إلغاء") }
                    Button(
                        onClick = { onConfirm(code, name, rate) },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = PureWhite),
                        modifier = Modifier.weight(1.4f)
                    ) { Text("حفظ الضريبة", fontWeight = FontWeight.Bold) }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("رمز الضريبة (مثل VAT-15)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم الضريبة") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                value = rate,
                onValueChange = { rate = it },
                label = { Text("النسبة %") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
