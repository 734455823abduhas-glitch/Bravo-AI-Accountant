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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.AccountEntity
import com.example.data.local.enums.AccountType
import com.example.domain.engine.AccountTreeNode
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
import com.example.ui.viewmodel.BravoUiState

@Composable
fun ChartOfAccountsScreen(
    state: BravoUiState,
    onCreateAccount: (
        parentId: Long?,
        code: String,
        nameAr: String,
        nameEn: String,
        accountType: AccountType,
        isPostable: Boolean,
        currencyCode: String?,
        requireCostCenter: Boolean,
        onSuccess: () -> Unit
    ) -> Unit,
    onToggleActive: (Long, Boolean) -> Unit,
    onDeleteAccount: (Long) -> Unit,
    onOpenStatement: (AccountEntity) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var preselectedParent by remember { mutableStateOf<AccountEntity?>(null) }

    val baseCurrency = state.activeCompany?.baseCurrencyCode ?: "SAR"
    val filteredNodes = remember(state.accountTree, searchQuery) {
        if (searchQuery.isBlank()) {
            state.accountTree
        } else {
            val q = searchQuery.trim()
            state.accountTree.filter {
                it.account.code.contains(q, ignoreCase = true) ||
                    it.account.nameAr.contains(q, ignoreCase = true) ||
                    it.account.nameEn.contains(q, ignoreCase = true)
            }
        }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    preselectedParent = null
                    showCreateDialog = true
                },
                containerColor = CrimsonAccent,
                contentColor = PureWhite,
                modifier = Modifier.testTag("add_root_account_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "إضافة حساب جديد")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("بحث برمز أو اسم الحساب...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("coa_search_input")
            )
            Spacer(Modifier.height(10.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 84.dp)
            ) {
                items(filteredNodes, key = { it.account.id }) { node ->
                    AccountTreeRow(
                        node = node,
                        baseCurrency = baseCurrency,
                        onAddChild = {
                            preselectedParent = node.account
                            showCreateDialog = true
                        },
                        onToggleActive = { onToggleActive(node.account.id, !node.account.isActive) },
                        onDelete = { onDeleteAccount(node.account.id) },
                        onOpenStatement = { onOpenStatement(node.account) }
                    )
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateAccountDialog(
            accounts = state.accounts,
            currencies = state.currencies.map { it.code },
            initialParent = preselectedParent,
            onDismiss = { showCreateDialog = false },
            onConfirm = { parentId, code, nameAr, nameEn, type, postable, currency, reqCc ->
                onCreateAccount(parentId, code, nameAr, nameEn, type, postable, currency, reqCc) {
                    showCreateDialog = false
                }
            }
        )
    }
}

@Composable
private fun AccountTreeRow(
    node: AccountTreeNode,
    baseCurrency: String,
    onAddChild: () -> Unit,
    onToggleActive: () -> Unit,
    onDelete: () -> Unit,
    onOpenStatement: () -> Unit
) {
    val acc = node.account
    val indentDp = ((acc.level - 1).coerceAtMost(6) * 14).dp
    val isHeader = !acc.isPostable

    Card(
        onClick = { if (acc.isPostable) onOpenStatement() },
        colors = CardDefaults.cardColors(
            containerColor = if (isHeader) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (acc.isActive) MaterialTheme.colorScheme.outline else CrimsonAccent.copy(alpha = 0.5f)
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = indentDp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isHeader) Icons.Default.Folder else Icons.Default.Receipt,
                        contentDescription = null,
                        tint = if (isHeader) NavyPrimary else CrimsonAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = acc.code,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = acc.nameAr,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (isHeader) FontWeight.Bold else FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = "مستوى ${acc.level} • ${acc.accountType.labelAr} (${acc.normalBalance.labelAr})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                MonoAmountText(
                    amount = node.balanceBase,
                    currencyCode = acc.currencyCode ?: baseCurrency,
                    color = if (node.balanceBase.signum() < 0) CrimsonAccent else NavyPrimary
                )
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill(
                        label = if (acc.isPostable) "فرعي قابل للترحيل" else "تجميعي",
                        containerColor = if (acc.isPostable) BalancedGreenContainer else NavyContainer,
                        contentColor = if (acc.isPostable) BalancedGreen else NavyPrimary
                    )
                    if (!acc.isActive) {
                        StatusPill(
                            label = "موقوف",
                            containerColor = CrimsonContainer,
                            contentColor = CrimsonAccent
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onAddChild) {
                        Icon(Icons.Default.Add, contentDescription = "إضافة حساب فرعي")
                    }
                    Switch(
                        checked = acc.isActive,
                        onCheckedChange = { onToggleActive() }
                    )
                    if (!acc.isSystemAccount && !node.hasChildren) {
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Default.Delete, contentDescription = "حذف الحساب", tint = CrimsonAccent)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateAccountDialog(
    accounts: List<AccountEntity>,
    currencies: List<String>,
    initialParent: AccountEntity?,
    onDismiss: () -> Unit,
    onConfirm: (
        parentId: Long?,
        code: String,
        nameAr: String,
        nameEn: String,
        accountType: AccountType,
        isPostable: Boolean,
        currencyCode: String?,
        requireCostCenter: Boolean
    ) -> Unit
) {
    var selectedParent by remember { mutableStateOf(initialParent) }
    var parentExpanded by remember { mutableStateOf(false) }

    val suggestedCode = remember(selectedParent, accounts) {
        val p = selectedParent
        if (p == null) {
            ""
        } else {
            val siblings = accounts.filter { it.parentId == p.id }
            "${p.code}${(siblings.size + 1).toString().padStart(2, '0')}"
        }
    }

    var code by remember(selectedParent) { mutableStateOf(suggestedCode) }
    var nameAr by remember { mutableStateOf("") }
    var nameEn by remember { mutableStateOf("") }
    var accountType by remember(selectedParent) {
        mutableStateOf(selectedParent?.accountType ?: AccountType.ASSET)
    }
    var typeExpanded by remember { mutableStateOf(false) }
    var isPostable by remember { mutableStateOf(true) }
    var selectedCurrency by remember { mutableStateOf<String?>(null) }
    var currencyExpanded by remember { mutableStateOf(false) }
    var requireCostCenter by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إضافة حساب جديد في الشجرة", fontWeight = FontWeight.Bold) },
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
                        value = selectedParent?.let { "${it.code} - ${it.nameAr}" } ?: "حساب رئيسي (المستوى 1)",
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
                        accounts.forEach { acc ->
                            DropdownMenuItem(
                                text = { Text("${acc.code} - ${acc.nameAr} (م${acc.level})") },
                                onClick = {
                                    selectedParent = acc
                                    accountType = acc.accountType
                                    parentExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("رمز الحساب") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("account_code_input")
                )
                OutlinedTextField(
                    value = nameAr,
                    onValueChange = { nameAr = it },
                    label = { Text("اسم الحساب (عربي)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("account_name_ar_input")
                )
                OutlinedTextField(
                    value = nameEn,
                    onValueChange = { nameEn = it },
                    label = { Text("اسم الحساب (إنجليزي - اختياري)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (selectedParent == null) {
                    ExposedDropdownMenuBox(
                        expanded = typeExpanded,
                        onExpandedChange = { typeExpanded = !typeExpanded }
                    ) {
                        OutlinedTextField(
                            value = accountType.labelAr,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("نوع الحساب") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeExpanded) },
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
                                        typeExpanded = false
                                    }
                                )
                            }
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
                        label = { Text("تقييد العملة") },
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
                    Checkbox(checked = isPostable, onCheckedChange = { isPostable = it })
                    Text("حساب تحليلي يقبل الترحيل المباشر")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = requireCostCenter, onCheckedChange = { requireCostCenter = it })
                    Text("إلزام تحديد مركز تكلفة في القيود")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        selectedParent?.id,
                        code,
                        nameAr,
                        nameEn,
                        accountType,
                        isPostable,
                        selectedCurrency,
                        requireCostCenter
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                modifier = Modifier.testTag("save_account_btn")
            ) {
                Text("حفظ الحساب")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}
