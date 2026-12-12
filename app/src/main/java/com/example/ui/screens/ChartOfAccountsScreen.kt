package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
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
import com.example.ui.theme.DarkBalancedContainer
import com.example.ui.theme.DarkBalancedTeal
import com.example.ui.theme.DarkBorder
import com.example.ui.theme.DarkCrimson
import com.example.ui.theme.DarkCrimsonContainer
import com.example.ui.theme.DarkGroupBadgeBg
import com.example.ui.theme.DarkHeaderSurface
import com.example.ui.theme.DarkInteractiveBlue
import com.example.ui.theme.DarkMutedText
import com.example.ui.theme.DarkSecondaryText
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceVariant
import com.example.ui.theme.LedgerSurfaceVariant
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NavyContainer
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextMuted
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
    onDownloadCoaTemplate: () -> Unit,
    onImportCoaExcel: (updateExisting: Boolean) -> Unit,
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
    var showImportDialog by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<AccountEntity?>(null) }
    var preselectedParent by remember { mutableStateOf<AccountEntity?>(null) }

    val treeListState = rememberLazyListState()
    val tableListState = rememberLazyListState()
    val activeListState = if (isTableView) tableListState else treeListState
    var isFabVisible by remember { mutableStateOf(true) }

    LaunchedEffect(activeListState, selectedTab, isTableView) {
        if (selectedTab != 0) {
            isFabVisible = false
            return@LaunchedEffect
        }
        isFabVisible = true
        var prevIndex = activeListState.firstVisibleItemIndex
        var prevOffset = activeListState.firstVisibleItemScrollOffset
        snapshotFlow {
            activeListState.firstVisibleItemIndex to activeListState.firstVisibleItemScrollOffset
        }.collect { (index, offset) ->
            if (index == 0 && offset <= 24) {
                isFabVisible = true
            } else if (index > prevIndex || (index == prevIndex && offset > prevOffset + 12)) {
                isFabVisible = false
            } else if (index < prevIndex || offset < prevOffset - 12) {
                isFabVisible = true
            }
            prevIndex = index
            prevOffset = offset
        }
    }

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val primaryTextColor = if (isDark) PureWhite else NavyPrimary
    val secondaryTextColor = if (isDark) DarkSecondaryText else SlateTextMuted
    val interactiveColor = if (isDark) DarkInteractiveBlue else NavyPrimary
    val negativeColor = if (isDark) DarkCrimson else CrimsonAccent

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
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            AnimatedVisibility(
                visible = selectedTab == 0 && isFabVisible,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut()
            ) {
                FloatingActionButton(
                    onClick = {
                        editingAccount = null
                        preselectedParent = null
                        showAccountDialog = true
                    },
                    containerColor = if (isDark) DarkInteractiveBlue else CrimsonAccent,
                    contentColor = if (isDark) NavyPrimary else PureWhite,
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
                containerColor = if (isDark) DarkSurface else MaterialTheme.colorScheme.surface,
                contentColor = interactiveColor
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    selectedContentColor = primaryTextColor,
                    unselectedContentColor = secondaryTextColor,
                    text = { Text("شجرة الحسابات", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1) },
                    modifier = Modifier.testTag("coa_tab_tree")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    selectedContentColor = primaryTextColor,
                    unselectedContentColor = secondaryTextColor,
                    text = { Text("الأرصدة الافتتاحية", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1) },
                    modifier = Modifier.testTag("coa_tab_opening")
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    selectedContentColor = primaryTextColor,
                    unselectedContentColor = secondaryTextColor,
                    text = { Text("الربط المحاسبي", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1) },
                    modifier = Modifier.testTag("coa_tab_linking")
                )
            }

            when (selectedTab) {
                0 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        // Compact Navy KPI strip
                        Surface(
                            color = if (isDark) DarkHeaderSurface else NavyPrimary,
                            border = if (isDark) BorderStroke(1.dp, DarkBorder) else null,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                CoaMetricBadge("إجمالي", totalCount.toString(), if (isDark) DarkInteractiveBlue else PureWhite)
                                CoaMetricBadge("حركة", postableCount.toString(), if (isDark) DarkBalancedTeal else PureWhite)
                                CoaMetricBadge("تجميعي", groupCount.toString(), PureWhite)
                                CoaMetricBadge("موقوف", inactiveCount.toString(), if (inactiveCount > 0 && isDark) DarkCrimson else PureWhite)
                            }
                        }

                        Spacer(Modifier.height(6.dp))

                        // Compact Excel & View Mode Toolbar
                        val toolbarBtnColors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (isDark) DarkSurface else Color.Transparent,
                            contentColor = interactiveColor
                        )
                        val toolbarBorder = BorderStroke(1.dp, if (isDark) DarkBorder else MaterialTheme.colorScheme.outline)
                        val toolbarPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onExportCoaExcel,
                                colors = toolbarBtnColors,
                                border = toolbarBorder,
                                contentPadding = toolbarPadding,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 34.dp)
                                    .testTag("export_coa_excel_btn")
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("تصدير Excel", fontSize = 12.sp, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { showImportDialog = true },
                                colors = toolbarBtnColors,
                                border = toolbarBorder,
                                contentPadding = toolbarPadding,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 34.dp)
                                    .testTag("import_coa_excel_btn")
                            ) {
                                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("استيراد Excel", fontSize = 12.sp, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onDownloadCoaTemplate,
                                colors = toolbarBtnColors,
                                border = toolbarBorder,
                                contentPadding = toolbarPadding,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 34.dp)
                                    .testTag("download_coa_template_btn")
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("نموذج Excel", fontSize = 12.sp, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { isTableView = !isTableView },
                                colors = toolbarBtnColors,
                                border = toolbarBorder,
                                contentPadding = toolbarPadding,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 34.dp)
                                    .testTag("toggle_coa_view_btn")
                            ) {
                                Icon(
                                    imageVector = if (isTableView) Icons.Default.AccountTree else Icons.Default.TableChart,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(if (isTableView) "عرض الشجرة" else "عرض الجدول", fontSize = 12.sp, maxLines = 1)
                            }
                            if (!isTableView && searchQuery.isBlank()) {
                                val allParentIds = remember(state.accountTree) {
                                    state.accountTree.filter { it.hasChildren }.map { it.account.id }.toSet()
                                }
                                val isMostlyCollapsed = collapsedIds.size >= (allParentIds.size / 2).coerceAtLeast(1)
                                OutlinedButton(
                                    onClick = {
                                        collapsedIds = if (isMostlyCollapsed) emptySet() else allParentIds
                                    },
                                    colors = toolbarBtnColors,
                                    border = toolbarBorder,
                                    contentPadding = toolbarPadding,
                                    modifier = Modifier.defaultMinSize(minHeight = 34.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isMostlyCollapsed) Icons.Default.UnfoldMore else Icons.Default.UnfoldLess,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isMostlyCollapsed) "توسيع الكل" else "طي الكل", fontSize = 12.sp, maxLines = 1)
                                }
                            }
                        }

                        Spacer(Modifier.height(6.dp))

                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = {
                                Text(
                                    "بحث برمز أو اسم أو تصنيف الحساب...",
                                    fontSize = 13.sp,
                                    color = if (isDark) DarkMutedText else SlateTextMuted
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Search,
                                    contentDescription = null,
                                    tint = interactiveColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = primaryTextColor),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = interactiveColor,
                                unfocusedBorderColor = if (isDark) DarkBorder else MaterialTheme.colorScheme.outline,
                                focusedContainerColor = if (isDark) DarkSurface else Color.Transparent,
                                unfocusedContainerColor = if (isDark) DarkSurface else Color.Transparent,
                                focusedTextColor = primaryTextColor,
                                unfocusedTextColor = primaryTextColor,
                                cursorColor = interactiveColor
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("coa_search_input")
                        )

                        Spacer(Modifier.height(5.dp))

                        val chipColors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = if (isDark) DarkInteractiveBlue.copy(alpha = 0.22f) else NavyPrimary,
                            selectedLabelColor = PureWhite,
                            containerColor = if (isDark) DarkSurface else Color.Transparent,
                            labelColor = secondaryTextColor
                        )
                        val chipBorderUnselected = if (isDark) DarkBorder else SlateBorder
                        val chipBorderSelected = if (isDark) DarkInteractiveBlue else NavyPrimary

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            FilterChip(
                                selected = selectedTypeFilter == null,
                                onClick = { selectedTypeFilter = null },
                                label = { Text("الكل", fontSize = 12.sp, fontWeight = if (selectedTypeFilter == null) FontWeight.Bold else FontWeight.Medium) },
                                colors = chipColors,
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selectedTypeFilter == null,
                                    borderColor = chipBorderUnselected,
                                    selectedBorderColor = chipBorderSelected
                                ),
                                modifier = Modifier.height(32.dp)
                            )
                            AccountType.entries.forEach { t ->
                                val isSel = selectedTypeFilter == t
                                FilterChip(
                                    selected = isSel,
                                    onClick = { selectedTypeFilter = t },
                                    label = { Text(t.labelAr, fontSize = 12.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium) },
                                    colors = chipColors,
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSel,
                                        borderColor = chipBorderUnselected,
                                        selectedBorderColor = chipBorderSelected
                                    ),
                                    modifier = Modifier.height(32.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(6.dp))

                        if (isTableView) {
                            CoaTableHeader(isDark = isDark)
                            LazyColumn(
                                state = tableListState,
                                contentPadding = PaddingValues(bottom = 96.dp)
                            ) {
                                itemsIndexed(visibleTreeNodes, key = { _, item -> item.account.id }) { idx, node ->
                                    CoaTableRow(
                                        node = node,
                                        isEven = idx % 2 == 0,
                                        isDark = isDark,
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
                                state = treeListState,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                contentPadding = PaddingValues(bottom = 96.dp)
                            ) {
                                items(visibleTreeNodes, key = { it.account.id }) { node ->
                                    val isCollapsed = node.account.id in collapsedIds
                                    AccountTreeRow(
                                        node = node,
                                        baseCurrency = baseCurrency,
                                        isCollapsed = isCollapsed,
                                        isDark = isDark,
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

    if (showImportDialog) {
        CoaExcelImportDialog(
            onDismiss = { showImportDialog = false },
            onDownloadTemplate = onDownloadCoaTemplate,
            onPickFile = { updateExisting ->
                showImportDialog = false
                onImportCoaExcel(updateExisting)
            }
        )
    }
}

@Composable
private fun CoaExcelImportDialog(
    onDismiss: () -> Unit,
    onDownloadTemplate: () -> Unit,
    onPickFile: (updateExisting: Boolean) -> Unit
) {
    var updateExisting by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("استيراد شجرة الحسابات (Excel / CSV)", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "يدعم المستورد ملفات XLSX و CSV/TSV بعناوين عربية أو إنجليزية بأي ترتيب للأعمدة، ويتجاهل الصفوف الفارغة وصفوف العناوين المكررة:",
                    style = MaterialTheme.typography.bodySmall
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("• الأعمدة المطلوبة: رقم الحساب (code) + الاسم العربي / اسم الحساب (name_ar)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        Text("• الأعمدة الاختيارية: الحساب الأب (parent_code)، نوع الحساب (type)، طبيعة الحساب (normal_balance)، التصنيف، حساب حركة (نعم/لا)، العملة، نشط، ملاحظات", style = MaterialTheme.typography.labelSmall)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("تحديث الحسابات الموجودة", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        Text("عند التفعيل يتم تحديث اسم وتصنيف الحسابات المكررة بدلاً من تخطيها", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = updateExisting,
                        onCheckedChange = { updateExisting = it }
                    )
                }
                OutlinedButton(
                    onClick = onDownloadTemplate,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_download_coa_template_btn")
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("تنزيل نموذج Excel المطابق (.xlsx)")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onPickFile(updateExisting) },
                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = PureWhite),
                modifier = Modifier.testTag("dialog_pick_coa_file_btn")
            ) {
                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("اختيار ملف Excel / CSV")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}

@Composable
private fun CoaMetricBadge(label: String, value: String, valueColor: Color = PureWhite) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = valueColor, fontWeight = FontWeight.Bold, fontFamily = MonoFontFamily, fontSize = 14.sp)
        Text(label, color = DarkSecondaryText, style = MaterialTheme.typography.labelSmall, fontSize = 11.sp)
    }
}

@Composable
private fun AccountTreeRow(
    node: AccountTreeNode,
    baseCurrency: String,
    isCollapsed: Boolean,
    isDark: Boolean,
    onToggleExpand: () -> Unit,
    onAddChild: () -> Unit,
    onEdit: () -> Unit,
    onToggleActive: () -> Unit,
    onDelete: () -> Unit,
    onOpenStatement: () -> Unit
) {
    val acc = node.account
    val indentDp = ((acc.level - 1).coerceAtLeast(0).coerceAtMost(6) * 12).dp
    val isHeader = !acc.isPostable

    val primaryTextColor = if (isDark) PureWhite else NavyPrimary
    val secondaryTextColor = if (isDark) DarkSecondaryText else SlateTextMuted
    val interactiveColor = if (isDark) DarkInteractiveBlue else NavyPrimary
    val negativeColor = if (isDark) DarkCrimson else CrimsonAccent
    val balanceColor = when {
        node.balanceBase.signum() < 0 -> negativeColor
        isDark -> DarkSecondaryText
        else -> NavyPrimary
    }
    val containerColor = if (isDark) {
        if (isHeader) DarkHeaderSurface else DarkSurface
    } else {
        if (isHeader) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface
    }
    val borderColor = when {
        !acc.isActive -> negativeColor.copy(alpha = 0.65f)
        isHeader && isDark -> DarkInteractiveBlue.copy(alpha = 0.30f)
        else -> if (isDark) DarkBorder else MaterialTheme.colorScheme.outline
    }

    Card(
        onClick = {
            if (acc.isPostable) onOpenStatement() else if (node.hasChildren) onToggleExpand()
        },
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(width = 1.dp, color = borderColor),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = indentDp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier.weight(1f)
                ) {
                    if (node.hasChildren) {
                        IconButton(
                            onClick = onToggleExpand,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = if (isCollapsed) {
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight
                                } else {
                                    Icons.Default.KeyboardArrowDown
                                },
                                contentDescription = if (isCollapsed) "توسيع" else "طي",
                                tint = interactiveColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    } else {
                        Spacer(Modifier.width(4.dp))
                    }
                    Icon(
                        imageVector = if (isHeader) Icons.Default.Folder else Icons.Default.Receipt,
                        contentDescription = null,
                        tint = if (isHeader) interactiveColor else if (isDark) DarkBalancedTeal else CrimsonAccent,
                        modifier = Modifier
                            .padding(top = 3.dp)
                            .size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = acc.code,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = interactiveColor,
                                maxLines = 1
                            )
                            Text(
                                text = "م${acc.level} • ${acc.classification.labelAr} (${acc.normalBalance.labelAr})",
                                fontSize = 11.sp,
                                color = secondaryTextColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = acc.nameAr,
                            style = MaterialTheme.typography.titleSmall,
                            fontSize = 13.5.sp,
                            lineHeight = 18.sp,
                            fontWeight = if (isHeader) FontWeight.Bold else FontWeight.SemiBold,
                            color = primaryTextColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                MonoAmountText(
                    amount = node.balanceBase,
                    currencyCode = acc.currencyCode ?: baseCurrency,
                    fontSize = 13.sp,
                    color = balanceColor,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }

            Spacer(Modifier.height(5.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    StatusPill(
                        label = if (acc.isPostable) "حركة" else "تجميعي",
                        containerColor = if (acc.isPostable) {
                            if (isDark) DarkBalancedContainer else BalancedGreenContainer
                        } else {
                            if (isDark) DarkGroupBadgeBg else NavyContainer
                        },
                        contentColor = if (acc.isPostable) {
                            if (isDark) DarkBalancedTeal else BalancedGreen
                        } else {
                            if (isDark) DarkInteractiveBlue else NavyPrimary
                        },
                        borderColor = if (!acc.isPostable && isDark) DarkInteractiveBlue.copy(alpha = 0.35f) else null,
                        compact = true
                    )
                    if (!acc.isActive) {
                        StatusPill(
                            label = "موقوف",
                            containerColor = if (isDark) DarkCrimsonContainer else CrimsonContainer,
                            contentColor = negativeColor,
                            compact = true
                        )
                    }
                    acc.currencyCode?.let { cur ->
                        StatusPill(
                            label = cur,
                            containerColor = if (isDark) DarkSurfaceVariant else NavyContainer,
                            contentColor = if (isDark) DarkSecondaryText else NavyPrimary,
                            compact = true
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(onClick = onAddChild, modifier = Modifier.size(34.dp)) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = "إضافة حساب فرعي",
                            tint = interactiveColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = "تعديل الحساب",
                            tint = interactiveColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Switch(
                        checked = acc.isActive,
                        onCheckedChange = { onToggleActive() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = PureWhite,
                            checkedTrackColor = if (isDark) DarkInteractiveBlue else BalancedGreen,
                            uncheckedThumbColor = if (isDark) DarkMutedText else SlateTextMuted,
                            uncheckedTrackColor = if (isDark) DarkSurfaceVariant else LedgerSurfaceVariant,
                            uncheckedBorderColor = if (isDark) DarkMutedText else SlateBorder
                        ),
                        modifier = Modifier
                            .scale(0.76f)
                            .width(42.dp)
                            .height(26.dp)
                    )
                    if (!acc.isSystemAccount && !node.hasChildren) {
                        IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "حذف الحساب",
                                tint = negativeColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CoaTableHeader(isDark: Boolean) {
    Surface(
        color = if (isDark) DarkHeaderSurface else NavyPrimary,
        border = if (isDark) BorderStroke(1.dp, DarkBorder) else null,
        shape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("الرمز", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, modifier = Modifier.weight(0.20f))
            Text("اسم الحساب", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, modifier = Modifier.weight(0.39f))
            Text("الطبيعة/النوع", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, modifier = Modifier.weight(0.19f))
            Text("الرصيد", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, modifier = Modifier.weight(0.22f))
        }
    }
}

@Composable
private fun CoaTableRow(
    node: AccountTreeNode,
    isEven: Boolean,
    isDark: Boolean,
    baseCurrency: String,
    onAddChild: () -> Unit,
    onEdit: () -> Unit,
    onToggleActive: () -> Unit,
    onDelete: () -> Unit,
    onOpenStatement: () -> Unit
) {
    val acc = node.account
    val bg = if (isDark) {
        when {
            !acc.isPostable -> DarkHeaderSurface
            isEven -> DarkSurface
            else -> DarkSurfaceVariant.copy(alpha = 0.55f)
        }
    } else {
        when {
            !acc.isPostable -> NavyContainer.copy(alpha = 0.55f)
            isEven -> PureWhite
            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        }
    }

    val primaryTextColor = if (isDark) PureWhite else NavyPrimary
    val secondaryTextColor = if (isDark) DarkSecondaryText else SlateTextMuted
    val interactiveColor = if (isDark) DarkInteractiveBlue else NavyPrimary
    val negativeColor = if (isDark) DarkCrimson else CrimsonAccent
    val activeAccent = if (isDark) DarkBalancedTeal else BalancedGreen

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg)
            .clickable { if (acc.isPostable) onOpenStatement() else onEdit() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = acc.code,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.5.sp,
                color = interactiveColor,
                modifier = Modifier.weight(0.20f),
                maxLines = 1
            )
            Column(
                modifier = Modifier
                    .weight(0.39f)
                    .padding(horizontal = 4.dp)
            ) {
                Text(
                    text = acc.nameAr,
                    fontWeight = if (acc.isPostable) FontWeight.Medium else FontWeight.Bold,
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                    color = primaryTextColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (!acc.isActive) "موقوف • م${acc.level}" else if (acc.isPostable) "حركة • م${acc.level}" else "تجميعي • م${acc.level}",
                    fontSize = 10.sp,
                    color = if (!acc.isActive) negativeColor else secondaryTextColor
                )
            }
            Text(
                text = "${acc.normalBalance.labelAr}\n${acc.accountType.labelAr}",
                fontSize = 10.5.sp,
                lineHeight = 13.sp,
                color = if (acc.normalBalance == NormalBalance.DEBIT) {
                    if (isDark) DarkInteractiveBlue else NavyPrimary
                } else {
                    negativeColor
                },
                modifier = Modifier.weight(0.19f)
            )
            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier.weight(0.22f)
            ) {
                MonoAmountText(
                    amount = node.balanceBase,
                    currencyCode = acc.currencyCode ?: baseCurrency,
                    fontSize = 11.sp,
                    color = if (node.balanceBase.signum() < 0) negativeColor else secondaryTextColor
                )
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(onClick = onEdit, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = "تعديل", tint = interactiveColor, modifier = Modifier.size(16.dp))
                    }
                    IconButton(onClick = onAddChild, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Add, contentDescription = "فرعي", tint = interactiveColor, modifier = Modifier.size(16.dp))
                    }
                    if (!acc.isSystemAccount && !node.hasChildren) {
                        IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = "حذف", tint = negativeColor, modifier = Modifier.size(16.dp))
                        }
                    } else {
                        IconButton(onClick = onToggleActive, modifier = Modifier.size(28.dp)) {
                            Icon(
                                imageVector = if (acc.isActive) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                                contentDescription = if (acc.isActive) "إيقاف" else "تفعيل",
                                tint = if (acc.isActive) activeAccent else negativeColor,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = (if (isDark) DarkBorder else MaterialTheme.colorScheme.outline).copy(alpha = 0.55f))
    }
}

