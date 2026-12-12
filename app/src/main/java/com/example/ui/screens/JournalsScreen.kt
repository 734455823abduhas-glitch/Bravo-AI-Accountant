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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.date.DateUtils
import com.example.core.decimal.DecimalMath
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.CostCenterEntity
import com.example.data.local.entity.JournalEntryWithLines
import com.example.data.local.enums.EntryStatus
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
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import com.example.ui.viewmodel.BravoUiState

@Composable
fun JournalsScreen(
    state: BravoUiState,
    onBack: () -> Unit,
    onOpenComposer: () -> Unit,
    onOpenEntryDetail: (Long) -> Unit,
    onOpenFxRevaluation: () -> Unit,
    onPostEntry: (Long) -> Unit,
    onDeleteDraft: (Long) -> Unit,
    onReverseEntry: (Long, String) -> Unit
) {
    var statusFilter by remember { mutableStateOf<EntryStatus?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var reversingTarget by remember { mutableStateOf<JournalEntryWithLines?>(null) }

    val baseCurrency = state.activeCompany?.baseCurrencyCode ?: "SAR"
    val accountMap = remember(state.accounts) { state.accounts.associateBy { it.id } }
    val costCenterMap = remember(state.costCenters) { state.costCenters.associateBy { it.id } }

    val filteredEntries = remember(state.journalEntries, statusFilter, searchQuery) {
        val byStatus = if (statusFilter == null) state.journalEntries
        else state.journalEntries.filter { it.entry.status == statusFilter }
        val q = searchQuery.trim()
        if (q.isEmpty()) byStatus
        else byStatus.filter {
            it.entry.entryNumber.contains(q, ignoreCase = true) ||
                it.entry.description.contains(q, ignoreCase = true) ||
                it.entry.entryType.labelAr.contains(q, ignoreCase = true)
        }
    }

    BravoFullScreenScaffold(
        title = "القيود اليومية",
        subtitle = "${state.journalEntries.size} قيد • ${state.journalEntries.count { it.entry.status == EntryStatus.POSTED }} مرحل",
        onBack = onBack,
        actions = {
            IconButton(
                onClick = onOpenFxRevaluation,
                modifier = Modifier.testTag("fx_reval_btn")
            ) {
                Icon(Icons.Default.CurrencyExchange, contentDescription = "إعادة تقييم العملات")
            }
            IconButton(onClick = onOpenComposer) {
                Icon(Icons.Default.Add, contentDescription = "إنشاء قيد جديد")
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onOpenComposer,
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
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            BravoSearchField(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                placeholder = "بحث برقم القيد أو البيان أو النوع..."
            )

            Spacer(Modifier.height(8.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                BravoEmptyStateCard(
                    icon = Icons.Default.ReceiptLong,
                    title = "لا توجد قيود أو مستندات مطابقة",
                    subtitle = "اضغط على زر (+) لإنشاء قيد يومية مزدوج أو سند قبض/صرف"
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 96.dp)
                ) {
                    items(filteredEntries, key = { it.entry.id }) { item ->
                        JournalEntryCard(
                            item = item,
                            baseCurrency = baseCurrency,
                            accountMap = accountMap,
                            costCenterMap = costCenterMap,
                            onClick = { onOpenEntryDetail(item.entry.id) },
                            onPost = { onPostEntry(item.entry.id) },
                            onDeleteDraft = { onDeleteDraft(item.entry.id) },
                            onReverse = { reversingTarget = item }
                        )
                    }
                }
            }
        }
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
    onClick: () -> Unit,
    onPost: () -> Unit,
    onDeleteDraft: () -> Unit,
    onReverse: () -> Unit
) {
    val entry = item.entry
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val statusColors = when (entry.status) {
        EntryStatus.DRAFT -> WarningAmberContainer to WarningAmber
        EntryStatus.POSTED -> BalancedGreenContainer to BalancedGreen
        EntryStatus.REVERSED -> CrimsonContainer to CrimsonAccent
    }

    Card(
        onClick = onClick,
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
                            color = if (isDark) DarkInteractiveBlue else NavyPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                        StatusPill(label = entry.entryType.labelAr, containerColor = NavyContainer, contentColor = NavyPrimary, compact = true)
                    }
                    Text(
                        text = "${DateUtils.formatDate(entry.entryDate)} • ${entry.currencyCode} (سعر: ${DecimalMath.formatRate(entry.exchangeRate)})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(label = entry.status.labelAr, containerColor = statusColors.first, contentColor = statusColors.second)
            }

            Spacer(Modifier.height(8.dp))
            Text(entry.description, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            HorizontalDivider()
            Spacer(Modifier.height(6.dp))

            item.lines.sortedBy { it.lineOrder }.take(4).forEach { line ->
                val acc = accountMap[line.accountId]
                val cc = line.costCenterId?.let { costCenterMap[it] }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${acc?.code ?: ""} ${acc?.nameAr ?: "حساب #${line.accountId}"}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        if (cc != null || line.description.isNotBlank()) {
                            Text(
                                text = listOfNotNull(cc?.let { "مركز: ${it.nameAr}" }, line.description.takeIf { it.isNotBlank() }).joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (DecimalMath.isPositive(line.debitBase)) {
                        MonoAmountText(line.debitBase, baseCurrency, color = if (isDark) DarkInteractiveBlue else NavyPrimary, fontSize = 13.sp)
                        Spacer(Modifier.width(6.dp))
                        StatusPill("مدين", NavyContainer, NavyPrimary, compact = true)
                    } else {
                        MonoAmountText(line.creditBase, baseCurrency, color = CrimsonAccent, fontSize = 13.sp)
                        Spacer(Modifier.width(6.dp))
                        StatusPill("دائن", CrimsonContainer, CrimsonAccent, compact = true)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider()
            Spacer(Modifier.height(8.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                MonoAmountText(amount = entry.totalDebitBase, currencyCode = baseCurrency, fontSize = 14.sp)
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
                            Button(onClick = onPost, colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)) {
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
                            Text("معكوس بالقيد #${entry.reversedByEntryId ?: "-"}", style = MaterialTheme.typography.labelSmall, color = CrimsonAccent)
                        }
                    }
                }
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
                Text("لا يُسمح بتعديل القيود المرحلة مباشرة. سيتم إنشاء قيد عكسي جديد يقلب أطراف المدين والدائن ويسجل في سجل التدقيق.", style = MaterialTheme.typography.bodySmall)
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
            ) { Text("اعتماد القيد العكسي") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}
