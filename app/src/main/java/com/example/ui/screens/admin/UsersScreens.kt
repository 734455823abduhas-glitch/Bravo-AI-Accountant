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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VpnKey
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
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.date.DateUtils
import com.example.data.local.entity.UserEntity
import com.example.data.local.enums.Permission
import com.example.data.local.enums.UserRole
import com.example.ui.components.BravoEmptyStateCard
import com.example.ui.components.BravoFullScreenScaffold
import com.example.ui.components.BravoSearchField
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.SwitchUserPinDialog
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.NavyContainer
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PureWhite
import com.example.ui.viewmodel.BravoUiState

@Composable
fun UsersAndPermissionsScreen(
    state: BravoUiState,
    onBack: () -> Unit,
    onOpenCreateUser: () -> Unit,
    onOpenUserPermissions: (Long) -> Unit,
    onOpenChangePin: () -> Unit,
    onSwitchUserWithPin: (Long, String, () -> Unit, (String) -> Unit) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var roleFilter by remember { mutableStateOf<UserRole?>(null) }
    var pendingSwitchUser by remember { mutableStateOf<UserEntity?>(null) }
    var switchError by remember { mutableStateOf<String?>(null) }

    val activePerms = state.activeUser?.effectivePermissions().orEmpty()
    val canManageUsers = activePerms.contains(Permission.MANAGE_USERS)
    val canViewAuditLog = activePerms.contains(Permission.VIEW_AUDIT_LOG)

    val filteredUsers = remember(state.users, searchQuery, roleFilter) {
        val byRole = if (roleFilter == null) state.users else state.users.filter { it.role == roleFilter }
        val q = searchQuery.trim()
        if (q.isEmpty()) byRole else byRole.filter {
            it.username.contains(q, true) || it.fullNameAr.contains(q, true)
        }
    }

    BravoFullScreenScaffold(
        title = "المستخدمون والصلاحيات",
        subtitle = "${state.users.size} مستخدم • النشط: ${state.activeUser?.fullNameAr ?: "-"}",
        onBack = onBack,
        actions = {
            IconButton(onClick = onOpenChangePin) {
                Icon(Icons.Default.VpnKey, contentDescription = "تغيير رمز PIN")
            }
            if (canManageUsers) {
                IconButton(onClick = onOpenCreateUser, modifier = Modifier.testTag("add_user_btn")) {
                    Icon(Icons.Default.Add, contentDescription = "إضافة مستخدم")
                }
            }
        },
        floatingActionButton = {
            if (canManageUsers) {
                FloatingActionButton(
                    onClick = onOpenCreateUser,
                    containerColor = NavyPrimary,
                    contentColor = PureWhite
                ) {
                    Icon(Icons.Default.Add, contentDescription = "مستخدم جديد")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BravoSearchField(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                placeholder = "بحث باسم المستخدم أو الاسم الكامل..."
            )

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(selected = roleFilter == null, onClick = { roleFilter = null }, label = { Text("الكل (${state.users.size})") })
                UserRole.entries.forEach { role ->
                    FilterChip(selected = roleFilter == role, onClick = { roleFilter = role }, label = { Text(role.labelAr) })
                }
            }

            OutlinedButton(onClick = onOpenChangePin, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.VpnKey, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("تغيير رمز الدخول الشخصي (PIN)")
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (filteredUsers.isEmpty()) {
                    item {
                        BravoEmptyStateCard(
                            icon = Icons.Default.Security,
                            title = "لا يوجد مستخدمون مطابقون",
                            subtitle = "تحقق من البحث أو أنشئ مستخدماً جديداً"
                        )
                    }
                } else {
                    items(filteredUsers, key = { "u_${it.id}" }) { user ->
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
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_user_${user.username}")
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "${user.fullNameAr} (${user.username})${if (!user.isActive) " [موقوف]" else ""}",
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    StatusPill(user.role.labelAr, NavyContainer, NavyPrimary, compact = true)
                                    if (canManageUsers) {
                                        IconButton(onClick = { onOpenUserPermissions(user.id) }) {
                                            Icon(Icons.Default.Edit, contentDescription = "تعديل الصلاحيات")
                                        }
                                    }
                                }
                                Text(
                                    "الصلاحيات: ${user.effectivePermissions().joinToString(" • ") { it.labelAr }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!isActiveUser && user.isActive) {
                                    Text(
                                        "اضغط للتبديل الآمن برمز PIN",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NavyPrimary
                                    )
                                }
                            }
                        }
                    }
                }

                if (canViewAuditLog) {
                    item { SectionHeader(title = "سجل التدقيق الكامل (${state.auditLogs.size})", subtitle = "سجل إلزامي غير قابل للتعديل") }
                    items(state.auditLogs, key = { "a_${it.id}" }) { log ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "عرض سجل التدقيق متاح لحسابات المدير ورئيس الحسابات والمراجع الداخلي فقط.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }
            }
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserCreateScreen(
    onBack: () -> Unit,
    onConfirm: (username: String, fullNameAr: String, role: UserRole, pin: String, customPerms: Set<Permission>?) -> Unit
) {
    var username by remember { mutableStateOf("") }
    var fullName by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var role by remember { mutableStateOf(UserRole.ACCOUNTANT) }
    var roleExp by remember { mutableStateOf(false) }
    var useCustom by remember { mutableStateOf(false) }
    var perms by remember { mutableStateOf(UserRole.ACCOUNTANT.permissions) }

    BravoFullScreenScaffold(
        title = "إنشاء مستخدم جديد",
        subtitle = "تعيين بيانات الدخول والصلاحيات (RBAC + PIN)",
        onBack = onBack,
        bottomBar = {
            Surface(tonalElevation = 3.dp, shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("إلغاء") }
                    Button(
                        onClick = { onConfirm(username, fullName, role, pin, if (useCustom) perms else null) },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = PureWhite),
                        modifier = Modifier.weight(1.4f)
                    ) { Text("إنشاء المستخدم", fontWeight = FontWeight.Bold) }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("اسم المستخدم (إنجليزي)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("الاسم الكامل بالعربية") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                value = pin, onValueChange = { pin = it }, label = { Text("رمز الدخول PIN (4+ أرقام قوية)") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            ExposedDropdownMenuBox(expanded = roleExp, onExpandedChange = { roleExp = !roleExp }) {
                OutlinedTextField(
                    value = role.labelAr, onValueChange = {}, readOnly = true, label = { Text("الدور القياسي") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(roleExp) },
                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                )
                ExposedDropdownMenu(expanded = roleExp, onDismissRequest = { roleExp = false }) {
                    UserRole.entries.forEach { r ->
                        DropdownMenuItem(text = { Text(r.labelAr) }, onClick = { role = r; perms = r.permissions; roleExp = false })
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("تخصيص الصلاحيات يدوياً")
                Switch(checked = useCustom, onCheckedChange = { useCustom = it })
            }
            if (useCustom) {
                HorizontalDivider()
                Permission.entries.forEach { p ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = p in perms, onCheckedChange = { checked -> perms = if (checked) perms + p else perms - p })
                        Text(p.labelAr, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserPermissionsScreen(
    state: BravoUiState,
    userId: Long,
    onBack: () -> Unit,
    onConfirm: (targetId: Long, role: UserRole, customPerms: Set<Permission>?, active: Boolean, newPin: String?) -> Unit
) {
    val user = remember(state.users, userId) { state.users.firstOrNull { it.id == userId } }
    if (user == null) {
        BravoFullScreenScaffold(title = "صلاحيات المستخدم", onBack = onBack) { innerPadding ->
            Column(Modifier.fillMaxSize().padding(innerPadding).padding(16.dp)) {
                Text("تعذر العثور على المستخدم المطلوب", color = MaterialTheme.colorScheme.error)
            }
        }
        return
    }

    var role by remember(user) { mutableStateOf(user.role) }
    var roleExp by remember { mutableStateOf(false) }
    var useCustom by remember(user) { mutableStateOf(!user.customPermissionsCsv.isNullOrBlank()) }
    var perms by remember(user) { mutableStateOf(user.effectivePermissions()) }
    var active by remember(user) { mutableStateOf(user.isActive) }
    var newPin by remember { mutableStateOf("") }

    BravoFullScreenScaffold(
        title = "صلاحيات: ${user.fullNameAr}",
        subtitle = user.username,
        onBack = onBack,
        bottomBar = {
            Surface(tonalElevation = 3.dp, shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("إلغاء") }
                    Button(
                        onClick = { onConfirm(user.id, role, if (useCustom) perms else null, active, newPin.takeIf { it.isNotBlank() }) },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = PureWhite),
                        modifier = Modifier.weight(1.4f)
                    ) { Text("حفظ التغييرات", fontWeight = FontWeight.Bold) }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ExposedDropdownMenuBox(expanded = roleExp, onExpandedChange = { roleExp = !roleExp }) {
                OutlinedTextField(
                    value = role.labelAr, onValueChange = {}, readOnly = true, label = { Text("الدور") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(roleExp) },
                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                )
                ExposedDropdownMenu(expanded = roleExp, onDismissRequest = { roleExp = false }) {
                    UserRole.entries.forEach { r ->
                        DropdownMenuItem(text = { Text(r.labelAr) }, onClick = { role = r; if (!useCustom) perms = r.permissions; roleExp = false })
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("الحساب مفعل (نشط)")
                Switch(checked = active, onCheckedChange = { active = it })
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("تخصيص الصلاحيات يدوياً")
                Switch(checked = useCustom, onCheckedChange = { useCustom = it })
            }
            OutlinedTextField(
                value = newPin, onValueChange = { newPin = it }, label = { Text("تعيين PIN جديد (اختياري)") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            if (useCustom) {
                HorizontalDivider()
                Permission.entries.forEach { p ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = p in perms, onCheckedChange = { checked -> perms = if (checked) perms + p else perms - p })
                        Text(p.labelAr, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
fun ChangePinScreen(
    onBack: () -> Unit,
    onConfirm: (currentPin: String, newPin: String) -> Unit
) {
    var oldPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }

    BravoFullScreenScaffold(
        title = "تغيير رمز الدخول PIN",
        subtitle = "استخدم رمزاً قوياً من 4 أرقام فأكثر",
        onBack = onBack,
        bottomBar = {
            Surface(tonalElevation = 3.dp, shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("إلغاء") }
                    Button(
                        onClick = { onConfirm(oldPin, newPin) },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = PureWhite),
                        modifier = Modifier.weight(1.4f)
                    ) { Text("تحديث الرمز", fontWeight = FontWeight.Bold) }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = oldPin, onValueChange = { oldPin = it }, label = { Text("الرمز الحالي") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = newPin, onValueChange = { newPin = it }, label = { Text("الرمز الجديد (4+ أرقام)") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), singleLine = true, modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
