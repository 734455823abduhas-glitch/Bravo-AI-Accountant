package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.NavyContainer
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PureWhite

@Composable
fun LoginLockScreen(
    isFirstRunSetup: Boolean,
    errorMessage: String?,
    onLogin: (String, String) -> Unit,
    onSetupInitialAdmin: (username: String, fullNameAr: String, pin: String) -> Unit
) {
    var username by remember(isFirstRunSetup) { mutableStateOf("") }
    var fullNameAr by remember(isFirstRunSetup) { mutableStateOf("") }
    var pin by remember(isFirstRunSetup) { mutableStateOf("") }
    var confirmPin by remember(isFirstRunSetup) { mutableStateOf("") }
    var localError by remember(isFirstRunSetup) { mutableStateOf<String?>(null) }

    val activeError = localError ?: errorMessage

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        color = NavyContainer,
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(
                            imageVector = if (isFirstRunSetup) Icons.Default.AdminPanelSettings else Icons.Default.Lock,
                            contentDescription = if (isFirstRunSetup) "إعداد مدير النظام" else "قفل النظام المحاسبي",
                            tint = NavyPrimary,
                            modifier = Modifier
                                .padding(14.dp)
                                .size(34.dp)
                        )
                    }
                    Text(
                        text = "Bravo AI Accountant",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = NavyPrimary
                    )
                    Text(
                        text = if (isFirstRunSetup) {
                            "التشغيل الأول: أنشئ حساب مدير النظام الرئيسي برمز PIN قوي ومشفر"
                        } else {
                            "نظام براڤو المحاسبي المتكامل والذكي — أدخل بياناتك ورمز PIN للمتابعة"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (isFirstRunSetup) {
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it; localError = null },
                            label = { Text("اسم المستخدم لمدير النظام (إنجليزي)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("setup_username_input")
                        )

                        OutlinedTextField(
                            value = fullNameAr,
                            onValueChange = { fullNameAr = it; localError = null },
                            label = { Text("الاسم الكامل بالعربية") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("setup_fullname_input")
                        )

                        OutlinedTextField(
                            value = pin,
                            onValueChange = { pin = it; localError = null },
                            label = { Text("رمز الدخول السري PIN (4 أرقام+ غير مكرر)") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("setup_pin_input")
                        )

                        OutlinedTextField(
                            value = confirmPin,
                            onValueChange = { confirmPin = it; localError = null },
                            label = { Text("تأكيد رمز الدخول PIN") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("setup_confirm_pin_input")
                        )

                        if (!activeError.isNullOrBlank()) {
                            Text(
                                text = activeError,
                                color = CrimsonAccent,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Button(
                            onClick = {
                                if (pin.trim() != confirmPin.trim()) {
                                    localError = "تأكيد رمز PIN غير متطابق"
                                } else {
                                    localError = null
                                    onSetupInitialAdmin(username, fullNameAr, pin)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = PureWhite),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("setup_admin_submit_btn")
                        ) {
                            Icon(Icons.Default.VerifiedUser, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text("إنشاء حساب المدير والدخول", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it; localError = null },
                            label = { Text("اسم المستخدم") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("login_username_input")
                        )

                        OutlinedTextField(
                            value = pin,
                            onValueChange = { pin = it; localError = null },
                            label = { Text("رمز الدخول السري (PIN)") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("login_pin_input")
                        )

                        if (!activeError.isNullOrBlank()) {
                            Text(
                                text = activeError,
                                color = CrimsonAccent,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Button(
                            onClick = {
                                localError = null
                                onLogin(username, pin)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = PureWhite),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("login_submit_btn")
                        ) {
                            Icon(Icons.Default.VerifiedUser, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text("دخول إلى النظام", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

