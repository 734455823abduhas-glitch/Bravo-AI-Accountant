package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.Surface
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
import com.example.data.local.enums.ActivityType
import com.example.data.local.enums.FiscalStatus
import com.example.ui.components.BravoFullScreenScaffold
import com.example.ui.components.SectionHeader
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

private enum class SettingsTab(val labelAr: String) {
    ORG("الشركات والإعدادات"),
    FX("العملات والصرف"),
    PERIODS("الفترات وإقفال السنة"),
    BACKUP("النسخ الاحتياطي")
}

@Composable
fun SettingsAndBackupScreen(
    state: BravoUiState,
    onBack: () -> Unit,
    onUpdateSettings: (Boolean, Boolean, String, String, Boolean) -> Unit,
    onSelectCompany: (Long) -> Unit,
    onSelectBranch: (Long) -> Unit,
    onOpenCompanyForm: () -> Unit,
    onOpenBranchForm: () -> Unit,
    onOpenCostCenterForm: () -> Unit,
    onOpenExchangeRateForm: () -> Unit,
    onClosePeriod: (Long) -> Unit,
    onReopenPeriod: (Long) -> Unit,
    onCloseFiscalYear: (Long, () -> Unit) -> Unit,
    onTriggerBackup: () -> Unit,
    onTriggerRestore: () -> Unit
) {
    var activeTab by remember { mutableStateOf(SettingsTab.ORG) }
    var closingYearTarget by remember { mutableStateOf<FiscalYearEntity?>(null) }

    BravoFullScreenScaffold(
        title = "الإعدادات والنسخ الاحتياطي",
        subtitle = "${state.activeCompany?.nameAr ?: ""} • الفترات والعملات والمنظمة",
        onBack = onBack
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SettingsTab.entries.forEach { tab ->
                    FilterChip(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        label = { Text(tab.labelAr) }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (activeTab) {
                    SettingsTab.ORG -> {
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
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = PureWhite)
                                        ) { Text("حفظ الإعدادات") }
                                    }
                                }
                            }
                        }

                        item {
                            SectionHeader(
                                title = "الشركات (${state.companies.size})",
                                trailing = {
                                    Button(onClick = onOpenCompanyForm, colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)) {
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
                                trailing = { OutlinedButton(onClick = onOpenBranchForm) { Text("+ فرع") } }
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
                                trailing = { OutlinedButton(onClick = onOpenCostCenterForm) { Text("+ مركز") } }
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

                    SettingsTab.FX -> {
                        item {
                            SectionHeader(
                                title = "أسعار الصرف التاريخية",
                                subtitle = "تُحفظ تاريخياً ولا تؤثر على القيود المرحلة سابقاً",
                                trailing = {
                                    Button(onClick = onOpenExchangeRateForm, colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)) {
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

                    SettingsTab.PERIODS -> {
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

                    SettingsTab.BACKUP -> {
                        item {
                            SectionHeader(
                                title = "النسخ الاحتياطي والاستعادة الآمنة (v3)",
                                subtitle = "يشمل كافة الجداول المالية والتجارية والتصنيعية والأصول مع بصمة SHA-256"
                            )
                        }
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Button(
                                        onClick = onTriggerBackup,
                                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = PureWhite),
                                        modifier = Modifier.fillMaxWidth().testTag("export_backup_btn")
                                    ) {
                                        Icon(Icons.Default.Backup, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text("تصدير نسخة احتياطية كاملة (.json)", fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = onTriggerRestore,
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonAccent),
                                        border = BorderStroke(1.dp, CrimsonAccent),
                                        modifier = Modifier.fillMaxWidth().testTag("restore_backup_btn")
                                    ) {
                                        Icon(Icons.Default.Restore, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text("استعادة من ملف نسخة احتياطية", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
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
fun CompanyFormScreen(
    currencies: List<String>,
    onBack: () -> Unit,
    onConfirm: (code: String, nameAr: String, nameEn: String, activity: ActivityType, currency: String, taxNumber: String?) -> Unit
) {
    var code by remember { mutableStateOf("") }
    var nameAr by remember { mutableStateOf("") }
    var nameEn by remember { mutableStateOf("") }
    var tax by remember { mutableStateOf("") }
    var activity by remember { mutableStateOf(ActivityType.COMMERCIAL) }
    var actExpanded by remember { mutableStateOf(false) }
    var currency by remember { mutableStateOf(currencies.firstOrNull() ?: "SAR") }
    var currExpanded by remember { mutableStateOf(false) }

    BravoFullScreenScaffold(
        title = "تأسيس شركة جديدة",
        subtitle = "إنشاء شركة مع شجرة حسابات وسنة مالية مستقلة",
        onBack = onBack,
        bottomBar = {
            Surface(tonalElevation = 3.dp, shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("إلغاء") }
                    Button(
                        onClick = { onConfirm(code, nameAr, nameEn, activity, currency, tax.takeIf { it.isNotBlank() }) },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = PureWhite),
                        modifier = Modifier.weight(1.4f)
                    ) { Text("تأسيس الشركة", fontWeight = FontWeight.Bold) }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("رمز الشركة") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = nameAr, onValueChange = { nameAr = it }, label = { Text("اسم الشركة (عربي)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = nameEn, onValueChange = { nameEn = it }, label = { Text("اسم الشركة (إنجليزي)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = tax, onValueChange = { tax = it }, label = { Text("الرقم الضريبي (اختياري)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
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
    }
}

@Composable
fun BranchFormScreen(
    onBack: () -> Unit,
    onConfirm: (code: String, nameAr: String, address: String?) -> Unit
) {
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }

    BravoFullScreenScaffold(
        title = "إضافة فرع جديد",
        onBack = onBack,
        bottomBar = {
            Surface(tonalElevation = 3.dp, shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("إلغاء") }
                    Button(
                        onClick = { onConfirm(code, name, address.takeIf { it.isNotBlank() }) },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = PureWhite),
                        modifier = Modifier.weight(1.4f)
                    ) { Text("حفظ الفرع", fontWeight = FontWeight.Bold) }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("رمز الفرع") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم الفرع") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("العنوان (اختياري)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun CostCenterFormScreen(
    onBack: () -> Unit,
    onConfirm: (code: String, nameAr: String) -> Unit
) {
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }

    BravoFullScreenScaffold(
        title = "إضافة مركز تكلفة",
        onBack = onBack,
        bottomBar = {
            Surface(tonalElevation = 3.dp, shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("إلغاء") }
                    Button(
                        onClick = { onConfirm(code, name) },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = PureWhite),
                        modifier = Modifier.weight(1.4f)
                    ) { Text("حفظ المركز", fontWeight = FontWeight.Bold) }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("رمز المركز") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم مركز التكلفة") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExchangeRateFormScreen(
    baseCurrency: String,
    currencies: List<String>,
    onBack: () -> Unit,
    onConfirm: (fromCurrency: String, rate: String, notes: String?) -> Unit
) {
    val foreignCurrencies = currencies.filter { it != baseCurrency }
    var selectedFrom by remember { mutableStateOf(foreignCurrencies.firstOrNull() ?: "USD") }
    var expanded by remember { mutableStateOf(false) }
    var rateText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    BravoFullScreenScaffold(
        title = "اعتماد سعر صرف تاريخي",
        subtitle = "مقابل العملة الأساسية ($baseCurrency)",
        onBack = onBack,
        bottomBar = {
            Surface(tonalElevation = 3.dp, shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("إلغاء") }
                    Button(
                        onClick = { onConfirm(selectedFrom, rateText, notes.takeIf { it.isNotBlank() }) },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = PureWhite),
                        modifier = Modifier.weight(1.4f)
                    ) { Text("اعتماد السعر", fontWeight = FontWeight.Bold) }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
                OutlinedTextField(value = selectedFrom, onValueChange = {}, readOnly = true, label = { Text("من العملة") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    foreignCurrencies.forEach { c -> DropdownMenuItem(text = { Text(c) }, onClick = { selectedFrom = c; expanded = false }) }
                }
            }
            OutlinedTextField(value = rateText, onValueChange = { rateText = it }, label = { Text("المقابل بـ $baseCurrency") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("ملاحظات (اختياري)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
    }
}
