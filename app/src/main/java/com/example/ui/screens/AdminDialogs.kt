package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.UserEntity
import com.example.data.local.enums.Permission
import com.example.data.local.enums.UserRole

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateUserDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String, UserRole, String, Set<Permission>?) -> Unit
) {
    var username by remember { mutableStateOf("") }
    var fullName by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var role by remember { mutableStateOf(UserRole.ACCOUNTANT) }
    var roleExp by remember { mutableStateOf(false) }
    var useCustom by remember { mutableStateOf(false) }
    var perms by remember { mutableStateOf(UserRole.ACCOUNTANT.permissions) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إنشاء مستخدم جديد", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("اسم المستخدم (إنجليزي)") }, singleLine = true)
                OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("الاسم الكامل بالعربية") }, singleLine = true)
                OutlinedTextField(
                    value = pin, onValueChange = { pin = it }, label = { Text("رمز الدخول PIN (4+ أرقام)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), singleLine = true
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
                    Text("تخصيص الصلاحيات يدوياً", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = useCustom, onCheckedChange = { useCustom = it })
                }
                if (useCustom) {
                    HorizontalDivider()
                    Permission.entries.forEach { p ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = p in perms,
                                onCheckedChange = { checked -> perms = if (checked) perms + p else perms - p }
                            )
                            Text(p.labelAr, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { onConfirm(username, fullName, role, pin, if (useCustom) perms else null) }) { Text("إنشاء") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditUserPermissionsDialog(
    user: UserEntity,
    onDismiss: () -> Unit,
    onConfirm: (UserRole, Set<Permission>?, Boolean, String?) -> Unit
) {
    var role by remember { mutableStateOf(user.role) }
    var roleExp by remember { mutableStateOf(false) }
    var useCustom by remember { mutableStateOf(!user.customPermissionsCsv.isNullOrBlank()) }
    var perms by remember { mutableStateOf(user.effectivePermissions()) }
    var active by remember { mutableStateOf(user.isActive) }
    var newPin by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تعديل صلاحيات: ${user.fullNameAr}", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    Text("تخصيص الصلاحيات")
                    Switch(checked = useCustom, onCheckedChange = { useCustom = it })
                }
                OutlinedTextField(
                    value = newPin, onValueChange = { newPin = it }, label = { Text("تعيين PIN جديد (اختياري)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), singleLine = true
                )
                if (useCustom) {
                    HorizontalDivider()
                    Permission.entries.forEach { p ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = p in perms,
                                onCheckedChange = { checked -> perms = if (checked) perms + p else perms - p }
                            )
                            Text(p.labelAr, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(role, if (useCustom) perms else null, active, newPin.takeIf { it.isNotBlank() }) }) { Text("حفظ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
fun ChangePinDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    var oldPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تغيير رمز الدخول PIN", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = oldPin, onValueChange = { oldPin = it }, label = { Text("الرمز الحالي") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), singleLine = true
                )
                OutlinedTextField(
                    value = newPin, onValueChange = { newPin = it }, label = { Text("الرمز الجديد (4+ أرقام)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), singleLine = true
                )
            }
        },
        confirmButton = { Button(onClick = { onConfirm(oldPin, newPin) }) { Text("تحديث") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}
