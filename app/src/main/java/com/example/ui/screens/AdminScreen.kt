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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.VpnKey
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.date.DateUtils
import com.example.core.decimal.DecimalMath
import com.example.data.local.entity.FiscalYearEntity
import com.example.data.local.entity.UserEntity
import com.example.data.local.enums.ActivityType
import com.example.data.local.enums.FiscalStatus
import com.example.data.local.enums.Permission
import com.example.data.local.enums.UserRole
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.SwitchUserPinDialog
import com.example.ui.theme.BalancedGreen
import com.example.ui.theme.BalancedGreenContainer
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NavyContainer
import com.example.ui.theme.NavyPrimary
import com.example.ui.viewmodel.BravoUiState

private enum class AdminTab(val labelAr: String) {
    ORG("الشركات والإعدادات"),
    FX("العملات والصرف"),
    PERIODS("الفترات وإقفال السنة"),
    SECURITY("المستخدمون والتدقيق"),
    BACKUP("النسخ الاحتياطي")
}

@Composable
fun AdminScreen(
    state: BravoUiState,
    onCreateCompany: (String, String, String, ActivityType, String, String?, () -> Unit) -> Unit,
    onCreateBranch: (String, String, String?, () -> Unit) -> Unit,
    onCreateCostCenter: (Long?, String, String, () -> Unit) -> Unit,
    onUpdateSettings: (Boolean, Boolean, String, String, Boolean) -> Unit,
    onSelectCompany: (Long) -> Unit,
    onSelectBranch: (Long) -> Unit,
    onSwitchUserWithPin: (Long, String, () -> Unit, (String) -> Unit) -> Unit,
    onCreateUser: (String, String, UserRole, String, Set<Permission>?, () -> Unit) -> Unit,
    onUpdateUserPermissions: (Long, UserRole, Set<Permission>?, Boolean, String?, () -> Unit) -> Unit,
    onChangeOwnPin: (String, String, () -> Unit) -> Unit,
    onAddExchangeRate: (String, String, String?, () -> Unit) -> Unit,
    onClosePeriod: (Long) -> Unit,
    onReopenPeriod: (Long) -> Unit,
    onCloseFiscalYear: (Long, () -> Unit) -> Unit,
    onTriggerBackup: () -> Unit,
    onTriggerRestore: () -> Unit
) {
    var activeTab by remember { mutableStateOf(AdminTab.ORG) }
    var showAddCompany by remember { mutableStateOf(false) }
    var showAddBranch by remember { mutableStateOf(false) }
    var showAddCostCenter by remember { mutableStateOf(false) }
    var showAddRate by remember { mutableStateOf(false) }
    var showCreateUser by remember { mutableStateOf(false) }
    var editingUser by remember { mutableStateOf<UserEntity?>(null) }
    var pendingSwitchUser by remember { mutableStateOf<UserEntity?>(null) }
    var switchError by remember { mutableStateOf<String?>(null) }
    var showChangePin by remember { mutableStateOf(false) }
    var closingYearTarget by remember { mutableStateOf<FiscalYearEntity?>(null) }
    val activePerms = state.activeUser?.effectivePermissions().orEmpty()
    val canManageUsers = activePerms.contains(Permission.MANAGE_USERS)
    val canViewAuditLog = activePerms.contains(Permission.VIEW_AUDIT_LOG)

    Column(modifier = Modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(AdminTab.entries) { tab ->
                FilterChip(selected = activeTab == tab, onClick = { activeTab = tab }, label = { Text(tab.labelAr) })
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (activeTab) {
                AdminTab.ORG -> {
                    item {
                        state.companySetting?.let { setting ->
                            var allowNeg by remember(setting) { mutableStateOf(setting.allowNegativeStock) }
                            var enforceCredit by remember(setting) { mutableStateOf(setting.enforceCreditLimit) }
                            var vatPct by remember(setting) { mutableStateOf(setting.defaultVatPercent.toPlainString()) }
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, NavyPrimary.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("إعدادات المخزون والائتمان والضريبة", fontWeight = FontWeight.Bold, color = NavyPrimary)
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("السماح بالصرف المخزني بالسالب", style = MaterialTheme.typography.bodySmall)
                                        Switch(checked = allowNeg, onCheckedChange = { allowNeg = it })
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("تطبيق حد الائتمان للعملاء", style = MaterialTheme.typography.bodySmall)
                                        Switch(checked = enforceCredit, onCheckedChange = { enforceCredit = it })
                                    }
                                    OutlinedTextField(
                                        value = vatPct,
                                        onValueChange = { vatPct = it },
                                        label = { Text("نسبة ضريبة القيمة المضافة الافتراضية %") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Button(
                                        onClick = { onUpdateSettings(allowNeg, enforceCredit, vatPct, setting.aiCloudEndpointHint, setting.aiCloudEnabled) },
                                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
                                    ) { Text("حفظ الإعدادات") }
                                }
                            }
                        }
                    }

                    item {
                        SectionHeader(
                            title = "الشركات (${state.companies.size})",
                            trailing = {
                                Button(onClick = { showAddCompany = true }, colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)) {
                                    Icon(Icons.Default.Add, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("شركة")
                                }
                            }
                        )
                    }
                    items(state.companies, key = { "c_${it.id}" }) { company ->
                        val isSelected = company.id == state.activeCompany?.id
                        Card(
                            onClick = { onSelectCompany(company.id) },
                            colors = CardDefaults.cardColors(containerColor = if (isSelected) NavyContainer else MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, if (isSelected) NavyPrimary else MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${company.code} - ${company.nameAr}", fontWeight = FontWeight.Bold)
                                    Text("${company.activityType.labelAr} • العملة: ${company.baseCurrencyCode}", style = MaterialTheme.typography.bodySmall)
                                }
                                if (isSelected) StatusPill("نشطة", BalancedGreenContainer, BalancedGreen)
                            }
                        }
                    }

                    item {
                        SectionHeader(
                            title = "الفروع (${state.branches.size})",
                            trailing = { OutlinedButton(onClick = { showAddBranch = true }) { Text("+ فرع") } }
                        )
                    }
                    items(state.branches, key = { "b_${it.id}" }) { branch ->
                        val isSelected = branch.id == state.activeBranch?.id
                        Card(
                            onClick = { onSelectBranch(branch.id) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, if (isSelected) NavyPrimary else MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column {
                                    Text("${branch.code} - ${branch.nameAr}", fontWeight = FontWeight.SemiBold)
                                    branch.address?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                                }
                                if (isSelected) StatusPill("النشط", NavyContainer, NavyPrimary)
                            }
                        }
                    }

                    item {
                        SectionHeader(
                            title = "مراكز التكلفة (${state.costCenters.size})",
                            trailing = { OutlinedButton(onClick = { showAddCostCenter = true }) { Text("+ مركز") } }
                        )
                    }
                    items(state.costCenters, key = { "cc_${it.id}" }) { cc ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${cc.code} - ${cc.nameAr}", fontWeight = FontWeight.Medium)
                                StatusPill("مستوى ${cc.level}", NavyContainer, NavyPrimary)
                            }
                        }
                    }
                }

                AdminTab.FX -> {
                    item {
                        SectionHeader(
                            title = "أسعار الصرف التاريخية",
                            subtitle = "تُحفظ تاريخياً ولا تؤثر على القيود المرحلة سابقاً",
                            trailing = {
                                Button(onClick = { showAddRate = true }, colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)) {
                                    Text("+ سعر صرف")
                                }
                            }
                        )
                    }
                    items(state.exchangeRates, key = { it.id }) { fx ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                Text("1 ${fx.fromCurrencyCode} = ${DecimalMath.formatRate(fx.rate)} ${fx.toCurrencyCode}", fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold)
                                Text("ساري من: ${DateUtils.formatDate(fx.effectiveDate)} ${fx.notes?.let { "• $it" } ?: ""}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                AdminTab.PERIODS -> {
                    item {
                        SectionHeader(
                            title = "السنوات المالية والإقفال السنوي",
                            subtitle = "ترحيل صافي الدخل للأرباح المحتجزة وتوليد السنة الجديدة وأرصدتها الافتتاحية آلياً"
                        )
                    }
                    items(state.fiscalYears, key = { "fy_${it.id}" }) { fy ->
                        val isClosed = fy.status == FiscalStatus.CLOSED
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, if (isClosed) CrimsonAccent else BalancedGreen),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${fy.code} - ${fy.nameAr}", fontWeight = FontWeight.Bold)
                                    Text("${DateUtils.formatDate(fy.startDate)} إلى ${DateUtils.formatDate(fy.endDate)}", style = MaterialTheme.typography.bodySmall)
                                }
                                if (isClosed) {
                                    StatusPill("سنة مقفلة", CrimsonContainer, CrimsonAccent)
                                } else {
                                    Button(
                                        onClick = { closingYearTarget = fy },
                                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonAccent),
                                        modifier = Modifier.testTag("close_fy_${fy.code}_btn")
                                    ) { Text("إقفال السنة") }
                                }
                            }
                        }
                    }

                    item { SectionHeader(title = "الفترات المحاسبية الشهرية") }
                    items(state.fiscalPeriods, key = { it.id }) { period ->
                        val isClosed = period.status == FiscalStatus.CLOSED
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(period.nameAr, fontWeight = FontWeight.Bold)
                                    Text("${DateUtils.formatDate(period.startDate)} - ${DateUtils.formatDate(period.endDate)}", style = MaterialTheme.typography.bodySmall)
                                }
                                if (isClosed) {
                                    OutlinedButton(onClick = { onReopenPeriod(period.id) }) {
                                        Icon(Icons.Default.LockOpen, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("فتح")
                                    }
                                } else {
                                    Button(onClick = { onClosePeriod(period.id) }, colors = ButtonDefaults.buttonColors(containerColor = CrimsonAccent)) {
                                        Icon(Icons.Default.Lock, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("إقفال")
                                    }
                                }
                            }
                        }
                    }
                }

                AdminTab.SECURITY -> {
                    item {
                        SectionHeader(
                            title = "المستخدمون والصلاحيات (RBAC + PIN)",
                            trailing = {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(onClick = { showChangePin = true }) {
                                        Icon(Icons.Default.VpnKey, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("تغيير PIN")
                                    }
                                    if (canManageUsers) {
                                        Button(onClick = { showCreateUser = true }, colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)) {
                                            Text("+ مستخدم")
                                        }
                                    }
                                }
                            }
                        )
                    }
                    items(state.users, key = { "u_${it.id}" }) { user ->
                        val isActiveUser = user.id == state.activeUser?.id
                        Card(
                            onClick = {
                                if (!isActiveUser && user.isActive) {
                                    switchError = null
                                    pendingSwitchUser = user
                                }
                            },
                            colors = CardDefaults.cardColors(containerColor = if (isActiveUser) CrimsonContainer else MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, if (isActiveUser) CrimsonAccent else MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_user_${user.username}")
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("${user.fullNameAr} (${user.username})${if (!user.isActive) " [موقوف]" else ""}", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    StatusPill(user.role.labelAr, NavyContainer, NavyPrimary)
                                    if (canManageUsers) {
                                        IconButton(onClick = { editingUser = user }) {
                                            Icon(Icons.Default.Edit, contentDescription = "تعديل الصلاحيات")
                                        }
                                    }
                                }
                                Text(
                                    "الصلاحيات: ${user.effectivePermissions().joinToString(" • ") { it.labelAr }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (canViewAuditLog) {
                        item { SectionHeader(title = "سجل التدقيق الكامل (${state.auditLogs.size})", subtitle = "سجل إلزامي غير قابل للتعديل") }
                        items(state.auditLogs, key = { "a_${it.id}" }) { log ->
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(log.action.labelAr, fontWeight = FontWeight.Bold, color = CrimsonAccent)
                                        Text("${log.username} • ${DateUtils.formatDateTime(log.createdAt)}", style = MaterialTheme.typography.labelSmall)
                                    }
                                    Text(log.summaryAr, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    } else {
                        item {
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline), modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    "عرض سجل التدقيق متاح لحسابات المدير ورئيس الحسابات والمراجع الداخلي فقط.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }

                AdminTab.BACKUP -> {
                    item {
                        SectionHeader(
                            title = "النسخ الاحتياطي والاستعادة الآمنة (v3)",
                            subtitle = "يشمل كافة الجداول المالية والتجارية والتصنيعية والأصول مع بصمة SHA-256"
                        )
                    }
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Button(onClick = onTriggerBackup, colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary), modifier = Modifier.fillMaxWidth().testTag("export_backup_btn")) {
                                    Icon(Icons.Default.Backup, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("تصدير نسخة احتياطية كاملة (.json)")
                                }
                                OutlinedButton(onClick = onTriggerRestore, colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonAccent), border = BorderStroke(1.dp, CrimsonAccent), modifier = Modifier.fillMaxWidth().testTag("restore_backup_btn")) {
                                    Icon(Icons.Default.Restore, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("استعادة من ملف نسخة احتياطية")
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showAddCompany) {
        AddCompanyDialog(state.currencies.map { it.code }, { showAddCompany = false }) { c, nA, nE, t, cur, tax ->
            onCreateCompany(c, nA, nE, t, cur, tax) { showAddCompany = false }
        }
    }
    if (showAddBranch) {
        AddSimpleOrgDialog("إضافة فرع جديد", "رمز الفرع", "اسم الفرع", "العنوان (اختياري)", { showAddBranch = false }) { c, n, a ->
            onCreateBranch(c, n, a) { showAddBranch = false }
        }
    }
    if (showAddCostCenter) {
        AddSimpleOrgDialog("إضافة مركز تكلفة", "رمز المركز", "اسم المركز", null, { showAddCostCenter = false }) { c, n, _ ->
            onCreateCostCenter(null, c, n) { showAddCostCenter = false }
        }
    }
    if (showAddRate) {
        AddExchangeRateDialog(state.activeCompany?.baseCurrencyCode ?: "SAR", state.currencies.map { it.code }, { showAddRate = false }) { f, r, n ->
            onAddExchangeRate(f, r, n) { showAddRate = false }
        }
    }
    if (showCreateUser) {
        CreateUserDialog({ showCreateUser = false }) { u, fn, r, p, cp ->
            onCreateUser(u, fn, r, p, cp) { showCreateUser = false }
        }
    }
    editingUser?.let { target ->
        EditUserPermissionsDialog(target, { editingUser = null }) { r, cp, act, np ->
            onUpdateUserPermissions(target.id, r, cp, act, np) { editingUser = null }
        }
    }
    if (showChangePin) {
        ChangePinDialog({ showChangePin = false }) { oldP, newP ->
            onChangeOwnPin(oldP, newP) { showChangePin = false }
        }
    }
    pendingSwitchUser?.let { target ->
        SwitchUserPinDialog(
            targetUser = target,
            errorMessage = switchError,
            onDismiss = {
                pendingSwitchUser = null
                switchError = null
            },
            onConfirmPin = { pin ->
                onSwitchUserWithPin(
                    target.id,
                    pin,
                    {
                        pendingSwitchUser = null
                        switchError = null
                    },
                    { err ->
                        switchError = err
                    }
                )
            }
        )
    }
    closingYearTarget?.let { fy ->
        AlertDialog(
            onDismissRequest = { closingYearTarget = null },
            title = { Text("تأكيد إقفال السنة المالية ${fy.code}", fontWeight = FontWeight.Bold) },
            text = { Text("سيتم إغلاق كافة الفترات المفتوحة في ${fy.nameAr} وترحيل صافي الربح/الخسارة إلى الأرباح المحتجزة وتوليد السنة المالية الجديدة مع الأرصدة الافتتاحية المرحّلة. لا يمكن التراجع بعد الإقفال.") },
            confirmButton = {
                Button(
                    onClick = { onCloseFiscalYear(fy.id) { closingYearTarget = null } },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAccent)
                ) { Text("اعتماد الإقفال النهائي") }
            },
            dismissButton = { TextButton(onClick = { closingYearTarget = null }) { Text("إلغاء") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddCompanyDialog(currencies: List<String>, onDismiss: () -> Unit, onConfirm: (String, String, String, ActivityType, String, String?) -> Unit) {
    var code by remember { mutableStateOf("") }
    var nameAr by remember { mutableStateOf("") }
    var nameEn by remember { mutableStateOf("") }
    var tax by remember { mutableStateOf("") }
    var activity by remember { mutableStateOf(ActivityType.COMMERCIAL) }
    var actExpanded by remember { mutableStateOf(false) }
    var currency by remember { mutableStateOf(currencies.firstOrNull() ?: "SAR") }
    var currExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تأسيس شركة جديدة", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("رمز الشركة") }, singleLine = true)
                OutlinedTextField(value = nameAr, onValueChange = { nameAr = it }, label = { Text("اسم الشركة (عربي)") }, singleLine = true)
                OutlinedTextField(value = nameEn, onValueChange = { nameEn = it }, label = { Text("اسم الشركة (إنجليزي)") }, singleLine = true)
                OutlinedTextField(value = tax, onValueChange = { tax = it }, label = { Text("الرقم الضريبي (اختياري)") }, singleLine = true)
                ExposedDropdownMenuBox(expanded = actExpanded, onExpandedChange = { actExpanded = !actExpanded }) {
                    OutlinedTextField(value = activity.labelAr, onValueChange = {}, readOnly = true, label = { Text("النشاط") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(actExpanded) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                    ExposedDropdownMenu(expanded = actExpanded, onDismissRequest = { actExpanded = false }) {
                        ActivityType.entries.forEach { t -> DropdownMenuItem(text = { Text(t.labelAr) }, onClick = { activity = t; actExpanded = false }) }
                    }
                }
                ExposedDropdownMenuBox(expanded = currExpanded, onExpandedChange = { currExpanded = !currExpanded }) {
                    OutlinedTextField(value = currency, onValueChange = {}, readOnly = true, label = { Text("العملة الأساسية") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(currExpanded) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                    ExposedDropdownMenu(expanded = currExpanded, onDismissRequest = { currExpanded = false }) {
                        currencies.forEach { c -> DropdownMenuItem(text = { Text(c) }, onClick = { currency = c; currExpanded = false }) }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { onConfirm(code, nameAr, nameEn, activity, currency, tax) }) { Text("تأسيس") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
private fun AddSimpleOrgDialog(title: String, codeLabel: String, nameLabel: String, extraLabel: String?, onDismiss: () -> Unit, onConfirm: (String, String, String?) -> Unit) {
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var extra by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text(codeLabel) }, singleLine = true)
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(nameLabel) }, singleLine = true)
                if (extraLabel != null) OutlinedTextField(value = extra, onValueChange = { extra = it }, label = { Text(extraLabel) }, singleLine = true)
            }
        },
        confirmButton = { Button(onClick = { onConfirm(code, name, extra) }) { Text("حفظ") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddExchangeRateDialog(baseCurrency: String, currencies: List<String>, onDismiss: () -> Unit, onConfirm: (String, String, String?) -> Unit) {
    val foreignCurrencies = currencies.filter { it != baseCurrency }
    var selectedFrom by remember { mutableStateOf(foreignCurrencies.firstOrNull() ?: "USD") }
    var expanded by remember { mutableStateOf(false) }
    var rateText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("اعتماد سعر صرف تاريخي", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
                    OutlinedTextField(value = selectedFrom, onValueChange = {}, readOnly = true, label = { Text("من العملة") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        foreignCurrencies.forEach { c -> DropdownMenuItem(text = { Text(c) }, onClick = { selectedFrom = c; expanded = false }) }
                    }
                }
                OutlinedTextField(value = rateText, onValueChange = { rateText = it }, label = { Text("المقابل بـ $baseCurrency") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("ملاحظات (اختياري)") }, singleLine = true)
            }
        },
        confirmButton = { Button(onClick = { onConfirm(selectedFrom, rateText, notes) }) { Text("اعتماد") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}
