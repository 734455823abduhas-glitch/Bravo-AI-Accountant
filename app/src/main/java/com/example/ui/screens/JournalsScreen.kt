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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.date.DateUtils
import com.example.core.decimal.DecimalMath
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.CostCenterEntity
import com.example.data.local.entity.JournalEntryWithLines
import com.example.data.local.enums.DocumentType
import com.example.data.local.enums.EntryStatus
import com.example.data.local.enums.EntryType
import com.example.domain.engine.JournalLineInput
import com.example.ui.components.MonoAmountText
import com.example.ui.components.StatusPill
import com.example.ui.theme.BalancedGreen
import com.example.ui.theme.BalancedGreenContainer
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NavyContainer
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PureWhite
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import com.example.ui.viewmodel.BravoUiState
import java.math.BigDecimal

@Composable
fun JournalsScreen(
    state: BravoUiState,
    openComposerImmediately: Boolean = false,
    onComposerOpenedConsumed: () -> Unit = {},
    onLookupHistoricalRate: suspend (String, Long) -> BigDecimal?,
    onCreateEntry: (
        docType: DocumentType,
        entryType: EntryType,
        entryDate: Long,
        currencyCode: String,
        exchangeRate: BigDecimal?,
        referenceNo: String?,
        description: String,
        lines: List<JournalLineInput>,
        postImmediately: Boolean,
        onSuccess: () -> Unit
    ) -> Unit,
    onPostEntry: (Long) -> Unit,
    onDeleteDraft: (Long) -> Unit,
    onReverseEntry: (Long, String) -> Unit,
    onPostFxRevaluation: (Long, String, String, () -> Unit) -> Unit = { _, _, _, _ -> }
) {
    var statusFilter by remember { mutableStateOf<EntryStatus?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var showFxDialog by remember { mutableStateOf(false) }
    var reversingTarget by remember { mutableStateOf<JournalEntryWithLines?>(null) }

    LaunchedEffect(openComposerImmediately) {
        if (openComposerImmediately) {
            showEditor = true
            onComposerOpenedConsumed()
        }
    }

    val baseCurrency = state.activeCompany?.baseCurrencyCode ?: "SAR"
    val accountMap = remember(state.accounts) { state.accounts.associateBy { it.id } }
    val costCenterMap = remember(state.costCenters) { state.costCenters.associateBy { it.id } }

    val filteredEntries = remember(state.journalEntries, statusFilter) {
        if (statusFilter == null) state.journalEntries
        else state.journalEntries.filter { it.entry.status == statusFilter }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showEditor = true },
                containerColor = CrimsonAccent,
                contentColor = PureWhite,
                modifier = Modifier.testTag("new_journal_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "إنشاء قيد أو سند جديد")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    OutlinedButton(onClick = { showFxDialog = true }, modifier = Modifier.testTag("fx_reval_btn")) {
                        Text("إعادة تقييم العملات")
                    }
                }
                item {
                    FilterChip(
                        selected = statusFilter == null,
                        onClick = { statusFilter = null },
                        label = { Text("الكل (${state.journalEntries.size})") }
                    )
                }
                EntryStatus.entries.forEach { st ->
                    item {
                        val count = state.journalEntries.count { it.entry.status == st }
                        FilterChip(
                            selected = statusFilter == st,
                            onClick = { statusFilter = st },
                            label = { Text("${st.labelAr} ($count)") }
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            if (filteredEntries.isEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("لا توجد قيود أو مستندات مطابقة", fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "اضغط على زر (+) لإنشاء قيد يومية مزدوج أو سند قبض/صرف",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 84.dp)
                ) {
                    items(filteredEntries, key = { it.entry.id }) { item ->
                        JournalEntryCard(
                            item = item,
                            baseCurrency = baseCurrency,
                            accountMap = accountMap,
                            costCenterMap = costCenterMap,
                            onPost = { onPostEntry(item.entry.id) },
                            onDeleteDraft = { onDeleteDraft(item.entry.id) },
                            onReverse = { reversingTarget = item }
                        )
                    }
                }
            }
        }
    }

    if (showEditor) {
        JournalComposerDialog(
            state = state,
            onLookupHistoricalRate = onLookupHistoricalRate,
            onDismiss = { showEditor = false },
            onSave = { docType, entryType, date, currency, rate, refNo, desc, lines, postNow ->
                onCreateEntry(docType, entryType, date, currency, rate, refNo, desc, lines, postNow) {
                    showEditor = false
                }
            }
        )
    }

    reversingTarget?.let { target ->
        ReversalEntryDialog(
            entryNumber = target.entry.entryNumber,
            onDismiss = { reversingTarget = null },
            onConfirm = { reason ->
                onReverseEntry(target.entry.id, reason)
                reversingTarget = null
            }
        )
    }
}

