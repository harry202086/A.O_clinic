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

enum class BadgeStyle { PRESENT, INSIDE, UPCOMING, DONE, DEBT, VIP, IN_PROGRESS, COMPLETED, PLANNED, CANCELLED, WARNING }

@Composable
fun StatusBadge(style: BadgeStyle, label: String? = null) {
    val (bgColor, textColor, borderColor) = when (style) {
        BadgeStyle.PRESENT -> Triple(GreenDim, Green, GreenBorder)
        BadgeStyle.INSIDE -> Triple(CyanDim, Cyan, CyanBorder)
        BadgeStyle.UPCOMING -> Triple(GoldDim, Gold, Gold.copy(alpha = 0.18f))
        BadgeStyle.DONE -> Triple(GreenDim, Green, Color.Transparent)
        BadgeStyle.DEBT -> Triple(RedDim, Red, Red.copy(alpha = 0.18f))
        BadgeStyle.VIP -> Triple(CyanDim, Cyan, Color.Transparent)
        BadgeStyle.IN_PROGRESS -> Triple(CyanDim, Cyan, Color.Transparent)
        BadgeStyle.COMPLETED -> Triple(GreenDim, Green, Color.Transparent)
        BadgeStyle.PLANNED -> Triple(Layer2, TextSecondary, Color.Transparent)
        BadgeStyle.CANCELLED -> Triple(Layer2, TextSecondary, Color.Transparent)
        BadgeStyle.WARNING -> Triple(GoldDim, Gold, Gold.copy(alpha = 0.18f))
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
