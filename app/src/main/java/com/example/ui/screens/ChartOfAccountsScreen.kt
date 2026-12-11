package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entity.AccountEntity
import com.example.data.local.enums.AccountClassification
import com.example.data.local.enums.AccountType
import com.example.data.local.enums.LinkEntityType
import com.example.data.local.enums.LinkRole
import com.example.data.local.enums.NormalBalance
import com.example.domain.engine.AccountTreeNode
import com.example.domain.engine.OpeningBalanceLineInput
import com.example.ui.components.MonoAmountText
import com.example.ui.components.StatusPill
import com.example.ui.screens.accounts.AccountFormDialog
import com.example.ui.screens.accounts.AccountLinkingTab
import com.example.ui.screens.accounts.OpeningBalancesTab
import com.example.ui.theme.BalancedGreen
import com.example.ui.theme.BalancedGreenContainer
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NavyContainer
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PureWhite
import com.example.ui.viewmodel.BravoUiState
import java.math.BigDecimal

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChartOfAccountsScreen(
    state: BravoUiState,
    onSuggestNextCode: suspend (Long?) -> String,
    onCreateAccount: (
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
        notes: String?,
        onSuccess: () -> Unit
    ) -> Unit,
    onUpdateAccount: (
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
        notes: String?,
        onSuccess: () -> Unit
    ) -> Unit,
    onToggleActive: (Long, Boolean) -> Unit,
    onDeleteAccount: (Long) -> Unit,
    onOpenStatement: (AccountEntity) -> Unit,
    onExportCoaExcel: () -> Unit,
    onImportCoaExcel: () -> Unit,
    onLookupHistoricalRate: suspend (String, Long) -> BigDecimal?,
    onSaveOpeningDraft: (
        batchId: Long?,
        fiscalYearId: Long,
        asOfDate: Long,
        description: String,
        lines: List<OpeningBalanceLineInput>,
        onSaved: (Long) -> Unit
    ) -> Unit,
    onApproveOpeningBalance: (batchId: Long, postOpeningEntry: Boolean, onSuccess: () -> Unit) -> Unit,
    onDeleteOpeningDraft: (batchId: Long) -> Unit,
    onUpsertMapping: (
        mappingId: Long?,
        entityType: LinkEntityType,
        linkRole: LinkRole,
        referenceCode: String,
        referenceNameAr: String,
        accountId: Long,
        currencyCode: String?,
        isDefault: Boolean,
        notes: String?,
        onSuccess: () -> Unit
    ) -> Unit,
    onToggleMappingActive: (Long, Boolean) -> Unit,
    onDeleteMapping: (Long) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedTypeFilter by remember { mutableStateOf<AccountType?>(null) }
    var isTableView by remember { mutableStateOf(false) }
    var collapsedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }

    var showAccountDialog by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<AccountEntity?>(null) }
    var preselectedParent by remember { mutableStateOf<AccountEntity?>(null) }

    val baseCurrency = state.activeCompany?.baseCurrencyCode ?: "SAR"
    val accountsById = remember(state.accounts) { state.accounts.associateBy { it.id } }

    val visibleTreeNodes = remember(state.accountTree, searchQuery, selectedTypeFilter, collapsedIds, accountsById) {
        val typeFiltered = if (selectedTypeFilter == null) {
            state.accountTree
        } else {
            state.accountTree.filter { it.account.accountType == selectedTypeFilter }
        }

        val q = searchQuery.trim()
        if (q.isNotEmpty()) {
            typeFiltered.filter {
                it.account.code.contains(q, ignoreCase = true) ||
                    it.account.nameAr.contains(q, ignoreCase = true) ||
                    it.account.nameEn.contains(q, ignoreCase = true) ||
                    it.account.classification.labelAr.contains(q, ignoreCase = true)
            }
        } else {
            typeFiltered.filter { node ->
                var pid = node.account.parentId
                var hidden = false
                while (pid != null) {
                    if (pid in collapsedIds) {
                        hidden = true
                        break
                    }
                    pid = accountsById[pid]?.parentId
                }
                !hidden
            }
        }
    }

    val totalCount = state.accounts.size
    val postableCount = remember(state.accounts) { state.accounts.count { it.isPostable } }
    val groupCount = totalCount - postableCount
    val inactiveCount = remember(state.accounts) { state.accounts.count { !it.isActive } }

    Scaffold(
        floatingActionButton = {
            if (selectedTab == 0) {
                FloatingActionButton(
                    onClick = {
                        editingAccount = null
                        preselectedParent = null
                        showAccountDialog = true
                    },
                    containerColor = CrimsonAccent,
                    contentColor = PureWhite,
                    modifier = Modifier.testTag("add_root_account_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "إضافة حساب جديد")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = NavyPrimary
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("شجرة الحسابات", fontWeight = FontWeight.Bold, maxLines = 1) },
                    modifier = Modifier.testTag("coa_tab_tree")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("الأرصدة الافتتاحية", fontWeight = FontWeight.Bold, maxLines = 1) },
                    modifier = Modifier.testTag("coa_tab_opening")
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("الربط المحاسبي", fontWeight = FontWeight.Bold, maxLines = 1) },
                    modifier = Modifier.testTag("coa_tab_linking")
                )
            }

            when (selectedTab) {
                0 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        // Compact Navy KPI strip
                        Surface(
                            color = NavyPrimary,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                CoaMetricBadge("إجمالي", totalCount.toString())
                                CoaMetricBadge("حركة", postableCount.toString())
                                CoaMetricBadge("تجميعي", groupCount.toString())
                                CoaMetricBadge("موقوف", inactiveCount.toString())
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        // Excel & View Mode Toolbar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onExportCoaExcel,
                                modifier = Modifier.testTag("export_coa_excel_btn")
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("تصدير Excel", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onImportCoaExcel,
                                modifier = Modifier.testTag("import_coa_excel_btn")
                            ) {
                                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("استيراد Excel", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { isTableView = !isTableView },
                                modifier = Modifier.testTag("toggle_coa_view_btn")
                            ) {
                                Icon(
                                    imageVector = if (isTableView) Icons.Default.AccountTree else Icons.Default.TableChart,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(if (isTableView) "عرض الشجرة" else "عرض الجدول", maxLines = 1)
                            }
                            if (!isTableView && searchQuery.isBlank()) {
                                val allParentIds = remember(state.accountTree) {
                                    state.accountTree.filter { it.hasChildren }.map { it.account.id }.toSet()
                                }
                                val isMostlyCollapsed = collapsedIds.size >= (allParentIds.size / 2).coerceAtLeast(1)
                                OutlinedButton(
                                    onClick = {
                                        collapsedIds = if (isMostlyCollapsed) emptySet() else allParentIds
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (isMostlyCollapsed) Icons.Default.UnfoldMore else Icons.Default.UnfoldLess,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isMostlyCollapsed) "توسيع الكل" else "طي الكل", maxLines = 1)
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            label = { Text("بحث برمز أو اسم أو تصنيف الحساب...") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("coa_search_input")
                        )

                        Spacer(Modifier.height(6.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = selectedTypeFilter == null,
                                onClick = { selectedTypeFilter = null },
                                label = { Text("الكل") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = NavyPrimary,
                                    selectedLabelColor = PureWhite
                                )
                            )
                            AccountType.entries.forEach { t ->
                                FilterChip(
                                    selected = selectedTypeFilter == t,
                                    onClick = { selectedTypeFilter = t },
                                    label = { Text(t.labelAr) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = NavyPrimary,
                                        selectedLabelColor = PureWhite
                                    )
                                )
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        if (isTableView) {
                            CoaTableHeader()
                            LazyColumn(
                                contentPadding = PaddingValues(bottom = 84.dp)
                            ) {
                                itemsIndexed(visibleTreeNodes, key = { _, item -> item.account.id }) { idx, node ->
                                    CoaTableRow(
                                        node = node,
                                        isEven = idx % 2 == 0,
                                        baseCurrency = baseCurrency,
                                        onAddChild = {
                                            editingAccount = null
                                            preselectedParent = node.account
                                            showAccountDialog = true
                                        },
                                        onEdit = {
                                            preselectedParent = null
                                            editingAccount = node.account
                                            showAccountDialog = true
                                        },
                                        onToggleActive = { onToggleActive(node.account.id, !node.account.isActive) },
                                        onDelete = { onDeleteAccount(node.account.id) },
                                        onOpenStatement = { onOpenStatement(node.account) }
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(bottom = 84.dp)
                            ) {
                                items(visibleTreeNodes, key = { it.account.id }) { node ->
                                    val isCollapsed = node.account.id in collapsedIds
                                    AccountTreeRow(
                                        node = node,
                                        baseCurrency = baseCurrency,
                                        isCollapsed = isCollapsed,
                                        onToggleExpand = {
                                            collapsedIds = if (isCollapsed) {
                                                collapsedIds - node.account.id
                                            } else {
                                                collapsedIds + node.account.id
                                            }
                                        },
                                        onAddChild = {
                                            editingAccount = null
                                            preselectedParent = node.account
                                            showAccountDialog = true
                                        },
                                        onEdit = {
                                            preselectedParent = null
                                            editingAccount = node.account
                                            showAccountDialog = true
                                        },
                                        onToggleActive = { onToggleActive(node.account.id, !node.account.isActive) },
                                        onDelete = { onDeleteAccount(node.account.id) },
                                        onOpenStatement = { onOpenStatement(node.account) }
                                    )
                                }
                            }
                        }
                    }
                }

                1 -> OpeningBalancesTab(
                    state = state,
                    onLookupHistoricalRate = onLookupHistoricalRate,
                    onSaveDraft = onSaveOpeningDraft,
                    onApproveBatch = onApproveOpeningBalance,
                    onDeleteDraft = onDeleteOpeningDraft
                )

                2 -> AccountLinkingTab(
                    state = state,
                    onUpsertMapping = onUpsertMapping,
                    onToggleActive = onToggleMappingActive,
                    onDeleteMapping = onDeleteMapping
                )
            }
        }
    }

    if (showAccountDialog) {
        AccountFormDialog(
            accounts = state.accounts,
            currencies = state.currencies.map { it.code },
            editingAccount = editingAccount,
            initialParent = preselectedParent,
            onSuggestNextCode = onSuggestNextCode,
            onDismiss = { showAccountDialog = false },
            onCreate = { parentId, code, nameAr, nameEn, type, classification, normalBalance, postable, currency, reqCc, notes ->
                onCreateAccount(
                    parentId,
                    code,
                    nameAr,
                    nameEn,
                    type,
                    classification,
                    normalBalance,
                    postable,
                    currency,
                    reqCc,
                    notes
                ) {
                    showAccountDialog = false
                }
            },
            onUpdate = { accId, parentId, code, nameAr, nameEn, type, classification, normalBalance, postable, currency, reqCc, active, notes ->
                onUpdateAccount(
                    accId,
                    parentId,
                    code,
                    nameAr,
                    nameEn,
                    type,
                    classification,
                    normalBalance,
                    postable,
                    currency,
                    reqCc,
                    active,
                    notes
                ) {
                    showAccountDialog = false
                }
            }
        )
    }
}

@Composable
private fun CoaMetricBadge(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = PureWhite, fontWeight = FontWeight.Bold, fontFamily = MonoFontFamily, fontSize = 15.sp)
        Text(label, color = PureWhite.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun AccountTreeRow(
    node: AccountTreeNode,
    baseCurrency: String,
    isCollapsed: Boolean,
    onToggleExpand: () -> Unit,
    onAddChild: () -> Unit,
    onEdit: () -> Unit,
    onToggleActive: () -> Unit,
    onDelete: () -> Unit,
    onOpenStatement: () -> Unit
) {
    val acc = node.account
    val indentDp = ((acc.level - 1).coerceAtMost(6) * 14).dp
    val isHeader = !acc.isPostable

    Card(
        onClick = {
            if (acc.isPostable) onOpenStatement() else if (node.hasChildren) onToggleExpand()
        },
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
                    if (node.hasChildren) {
                        IconButton(
                            onClick = onToggleExpand,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = if (isCollapsed) Icons.Default.KeyboardArrowLeft else Icons.Default.KeyboardArrowDown,
                                contentDescription = if (isCollapsed) "توسيع" else "طي",
                                tint = NavyPrimary
                            )
                        }
                    } else {
                        Spacer(Modifier.width(6.dp))
                    }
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
                                fontWeight = if (isHeader) FontWeight.Bold else FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "م${acc.level} • ${acc.classification.labelAr} (${acc.normalBalance.labelAr})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    StatusPill(
                        label = if (acc.isPostable) "حركة" else "تجميعي",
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
                    acc.currencyCode?.let { cur ->
                        StatusPill(label = cur, containerColor = NavyContainer, contentColor = NavyPrimary)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onAddChild) {
                        Icon(Icons.Default.Add, contentDescription = "إضافة حساب فرعي", tint = NavyPrimary)
                    }
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Default.Edit, contentDescription = "تعديل الحساب", tint = NavyPrimary)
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

@Composable
private fun CoaTableHeader() {
    Surface(
        color = NavyPrimary,
        shape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("الرمز", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(0.22f))
            Text("اسم الحساب", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(0.38f))
            Text("الطبيعة/النوع", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(0.20f))
            Text("الرصيد", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(0.20f))
        }
    }
}

@Composable
private fun CoaTableRow(
    node: AccountTreeNode,
    isEven: Boolean,
    baseCurrency: String,
    onAddChild: () -> Unit,
    onEdit: () -> Unit,
    onToggleActive: () -> Unit,
    onDelete: () -> Unit,
    onOpenStatement: () -> Unit
) {
    val acc = node.account
    val bg = when {
        !acc.isPostable -> NavyContainer.copy(alpha = 0.55f)
        isEven -> PureWhite
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg)
            .clickable { if (acc.isPostable) onOpenStatement() else onEdit() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = acc.code,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = NavyPrimary,
                modifier = Modifier.weight(0.22f),
                maxLines = 1
            )
            Column(modifier = Modifier.weight(0.38f)) {
                Text(
                    text = acc.nameAr,
                    fontWeight = if (acc.isPostable) FontWeight.Medium else FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (!acc.isActive) "موقوف • م${acc.level}" else if (acc.isPostable) "حركة • م${acc.level}" else "تجميعي • م${acc.level}",
                    fontSize = 10.sp,
                    color = if (!acc.isActive) CrimsonAccent else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "${acc.normalBalance.labelAr}\n${acc.accountType.labelAr}",
                fontSize = 11.sp,
                lineHeight = 14.sp,
                color = if (acc.normalBalance == NormalBalance.DEBIT) NavyPrimary else CrimsonAccent,
                modifier = Modifier.weight(0.20f)
            )
            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier.weight(0.20f)
            ) {
                MonoAmountText(
                    amount = node.balanceBase,
                    currencyCode = acc.currencyCode ?: baseCurrency,
                    fontSize = 11.sp,
                    color = if (node.balanceBase.signum() < 0) CrimsonAccent else NavyPrimary
                )
                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = "تعديل", tint = NavyPrimary, modifier = Modifier.size(16.dp))
                    }
                    IconButton(onClick = onAddChild, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Add, contentDescription = "فرعي", tint = NavyPrimary, modifier = Modifier.size(16.dp))
                    }
                    if (!acc.isSystemAccount && !node.hasChildren) {
                        IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = "حذف", tint = CrimsonAccent, modifier = Modifier.size(16.dp))
                        }
                    } else {
                        IconButton(onClick = onToggleActive, modifier = Modifier.size(28.dp)) {
                            Icon(
                                imageVector = if (acc.isActive) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                                contentDescription = if (acc.isActive) "إيقاف" else "تفعيل",
                                tint = if (acc.isActive) BalancedGreen else CrimsonAccent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    }
}
