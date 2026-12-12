package com.aoclinic.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors

enum class BadgeStyle { PRESENT, INSIDE, UPCOMING, DONE, DEBT, VIP, IN_PROGRESS, COMPLETED, PLANNED, CANCELLED, WARNING }

@Composable
fun StatusBadge(style: BadgeStyle, label: String? = null) {
    val (bgColor, textColor, borderColor) = when (style) {
        BadgeStyle.PRESENT -> Triple(LocalAppColors.current.success.copy(alpha = 0.12f), LocalAppColors.current.success, LocalAppColors.current.success.copy(alpha = 0.2f))
        BadgeStyle.INSIDE -> Triple(LocalAppColors.current.primary.copy(alpha = 0.08f), LocalAppColors.current.primary, LocalAppColors.current.primary.copy(alpha = 0.18f))
        BadgeStyle.UPCOMING -> Triple(LocalAppColors.current.warning.copy(alpha = 0.08f), LocalAppColors.current.warning, LocalAppColors.current.warning.copy(alpha = 0.18f))
        BadgeStyle.DONE -> Triple(LocalAppColors.current.success.copy(alpha = 0.12f), LocalAppColors.current.success, Color.Transparent)
        BadgeStyle.DEBT -> Triple(LocalAppColors.current.danger.copy(alpha = 0.08f), LocalAppColors.current.danger, LocalAppColors.current.danger.copy(alpha = 0.18f))
        BadgeStyle.VIP -> Triple(LocalAppColors.current.primary.copy(alpha = 0.08f), LocalAppColors.current.primary, Color.Transparent)
        BadgeStyle.IN_PROGRESS -> Triple(LocalAppColors.current.primary.copy(alpha = 0.08f), LocalAppColors.current.primary, Color.Transparent)
        BadgeStyle.COMPLETED -> Triple(LocalAppColors.current.success.copy(alpha = 0.12f), LocalAppColors.current.success, Color.Transparent)
        BadgeStyle.PLANNED -> Triple(LocalAppColors.current.surfaceAlt, LocalAppColors.current.textMuted, Color.Transparent)
        BadgeStyle.CANCELLED -> Triple(LocalAppColors.current.surfaceAlt, LocalAppColors.current.textMuted, Color.Transparent)
        BadgeStyle.WARNING -> Triple(LocalAppColors.current.warning.copy(alpha = 0.08f), LocalAppColors.current.warning, LocalAppColors.current.warning.copy(alpha = 0.18f))
    }

    val defaultText = when (style) {
        BadgeStyle.PRESENT -> "PRESENT"
        BadgeStyle.INSIDE -> "INSIDE"
        BadgeStyle.UPCOMING -> "UPCOMING"
        BadgeStyle.DONE -> "DONE"
        BadgeStyle.DEBT -> "DEBT"
        BadgeStyle.VIP -> "✦ VIP"
        BadgeStyle.IN_PROGRESS -> "IN PROGRESS"
        BadgeStyle.COMPLETED -> "COMPLETED"
        BadgeStyle.PLANNED -> "PLANNED"
        BadgeStyle.CANCELLED -> "CANCELLED"
        BadgeStyle.WARNING -> "WARNING"
    }

    Text(
        text = label ?: defaultText,
        style = MonoStyle.copy(
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = textColor
        ),
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .clip(ShapeChip)
            .background(bgColor)
            .then(
                if (borderColor != Color.Transparent) Modifier.border(1.dp, borderColor, ShapeChip)
                else Modifier
            )
            .padding(horizontal = 10.dp, vertical = 6.dp)
    )
}
