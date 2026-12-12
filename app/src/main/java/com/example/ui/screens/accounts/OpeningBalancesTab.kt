package com.example.ui.screens.accounts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.date.DateUtils
import com.example.core.decimal.DecimalMath
import com.example.data.local.entity.OpeningBalanceBatchWithLines
import com.example.data.local.enums.OpeningBalanceStatus
import com.example.ui.components.BravoFullScreenScaffold
import com.example.ui.components.MonoAmountText
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.BalancedGreen
import com.example.ui.theme.BalancedGreenContainer
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.DarkBalancedContainer
import com.example.ui.theme.DarkBalancedTeal
import com.example.ui.theme.DarkCrimson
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

@Composable
fun OpeningBalancesScreen(
    state: BravoUiState,
    onBack: () -> Unit,
    onOpenNewComposer: () -> Unit,
    onOpenEditComposer: (OpeningBalanceBatchWithLines) -> Unit,
    onApproveBatch: (batchId: Long, postOpeningEntry: Boolean, onSuccess: () -> Unit) -> Unit,
    onDeleteDraft: (batchId: Long) -> Unit
) {
    BravoFullScreenScaffold(
        title = "الأرصدة الافتتاحية",
        subtitle = "دفعات الأرصدة متعددة العملات وترحيل القيد الافتتاحي",
        onBack = onBack,
        actions = {
            IconButton(
                onClick = onOpenNewComposer,
                modifier = Modifier.testTag("new_opening_balance_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = "إدخال أرصدة")
            }
        }
    ) { innerPadding ->
        OpeningBalancesListContent(
            state = state,
            onOpenNewComposer = onOpenNewComposer,
            onOpenEditComposer = onOpenEditComposer,
            onApproveBatch = onApproveBatch,
            onDeleteDraft = onDeleteDraft,
            modifier = Modifier.padding(innerPadding)
        )
    }
}

@Composable
fun OpeningBalancesListContent(
    state: BravoUiState,
    onOpenNewComposer: () -> Unit,
    onOpenEditComposer: (OpeningBalanceBatchWithLines) -> Unit,
    onApproveBatch: (batchId: Long, postOpeningEntry: Boolean, onSuccess: () -> Unit) -> Unit,
    onDeleteDraft: (batchId: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val baseCurrency = state.activeCompany?.baseCurrencyCode ?: "SAR"
    val accountsById = remember(state.accounts) { state.accounts.associateBy { it.id } }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val primaryTextColor = if (isDark) PureWhite else NavyPrimary
    val secondaryTextColor = if (isDark) DarkSecondaryText else SlateTextMuted
    val interactiveColor = if (isDark) DarkInteractiveBlue else NavyPrimary
    val negativeColor = if (isDark) DarkCrimson else CrimsonAccent
    val positiveColor = if (isDark) DarkBalancedTeal else BalancedGreen

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            SectionHeader(
                title = "دفعات الأرصدة الافتتاحية (${state.openingBalanceBatches.size})",
                subtitle = "حفظ كمسودة أو اعتماد وربط بقيد افتتاحي متوازن",
                trailing = {
                    Button(
                        onClick = onOpenNewComposer,
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonAccent, contentColor = PureWhite)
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
                        Text("لا توجد دفعات أرصدة افتتاحية مسجلة حتى الآن.", fontWeight = FontWeight.Bold)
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
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(batch.batchNumber, fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold, color = interactiveColor)
                                Text(batch.description, style = MaterialTheme.typography.titleSmall, color = primaryTextColor, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "تاريخ الافتتاح: ${DateUtils.formatDate(batch.asOfDate)} • ${item.lines.size} سطر",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = secondaryTextColor
                                )
                            }
                            StatusPill(
                                label = batch.status.labelAr,
                                containerColor = if (isApproved) (if (isDark) DarkBalancedContainer else BalancedGreenContainer) else WarningAmberContainer,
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

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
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
                                MonoAmountText(diff, baseCurrency, color = if (DecimalMath.isZero(diff)) positiveColor else negativeColor)
                            }
                        }

                        item.lines.take(3).forEach { line ->
                            val acc = accountsById[line.accountId]
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    text = acc?.let { "${it.code} - ${it.nameAr}" } ?: "#${line.accountId}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = primaryTextColor,
                                    modifier = Modifier.weight(1f)
                                )
                                if (DecimalMath.isPositive(line.debitForeign)) {
                                    Text("مدين ${DecimalMath.formatMoney(line.debitForeign, 2, line.currencyCode)}", style = MaterialTheme.typography.labelSmall, color = interactiveColor)
                                } else {
                                    Text("دائن ${DecimalMath.formatMoney(line.creditForeign, 2, line.currencyCode)}", style = MaterialTheme.typography.labelSmall, color = negativeColor)
                                }
                            }
                        }

                        if (!isApproved) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { onOpenEditComposer(item) }, modifier = Modifier.weight(1f)) {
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
}
