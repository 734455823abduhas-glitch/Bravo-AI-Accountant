package com.example.ui.screens.accounts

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.data.local.enums.OpeningBalanceStatus
import com.example.domain.engine.OpeningBalanceLineInput
import com.example.ui.components.MonoAmountText
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.BalancedGreen
import com.example.ui.theme.BalancedGreenContainer
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.DarkBalancedContainer
import com.example.ui.theme.DarkBalancedTeal
import com.example.ui.theme.DarkCrimson
import com.example.ui.theme.DarkCrimsonContainer
import com.example.ui.theme.DarkGroupBadgeBg
import com.example.ui.theme.DarkInteractiveBlue
import com.example.ui.theme.DarkSecondaryText
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NavyContainer
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import com.example.ui.viewmodel.BravoUiState
import kotlinx.coroutines.launch
import java.math.BigDecimal

@Composable
fun OpeningBalancesTab(
    state: BravoUiState,
    onLookupHistoricalRate: suspend (String, Long) -> BigDecimal?,
    onSaveDraft: (
        batchId: Long?,
        fiscalYearId: Long,
        asOfDate: Long,
        description: String,
        lines: List<OpeningBalanceLineInput>,
        onSaved: (Long) -> Unit
    ) -> Unit,
    onApproveBatch: (batchId: Long, postOpeningEntry: Boolean, onSuccess: () -> Unit) -> Unit,
    onDeleteDraft: (batchId: Long) -> Unit
) {
    val baseCurrency = state.activeCompany?.baseCurrencyCode ?: "SAR"
    val accountsById = remember(state.accounts) { state.accounts.associateBy { it.id } }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val primaryTextColor = if (isDark) PureWhite else NavyPrimary
    val secondaryTextColor = if (isDark) DarkSecondaryText else SlateTextMuted
    val interactiveColor = if (isDark) DarkInteractiveBlue else NavyPrimary
    val negativeColor = if (isDark) DarkCrimson else CrimsonAccent
    val positiveColor = if (isDark) DarkBalancedTeal else BalancedGreen

    var showComposer by remember { mutableStateOf(false) }
    var editingBatch by remember { mutableStateOf<OpeningBalanceBatchWithLines?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            SectionHeader(
                title = "الأرصدة الافتتاحية متعددة العملات",
                subtitle = "حفظ كمسودة أو اعتماد وربط بقيد افتتاحي متوازن",
                trailing = {
                    Button(
                        onClick = {
                            editingBatch = null
                            showComposer = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonAccent, contentColor = PureWhite),
                        modifier = Modifier.testTag("new_opening_balance_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("إدخال أرصدة")
                    }
                }
            )
        }

        if (state.openingBalanceBatches.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            "لا توجد دفعات أرصدة افتتاحية مسجلة حتى الآن.",
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "يمكنك إدخال الأرصدة الافتتاحية لحسابات الحركة بعملات متعددة وحفظها كمسودة، ثم اعتمادها بعد التحقق من التوازن لتوليد قيد افتتاحي معتمد.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(state.openingBalanceBatches, key = { it.batch.id }) { item ->
                val batch = item.batch
                val isApproved = batch.status == OpeningBalanceStatus.APPROVED
                val balanced = DecimalMath.isBalanced(batch.totalDebitBase, batch.totalCreditBase)
                Card(
                    colors = CardDefaults.cardColors(containerColor = if (isDark) DarkSurface else MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        if (isApproved) positiveColor else if (balanced) interactiveColor else negativeColor
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = batch.batchNumber,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = interactiveColor
                                )
                                Text(
                                    text = batch.description,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = primaryTextColor,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "تاريخ الافتتاح: ${DateUtils.formatDate(batch.asOfDate)} • ${item.lines.size} سطر",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = secondaryTextColor
                                )
                            }
                            StatusPill(
                                label = batch.status.labelAr,
                                containerColor = if (isApproved) {
                                    if (isDark) DarkBalancedContainer else BalancedGreenContainer
                                } else {
                                    WarningAmberContainer
                                },
                                contentColor = if (isApproved) positiveColor else WarningAmber,
                                compact = true
                            )
                        }

                        if (!batch.linkedEntryNumber.isNullOrBlank()) {
                            StatusPill(
                                label = "مرتبط بالقيد الافتتاحي: ${batch.linkedEntryNumber}",
                                containerColor = if (isDark) DarkGroupBadgeBg else NavyContainer,
                                contentColor = interactiveColor,
                                compact = true
                            )
                        }

                        HorizontalDivider()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("إجمالي المدين", style = MaterialTheme.typography.labelSmall, color = secondaryTextColor)
                                MonoAmountText(batch.totalDebitBase, baseCurrency, color = interactiveColor)
                            }
                            Column {
                                Text("إجمالي الدائن", style = MaterialTheme.typography.labelSmall, color = secondaryTextColor)
                                MonoAmountText(batch.totalCreditBase, baseCurrency, color = negativeColor)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                val diff = batch.totalDebitBase.subtract(batch.totalCreditBase).abs()
                                Text("الفرق", style = MaterialTheme.typography.labelSmall, color = secondaryTextColor)
                                MonoAmountText(
                                    diff,
                                    baseCurrency,
                                    color = if (DecimalMath.isZero(diff)) positiveColor else negativeColor
                                )
                            }
                        }

                        // Preview first 3 lines cleanly
                        item.lines.take(3).forEach { line ->
                            val acc = accountsById[line.accountId]
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = acc?.let { "${it.code} - ${it.nameAr}" } ?: "#${line.accountId}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = primaryTextColor,
                                    modifier = Modifier.weight(1f)
                                )
                                if (DecimalMath.isPositive(line.debitForeign)) {
                                    Text(
                                        "مدين ${DecimalMath.formatMoney(line.debitForeign, 2, line.currencyCode)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = interactiveColor
                                    )
                                } else {
                                    Text(
                                        "دائن ${DecimalMath.formatMoney(line.creditForeign, 2, line.currencyCode)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = negativeColor
                                    )
                                }
                            }
                        }

                        if (!isApproved) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        editingBatch = item
                                        showComposer = true
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = null, tint = interactiveColor, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("تعديل المسودة", color = interactiveColor)
                                }
                                Button(
                                    onClick = { onApproveBatch(batch.id, true) {} },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isDark) DarkInteractiveBlue else NavyPrimary,
                                        contentColor = if (isDark) NavyPrimary else PureWhite
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("اعتماد")
                                }
                                IconButton(onClick = { onDeleteDraft(batch.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "حذف المسودة", tint = negativeColor)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showComposer) {
        OpeningBalanceComposerDialog(
            state = state,
            initialBatch = editingBatch,
            onLookupHistoricalRate = onLookupHistoricalRate,
            onDismiss = { showComposer = false },
            onSaveDraft = { fyId, date, desc, lines ->
                onSaveDraft(editingBatch?.batch?.id, fyId, date, desc, lines) {
                    showComposer = false
                }
            },
            onSaveAndApprove = { fyId, date, desc, lines, postEntry ->
                onSaveDraft(editingBatch?.batch?.id, fyId, date, desc, lines) { savedId ->
                    onApproveBatch(savedId, postEntry) {
                        showComposer = false
                    }
                }
            }
        )
    }
}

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
private fun OpeningBalanceComposerDialog(
    state: BravoUiState,
    initialBatch: OpeningBalanceBatchWithLines?,
    onLookupHistoricalRate: suspend (String, Long) -> BigDecimal?,
    onDismiss: () -> Unit,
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

    var description by remember {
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

    var uiTick by remember { mutableStateOf(0) }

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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إدخال الأرصدة الافتتاحية", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("البيان / الوصف") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                val dialogIsDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isBalanced) {
                            if (dialogIsDark) DarkBalancedContainer else BalancedGreenContainer
                        } else {
                            if (dialogIsDark) DarkCrimsonContainer else CrimsonContainer
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (isBalanced) "الأرصدة متوازنة ✓" else "الأرصدة غير متوازنة (يُمنع الاعتماد)",
                                fontWeight = FontWeight.Bold,
                                color = if (isBalanced) (if (dialogIsDark) DarkBalancedTeal else BalancedGreen) else (if (dialogIsDark) DarkCrimson else CrimsonAccent),
                                style = MaterialTheme.typography.labelLarge
                            )
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = if (isBalanced) (if (dialogIsDark) DarkBalancedTeal else BalancedGreen) else (if (dialogIsDark) DarkCrimson else CrimsonAccent),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("المدين: ${DecimalMath.formatMoney(computedTotals.first, 2, baseCurrency)}", fontSize = 12.sp, color = if (dialogIsDark) PureWhite else NavyPrimary)
                            Text("الدائن: ${DecimalMath.formatMoney(computedTotals.second, 2, baseCurrency)}", fontSize = 12.sp, color = if (dialogIsDark) PureWhite else NavyPrimary)
                        }
                        if (!isBalanced) {
                            Text(
                                text = "الفرق: ${DecimalMath.formatMoney(computedTotals.third.abs(), 2, baseCurrency)}",
                                color = if (dialogIsDark) DarkCrimson else CrimsonAccent,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                lineRows.forEachIndexed { index, row ->
                    var accMenu by remember { mutableStateOf(false) }
                    var curMenu by remember { mutableStateOf(false) }

                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("السطر #${index + 1}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                if (lineRows.size > 1) {
                                    IconButton(
                                        onClick = {
                                            lineRows.removeAt(index)
                                            uiTick++
                                        },
                                        modifier = Modifier.size(28.dp)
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
                                                acc.currencyCode?.let { locked ->
                                                    row.currencyCode = locked
                                                }
                                                accMenu = false
                                                uiTick++
                                            }
                                        )
                                    }
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                ExposedDropdownMenuBox(
                                    expanded = curMenu,
                                    onExpandedChange = {
                                        if (row.account?.currencyCode == null) curMenu = !curMenu
                                    },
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
                                    onValueChange = {
                                        row.rateStr = it
                                        uiTick++
                                    },
                                    label = { Text("سعر الصرف") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    enabled = row.currencyCode != baseCurrency,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                    Checkbox(
                        checked = postOpeningImmediately,
                        onCheckedChange = { postOpeningImmediately = it }
                    )
                    Text(
                        "اعتماد وترحيل القيد الافتتاحي فوراً (إلغاء = قيد مرتبط مسودة)",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = {
                        val fyId = selectedFy?.id ?: return@OutlinedButton
                        onSaveDraft(fyId, asOfDate, description, buildInputs())
                    },
                    modifier = Modifier.testTag("save_opening_draft_btn")
                ) {
                    Text("حفظ كمسودة")
                }
                val approveBtnDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                Button(
                    onClick = {
                        val fyId = selectedFy?.id ?: return@Button
                        onSaveAndApprove(fyId, asOfDate, description, buildInputs(), postOpeningImmediately)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (approveBtnDark) DarkInteractiveBlue else NavyPrimary,
                        contentColor = if (approveBtnDark) NavyPrimary else PureWhite
                    ),
                    modifier = Modifier.testTag("approve_opening_btn")
                ) {
                    Text("اعتماد")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}
