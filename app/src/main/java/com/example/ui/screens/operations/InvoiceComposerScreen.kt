package com.example.ui.screens.operations

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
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
import com.example.core.decimal.DecimalMath
import com.example.data.local.entity.CostCenterEntity
import com.example.data.local.enums.InvoiceType
import com.example.data.local.enums.PaymentMethod
import com.example.domain.engine.InvoiceLineInput
import com.example.ui.components.BravoFullScreenScaffold
import com.example.ui.components.MonoAmountText
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PureWhite
import com.example.ui.viewmodel.BravoUiState
import java.math.BigDecimal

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
fun InvoiceComposerScreen(
    state: BravoUiState,
    onBack: () -> Unit,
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
    var costCenter by remember { mutableStateOf<CostCenterEntity?>(null) }
    var ccExp by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("") }
    var discount by remember { mutableStateOf("0") }
    val defaultTax = state.taxes.firstOrNull { it.isDefault } ?: state.taxes.firstOrNull()
    val baseCurrency = state.activeCompany?.baseCurrencyCode ?: "SAR"

    val lines = remember {
        mutableStateListOf(
            InvLineDraft(
                itemId = state.items.firstOrNull()?.id ?: 0L,
                price = (state.items.firstOrNull()?.salePriceBase ?: BigDecimal("100")).toPlainString(),
                taxId = defaultTax?.id
            )
        )
    }

    val taxMap = remember(state.taxes) { state.taxes.associateBy { it.id } }
    val estimatedTotal = remember(lines.toList(), discount) {
        var sub = BigDecimal.ZERO
        var taxSum = BigDecimal.ZERO
        for (l in lines) {
            val q = DecimalMath.parseOrZero(l.qty)
            val p = DecimalMath.parseOrZero(l.price)
            val d = DecimalMath.parseOrZero(l.discPct)
            val gross = q.multiply(p)
            val discAmt = gross.multiply(d).divide(BigDecimal("100"))
            val net = gross.subtract(discAmt).max(BigDecimal.ZERO)
            val tRate = l.taxId?.let { taxMap[it]?.ratePercent } ?: BigDecimal.ZERO
            val tAmt = net.multiply(tRate).divide(BigDecimal("100"))
            sub = sub.add(net)
            taxSum = taxSum.add(tAmt)
        }
        sub.subtract(DecimalMath.parseOrZero(discount)).max(BigDecimal.ZERO).add(taxSum)
    }

    fun submit() {
        val wh = warehouse ?: return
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
        onConfirm(invType, payMethod, party?.id, wh.id, treasury?.id, costCenter?.id, baseCurrency, discount, notes, inputs)
    }

    BravoFullScreenScaffold(
        title = "إنشاء وترحيل فاتورة",
        subtitle = "${invType.labelAr} • ${payMethod.labelAr}",
        onBack = onBack,
        bottomBar = {
            Surface(tonalElevation = 4.dp, shadowElevation = 8.dp, color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("الإجمالي التقديري (شامل الضريبة):", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        MonoAmountText(estimatedTotal, baseCurrency, fontSize = 16.sp)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("إلغاء") }
                        Button(
                            onClick = ::submit,
                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = PureWhite),
                            modifier = Modifier.weight(1.4f)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("اعتماد وترحيل", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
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
                Text("بنود الفاتورة (${lines.size})", fontWeight = FontWeight.Bold)
                OutlinedButton(onClick = {
                    state.items.firstOrNull()?.let { lines.add(InvLineDraft(it.id, "1", it.salePriceBase.toPlainString(), "0", defaultTax?.id)) }
                }) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("إضافة صنف")
                }
            }

            lines.forEachIndexed { idx, row ->
                var itemExp by remember { mutableStateOf(false) }
                val itemObj = state.items.firstOrNull { it.id == row.itemId }
                Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("بند #${idx + 1}", fontWeight = FontWeight.SemiBold)
                            if (lines.size > 1) {
                                IconButton(onClick = { lines.removeAt(idx) }, modifier = Modifier.size(30.dp)) {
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
            Spacer(Modifier.height(16.dp))
        }
    }
}
