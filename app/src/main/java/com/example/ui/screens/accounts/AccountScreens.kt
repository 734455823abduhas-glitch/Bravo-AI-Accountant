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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.UploadFile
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.sp
import com.example.data.local.entity.AccountEntity
import com.example.data.local.enums.AccountClassification
import com.example.data.local.enums.AccountType
import com.example.data.local.enums.NormalBalance
import com.example.ui.components.BravoFullScreenScaffold
import com.example.ui.components.MonoAmountText
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.BalancedGreen
import com.example.ui.theme.BalancedGreenContainer
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.DarkBalancedContainer
import com.example.ui.theme.DarkBalancedTeal
import com.example.ui.theme.DarkBorder
import com.example.ui.theme.DarkCrimson
import com.example.ui.theme.DarkCrimsonContainer
import com.example.ui.theme.DarkInteractiveBlue
import com.example.ui.theme.DarkSecondaryText
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NavyContainer
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PureWhite
import com.example.ui.viewmodel.BravoUiState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountFormScreen(
    accounts: List<AccountEntity>,
    currencies: List<String>,
    editingAccount: AccountEntity?,
    initialParent: AccountEntity?,
    onSuggestNextCode: suspend (parentId: Long?) -> String,
    onBack: () -> Unit,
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
        if (editingAccount != null) accounts.firstOrNull { it.id == editingAccount.parentId }
        else initialParent
    }

    var selectedParent by remember(editingAccount, initialParent) { mutableStateOf(resolvedInitialParent) }
    var parentExpanded by remember { mutableStateOf(false) }

    var code by remember(editingAccount) { mutableStateOf(editingAccount?.code.orEmpty()) }
    var nameAr by remember(editingAccount) { mutableStateOf(editingAccount?.nameAr.orEmpty()) }
    var nameEn by remember(editingAccount) { mutableStateOf(editingAccount?.nameEn.orEmpty()) }
    var accountType by remember(editingAccount, resolvedInitialParent) {
        mutableStateOf(editingAccount?.accountType ?: resolvedInitialParent?.accountType ?: AccountType.ASSET)
    }
    var typeExpanded by remember { mutableStateOf(false) }

    var classification by remember(editingAccount, resolvedInitialParent) {
        mutableStateOf(editingAccount?.classification ?: resolvedInitialParent?.classification ?: AccountClassification.GENERAL)
    }
    var classExpanded by remember { mutableStateOf(false) }

    var normalBalance by remember(editingAccount, resolvedInitialParent) {
        mutableStateOf(editingAccount?.normalBalance ?: resolvedInitialParent?.normalBalance ?: accountType.defaultNormalBalance)
    }

    var isPostable by remember(editingAccount) { mutableStateOf(editingAccount?.isPostable ?: true) }
    var selectedCurrency by remember(editingAccount) { mutableStateOf(editingAccount?.currencyCode) }
    var currencyExpanded by remember { mutableStateOf(false) }
    var requireCostCenter by remember(editingAccount) { mutableStateOf(editingAccount?.requireCostCenter ?: false) }
    var isActive by remember(editingAccount) { mutableStateOf(editingAccount?.isActive ?: true) }
    var notes by remember(editingAccount) { mutableStateOf(editingAccount?.notes.orEmpty()) }

    LaunchedEffect(selectedParent, isEdit) {
        if (!isEdit) {
            code = onSuggestNextCode(selectedParent?.id)
        }
    }

    val eligibleParents = remember(accounts, editingAccount) {
        if (editingAccount == null) accounts
        else accounts.filter { it.id != editingAccount.id && !it.path.startsWith(editingAccount.path) }
    }

    val filteredClassifications = remember(accountType) {
        AccountClassification.entries.filter { it.recommendedType == null || it.recommendedType == accountType }
    }

    fun submit() {
        val acc = editingAccount
        if (acc == null) {
            onCreate(selectedParent?.id, code, nameAr, nameEn, accountType, classification, normalBalance, isPostable, selectedCurrency, requireCostCenter, notes)
        } else {
            onUpdate(acc.id, selectedParent?.id, code, nameAr, nameEn, accountType, classification, normalBalance, isPostable, selectedCurrency, requireCostCenter, isActive, notes)
        }
    }

    BravoFullScreenScaffold(
        title = if (isEdit) "تعديل بيانات الحساب" else "إضافة حساب جديد",
        subtitle = selectedParent?.let { "تابع للحساب: ${it.code} - ${it.nameAr}" } ?: "المستوى الرئيسي في الشجرة",
        onBack = onBack,
        actions = {
            IconButton(onClick = ::submit) {
                Icon(Icons.Default.Check, contentDescription = "حفظ")
            }
        },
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
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) {
                        Text("إلغاء")
                    }
                    Button(
                        onClick = ::submit,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isDark) DarkInteractiveBlue else NavyPrimary,
                            contentColor = if (isDark) NavyPrimary else PureWhite
                        ),
                        modifier = Modifier
                            .weight(1.6f)
                            .testTag("save_account_btn")
                    ) {
                        Text(if (isEdit) "حفظ التعديلات" else "حفظ الحساب", fontWeight = FontWeight.Bold)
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
                ExposedDropdownMenu(expanded = parentExpanded, onDismissRequest = { parentExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text("حساب رئيسي (المستوى 1)") },
                        onClick = { selectedParent = null; parentExpanded = false }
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
                    IconButton(onClick = { scope.launch { code = onSuggestNextCode(selectedParent?.id) } }) {
                        Icon(Icons.Default.AutoFixHigh, contentDescription = "ترقيم آلي", tint = interactiveColor)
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
                onExpandedChange = { if (selectedParent == null) typeExpanded = !typeExpanded }
            ) {
                OutlinedTextField(
                    value = accountType.labelAr,
                    onValueChange = {},
                    readOnly = true,
                    enabled = selectedParent == null,
                    label = { Text("نوع الحساب الرئيسي") },
                    trailingIcon = {
                        if (selectedParent == null) ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeExpanded)
                    },
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(expanded = typeExpanded, onDismissRequest = { typeExpanded = false }) {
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
                ExposedDropdownMenu(expanded = classExpanded, onDismissRequest = { classExpanded = false }) {
                    filteredClassifications.forEach { cls ->
                        DropdownMenuItem(
                            text = { Text(cls.labelAr) },
                            onClick = {
                                classification = cls
                                if (cls == AccountClassification.CONTRA_ASSET) normalBalance = NormalBalance.CREDIT
                                classExpanded = false
                            }
                        )
                    }
                }
            }

            Column {
                Text("طبيعة الحساب", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NormalBalance.entries.forEach { nb ->
                        val selected = normalBalance == nb
                        FilterChip(
                            selected = selected,
                            onClick = { normalBalance = nb },
                            label = { Text(nb.labelAr, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal) },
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
                ExposedDropdownMenu(expanded = currencyExpanded, onDismissRequest = { currencyExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text("متعدد العملات (غير مقيد)") },
                        onClick = { selectedCurrency = null; currencyExpanded = false }
                    )
                    currencies.forEach { c ->
                        DropdownMenuItem(
                            text = { Text(c) },
                            onClick = { selectedCurrency = c; currencyExpanded = false }
                        )
                    }
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, if (isDark) DarkBorder else MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                        Checkbox(checked = requireCostCenter, onCheckedChange = { requireCostCenter = it })
                        Spacer(Modifier.width(4.dp))
                        Text("إلزام تحديد مركز تكلفة في القيود")
                    }
                    if (isEdit) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = isActive, onCheckedChange = { isActive = it })
                            Spacer(Modifier.width(4.dp))
                            Text("الحساب نشط ومتاح للعمليات")
                        }
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("ملاحظات (اختياري)") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun AccountDetailScreen(
    state: BravoUiState,
    accountId: Long,
    onBack: () -> Unit,
    onAddChild: (AccountEntity) -> Unit,
    onEdit: (AccountEntity) -> Unit,
    onToggleActive: (Long, Boolean) -> Unit,
    onDeleteAccount: (Long) -> Unit,
    onOpenStatement: (AccountEntity) -> Unit,
    onOpenChildDetail: (AccountEntity) -> Unit
) {
    val node = remember(state.accountTree, accountId) {
        state.accountTree.firstOrNull { it.account.id == accountId }
    }
    val account = node?.account ?: state.accounts.firstOrNull { it.id == accountId }
    val children = remember(state.accountTree, accountId) {
        state.accountTree.filter { it.account.parentId == accountId }
    }
    val parent = remember(state.accounts, account) {
        account?.parentId?.let { pid -> state.accounts.firstOrNull { it.id == pid } }
    }
    val baseCurrency = state.activeCompany?.baseCurrencyCode ?: "SAR"
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    var confirmDelete by remember { mutableStateOf(false) }

    BravoFullScreenScaffold(
        title = account?.let { "${it.code} - ${it.nameAr}" } ?: "تفاصيل الحساب",
        subtitle = account?.let { "${it.accountType.labelAr} • المستوى ${it.level}" },
        onBack = onBack,
        actions = {
            if (account != null) {
                IconButton(onClick = { onEdit(account) }) {
                    Icon(Icons.Default.Edit, contentDescription = "تعديل")
                }
            }
        }
    ) { innerPadding ->
        if (account == null) {
            Column(modifier = Modifier.fillMaxSize().padding(innerPadding).padding(16.dp)) {
                Text("تعذر العثور على الحساب المطلوب", color = MaterialTheme.colorScheme.error)
            }
            return@BravoFullScreenScaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, if (isDark) DarkBorder else MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(account.code, fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = MaterialTheme.colorScheme.primary)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                StatusPill(
                                    label = if (account.isPostable) "حساب حركة" else "حساب تجميعي",
                                    containerColor = if (isDark) DarkBalancedContainer else BalancedGreenContainer,
                                    contentColor = if (isDark) DarkBalancedTeal else BalancedGreen
                                )
                                StatusPill(
                                    label = if (account.isActive) "نشط" else "موقوف",
                                    containerColor = if (account.isActive) NavyContainer else CrimsonContainer,
                                    contentColor = if (account.isActive) NavyPrimary else CrimsonAccent
                                )
                            }
                        }
                        Text(account.nameAr, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        if (account.nameEn.isNotBlank()) {
                            Text(account.nameEn, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        HorizontalDivider()
                        DetailRow("الرصيد الحالي", null) {
                            MonoAmountText(node?.balanceBase ?: com.example.core.decimal.DecimalMath.ZERO, account.currencyCode ?: baseCurrency, fontSize = 17.sp)
                        }
                        DetailRow("الطبيعة والنوع", "${account.normalBalance.labelAr} • ${account.accountType.labelAr}")
                        DetailRow("التصنيف", account.classification.labelAr)
                        DetailRow("الحساب الأب", parent?.let { "${it.code} - ${it.nameAr}" } ?: "حساب رئيسي (المستوى 1)")
                        DetailRow("العملة المقيدة", account.currencyCode ?: "متعدد العملات")
                        DetailRow("مركز التكلفة", if (account.requireCostCenter) "إلزامي في القيود" else "اختياري")
                        if (!account.notes.isNullOrBlank()) {
                            DetailRow("ملاحظات", account.notes)
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (account.isPostable) {
                        Button(
                            onClick = { onOpenStatement(account) },
                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = PureWhite),
                            modifier = Modifier.fillMaxWidth().testTag("account_detail_statement_btn")
                        ) {
                            Icon(Icons.Default.ReceiptLong, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("عرض كشف الحساب التفصيلي", fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onAddChild(account) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("حساب فرعي")
                        }
                        OutlinedButton(
                            onClick = { onEdit(account) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("تعديل")
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("تفعيل الحساب")
                                Switch(checked = account.isActive, onCheckedChange = { onToggleActive(account.id, !account.isActive) })
                            }
                        }
                        if (!account.isSystemAccount && !(node?.hasChildren ?: false)) {
                            OutlinedButton(
                                onClick = { confirmDelete = true },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonAccent),
                                border = BorderStroke(1.dp, CrimsonAccent)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("حذف")
                            }
                        }
                    }
                }
            }

            if (children.isNotEmpty()) {
                item {
                    SectionHeader(title = "الحسابات الفرعية المباشرة (${children.size})")
                }
                items(children, key = { it.account.id }) { child ->
                    Card(
                        onClick = { onOpenChildDetail(child.account) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${child.account.code} - ${child.account.nameAr}", fontWeight = FontWeight.Bold)
                                Text(
                                    "${if (child.account.isPostable) "حركة" else "تجميعي"} • ${child.account.classification.labelAr}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            MonoAmountText(child.balanceBase, child.account.currencyCode ?: baseCurrency, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete && account != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("تأكيد حذف الحساب", fontWeight = FontWeight.Bold) },
            text = { Text("هل تريد حذف الحساب (${account.code} - ${account.nameAr})؟ لا يمكن الحذف إذا كان مرتبطاً بقيود.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        onDeleteAccount(account.id)
                        onBack()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAccent)
                ) { Text("تأكيد الحذف") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("إلغاء") }
            }
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String?, valueContent: @Composable (() -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (valueContent != null) {
            valueContent()
        } else {
            Text(value.orEmpty(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun CoaExcelImportScreen(
    onBack: () -> Unit,
    onDownloadTemplate: () -> Unit,
    onPickFile: (updateExisting: Boolean) -> Unit
) {
    var updateExisting by remember { mutableStateOf(false) }

    BravoFullScreenScaffold(
        title = "استيراد شجرة الحسابات (Excel / CSV)",
        subtitle = "استيراد وتحديث الحسابات بشكل جماعي",
        onBack = onBack
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("مواصفات ملف الاستيراد المدعوم", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "يدعم المستورد ملفات XLSX و CSV/TSV بعناوين عربية أو إنجليزية بأي ترتيب للأعمدة، ويتجاهل الصفوف الفارغة وصفوف العناوين المكررة:",
                        style = MaterialTheme.typography.bodySmall
                    )
                    HorizontalDivider()
                    Text("• الأعمدة المطلوبة: رقم الحساب (code) + الاسم العربي / اسم الحساب (name_ar)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Text("• الأعمدة الاختيارية: الحساب الأب (parent_code)، نوع الحساب (type)، طبيعة الحساب (normal_balance)، التصنيف، حساب حركة (نعم/لا)، العملة، نشط، ملاحظات", style = MaterialTheme.typography.bodySmall)
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("تحديث الحسابات الموجودة", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text("عند التفعيل يتم تحديث اسم وتصنيف الحسابات المكررة بدلاً من تخطيها", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(checked = updateExisting, onCheckedChange = { updateExisting = it })
                }
            }

            OutlinedButton(
                onClick = onDownloadTemplate,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dialog_download_coa_template_btn")
            ) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("تنزيل نموذج Excel المطابق (.xlsx)")
            }

            Button(
                onClick = { onPickFile(updateExisting) },
                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = PureWhite),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dialog_pick_coa_file_btn")
            ) {
                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("اختيار ملف Excel / CSV للاستيراد", fontWeight = FontWeight.Bold)
            }
        }
    }
}
