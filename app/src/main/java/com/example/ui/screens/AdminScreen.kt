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
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Restore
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.date.DateUtils
import com.example.core.decimal.DecimalMath
import com.example.data.local.enums.ActivityType
import com.example.data.local.enums.FiscalStatus
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.BalancedGreen
import com.example.ui.theme.BalancedGreenContainer
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NavyContainer
import com.example.ui.theme.NavyPrimary
import com.example.ui.viewmodel.BravoUiState

private enum class AdminTab(val labelAr: String) {
    ORG("الشركات والفروع"),
    FX("العملات والصرف"),
    PERIODS("الفترات المالية"),
    SECURITY("الصلاحيات والتدقيق"),
    BACKUP("النسخ الاحتياطي")
}

@Composable
fun AdminScreen(
    state: BravoUiState,
    onCreateCompany: (String, String, String, ActivityType, String, String?, () -> Unit) -> Unit,
    onCreateBranch: (String, String, String?, () -> Unit) -> Unit,
    onCreateCostCenter: (Long?, String, String, () -> Unit) -> Unit,
    onSelectCompany: (Long) -> Unit,
    onSelectBranch: (Long) -> Unit,
    onSelectUser: (Long) -> Unit,
    onAddExchangeRate: (String, String, String?, () -> Unit) -> Unit,
    onClosePeriod: (Long) -> Unit,
    onReopenPeriod: (Long) -> Unit,
    onTriggerBackup: () -> Unit,
    onTriggerRestore: () -> Unit
) {
    var activeTab by remember { mutableStateOf(AdminTab.ORG) }
    var showAddCompany by remember { mutableStateOf(false) }
    var showAddBranch by remember { mutableStateOf(false) }
    var showAddCostCenter by remember { mutableStateOf(false) }
    var showAddRate by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(AdminTab.entries) { tab ->
                FilterChip(
                    selected = activeTab == tab,
                    onClick = { activeTab = tab },
                    label = { Text(tab.labelAr) }
                )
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
                        SectionHeader(
                            title = "الشركات (${state.companies.size})",
                            trailing = {
                                Button(
                                    onClick = { showAddCompany = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
                                ) {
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
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) NavyContainer else MaterialTheme.colorScheme.surface
                            ),
                            border = BorderStroke(1.dp, if (isSelected) NavyPrimary else MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${company.code} - ${company.nameAr}", fontWeight = FontWeight.Bold)
                                    Text(
                                        "${company.activityType.labelAr} • العملة: ${company.baseCurrencyCode}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                if (isSelected) {
                                    StatusPill("نشطة", BalancedGreenContainer, BalancedGreen)
                                }
                            }
                        }
                    }

                    item {
                        SectionHeader(
                            title = "الفروع (${state.branches.size})",
                            trailing = {
                                OutlinedButton(onClick = { showAddBranch = true }) {
                                    Icon(Icons.Default.Add, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("فرع")
                                }
                            }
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
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("${branch.code} - ${branch.nameAr}", fontWeight = FontWeight.SemiBold)
                                    branch.address?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                                }
                                if (isSelected) StatusPill("الفرع النشط", NavyContainer, NavyPrimary)
                            }
                        }
                    }

                    item {
                        SectionHeader(
                            title = "مراكز التكلفة (${state.costCenters.size})",
                            trailing = {
                                OutlinedButton(onClick = { showAddCostCenter = true }) {
                                    Icon(Icons.Default.Add, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("مركز")
                                }
                            }
                        )
                    }
                    items(state.costCenters, key = { "cc_${it.id}" }) { cc ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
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
                                Button(
                                    onClick = { showAddRate = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("سعر صرف")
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
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        "1 ${fx.fromCurrencyCode} = ${DecimalMath.formatRate(fx.rate)} ${fx.toCurrencyCode}",
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "ساري من: ${DateUtils.formatDate(fx.effectiveDate)} ${fx.notes?.let { "• $it" } ?: ""}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                AdminTab.PERIODS -> {
                    item {
                        SectionHeader(
                            title = "الفترات المالية",
                            subtitle = "يُمنع الترحيل إلى أي فترة مغلقة أو إقفال فترة تحتوي على مسودات"
                        )
                    }
                    items(state.fiscalPeriods, key = { it.id }) { period ->
                        val isClosed = period.status == FiscalStatus.CLOSED
                        Card(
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
                                    Text(period.nameAr, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${DateUtils.formatDate(period.startDate)} - ${DateUtils.formatDate(period.endDate)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isClosed) {
                                    OutlinedButton(onClick = { onReopenPeriod(period.id) }) {
                                        Icon(Icons.Default.LockOpen, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("إعادة فتح")
                                    }
                                } else {
                                    Button(
                                        onClick = { onClosePeriod(period.id) },
                                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonAccent)
                                    ) {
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
                            title = "المستخدمون والصلاحيات (RBAC)",
                            subtitle = "تبديل المستخدم النشط لاختبار صلاحيات الترحيل والعكس والإقفال"
                        )
                    }
                    items(state.users, key = { "u_${it.id}" }) { user ->
                        val isActive = user.id == state.activeUser?.id
                        Card(
                            onClick = { onSelectUser(user.id) },
                            colors = CardDefaults.cardColors(
                                containerColor = if (isActive) CrimsonContainer else MaterialTheme.colorScheme.surface
                            ),
                            border = BorderStroke(1.dp, if (isActive) CrimsonAccent else MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("${user.fullNameAr} (${user.username})", fontWeight = FontWeight.Bold)
                                    StatusPill(user.role.labelAr, NavyContainer, NavyPrimary)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "الصلاحيات: ${user.role.permissions.joinToString(" • ") { it.labelAr }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    item {
                        SectionHeader(
                            title = "سجل التدقيق الكامل (${state.auditLogs.size})",
                            subtitle = "سجل إلزامي غير قابل للتعديل أو الحذف"
                        )
                    }
                    items(state.auditLogs, key = { "a_${it.id}" }) { log ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(log.action.labelAr, fontWeight = FontWeight.Bold, color = CrimsonAccent)
                                    Text(
                                        "${log.username} • ${DateUtils.formatDateTime(log.createdAt)}",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                Text(log.summaryAr, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                AdminTab.BACKUP -> {
                    item {
                        SectionHeader(
                            title = "النسخ الاحتياطي والاستعادة الآمنة",
                            subtitle = "ملف JSON مشفر البصمة SHA-256 مع استعادة ذرية كاملة داخل قاعدة البيانات"
                        )
                    }
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    "يشمل النسخ الاحتياطي: جميع الشركات والفروع ومراكز التكلفة والعملات وأسعار الصرف التاريخية وشجرة الحسابات والفترات المالية والمستندات والقيود وسجل التدقيق.",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Button(
                                    onClick = onTriggerBackup,
                                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                                    modifier = Modifier.fillMaxWidth().testTag("export_backup_btn")
                                ) {
                                    Icon(Icons.Default.Backup, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("تصدير نسخة احتياطية كاملة (.json)")
                                }
                                OutlinedButton(
                                    onClick = onTriggerRestore,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonAccent),
                                    border = BorderStroke(1.dp, CrimsonAccent),
                                    modifier = Modifier.fillMaxWidth().testTag("restore_backup_btn")
                                ) {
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
        AddCompanyDialog(
            currencies = state.currencies.map { it.code },
            onDismiss = { showAddCompany = false },
            onConfirm = { code, nameAr, nameEn, type, curr, tax ->
                onCreateCompany(code, nameAr, nameEn, type, curr, tax) { showAddCompany = false }
            }
        )
    }
    if (showAddBranch) {
        AddSimpleOrgDialog(
            title = "إضافة فرع جديد",
            codeLabel = "رمز الفرع (مثلاً BR-03)",
            nameLabel = "اسم الفرع",
            extraLabel = "العنوان (اختياري)",
            onDismiss = { showAddBranch = false },
            onConfirm = { code, name, addr ->
                onCreateBranch(code, name, addr) { showAddBranch = false }
            }
        )
    }
    if (showAddCostCenter) {
        AddSimpleOrgDialog(
            title = "إضافة مركز تكلفة",
            codeLabel = "رمز المركز (مثلاً CC-02)",
            nameLabel = "اسم مركز التكلفة",
            extraLabel = null,
            onDismiss = { showAddCostCenter = false },
            onConfirm = { code, name, _ ->
                onCreateCostCenter(null, code, name) { showAddCostCenter = false }
            }
        )
    }
    if (showAddRate) {
        AddExchangeRateDialog(
            baseCurrency = state.activeCompany?.baseCurrencyCode ?: "SAR",
            currencies = state.currencies.map { it.code },
            onDismiss = { showAddRate = false },
            onConfirm = { fromCode, rate, notes ->
                onAddExchangeRate(fromCode, rate, notes) { showAddRate = false }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddCompanyDialog(
    currencies: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, ActivityType, String, String?) -> Unit
) {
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
                OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("رمز الشركة (مثلاً CMP-02)") }, singleLine = true)
                OutlinedTextField(value = nameAr, onValueChange = { nameAr = it }, label = { Text("اسم الشركة (عربي)") }, singleLine = true)
                OutlinedTextField(value = nameEn, onValueChange = { nameEn = it }, label = { Text("اسم الشركة (إنجليزي)") }, singleLine = true)
                OutlinedTextField(value = tax, onValueChange = { tax = it }, label = { Text("الرقم الضريبي (اختياري)") }, singleLine = true)
                ExposedDropdownMenuBox(expanded = actExpanded, onExpandedChange = { actExpanded = !actExpanded }) {
                    OutlinedTextField(
                        value = activity.labelAr,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("نوع النشاط") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = actExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = actExpanded, onDismissRequest = { actExpanded = false }) {
                        ActivityType.entries.forEach { t ->
                            DropdownMenuItem(text = { Text(t.labelAr) }, onClick = { activity = t; actExpanded = false })
                        }
                    }
                }
                ExposedDropdownMenuBox(expanded = currExpanded, onExpandedChange = { currExpanded = !currExpanded }) {
                    OutlinedTextField(
                        value = currency,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("العملة الأساسية") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = currExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = currExpanded, onDismissRequest = { currExpanded = false }) {
                        currencies.forEach { c ->
                            DropdownMenuItem(text = { Text(c) }, onClick = { currency = c; currExpanded = false })
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(code, nameAr, nameEn, activity, currency, tax) }) { Text("تأسيس") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
private fun AddSimpleOrgDialog(
    title: String,
    codeLabel: String,
    nameLabel: String,
    extraLabel: String?,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String?) -> Unit
) {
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
                if (extraLabel != null) {
                    OutlinedTextField(value = extra, onValueChange = { extra = it }, label = { Text(extraLabel) }, singleLine = true)
                }
            }
        },
        confirmButton = { Button(onClick = { onConfirm(code, name, extra) }) { Text("حفظ") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddExchangeRateDialog(
    baseCurrency: String,
    currencies: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String?) -> Unit
) {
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
                    OutlinedTextField(
                        value = selectedFrom,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("من العملة") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        foreignCurrencies.forEach { c ->
                            DropdownMenuItem(text = { Text(c) }, onClick = { selectedFrom = c; expanded = false })
                        }
                    }
                }
                OutlinedTextField(
                    value = rateText,
                    onValueChange = { rateText = it },
                    label = { Text("المقابل بـ $baseCurrency") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("ملاحظات (اختياري)") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(selectedFrom, rateText, notes) }) { Text("اعتماد") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}
