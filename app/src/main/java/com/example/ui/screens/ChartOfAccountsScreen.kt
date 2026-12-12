package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entity.AccountEntity
import com.example.data.local.enums.AccountType
import com.example.ui.components.BravoFullScreenScaffold
import com.example.ui.screens.accounts.AccountTreeRow
import com.example.ui.screens.accounts.CoaMetricBadge
import com.example.ui.screens.accounts.CoaTableHeader
import com.example.ui.screens.accounts.CoaTableRow
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.DarkBalancedTeal
import com.example.ui.theme.DarkBorder
import com.example.ui.theme.DarkCrimson
import com.example.ui.theme.DarkHeaderSurface
import com.example.ui.theme.DarkInteractiveBlue
import com.example.ui.theme.DarkMutedText
import com.example.ui.theme.DarkSecondaryText
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextMuted
import com.example.ui.viewmodel.BravoUiState

@Composable
fun ChartOfAccountsScreen(
    state: BravoUiState,
    onBack: () -> Unit,
    onOpenNewAccount: (parent: AccountEntity?) -> Unit,
    onOpenEditAccount: (AccountEntity) -> Unit,
    onOpenAccountDetail: (AccountEntity) -> Unit,
    onOpenImportScreen: () -> Unit,
    onOpenOpeningBalances: () -> Unit,
    onOpenAccountLinking: () -> Unit,
    onToggleActive: (Long, Boolean) -> Unit,
    onDeleteAccount: (Long) -> Unit,
    onExportCoaExcel: () -> Unit,
    onDownloadCoaTemplate: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedTypeFilter by remember { mutableStateOf<AccountType?>(null) }
    var isTableView by remember { mutableStateOf(false) }
    var collapsedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var confirmDeleteAcc by remember { mutableStateOf<AccountEntity?>(null) }

    val treeListState = rememberLazyListState()
    val tableListState = rememberLazyListState()
    val activeListState = if (isTableView) tableListState else treeListState
    var isFabVisible by remember { mutableStateOf(true) }

    LaunchedEffect(activeListState, isTableView) {
        isFabVisible = true
        var prevIndex = activeListState.firstVisibleItemIndex
        var prevOffset = activeListState.firstVisibleItemScrollOffset
        snapshotFlow {
            activeListState.firstVisibleItemIndex to activeListState.firstVisibleItemScrollOffset
        }.collect { (index, offset) ->
            if (index == 0 && offset <= 24) isFabVisible = true
            else if (index > prevIndex || (index == prevIndex && offset > prevOffset + 12)) isFabVisible = false
            else if (index < prevIndex || offset < prevOffset - 12) isFabVisible = true
            prevIndex = index
            prevOffset = offset
        }
    }

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val primaryTextColor = if (isDark) PureWhite else NavyPrimary
    val secondaryTextColor = if (isDark) DarkSecondaryText else SlateTextMuted
    val interactiveColor = if (isDark) DarkInteractiveBlue else NavyPrimary
    val baseCurrency = state.activeCompany?.baseCurrencyCode ?: "SAR"
    val accountsById = remember(state.accounts) { state.accounts.associateBy { it.id } }

    val visibleTreeNodes = remember(state.accountTree, searchQuery, selectedTypeFilter, collapsedIds, accountsById) {
        val typeFiltered = if (selectedTypeFilter == null) state.accountTree
        else state.accountTree.filter { it.account.accountType == selectedTypeFilter }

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

    BravoFullScreenScaffold(
        title = "شجرة الحسابات",
        subtitle = "$totalCount حساب • $postableCount حركة • $groupCount تجميعي",
        onBack = onBack,
        actions = {
            IconButton(
                onClick = onOpenOpeningBalances,
                modifier = Modifier.testTag("coa_tab_opening")
            ) {
                Icon(Icons.Default.AccountBalanceWallet, contentDescription = "الأرصدة الافتتاحية")
            }
            IconButton(
                onClick = onOpenAccountLinking,
                modifier = Modifier.testTag("coa_tab_linking")
            ) {
                Icon(Icons.Default.Link, contentDescription = "الربط المحاسبي")
            }
            IconButton(onClick = { onOpenNewAccount(null) }) {
                Icon(Icons.Default.Add, contentDescription = "إضافة حساب")
            }
        },
        floatingActionButton = {
            AnimatedVisibility(
                visible = isFabVisible,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut()
            ) {
                FloatingActionButton(
                    onClick = { onOpenNewAccount(null) },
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
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Surface(
                color = if (isDark) DarkHeaderSurface else NavyPrimary,
                border = if (isDark) BorderStroke(1.dp, DarkBorder) else null,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    CoaMetricBadge("إجمالي", totalCount.toString(), if (isDark) DarkInteractiveBlue else PureWhite)
                    CoaMetricBadge("حركة", postableCount.toString(), if (isDark) DarkBalancedTeal else PureWhite)
                    CoaMetricBadge("تجميعي", groupCount.toString(), PureWhite)
                    CoaMetricBadge("موقوف", inactiveCount.toString(), if (inactiveCount > 0 && isDark) DarkCrimson else PureWhite)
                }
            }

            Spacer(Modifier.height(8.dp))

            val toolbarBtnColors = ButtonDefaults.outlinedButtonColors(
                containerColor = if (isDark) DarkSurface else Color.Transparent,
                contentColor = interactiveColor
            )
            val toolbarBorder = BorderStroke(1.dp, if (isDark) DarkBorder else MaterialTheme.colorScheme.outline)
            val toolbarPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onOpenOpeningBalances,
                    colors = toolbarBtnColors,
                    border = toolbarBorder,
                    contentPadding = toolbarPadding,
                    modifier = Modifier.defaultMinSize(minHeight = 36.dp)
                ) {
                    Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("الأرصدة الافتتاحية", fontSize = 12.sp, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpenAccountLinking,
                    colors = toolbarBtnColors,
                    border = toolbarBorder,
                    contentPadding = toolbarPadding,
                    modifier = Modifier.defaultMinSize(minHeight = 36.dp)
                ) {
                    Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("الربط المحاسبي", fontSize = 12.sp, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onExportCoaExcel,
                    colors = toolbarBtnColors,
                    border = toolbarBorder,
                    contentPadding = toolbarPadding,
                    modifier = Modifier.defaultMinSize(minHeight = 36.dp).testTag("export_coa_excel_btn")
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("تصدير Excel", fontSize = 12.sp, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpenImportScreen,
                    colors = toolbarBtnColors,
                    border = toolbarBorder,
                    contentPadding = toolbarPadding,
                    modifier = Modifier.defaultMinSize(minHeight = 36.dp).testTag("import_coa_excel_btn")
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
                    modifier = Modifier.defaultMinSize(minHeight = 36.dp).testTag("download_coa_template_btn")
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
                    modifier = Modifier.defaultMinSize(minHeight = 36.dp).testTag("toggle_coa_view_btn")
                ) {
                    Icon(if (isTableView) Icons.Default.AccountTree else Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isTableView) "عرض الشجرة" else "عرض الجدول", fontSize = 12.sp, maxLines = 1)
                }
                if (!isTableView && searchQuery.isBlank()) {
                    val allParentIds = remember(state.accountTree) { state.accountTree.filter { it.hasChildren }.map { it.account.id }.toSet() }
                    val isMostlyCollapsed = collapsedIds.size >= (allParentIds.size / 2).coerceAtLeast(1)
                    OutlinedButton(
                        onClick = { collapsedIds = if (isMostlyCollapsed) emptySet() else allParentIds },
                        colors = toolbarBtnColors,
                        border = toolbarBorder,
                        contentPadding = toolbarPadding,
                        modifier = Modifier.defaultMinSize(minHeight = 36.dp)
                    ) {
                        Icon(if (isMostlyCollapsed) Icons.Default.UnfoldMore else Icons.Default.UnfoldLess, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isMostlyCollapsed) "توسيع الكل" else "طي الكل", fontSize = 12.sp, maxLines = 1)
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("بحث برمز أو اسم أو تصنيف الحساب...", fontSize = 13.sp, color = if (isDark) DarkMutedText else SlateTextMuted) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = interactiveColor, modifier = Modifier.size(18.dp)) },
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
                modifier = Modifier.fillMaxWidth().testTag("coa_search_input")
            )

            Spacer(Modifier.height(6.dp))

            val chipColors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = if (isDark) DarkInteractiveBlue.copy(alpha = 0.22f) else NavyPrimary,
                selectedLabelColor = PureWhite,
                containerColor = if (isDark) DarkSurface else Color.Transparent,
                labelColor = secondaryTextColor
            )
            val chipBorderUnselected = if (isDark) DarkBorder else SlateBorder
            val chipBorderSelected = if (isDark) DarkInteractiveBlue else NavyPrimary

            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                FilterChip(
                    selected = selectedTypeFilter == null,
                    onClick = { selectedTypeFilter = null },
                    label = { Text("الكل", fontSize = 12.sp, fontWeight = if (selectedTypeFilter == null) FontWeight.Bold else FontWeight.Medium) },
                    colors = chipColors,
                    border = FilterChipDefaults.filterChipBorder(enabled = true, selected = selectedTypeFilter == null, borderColor = chipBorderUnselected, selectedBorderColor = chipBorderSelected),
                    modifier = Modifier.height(34.dp)
                )
                AccountType.entries.forEach { t ->
                    val isSel = selectedTypeFilter == t
                    FilterChip(
                        selected = isSel,
                        onClick = { selectedTypeFilter = t },
                        label = { Text(t.labelAr, fontSize = 12.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium) },
                        colors = chipColors,
                        border = FilterChipDefaults.filterChipBorder(enabled = true, selected = isSel, borderColor = chipBorderUnselected, selectedBorderColor = chipBorderSelected),
                        modifier = Modifier.height(34.dp)
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            if (isTableView) {
                CoaTableHeader(isDark = isDark)
                LazyColumn(state = tableListState, contentPadding = PaddingValues(bottom = 96.dp)) {
                    itemsIndexed(visibleTreeNodes, key = { _, item -> item.account.id }) { idx, node ->
                        CoaTableRow(
                            node = node,
                            isEven = idx % 2 == 0,
                            isDark = isDark,
                            baseCurrency = baseCurrency,
                            onAddChild = { onOpenNewAccount(node.account) },
                            onEdit = { onOpenEditAccount(node.account) },
                            onToggleActive = { onToggleActive(node.account.id, !node.account.isActive) },
                            onDelete = { confirmDeleteAcc = node.account },
                            onOpenDetail = { onOpenAccountDetail(node.account) }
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
                                collapsedIds = if (isCollapsed) collapsedIds - node.account.id else collapsedIds + node.account.id
                            },
                            onAddChild = { onOpenNewAccount(node.account) },
                            onEdit = { onOpenEditAccount(node.account) },
                            onToggleActive = { onToggleActive(node.account.id, !node.account.isActive) },
                            onDelete = { confirmDeleteAcc = node.account },
                            onOpenDetail = { onOpenAccountDetail(node.account) }
                        )
                    }
                }
            }
        }
    }

    confirmDeleteAcc?.let { acc ->
        AlertDialog(
            onDismissRequest = { confirmDeleteAcc = null },
            title = { Text("تأكيد حذف الحساب", fontWeight = FontWeight.Bold) },
            text = { Text("هل تريد حذف الحساب (${acc.code} - ${acc.nameAr})؟") },
            confirmButton = {
                Button(
                    onClick = { onDeleteAccount(acc.id); confirmDeleteAcc = null },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAccent)
                ) { Text("حذف") }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteAcc = null }) { Text("إلغاء") } }
        )
    }
}
