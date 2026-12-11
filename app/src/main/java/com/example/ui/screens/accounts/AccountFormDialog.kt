package com.example.ui.screens.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.AccountEntity
import com.example.data.local.enums.AccountClassification
import com.example.data.local.enums.AccountType
import com.example.data.local.enums.NormalBalance
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.DarkCrimson
import com.example.ui.theme.DarkCrimsonContainer
import com.example.ui.theme.DarkInteractiveBlue
import com.example.ui.theme.DarkSecondaryText
import com.example.ui.theme.NavyContainer
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PureWhite
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountFormDialog(
    accounts: List<AccountEntity>,
    currencies: List<String>,
    editingAccount: AccountEntity?,
    initialParent: AccountEntity?,
    onSuggestNextCode: suspend (parentId: Long?) -> String,
    onDismiss: () -> Unit,
    onCreate: (
        parentId: Long?,
        code: String,
        nameAr: String,
        nameEn: String,
        accountType: AccountType,
        classification: AccountClassification,
        normalBalance: NormalBalance,
        isPostable: Boolean,
        currencyCode: String?,
        requireCostCenter: Boolean,
        notes: String?
    ) -> Unit,
    onUpdate: (
        accountId: Long,
        parentId: Long?,
        code: String,
        nameAr: String,
        nameEn: String,
        accountType: AccountType,
        classification: AccountClassification,
        normalBalance: NormalBalance,
        isPostable: Boolean,
        currencyCode: String?,
        requireCostCenter: Boolean,
        isActive: Boolean,
        notes: String?
    ) -> Unit
) {
    val isEdit = editingAccount != null
    val scope = rememberCoroutineScope()
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val interactiveColor = if (isDark) DarkInteractiveBlue else NavyPrimary

    val resolvedInitialParent = remember(editingAccount, initialParent, accounts) {
        if (editingAccount != null) {
            accounts.firstOrNull { it.id == editingAccount.parentId }
        } else {
            initialParent
        }
    }

    var selectedParent by remember { mutableStateOf(resolvedInitialParent) }
    var parentExpanded by remember { mutableStateOf(false) }

    var code by remember { mutableStateOf(editingAccount?.code.orEmpty()) }
    var nameAr by remember { mutableStateOf(editingAccount?.nameAr.orEmpty()) }
    var nameEn by remember { mutableStateOf(editingAccount?.nameEn.orEmpty()) }
    var accountType by remember {
        mutableStateOf(
            editingAccount?.accountType
                ?: resolvedInitialParent?.accountType
                ?: AccountType.ASSET
        )
    }
    var typeExpanded by remember { mutableStateOf(false) }

    var classification by remember {
        mutableStateOf(
            editingAccount?.classification
                ?: resolvedInitialParent?.classification
                ?: AccountClassification.GENERAL
        )
    }
    var classExpanded by remember { mutableStateOf(false) }

    var normalBalance by remember {
        mutableStateOf(
            editingAccount?.normalBalance
                ?: resolvedInitialParent?.normalBalance
                ?: accountType.defaultNormalBalance
        )
    }

    var isPostable by remember { mutableStateOf(editingAccount?.isPostable ?: true) }
    var selectedCurrency by remember { mutableStateOf(editingAccount?.currencyCode) }
    var currencyExpanded by remember { mutableStateOf(false) }
    var requireCostCenter by remember { mutableStateOf(editingAccount?.requireCostCenter ?: false) }
    var isActive by remember { mutableStateOf(editingAccount?.isActive ?: true) }
    var notes by remember { mutableStateOf(editingAccount?.notes.orEmpty()) }

    // Auto-number new accounts whenever parent changes
    LaunchedEffect(selectedParent, isEdit) {
        if (!isEdit) {
            code = onSuggestNextCode(selectedParent?.id)
        }
    }

    val eligibleParents = remember(accounts, editingAccount) {
        if (editingAccount == null) accounts
        else accounts.filter {
            it.id != editingAccount.id && !it.path.startsWith(editingAccount.path)
        }
    }

    val filteredClassifications = remember(accountType) {
        AccountClassification.entries.filter {
            it.recommendedType == null || it.recommendedType == accountType
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isEdit) "تعديل بيانات الحساب" else "إضافة حساب جديد في الشجرة",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExposedDropdownMenuBox(
                    expanded = parentExpanded,
                    onExpandedChange = { parentExpanded = !parentExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedParent?.let { "${it.code} - ${it.nameAr}" }
                            ?: "حساب رئيسي (المستوى 1)",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("الحساب الأب") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = parentExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = parentExpanded,
                        onDismissRequest = { parentExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("حساب رئيسي (المستوى 1)") },
                            onClick = {
                                selectedParent = null
                                parentExpanded = false
                            }
                        )
                        eligibleParents.forEach { acc ->
                            DropdownMenuItem(
                                text = { Text("${acc.code} - ${acc.nameAr} (م${acc.level})") },
                                onClick = {
                                    selectedParent = acc
                                    accountType = acc.accountType
                                    normalBalance = acc.normalBalance
                                    classification = acc.classification
                                    parentExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("رقم الحساب (آلي مع إمكانية التخصيص)") },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                scope.launch { code = onSuggestNextCode(selectedParent?.id) }
                            }
                        ) {
                            Icon(
                                Icons.Default.AutoFixHigh,
                                contentDescription = "ترقيم آلي",
                                tint = interactiveColor
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_code_input")
                )

                OutlinedTextField(
                    value = nameAr,
                    onValueChange = { nameAr = it },
                    label = { Text("اسم الحساب (عربي)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_name_ar_input")
                )

                OutlinedTextField(
                    value = nameEn,
                    onValueChange = { nameEn = it },
                    label = { Text("اسم الحساب (إنجليزي - اختياري)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                ExposedDropdownMenuBox(
                    expanded = typeExpanded,
                    onExpandedChange = {
                        if (selectedParent == null) typeExpanded = !typeExpanded
                    }
                ) {
                    OutlinedTextField(
                        value = accountType.labelAr,
                        onValueChange = {},
                        readOnly = true,
                        enabled = selectedParent == null,
                        label = { Text("نوع الحساب الرئيسي") },
                        trailingIcon = {
                            if (selectedParent == null) {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeExpanded)
                            }
                        },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = typeExpanded,
                        onDismissRequest = { typeExpanded = false }
                    ) {
                        AccountType.entries.forEach { t ->
                            DropdownMenuItem(
                                text = { Text(t.labelAr) },
                                onClick = {
                                    accountType = t
                                    normalBalance = t.defaultNormalBalance
                                    classification = AccountClassification.GENERAL
                                    typeExpanded = false
                                }
                            )
                        }
                    }
                }

                ExposedDropdownMenuBox(
                    expanded = classExpanded,
                    onExpandedChange = { classExpanded = !classExpanded }
                ) {
                    OutlinedTextField(
                        value = classification.labelAr,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("التصنيف المحاسبي") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = classExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = classExpanded,
                        onDismissRequest = { classExpanded = false }
                    ) {
                        filteredClassifications.forEach { cls ->
                            DropdownMenuItem(
                                text = { Text(cls.labelAr) },
                                onClick = {
                                    classification = cls
                                    if (cls == AccountClassification.CONTRA_ASSET) {
                                        normalBalance = NormalBalance.CREDIT
                                    }
                                    classExpanded = false
                                }
                            )
                        }
                    }
                }

                // Normal Balance Selector (Debit vs Credit)
                Column {
                    Text(
                        text = "طبيعة الحساب",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NormalBalance.entries.forEach { nb ->
                            val selected = normalBalance == nb
                            FilterChip(
                                selected = selected,
                                onClick = { normalBalance = nb },
                                label = {
                                    Text(
                                        nb.labelAr,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = if (nb == NormalBalance.DEBIT) {
                                        if (isDark) DarkInteractiveBlue.copy(alpha = 0.22f) else NavyContainer
                                    } else {
                                        if (isDark) DarkCrimsonContainer else CrimsonAccent.copy(alpha = 0.14f)
                                    },
                                    selectedLabelColor = if (nb == NormalBalance.DEBIT) {
                                        if (isDark) DarkInteractiveBlue else NavyPrimary
                                    } else {
                                        if (isDark) DarkCrimson else CrimsonAccent
                                    },
                                    labelColor = if (isDark) DarkSecondaryText else NavyPrimary
                                ),
                                modifier = Modifier.testTag("normal_balance_${nb.name.lowercase()}")
                            )
                        }
                    }
                }

                ExposedDropdownMenuBox(
                    expanded = currencyExpanded,
                    onExpandedChange = { currencyExpanded = !currencyExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedCurrency ?: "متعدد العملات (غير مقيد)",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("العملة المقيدة") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = currencyExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = currencyExpanded,
                        onDismissRequest = { currencyExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("متعدد العملات (غير مقيد)") },
                            onClick = {
                                selectedCurrency = null
                                currencyExpanded = false
                            }
                        )
                        currencies.forEach { c ->
                            DropdownMenuItem(
                                text = { Text(c) },
                                onClick = {
                                    selectedCurrency = c
                                    currencyExpanded = false
                                }
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = isPostable,
                        onCheckedChange = { isPostable = it },
                        modifier = Modifier.testTag("account_postable_checkbox")
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("حساب حركة يقبل الترحيل (إلغاء التحديد = تجميعي)")
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = requireCostCenter,
                        onCheckedChange = { requireCostCenter = it }
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("إلزام تحديد مركز تكلفة في القيود")
                }

                if (isEdit) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = isActive,
                            onCheckedChange = { isActive = it }
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("الحساب نشط ومتاح للعمليات")
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("ملاحظات (اختياري)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val acc = editingAccount
                    if (acc == null) {
                        onCreate(
                            selectedParent?.id,
                            code,
                            nameAr,
                            nameEn,
                            accountType,
                            classification,
                            normalBalance,
                            isPostable,
                            selectedCurrency,
                            requireCostCenter,
                            notes
                        )
                    } else {
                        onUpdate(
                            acc.id,
                            selectedParent?.id,
                            code,
                            nameAr,
                            nameEn,
                            accountType,
                            classification,
                            normalBalance,
                            isPostable,
                            selectedCurrency,
                            requireCostCenter,
                            isActive,
                            notes
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isDark) DarkInteractiveBlue else NavyPrimary,
                    contentColor = if (isDark) NavyPrimary else PureWhite
                ),
                modifier = Modifier
                    .padding(end = 4.dp)
                    .testTag("save_account_btn")
            ) {
                Text(if (isEdit) "حفظ التعديلات" else "حفظ الحساب")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}