@Composable
private fun JournalEntryCard(
    item: JournalEntryWithLines,
    baseCurrency: String,
    accountMap: Map<Long, AccountEntity>,
    costCenterMap: Map<Long, CostCenterEntity>,
    onPost: () -> Unit,
    onDeleteDraft: () -> Unit,
    onReverse: () -> Unit
) {
    val entry = item.entry
    val statusColors = when (entry.status) {
        EntryStatus.DRAFT -> WarningAmberContainer to WarningAmber
        EntryStatus.POSTED -> BalancedGreenContainer to BalancedGreen
        EntryStatus.REVERSED -> CrimsonContainer to CrimsonAccent
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = entry.entryNumber,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = NavyPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                        StatusPill(
                            label = entry.entryType.labelAr,
                            containerColor = NavyContainer,
                            contentColor = NavyPrimary
                        )
                    }
                    Text(
                        text = "${DateUtils.formatDate(entry.entryDate)} • ${entry.currencyCode} (سعر: ${DecimalMath.formatRate(entry.exchangeRate)})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    label = entry.status.labelAr,
                    containerColor = statusColors.first,
                    contentColor = statusColors.second
                )
            }

            Spacer(Modifier.height(8.dp))
            Text(entry.description, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            HorizontalDivider()
            Spacer(Modifier.height(6.dp))

            item.lines.sortedBy { it.lineOrder }.forEach { line ->
                val acc = accountMap[line.accountId]
                val cc = line.costCenterId?.let { costCenterMap[it] }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${acc?.code ?: ""} ${acc?.nameAr ?: "حساب #${line.accountId}"}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                        if (cc != null || line.description.isNotBlank()) {
                            Text(
                                text = listOfNotNull(cc?.let { "مركز: ${it.nameAr}" }, line.description.takeIf { it.isNotBlank() }).joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (DecimalMath.isPositive(line.debitBase)) {
                        MonoAmountText(
                            amount = line.debitBase,
                            currencyCode = baseCurrency,
                            color = NavyPrimary,
                            fontSize = 13.sp
                        )
                        Spacer(Modifier.width(6.dp))
                        StatusPill("مدين", NavyContainer, NavyPrimary)
                    } else {
                        MonoAmountText(
                            amount = line.creditBase,
                            currencyCode = baseCurrency,
                            color = CrimsonAccent,
                            fontSize = 13.sp
                        )
                        Spacer(Modifier.width(6.dp))
                        StatusPill("دائن", CrimsonContainer, CrimsonAccent)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider()
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MonoAmountText(
                    amount = entry.totalDebitBase,
                    currencyCode = baseCurrency,
                    fontSize = 14.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (entry.status) {
                        EntryStatus.DRAFT -> {
                            OutlinedButton(
                                onClick = onDeleteDraft,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonAccent),
                                border = BorderStroke(1.dp, CrimsonAccent)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("حذف")
                            }
                            Button(
                                onClick = onPost,
                                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("ترحيل")
                            }
                        }
                        EntryStatus.POSTED -> {
                            OutlinedButton(
                                onClick = onReverse,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonAccent),
                                border = BorderStroke(1.dp, CrimsonAccent)
                            ) {
                                Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("قيد عكسي")
                            }
                        }
                        EntryStatus.REVERSED -> {
                            Text(
                                text = "معكوس بالقيد #${entry.reversedByEntryId ?: "-"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = CrimsonAccent
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class DraftLineUi(
    val account: AccountEntity? = null,
    val costCenter: CostCenterEntity? = null,
    val debitText: String = "",
    val creditText: String = "",
    val note: String = ""
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JournalComposerDialog(
    state: BravoUiState,
    onLookupHistoricalRate: suspend (String, Long) -> BigDecimal?,
    onDismiss: () -> Unit,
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

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "محرر القيود والمستندات المزدوجة",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = NavyPrimary
                )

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
                                    onClick = {
                                        selectedDocType = dt
                                        docTypeExpanded = false
                                    }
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
                                    onClick = {
                                        selectedCurrency = cur.code
                                        currencyExpanded = false
                                    }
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("أسطر القيد المحاسبي", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { draftLines.add(DraftLineUi(account = postableAccounts.firstOrNull())) }) {
                        Icon(Icons.Default.Add, contentDescription = null)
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

                // Balance Indicator Bar
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isBalanced) BalancedGreenContainer else CrimsonContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("إجمالي المدين ($baseCurrency):", fontWeight = FontWeight.Bold)
                            MonoAmountText(totalDebitBase, baseCurrency, color = NavyPrimary)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("إجمالي الدائن ($baseCurrency):", fontWeight = FontWeight.Bold)
                            MonoAmountText(totalCreditBase, baseCurrency, color = CrimsonAccent)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (isBalanced) "الحالة: القيد متوازن وجاهز للترحيل ✓" else "الفرق (غير متوازن):",
                                fontWeight = FontWeight.Bold,
                                color = if (isBalanced) BalancedGreen else CrimsonAccent
                            )
                            if (!isBalanced) {
                                MonoAmountText(diffBase, baseCurrency, color = CrimsonAccent)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(onClick = onDismiss) { Text("إلغاء") }
                    Spacer(Modifier.weight(1f))
                    OutlinedButton(
                        onClick = {
                            val inputs = buildLineInputs(draftLines, selectedCurrency, parsedRate)
                            onSave(
                                selectedDocType,
                                if (selectedDocType == DocumentType.OPENING_BALANCE) EntryType.OPENING else EntryType.STANDARD,
                                entryDate,
                                selectedCurrency,
                                parsedRate,
                                referenceNo,
                                description,
                                inputs,
                                false
                            )
                        },
                        modifier = Modifier.testTag("save_draft_journal_btn")
                    ) {
                        Text("حفظ كمسودة")
                    }
                    Button(
                        onClick = {
                            val inputs = buildLineInputs(draftLines, selectedCurrency, parsedRate)
                            onSave(
                                selectedDocType,
                                if (selectedDocType == DocumentType.OPENING_BALANCE) EntryType.OPENING else EntryType.STANDARD,
                                entryDate,
                                selectedCurrency,
                                parsedRate,
                                referenceNo,
                                description,
                                inputs,
                                true
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                        modifier = Modifier.testTag("post_journal_btn")
                    ) {
                        Text("حفظ وترحيل")
                    }
                }
            }
        }
    }
}

private fun buildLineInputs(
    draftLines: List<DraftLineUi>,
    currencyCode: String,
    rate: BigDecimal
): List<JournalLineInput> {
    return draftLines.mapNotNull { row ->
        val acc = row.account ?: return@mapNotNull null
        JournalLineInput(
            accountId = acc.id,
            costCenterId = row.costCenter?.id,
            currencyCode = currencyCode,
            exchangeRate = rate,
            debitForeign = DecimalMath.parseOrZero(row.debitText),
            creditForeign = DecimalMath.parseOrZero(row.creditText),
            description = row.note
        )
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
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("السطر #${index + 1}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                if (canRemove) {
                    IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.RemoveCircleOutline, contentDescription = "إزالة السطر", tint = CrimsonAccent)
                    }
                }
            }

            ExposedDropdownMenuBox(
                expanded = accExpanded,
                onExpandedChange = { accExpanded = !accExpanded }
            ) {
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
                            onClick = {
                                onUpdate(row.copy(account = acc))
                                accExpanded = false
                            }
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
                        DropdownMenuItem(
                            text = { Text("بدون مركز تكلفة") },
                            onClick = {
                                onUpdate(row.copy(costCenter = null))
                                ccExpanded = false
                            }
                        )
                        costCenters.forEach { cc ->
                            DropdownMenuItem(
                                text = { Text("${cc.code} - ${cc.nameAr}") },
                                onClick = {
                                    onUpdate(row.copy(costCenter = cc))
                                    ccExpanded = false
                                }
                            )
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
private fun ReversalEntryDialog(
    entryNumber: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إصدار قيد عكسي للقيد $entryNumber", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "لا يُسمح بتعديل القيود المرحلة مباشرة. سيتم إنشاء قيد عكسي جديد يقلب أطراف المدين والدائن ويسجل في سجل التدقيق.",
                    style = MaterialTheme.typography.bodySmall
                )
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
                onClick = { onConfirm(reason) },
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonAccent),
                modifier = Modifier.testTag("confirm_reversal_btn")
            ) {
                Text("اعتماد القيد العكسي")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FxRevaluationDialog(
    state: BravoUiState,
    onDismiss: () -> Unit,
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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إعادة تقييم فروق العملات الأجنبية", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "يحتسب النظام رصيد الحساب بالعملة الأجنبية ويُثبت قيد أرباح (4302) أو خسائر (5203) فروق العملة تلقائياً.",
                    style = MaterialTheme.typography.bodySmall
                )
                ExposedDropdownMenuBox(expanded = accExp, onExpandedChange = { accExp = !accExp }) {
                    OutlinedTextField(
                        value = selAcc?.let { "${it.code} - ${it.nameAr}" } ?: "",
                        onValueChange = {}, readOnly = true, label = { Text("الحساب المراد تقييمه") },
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
                        value = selCcy, onValueChange = {}, readOnly = true, label = { Text("العملة الأجنبية") },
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
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { selAcc?.let { onConfirm(it.id, selCcy, newRate) } },
                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
            ) { Text("ترحيل التقييم") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

