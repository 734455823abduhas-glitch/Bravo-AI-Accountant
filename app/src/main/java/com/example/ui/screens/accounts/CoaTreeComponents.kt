package com.example.ui.screens.accounts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.enums.NormalBalance
import com.example.domain.engine.AccountTreeNode
import com.example.ui.components.MonoAmountText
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

@Composable
fun CoaMetricBadge(label: String, value: String, valueColor: Color = PureWhite) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = valueColor, fontWeight = FontWeight.Bold, fontFamily = MonoFontFamily, fontSize = 14.sp)
        Text(label, color = DarkSecondaryText, style = MaterialTheme.typography.labelSmall, fontSize = 11.sp)
    }
}

@Composable
fun AccountTreeRow(
    node: AccountTreeNode,
    baseCurrency: String,
    isCollapsed: Boolean,
    isDark: Boolean,
    onToggleExpand: () -> Unit,
    onAddChild: () -> Unit,
    onEdit: () -> Unit,
    onToggleActive: () -> Unit,
    onDelete: () -> Unit,
    onOpenDetail: () -> Unit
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
        onClick = { onOpenDetail() },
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
                Row(verticalAlignment = Alignment.Top, modifier = Modifier.weight(1f)) {
                    if (node.hasChildren) {
                        IconButton(onClick = onToggleExpand, modifier = Modifier.size(30.dp)) {
                            Icon(
                                imageVector = if (isCollapsed) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.Default.KeyboardArrowDown,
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
                        modifier = Modifier.padding(top = 3.dp).size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(acc.code, fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = interactiveColor, maxLines = 1)
                            Text("م${acc.level} • ${acc.classification.labelAr} (${acc.normalBalance.labelAr})", fontSize = 11.sp, color = secondaryTextColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    StatusPill(
                        label = if (acc.isPostable) "حركة" else "تجميعي",
                        containerColor = if (acc.isPostable) (if (isDark) DarkBalancedContainer else BalancedGreenContainer) else (if (isDark) DarkGroupBadgeBg else NavyContainer),
                        contentColor = if (acc.isPostable) (if (isDark) DarkBalancedTeal else BalancedGreen) else (if (isDark) DarkInteractiveBlue else NavyPrimary),
                        borderColor = if (!acc.isPostable && isDark) DarkInteractiveBlue.copy(alpha = 0.35f) else null,
                        compact = true
                    )
                    if (!acc.isActive) {
                        StatusPill(label = "موقوف", containerColor = if (isDark) DarkCrimsonContainer else CrimsonContainer, contentColor = negativeColor, compact = true)
                    }
                    acc.currencyCode?.let { cur ->
                        StatusPill(label = cur, containerColor = if (isDark) DarkSurfaceVariant else NavyContainer, contentColor = if (isDark) DarkSecondaryText else NavyPrimary, compact = true)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(onClick = onAddChild, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Add, contentDescription = "إضافة حساب فرعي", tint = interactiveColor, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = "تعديل الحساب", tint = interactiveColor, modifier = Modifier.size(18.dp))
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
                        modifier = Modifier.scale(0.76f).width(42.dp).height(26.dp)
                    )
                    if (!acc.isSystemAccount && !node.hasChildren) {
                        IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = "حذف الحساب", tint = negativeColor, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CoaTableHeader(isDark: Boolean) {
    Surface(
        color = if (isDark) DarkHeaderSurface else NavyPrimary,
        border = if (isDark) BorderStroke(1.dp, DarkBorder) else null,
        shape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp),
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
fun CoaTableRow(
    node: AccountTreeNode,
    isEven: Boolean,
    isDark: Boolean,
    baseCurrency: String,
    onAddChild: () -> Unit,
    onEdit: () -> Unit,
    onToggleActive: () -> Unit,
    onDelete: () -> Unit,
    onOpenDetail: () -> Unit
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
            .clickable { onOpenDetail() }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(acc.code, fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = interactiveColor, modifier = Modifier.weight(0.20f), maxLines = 1)
            Column(modifier = Modifier.weight(0.39f).padding(horizontal = 4.dp)) {
                Text(acc.nameAr, fontWeight = if (acc.isPostable) FontWeight.Medium else FontWeight.Bold, fontSize = 12.5.sp, lineHeight = 16.sp, color = primaryTextColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(if (!acc.isActive) "موقوف • م${acc.level}" else if (acc.isPostable) "حركة • م${acc.level}" else "تجميعي • م${acc.level}", fontSize = 10.sp, color = if (!acc.isActive) negativeColor else secondaryTextColor)
            }
            Text(
                text = "${acc.normalBalance.labelAr}\n${acc.accountType.labelAr}",
                fontSize = 10.5.sp,
                lineHeight = 13.sp,
                color = if (acc.normalBalance == NormalBalance.DEBIT) interactiveColor else negativeColor,
                modifier = Modifier.weight(0.19f)
            )
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(0.22f)) {
                MonoAmountText(amount = node.balanceBase, currencyCode = acc.currencyCode ?: baseCurrency, fontSize = 11.sp, color = if (node.balanceBase.signum() < 0) negativeColor else secondaryTextColor)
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
