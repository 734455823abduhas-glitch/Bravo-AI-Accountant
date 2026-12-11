package com.example.ui.screens.accounts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.SwitchDefaults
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
import com.example.data.local.entity.AccountMappingEntity
import com.example.data.local.enums.LinkEntityType
import com.example.data.local.enums.LinkRole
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
import com.example.ui.theme.DarkMutedText
import com.example.ui.theme.DarkSecondaryText
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceVariant
import com.example.ui.theme.LedgerSurfaceVariant
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextMuted
import com.example.ui.viewmodel.BravoUiState

@Composable
fun AccountLinkingTab(
    state: BravoUiState,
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
    onToggleActive: (Long, Boolean) -> Unit,
    onDeleteMapping: (Long) -> Unit
) {
    var selectedFilter by remember { mutableStateOf<LinkEntityType?>(null) }
    var showDialog by remember { mutableStateOf(false) }
    var editingMapping by remember { mutableStateOf<AccountMappingEntity?>(null) }

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val primaryTextColor = if (isDark) PureWhite else NavyPrimary
    val secondaryTextColor = if (isDark) DarkSecondaryText else SlateTextMuted
    val interactiveColor = if (isDark) DarkInteractiveBlue else NavyPrimary
    val negativeColor = if (isDark) DarkCrimson else CrimsonAccent

    val accountsById = remember(state.accounts) { state.accounts.associateBy { it.id } }
    val filteredMappings = remember(state.accountMappings, selectedFilter) {
        if (selectedFilter == null) state.accountMappings
        else state.accountMappings.filter { it.entityType == selectedFilter }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            SectionHeader(
                title = "الربط المحاسبي للوحدات الفرعية",
                subtitle = "ربط العملاء والموردين والصناديق والبنوك والمخزون والأصول بالحسابات",
                trailing = {
                    Button(
                        onClick = {
                            editingMapping = null
                            showDialog = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonAccent, contentColor = PureWhite),
                        modifier = Modifier.testTag("add_account_link_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("ربط جديد")
                    }
                }
            )
        }

        item {
            val chipColors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = if (isDark) DarkInteractiveBlue.copy(alpha = 0.22f) else NavyPrimary,
                selectedLabelColor = PureWhite,
                containerColor = if (isDark) DarkSurface else Color.Transparent,
                labelColor = secondaryTextColor
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                FilterChip(
                    selected = selectedFilter == null,
                    onClick = { selectedFilter = null },
                    label = { Text("الكل (${state.accountMappings.size})", fontSize = 12.sp) },
                    colors = chipColors,
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selectedFilter == null,
                        borderColor = if (isDark) DarkBorder else SlateBorder,
                        selectedBorderColor = if (isDark) DarkInteractiveBlue else NavyPrimary
                    )
                )
                LinkEntityType.entries.forEach { type ->
                    val count = state.accountMappings.count { it.entityType == type }
                    FilterChip(
                        selected = selectedFilter == type,
                        onClick = { selectedFilter = type },
                        label = { Text("${type.labelAr} ($count)", fontSize = 12.sp) },
                        colors = chipColors,
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selectedFilter == type,
                            borderColor = if (isDark) DarkBorder else SlateBorder,
                            selectedBorderColor = if (isDark) DarkInteractiveBlue else NavyPrimary
                        )
                    )
                }
            }
        }

        items(filteredMappings, key = { it.id }) { mapping ->
            val linkedAccount = accountsById[mapping.accountId]
            Card(
                colors = CardDefaults.cardColors(containerColor = if (isDark) DarkSurface else MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    1.dp,
                    if (mapping.isActive) (if (isDark) DarkBorder else MaterialTheme.colorScheme.outline) else negativeColor.copy(alpha = 0.65f)
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Link, contentDescription = null, tint = interactiveColor, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mapping.referenceCode,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = interactiveColor
                                )
                                Text(
                                    text = mapping.referenceNameAr,
                                    fontWeight = FontWeight.Bold,
                                    color = primaryTextColor,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${mapping.entityType.labelAr} • ${mapping.linkRole.labelAr}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = secondaryTextColor
                                )
                            }
                        }
                        Spacer(Modifier.width(6.dp))
                        StatusPill(
                            label = if (mapping.isActive) "نشط" else "موقوف",
                            containerColor = if (mapping.isActive) {
                                if (isDark) DarkBalancedContainer else BalancedGreenContainer
                            } else {
                                if (isDark) DarkCrimsonContainer else CrimsonContainer
                            },
                            contentColor = if (mapping.isActive) {
                                if (isDark) DarkBalancedTeal else BalancedGreen
                            } else {
                                negativeColor
                            },
                            compact = true
                        )
                    }

                    HorizontalDivider(color = (if (isDark) DarkBorder else MaterialTheme.colorScheme.outline).copy(alpha = 0.55f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "الحساب المرتبط:",
                                style = MaterialTheme.typography.labelSmall,
                                color = secondaryTextColor
                            )
                            Text(
                                text = linkedAccount?.let { "${it.code} - ${it.nameAr}" } ?: "#${mapping.accountId}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = primaryTextColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!mapping.notes.isNullOrBlank()) {
                                Text(
                                    text = mapping.notes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = secondaryTextColor
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    editingMapping = mapping
                                    showDialog = true
                                },
                                modifier = Modifier.defaultMinSize(minWidth = 34.dp, minHeight = 34.dp).size(34.dp)
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = "تعديل الربط", tint = interactiveColor, modifier = Modifier.size(18.dp))
                            }
                            Switch(
                                checked = mapping.isActive,
                                onCheckedChange = { onToggleActive(mapping.id, !mapping.isActive) },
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
                            IconButton(
                                onClick = { onDeleteMapping(mapping.id) },
                                modifier = Modifier.defaultMinSize(minWidth = 34.dp, minHeight = 34.dp).size(34.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "حذف الربط", tint = negativeColor, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        AccountMappingDialog(
            accounts = state.accounts.filter { it.isPostable && it.isActive },
            initialMapping = editingMapping,
            defaultType = selectedFilter ?: LinkEntityType.CUSTOMER,
            onDismiss = { showDialog = false },
            onSave = { type, role, refCode, refName, accId, currency, isDefault, notes ->
                onUpsertMapping(editingMapping?.id, type, role, refCode, refName, accId, currency, isDefault, notes) {
                    showDialog = false
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountMappingDialog(
    accounts: List<AccountEntity>,
    initialMapping: AccountMappingEntity?,
    defaultType: LinkEntityType,
    onDismiss: () -> Unit,
    onSave: (
        entityType: LinkEntityType,
        linkRole: LinkRole,
        referenceCode: String,
        referenceNameAr: String,
        accountId: Long,
        currencyCode: String?,
        isDefault: Boolean,
        notes: String?
    ) -> Unit
) {
    var entityType by remember { mutableStateOf(initialMapping?.entityType ?: defaultType) }
    var typeExpanded by remember { mutableStateOf(false) }

    var linkRole by remember { mutableStateOf(initialMapping?.linkRole ?: LinkRole.PRIMARY_CONTROL) }
    var roleExpanded by remember { mutableStateOf(false) }

    var refCode by remember { mutableStateOf(initialMapping?.referenceCode.orEmpty()) }
    var refNameAr by remember { mutableStateOf(initialMapping?.referenceNameAr.orEmpty()) }

    var selectedAccount by remember {
        mutableStateOf(
            accounts.firstOrNull { it.id == initialMapping?.accountId } ?: accounts.firstOrNull()
        )
    }
    var accountExpanded by remember { mutableStateOf(false) }
    var isDefault by remember { mutableStateOf(initialMapping?.isDefault ?: true) }
    var notes by remember { mutableStateOf(initialMapping?.notes.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initialMapping == null) "إضافة ربط محاسبي جديد" else "تعديل الربط المحاسبي",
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
                    expanded = typeExpanded,
                    onExpandedChange = { typeExpanded = !typeExpanded }
                ) {
                    OutlinedTextField(
                        value = entityType.labelAr,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("نوع الكيان / الوحدة") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = typeExpanded, onDismissRequest = { typeExpanded = false }) {
                        LinkEntityType.entries.forEach { t ->
                            DropdownMenuItem(
                                text = { Text(t.labelAr) },
                                onClick = {
                                    entityType = t
                                    typeExpanded = false
                                }
                            )
                        }
                    }
                }

                ExposedDropdownMenuBox(
                    expanded = roleExpanded,
                    onExpandedChange = { roleExpanded = !roleExpanded }
                ) {
                    OutlinedTextField(
                        value = linkRole.labelAr,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("الدور المحاسبي") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = roleExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = roleExpanded, onDismissRequest = { roleExpanded = false }) {
                        LinkRole.entries.forEach { r ->
                            DropdownMenuItem(
                                text = { Text(r.labelAr) },
                                onClick = {
                                    linkRole = r
                                    roleExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = refCode,
                    onValueChange = { refCode = it },
                    label = { Text("رمز الكيان (مثل: CUST-001 أو WH-02)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = refNameAr,
                    onValueChange = { refNameAr = it },
                    label = { Text("اسم الكيان / المجموعة") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                ExposedDropdownMenuBox(
                    expanded = accountExpanded,
                    onExpandedChange = { accountExpanded = !accountExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedAccount?.let { "${it.code} - ${it.nameAr}" } ?: "اختر حساب الحركة",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("حساب الأستاذ المرتبط") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = accountExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = accountExpanded, onDismissRequest = { accountExpanded = false }) {
                        accounts.forEach { acc ->
                            DropdownMenuItem(
                                text = { Text("${acc.code} - ${acc.nameAr}") },
                                onClick = {
                                    selectedAccount = acc
                                    accountExpanded = false
                                }
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isDefault, onCheckedChange = { isDefault = it })
                    Text("ربط افتراضي لهذا النوع")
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
                    val acc = selectedAccount ?: return@Button
                    onSave(entityType, linkRole, refCode, refNameAr, acc.id, acc.currencyCode, isDefault, notes)
                },
                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = PureWhite)
            ) {
                Text("حفظ الربط")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}
