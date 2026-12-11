package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddTask
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.decimal.DecimalMath
import com.example.domain.engine.SuggestedDraftVoucher
import com.example.ui.components.MonoAmountText
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.BalancedGreen
import com.example.ui.theme.BalancedGreenContainer
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.NavyContainer
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import com.example.ui.viewmodel.BravoUiState

@Composable
fun AiAdvisorSection(
    state: BravoUiState,
    onRunAiAudit: () -> Unit,
    onCreateDraftFromSuggestion: (SuggestedDraftVoucher) -> Unit,
    onPickFileToInspect: () -> Unit
) {
    val ccy = state.activeCompany?.baseCurrencyCode ?: "SAR"

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(
            title = "المستشار المالي الذكي (Offline First)",
            subtitle = "تحليل نسب السيولة والربحية، كشف القيود الشاذة (Z-Score) والتكرار، وفحص ملفات Excel و PDF محلياً",
            trailing = {
                Button(
                    onClick = onRunAiAudit,
                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                    modifier = Modifier.testTag("run_ai_audit_btn")
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("تحليل الآن")
                }
            }
        )

        if (state.isAiRunning) {
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.Center) {
                CircularProgressIndicator(color = NavyPrimary)
            }
        }

        state.aiAnalysis?.let { ai ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("المؤشرات والنسب الذكية", fontWeight = FontWeight.Bold, color = NavyPrimary)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("نسبة التداول", style = MaterialTheme.typography.labelSmall)
                            Text("${ai.currentRatio.toPlainString()}x", fontWeight = FontWeight.Bold, color = NavyPrimary)
                        }
                        Column {
                            Text("مجمل الهامش", style = MaterialTheme.typography.labelSmall)
                            Text("${ai.grossMarginPercent.toPlainString()}%", fontWeight = FontWeight.Bold, color = BalancedGreen)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("رأس المال العامل", style = MaterialTheme.typography.labelSmall)
                            MonoAmountText(ai.workingCapitalBase, ccy, fontSize = 13.sp)
                        }
                    }
                    HorizontalDivider()
                    ai.insights.forEach { insight ->
                        val (bg, fg) = when (insight.severity) {
                            "CRITICAL" -> CrimsonContainer to CrimsonAccent
                            "WARNING" -> WarningAmberContainer to WarningAmber
                            "OK" -> BalancedGreenContainer to BalancedGreen
                            else -> NavyContainer to NavyPrimary
                        }
                        Card(
                            colors = CardDefaults.cardColors(containerColor = bg.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(insight.titleAr, fontWeight = FontWeight.Bold, color = fg)
                                Text(insight.summaryAr, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }

            if (ai.suggestedDrafts.isNotEmpty()) {
                SectionHeader(
                    title = "مسودات التسوية المقترحة (${ai.suggestedDrafts.size})",
                    subtitle = "ملاحظة أمان: المساعد الذكي ينشئ مسودة فقط ولا يرحل أي قيد آلياً"
                )
                ai.suggestedDrafts.forEach { sug ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, CrimsonAccent.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(sug.titleAr, fontWeight = FontWeight.Bold, color = CrimsonAccent)
                            Text(sug.rationaleAr, style = MaterialTheme.typography.bodySmall)
                            Button(
                                onClick = { onCreateDraftFromSuggestion(sug) },
                                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
                            ) {
                                Icon(Icons.Default.AddTask, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("إنشاء كقيد مسودة للمراجعة")
                            }
                        }
                    }
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = NavyContainer.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CloudQueue, contentDescription = null, tint = NavyPrimary)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("جاهزية المزود السحابي المستقبلي", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                        Text(ai.futureCloudProviderNote, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        HorizontalDivider()
        SectionHeader(
            title = "قارئ وفاحص المستندات المالي المحلي",
            subtitle = "فحص جداول Excel (.xlsx / .csv) وملفات PDF ومعاينة الصفحات محلياً",
            trailing = {
                OutlinedButton(onClick = onPickFileToInspect, modifier = Modifier.testTag("inspect_file_btn")) {
                    Icon(Icons.Default.UploadFile, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("فتح ملف")
                }
            }
        )

        state.inspectedFile?.let { file ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(file.fileName, fontWeight = FontWeight.Bold)
                        StatusPill(file.fileKind, NavyContainer, NavyPrimary)
                    }
                    file.extractedHighlights.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                    Text("المجاميع الرقمية المرصودة: ${file.numericTotalsAr}", style = MaterialTheme.typography.labelMedium, color = BalancedGreen)
                    state.inspectedPdfBitmap?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "معاينة الصفحة الأولى PDF",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                        )
                    }
                    file.previewRows.take(6).forEach { row ->
                        Text(
                            row.joinToString(" | "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
