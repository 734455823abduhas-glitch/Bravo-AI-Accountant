package com.example.ui.screens.journals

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
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.CostCenterEntity
import com.example.data.local.enums.DocumentType
import com.example.data.local.enums.EntryStatus
import com.example.data.local.enums.EntryType
import com.example.domain.engine.JournalLineInput
import com.example.ui.components.BravoFullScreenScaffold
import com.example.ui.components.MonoAmountText
import com.example.ui.components.StatusPill
import com.example.ui.theme.BalancedGreen
import com.example.ui.theme.BalancedGreenContainer
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.DarkBalancedContainer
import com.example.ui.theme.DarkBalancedTeal
import com.example.ui.theme.DarkCrimson
import com.example.ui.theme.DarkCrimsonContainer
import com.example.ui.theme.DarkInteractiveBlue
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NavyContainer
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PureWhite
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import com.example.ui.viewmodel.BravoUiState
import java.math.BigDecimal

private data class DraftLineUi(
    val account: AccountEntity? = null,
    val costCenter: CostCenterEntity? = null,
    val debitText: String = "",
    val creditText: String = "",
    val note: String = ""
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JournalComposerScreen(
    state: BravoUiState,
    onLookupHistoricalRate: suspend (String, Long) -> BigDecimal?,
    onBack: () -> Unit,
    onSave: (
        docType: DocumentType,
        entryType: EntryType,
        date: Long,
        currency: String,
        rate: BigDecimal?,
        refNo: String?,
        description: String,
        lines: List<JournalLineInput>,
        postNow: Boolean
    ) -> Unit
) {
    val postableAccounts = remember(state.accounts) {
        state.accounts.filter { it.isPostable && it.isActive }.sortedBy { it.code }
    }
    val baseCurrency = state.activeCompany?.baseCurrencyCode ?: "SAR"

    var selectedDocType by remember { mutableStateOf(DocumentType.JOURNAL_VOUCHER) }
    var docTypeExpanded by remember { mutableStateOf(false) }

    var selectedCurrency by remember { mutableStateOf(baseCurrency) }
    var currencyExpanded by remember { mutableStateOf(false) }

    var exchangeRateText by remember { mutableStateOf("1.000000") }
    var referenceNo by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    val entryDate = remember { System.currentTimeMillis() }

    LaunchedEffect(selectedCurrency) {
        if (selectedCurrency == baseCurrency) {
            exchangeRateText = "1.000000"
        } else {
            val rate = onLookupHistoricalRate(selectedCurrency, entryDate)
            exchangeRateText = rate?.let { DecimalMath.formatRate(it) } ?: ""
        }
    }

    val draftLines = remember {
        mutableStateListOf(
            DraftLineUi(account = postableAccounts.getOrNull(0)),
            DraftLineUi(account = postableAccounts.getOrNull(1))
        )
    }

    val parsedRate = remember(exchangeRateText) {
        runCatching { DecimalMath.parseRateStrict(exchangeRateText) }.getOrNull() ?: DecimalMath.ONE
    }
    val totalDebitBase = remember(draftLines.toList(), parsedRate) {
        DecimalMath.sum(
            draftLines.map { line ->
                val d = DecimalMath.parseOrZero(line.debitText)
                if (DecimalMath.isPositive(d)) DecimalMath.convertToBase(d, parsedRate, 2) else DecimalMath.ZERO
            }
        )
    }
    val totalCreditBase = remember(draftLines.toList(), parsedRate) {
        DecimalMath.sum(
            draftLines.map { line ->
                val c = DecimalMath.parseOrZero(line.creditText)
                if (DecimalMath.isPositive(c)) DecimalMath.convertToBase(c, parsedRate, 2) else DecimalMath.ZERO
            }
        )
    }
    val diffBase = totalDebitBase.subtract(totalCreditBase).abs()
    val isBalanced = DecimalMath.isBalanced(totalDebitBase, totalCreditBase)
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    fun submit(postNow: Boolean) {
        val inputs = draftLines.mapNotNull { row ->
            val acc = row.account ?: return@mapNotNull null
            JournalLineInput(
                accountId = acc.id,
                costCenterId = row.costCenter?.id,
                currencyCode = selectedCurrency,
                exchangeRate = parsedRate,
                debitForeign = DecimalMath.parseOrZero(row.debitText),
                creditForeign = DecimalMath.parseOrZero(row.creditText),
                description = row.note
            )
        }
        onSave(
            selectedDocType,
            if (selectedDocType == DocumentType.OPENING_BALANCE) EntryType.OPENING else EntryType.STANDARD,
            entryDate,
            selectedCurrency,
            parsedRate,
            referenceNo,
            description,
            inputs,
            postNow
        )
    }

    BravoFullScreenScaffold(
        title = "إنشاء قيد يومية مزدوج",
        subtitle = "${DateUtils.formatDate(entryDate)} • العملة: $selectedCurrency",
        onBack = onBack,
        bottomBar = {
            Surface(tonalElevation = 4.dp, shadowElevation = 8.dp, color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (isBalanced) "القيد متوازن ✓" else "غير متوازن (فرق: ${DecimalMath.formatMoney(diffBase, 2, baseCurrency)})",
                            color = if (isBalanced) (if (isDark) DarkBalancedTeal else BalancedGreen) else (if (isDark) DarkCrimson else CrimsonAccent),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        MonoAmountText(totalDebitBase, baseCurrency, fontSize = 14.sp)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { submit(false) },
                            modifier = Modifier.weight(1f).testTag("save_draft_journal_btn")
                        ) {
                            Text("حفظ كمسودة")
                        }
                        Button(
                            onClick = { submit(true) },
                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = PureWhite),
                            modifier = Modifier.weight(1.2f).testTag("post_journal_btn")
                        ) {
                            Text("حفظ وترحيل", fontWeight = FontWeight.Bold)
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
                ExposedDropdownMenuBox(
                    expanded = docTypeExpanded,
                    onExpandedChange = { docTypeExpanded = !docTypeExpanded },
                    modifier = Modifier.weight(1f)
                ) {
                    OutlinedTextField(
                        value = selectedDocType.labelAr,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("نوع المستند") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = docTypeExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = docTypeExpanded, onDismissRequest = { docTypeExpanded = false }) {
                        listOf(
                            DocumentType.JOURNAL_VOUCHER,
                            DocumentType.RECEIPT_VOUCHER,
                            DocumentType.PAYMENT_VOUCHER,
                            DocumentType.SALES_INVOICE,
                            DocumentType.PURCHASE_INVOICE,
                            DocumentType.OPENING_BALANCE
                        ).forEach { dt ->
                            DropdownMenuItem(
                                text = { Text("${dt.prefix} - ${dt.labelAr}") },
                                onClick = { selectedDocType = dt; docTypeExpanded = false }
                            )
                        }
                    }
                }

                ExposedDropdownMenuBox(
                    expanded = currencyExpanded,
                    onExpandedChange = { currencyExpanded = !currencyExpanded },
                    modifier = Modifier.weight(0.75f)
                ) {
                    OutlinedTextField(
                        value = selectedCurrency,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("العملة") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = currencyExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = currencyExpanded, onDismissRequest = { currencyExpanded = false }) {
                        state.currencies.filter { it.isActive }.forEach { cur ->
                            DropdownMenuItem(
                                text = { Text("${cur.code} - ${cur.nameAr}") },
                                onClick = { selectedCurrency = cur.code; currencyExpanded = false }
                            )
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = exchangeRateText,
                    onValueChange = { exchangeRateText = it },
                    enabled = selectedCurrency != baseCurrency,
                    label = { Text("سعر الصرف إلى $baseCurrency") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = referenceNo,
                    onValueChange = { referenceNo = it },
                    label = { Text("مرجع ورقي (اختياري)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("البيان / شرح القيد") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("journal_desc_input")
            )

            HorizontalDivider()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("أسطر القيد المحاسبي (${draftLines.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                OutlinedButton(onClick = { draftLines.add(DraftLineUi(account = postableAccounts.firstOrNull())) }) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("إضافة سطر")
                }
            }

            draftLines.forEachIndexed { idx, row ->
                JournalLineEditorCard(
                    index = idx,
                    row = row,
                    postableAccounts = postableAccounts,
                    costCenters = state.costCenters.filter { it.isActive },
                    canRemove = draftLines.size > 2,
                    onUpdate = { updated -> draftLines[idx] = updated },
                    onRemove = { draftLines.removeAt(idx) }
                )
            }

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (isBalanced) (if (isDark) DarkBalancedContainer else BalancedGreenContainer)
                    else (if (isDark) DarkCrimsonContainer else CrimsonContainer)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("إجمالي المدين ($baseCurrency):", fontWeight = FontWeight.Bold)
                        MonoAmountText(totalDebitBase, baseCurrency, color = if (isDark) PureWhite else NavyPrimary)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("إجمالي الدائن ($baseCurrency):", fontWeight = FontWeight.Bold)
                        MonoAmountText(totalCreditBase, baseCurrency, color = if (isDark) DarkCrimson else CrimsonAccent)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JournalLineEditorCard(
    index: Int,
    row: DraftLineUi,
    postableAccounts: List<AccountEntity>,
    costCenters: List<CostCenterEntity>,
    canRemove: Boolean,
    onUpdate: (DraftLineUi) -> Unit,
    onRemove: () -> Unit
) {
    var accExpanded by remember { mutableStateOf(false) }
    var ccExpanded by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("السطر #${index + 1}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                if (canRemove) {
                    IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.RemoveCircleOutline, contentDescription = "إزالة السطر", tint = CrimsonAccent)
                    }
                }
            }

            ExposedDropdownMenuBox(expanded = accExpanded, onExpandedChange = { accExpanded = !accExpanded }) {
                OutlinedTextField(
                    value = row.account?.let { "${it.code} - ${it.nameAr}" } ?: "اختر حساباً فرعياً",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("الحساب التحليلي") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = accExpanded) },
                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                )
                ExposedDropdownMenu(expanded = accExpanded, onDismissRequest = { accExpanded = false }) {
                    postableAccounts.forEach { acc ->
                        DropdownMenuItem(
                            text = { Text("${acc.code} - ${acc.nameAr}") },
                            onClick = { onUpdate(row.copy(account = acc)); accExpanded = false }
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = row.debitText,
                    onValueChange = { onUpdate(row.copy(debitText = it, creditText = if (it.isNotBlank()) "" else row.creditText)) },
                    label = { Text("مدين") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("line_${index}_debit")
                )
                OutlinedTextField(
                    value = row.creditText,
                    onValueChange = { onUpdate(row.copy(creditText = it, debitText = if (it.isNotBlank()) "" else row.debitText)) },
                    label = { Text("دائن") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("line_${index}_credit")
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExposedDropdownMenuBox(
                    expanded = ccExpanded,
                    onExpandedChange = { ccExpanded = !ccExpanded },
                    modifier = Modifier.weight(1f)
                ) {
                    OutlinedTextField(
                        value = row.costCenter?.nameAr ?: "بدون مركز تكلفة",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("مركز التكلفة") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = ccExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = ccExpanded, onDismissRequest = { ccExpanded = false }) {
                        DropdownMenuItem(text = { Text("بدون مركز تكلفة") }, onClick = { onUpdate(row.copy(costCenter = null)); ccExpanded = false })
                        costCenters.forEach { cc ->
                            DropdownMenuItem(text = { Text("${cc.code} - ${cc.nameAr}") }, onClick = { onUpdate(row.copy(costCenter = cc)); ccExpanded = false })
                        }
                    }
                }
                OutlinedTextField(
                    value = row.note,
                    onValueChange = { onUpdate(row.copy(note = it)) },
                    label = { Text("ملاحظة") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
fun JournalDetailScreen(
    state: BravoUiState,
    entryId: Long,
    onBack: () -> Unit,
    onPostEntry: (Long) -> Unit,
    onDeleteDraft: (Long) -> Unit,
    onReverseEntry: (Long, String) -> Unit
) {
    val item = remember(state.journalEntries, entryId) {
        state.journalEntries.firstOrNull { it.entry.id == entryId }
    }
    val accountMap = remember(state.accounts) { state.accounts.associateBy { it.id } }
    val costCenterMap = remember(state.costCenters) { state.costCenters.associateBy { it.id } }
    val baseCurrency = state.activeCompany?.baseCurrencyCode ?: "SAR"
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    var showReverseConfirm by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    BravoFullScreenScaffold(
        title = item?.entry?.entryNumber ?: "تفاصيل القيد",
        subtitle = item?.entry?.let { "${it.entryType.labelAr} • ${DateUtils.formatDate(it.entryDate)}" },
        onBack = onBack
    ) { innerPadding ->
        if (item == null) {
            Column(Modifier.fillMaxSize().padding(innerPadding).padding(16.dp)) {
                Text("تعذر العثور على القيد المطلوب", color = MaterialTheme.colorScheme.error)
            }
            return@BravoFullScreenScaffold
        }
        val entry = item.entry
        val statusColors = when (entry.status) {
            EntryStatus.DRAFT -> WarningAmberContainer to WarningAmber
            EntryStatus.POSTED -> BalancedGreenContainer to BalancedGreen
            EntryStatus.REVERSED -> CrimsonContainer to CrimsonAccent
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
                            Text(entry.entryNumber, fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = if (isDark) DarkInteractiveBlue else NavyPrimary)
                            StatusPill(entry.status.labelAr, statusColors.first, statusColors.second)
                        }
                        Text(entry.description, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        HorizontalDivider()
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("التاريخ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(DateUtils.formatDateTime(entry.entryDate), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("العملة وسعر الصرف", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${entry.currencyCode} (${DecimalMath.formatRate(entry.exchangeRate)})", fontFamily = MonoFontFamily)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("إجمالي المدين / الدائن", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            MonoAmountText(entry.totalDebitBase, baseCurrency, fontSize = 15.sp)
                        }
                        entry.reversedByEntryId?.let { revId ->
                            StatusPill("معكوس بالقيد #$revId", CrimsonContainer, CrimsonAccent)
                        }
                    }
                }
            }

            item {
                Text("بنود القيد (${item.lines.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }

            items(item.lines.sortedBy { it.lineOrder }, key = { it.id }) { line ->
                val acc = accountMap[line.accountId]
                val cc = line.costCenterId?.let { costCenterMap[it] }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("${acc?.code ?: ""} - ${acc?.nameAr ?: "حساب #${line.accountId}"}", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            if (DecimalMath.isPositive(line.debitBase)) {
                                StatusPill("مدين", NavyContainer, NavyPrimary, compact = true)
                            } else {
                                StatusPill("دائن", CrimsonContainer, CrimsonAccent, compact = true)
                            }
                        }
                        if (cc != null || line.description.isNotBlank()) {
                            Text(
                                text = listOfNotNull(cc?.let { "مركز: ${it.nameAr}" }, line.description.takeIf { it.isNotBlank() }).joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("العملة: ${line.currencyCode}", style = MaterialTheme.typography.labelSmall)
                            MonoAmountText(
                                amount = if (DecimalMath.isPositive(line.debitBase)) line.debitBase else line.creditBase,
                                currencyCode = baseCurrency,
                                color = if (DecimalMath.isPositive(line.debitBase)) (if (isDark) DarkInteractiveBlue else NavyPrimary) else CrimsonAccent
                            )
                        }
                    }
                }
            }

            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (entry.status) {
                        EntryStatus.DRAFT -> {
                            OutlinedButton(
                                onClick = { showDeleteConfirm = true },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonAccent),
                                border = BorderStroke(1.dp, CrimsonAccent),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("حذف المسودة")
                            }
                            Button(
                                onClick = { onPostEntry(entry.id) },
                                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = PureWhite),
                                modifier = Modifier.weight(1.2f)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("ترحيل القيد")
                            }
                        }
                        EntryStatus.POSTED -> {
                            Button(
                                onClick = { showReverseConfirm = true },
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonAccent, contentColor = PureWhite),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("إصدار قيد عكسي")
                            }
                        }
                        EntryStatus.REVERSED -> Unit
                    }
                }
            }
        }
    }

    if (showDeleteConfirm && item != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("تأكيد حذف المسودة", fontWeight = FontWeight.Bold) },
            text = { Text("هل تريد حذف مسودة القيد ${item.entry.entryNumber}؟") },
            confirmButton = {
                Button(
                    onClick = { showDeleteConfirm = false; onDeleteDraft(item.entry.id); onBack() },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAccent)
                ) { Text("حذف") }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("إلغاء") } }
        )
    }

    if (showReverseConfirm && item != null) {
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showReverseConfirm = false },
            title = { Text("إصدار قيد عكسي للقيد ${item.entry.entryNumber}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("سيتم إنشاء قيد عكسي جديد يقلب أطراف المدين والدائن ويسجل في سجل التدقيق.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("سبب إصدار القيد العكسي (إلزامي)") },
                        modifier = Modifier.fillMaxWidth().testTag("reversal_reason_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { onReverseEntry(item.entry.id, reason); showReverseConfirm = false },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAccent),
                    modifier = Modifier.testTag("confirm_reversal_btn")
                ) { Text("اعتماد القيد العكسي") }
            },
            dismissButton = { TextButton(onClick = { showReverseConfirm = false }) { Text("إلغاء") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FxRevaluationScreen(
    state: BravoUiState,
    onBack: () -> Unit,
    onConfirm: (Long, String, String) -> Unit
) {
    val baseCcy = state.activeCompany?.baseCurrencyCode ?: "SAR"
    val foreignCurrencies = remember(state.currencies, baseCcy) {
        state.currencies.filter { it.isActive && it.code != baseCcy }.map { it.code }
    }
    val postables = remember(state.accounts) { state.accounts.filter { it.isPostable && it.isActive } }
    var selAcc by remember { mutableStateOf(postables.firstOrNull { it.code.startsWith("1101") || it.code.startsWith("1102") } ?: postables.firstOrNull()) }
    var accExp by remember { mutableStateOf(false) }
    var selCcy by remember { mutableStateOf(foreignCurrencies.firstOrNull() ?: "USD") }
    var ccyExp by remember { mutableStateOf(false) }
    var newRate by remember { mutableStateOf("") }

    BravoFullScreenScaffold(
        title = "إعادة تقييم العملات الأجنبية",
        subtitle = "احتساب فروق تقييم الصرف مقابل $baseCcy",
        onBack = onBack,
        bottomBar = {
            Surface(tonalElevation = 3.dp, shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("إلغاء") }
                    Button(
                        onClick = { selAcc?.let { onConfirm(it.id, selCcy, newRate) } },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = PureWhite),
                        modifier = Modifier.weight(1.4f)
                    ) {
                        Icon(Icons.Default.CurrencyExchange, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("ترحيل التقييم", fontWeight = FontWeight.Bold)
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
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "يحتسب النظام رصيد الحساب بالعملة الأجنبية ويُثبت قيد أرباح (4302) أو خسائر (5203) فروق العملة تلقائياً.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(14.dp)
                )
            }

            ExposedDropdownMenuBox(expanded = accExp, onExpandedChange = { accExp = !accExp }) {
                OutlinedTextField(
                    value = selAcc?.let { "${it.code} - ${it.nameAr}" } ?: "",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("الحساب المراد تقييمه") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(accExp) },
                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                )
                ExposedDropdownMenu(expanded = accExp, onDismissRequest = { accExp = false }) {
                    postables.forEach { a ->
                        DropdownMenuItem(text = { Text("${a.code} - ${a.nameAr}") }, onClick = { selAcc = a; accExp = false })
                    }
                }
            }

            ExposedDropdownMenuBox(expanded = ccyExp, onExpandedChange = { ccyExp = !ccyExp }) {
                OutlinedTextField(
                    value = selCcy,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("العملة الأجنبية") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(ccyExp) },
                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                )
                ExposedDropdownMenu(expanded = ccyExp, onDismissRequest = { ccyExp = false }) {
                    foreignCurrencies.forEach { c ->
                        DropdownMenuItem(text = { Text(c) }, onClick = { selCcy = c; ccyExp = false })
                    }
                }
            }

            OutlinedTextField(
                value = newRate,
                onValueChange = { newRate = it },
                label = { Text("سعر الصرف الجديد (بـ $baseCcy)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
