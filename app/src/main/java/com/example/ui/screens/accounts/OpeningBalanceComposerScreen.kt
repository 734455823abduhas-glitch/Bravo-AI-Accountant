package com.example.ui.screens.accounts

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
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.OpeningBalanceBatchWithLines
import com.example.domain.engine.OpeningBalanceLineInput
import com.example.ui.components.BravoFullScreenScaffold
import com.example.ui.theme.BalancedGreen
import com.example.ui.theme.BalancedGreenContainer
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.DarkBalancedContainer
import com.example.ui.theme.DarkBalancedTeal
import com.example.ui.theme.DarkCrimson
import com.example.ui.theme.DarkCrimsonContainer
import com.example.ui.theme.DarkInteractiveBlue
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PureWhite
import com.example.ui.viewmodel.BravoUiState
import kotlinx.coroutines.launch
import java.math.BigDecimal

private data class EditableOpeningLine(
    var account: AccountEntity?,
    var currencyCode: String,
    var rateStr: String,
    var debitStr: String,
    var creditStr: String,
    var notes: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpeningBalanceComposerScreen(
    state: BravoUiState,
    initialBatch: OpeningBalanceBatchWithLines?,
    onLookupHistoricalRate: suspend (String, Long) -> BigDecimal?,
    onBack: () -> Unit,
    onSaveDraft: (Long, Long, String, List<OpeningBalanceLineInput>) -> Unit,
    onSaveAndApprove: (Long, Long, String, List<OpeningBalanceLineInput>, Boolean) -> Unit
) {
    val scope = rememberCoroutineScope()
    val baseCurrency = state.activeCompany?.baseCurrencyCode ?: "SAR"
    val postableAccounts = remember(state.accounts) {
        state.accounts.filter { it.isPostable && it.isActive }
    }
    val accountsById = remember(state.accounts) { state.accounts.associateBy { it.id } }
    val currencies = state.currencies.map { it.code }.ifEmpty { listOf(baseCurrency) }

    val selectedFy = remember(state.fiscalYears, initialBatch) {
        state.fiscalYears.firstOrNull { it.id == initialBatch?.batch?.fiscalYearId }
            ?: state.fiscalYears.firstOrNull()
    }
    val asOfDate = initialBatch?.batch?.asOfDate ?: selectedFy?.startDate ?: DateUtils.startOfYear(DateUtils.currentYear())

    var description by remember(initialBatch) {
        mutableStateOf(initialBatch?.batch?.description ?: "أرصدة افتتاحية بداية الفترة المالية")
    }
    var postOpeningImmediately by remember { mutableStateOf(true) }

    val lineRows = remember(initialBatch) {
        mutableStateListOf<EditableOpeningLine>().apply {
            if (initialBatch != null && initialBatch.lines.isNotEmpty()) {
                initialBatch.lines.forEach { l ->
                    add(
                        EditableOpeningLine(
                            account = accountsById[l.accountId],
                            currencyCode = l.currencyCode,
                            rateStr = DecimalMath.formatRate(l.exchangeRate),
                            debitStr = if (DecimalMath.isPositive(l.debitForeign)) l.debitForeign.stripTrailingZeros().toPlainString() else "",
                            creditStr = if (DecimalMath.isPositive(l.creditForeign)) l.creditForeign.stripTrailingZeros().toPlainString() else "",
                            notes = l.notes
                        )
                    )
                }
            } else {
                add(EditableOpeningLine(postableAccounts.getOrNull(0), baseCurrency, "1.00", "", "", "رصيد افتتاحي"))
                add(EditableOpeningLine(postableAccounts.getOrNull(1), baseCurrency, "1.00", "", "", "رصيد افتتاحي"))
            }
        }
    }

    var uiTick by remember { mutableIntStateOf(0) }

    val computedTotals = remember(lineRows.size, uiTick, baseCurrency) {
        var debitBase = DecimalMath.ZERO
        var creditBase = DecimalMath.ZERO
        for (row in lineRows) {
            val rate = DecimalMath.parseOrZero(row.rateStr).let { if (DecimalMath.isPositive(it)) it else DecimalMath.ONE }
            val df = DecimalMath.parseOrZero(row.debitStr)
            val cf = DecimalMath.parseOrZero(row.creditStr)
            if (DecimalMath.isPositive(df)) debitBase = debitBase.add(DecimalMath.convertToBase(df, rate, 2))
            if (DecimalMath.isPositive(cf)) creditBase = creditBase.add(DecimalMath.convertToBase(cf, rate, 2))
        }
        Triple(debitBase, creditBase, debitBase.subtract(creditBase))
    }

    val isBalanced = DecimalMath.isBalanced(computedTotals.first, computedTotals.second)
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    fun buildInputs(): List<OpeningBalanceLineInput> = lineRows.mapNotNull { row ->
        val acc = row.account ?: return@mapNotNull null
        val rate = DecimalMath.parseOrZero(row.rateStr)
        OpeningBalanceLineInput(
            accountId = acc.id,
            currencyCode = row.currencyCode,
            exchangeRate = if (DecimalMath.isPositive(rate)) rate else null,
            debitForeign = DecimalMath.parseOrZero(row.debitStr),
            creditForeign = DecimalMath.parseOrZero(row.creditStr),
            notes = row.notes
        )
    }

    BravoFullScreenScaffold(
        title = if (initialBatch == null) "إدخال الأرصدة الافتتاحية" else "تعديل مسودة الأرصدة",
        subtitle = selectedFy?.nameAr ?: DateUtils.formatDate(asOfDate),
        onBack = onBack,
        bottomBar = {
            Surface(
                tonalElevation = 3.dp,
                shadowElevation = 6.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val fyId = selectedFy?.id ?: return@OutlinedButton
                            onSaveDraft(fyId, asOfDate, description, buildInputs())
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_opening_draft_btn")
                    ) {
                        Text("حفظ كمسودة")
                    }
                    Button(
                        onClick = {
                            val fyId = selectedFy?.id ?: return@Button
                            onSaveAndApprove(fyId, asOfDate, description, buildInputs(), postOpeningImmediately)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isDark) DarkInteractiveBlue else NavyPrimary,
                            contentColor = if (isDark) NavyPrimary else PureWhite
                        ),
                        modifier = Modifier
                            .weight(1.2f)
                            .testTag("approve_opening_btn")
                    ) {
                        Text("اعتماد وترحيل", fontWeight = FontWeight.Bold)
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("البيان / الوصف") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (isBalanced) {
                        if (isDark) DarkBalancedContainer else BalancedGreenContainer
                    } else {
                        if (isDark) DarkCrimsonContainer else CrimsonContainer
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isBalanced) "الأرصدة متوازنة ✓" else "الأرصدة غير متوازنة (يُمنع الاعتماد)",
                            fontWeight = FontWeight.Bold,
                            color = if (isBalanced) (if (isDark) DarkBalancedTeal else BalancedGreen) else (if (isDark) DarkCrimson else CrimsonAccent),
                            style = MaterialTheme.typography.labelLarge
                        )
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = if (isBalanced) (if (isDark) DarkBalancedTeal else BalancedGreen) else (if (isDark) DarkCrimson else CrimsonAccent),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("المدين: ${DecimalMath.formatMoney(computedTotals.first, 2, baseCurrency)}", fontSize = 13.sp, color = if (isDark) PureWhite else NavyPrimary)
                        Text("الدائن: ${DecimalMath.formatMoney(computedTotals.second, 2, baseCurrency)}", fontSize = 13.sp, color = if (isDark) PureWhite else NavyPrimary)
                    }
                    if (!isBalanced) {
                        Text(
                            text = "الفرق: ${DecimalMath.formatMoney(computedTotals.third.abs(), 2, baseCurrency)}",
                            color = if (isDark) DarkCrimson else CrimsonAccent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }

            lineRows.forEachIndexed { index, row ->
                var accMenu by remember { mutableStateOf(false) }
                var curMenu by remember { mutableStateOf(false) }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("السطر #${index + 1}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                            if (lineRows.size > 1) {
                                IconButton(
                                    onClick = {
                                        lineRows.removeAt(index)
                                        uiTick++
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "حذف السطر", tint = CrimsonAccent)
                                }
                            }
                        }

                        ExposedDropdownMenuBox(
                            expanded = accMenu,
                            onExpandedChange = { accMenu = !accMenu }
                        ) {
                            OutlinedTextField(
                                value = row.account?.let { "${it.code} - ${it.nameAr}" } ?: "اختر حساب الحركة",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("الحساب") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = accMenu) },
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                            )
                            ExposedDropdownMenu(expanded = accMenu, onDismissRequest = { accMenu = false }) {
                                postableAccounts.forEach { acc ->
                                    DropdownMenuItem(
                                        text = { Text("${acc.code} - ${acc.nameAr}") },
                                        onClick = {
                                            row.account = acc
                                            acc.currencyCode?.let { locked -> row.currencyCode = locked }
                                            accMenu = false
                                            uiTick++
                                        }
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExposedDropdownMenuBox(
                                expanded = curMenu,
                                onExpandedChange = { if (row.account?.currencyCode == null) curMenu = !curMenu },
                                modifier = Modifier.weight(1f)
                            ) {
                                OutlinedTextField(
                                    value = row.currencyCode,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("العملة") },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = curMenu) },
                                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                )
                                ExposedDropdownMenu(expanded = curMenu, onDismissRequest = { curMenu = false }) {
                                    currencies.forEach { cur ->
                                        DropdownMenuItem(
                                            text = { Text(cur) },
                                            onClick = {
                                                row.currencyCode = cur
                                                curMenu = false
                                                scope.launch {
                                                    val rate = if (cur == baseCurrency) DecimalMath.ONE
                                                    else onLookupHistoricalRate(cur, asOfDate) ?: BigDecimal.ONE
                                                    row.rateStr = DecimalMath.formatRate(rate)
                                                    uiTick++
                                                }
                                            }
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = row.rateStr,
                                onValueChange = { row.rateStr = it; uiTick++ },
                                label = { Text("سعر الصرف") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                enabled = row.currencyCode != baseCurrency,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = row.debitStr,
                                onValueChange = {
                                    row.debitStr = it
                                    if (it.isNotBlank()) row.creditStr = ""
                                    uiTick++
                                },
                                label = { Text("مدين") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = row.creditStr,
                                onValueChange = {
                                    row.creditStr = it
                                    if (it.isNotBlank()) row.debitStr = ""
                                    uiTick++
                                },
                                label = { Text("دائن") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = {
                    lineRows.add(EditableOpeningLine(null, baseCurrency, "1.00", "", "", "رصيد افتتاحي"))
                    uiTick++
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("إضافة حساب آخر")
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = postOpeningImmediately, onCheckedChange = { postOpeningImmediately = it })
                Text(
                    "اعتماد وترحيل القيد الافتتاحي فوراً (إلغاء = قيد مرتبط مسودة)",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
