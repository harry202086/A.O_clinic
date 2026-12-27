package com.aoclinic.ui.screens.appointments

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.ui.theme.v2.LocalAppColors
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun AppointmentDayChip(
    dayStart: Long,
    isSelected: Boolean,
    isToday: Boolean,
    todayLabel: String,
    locale: Locale,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current

    Surface(
        modifier = Modifier
            .defaultMinSize(minWidth = 58.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) colors.primary else colors.surface,
        border = BorderStroke(1.dp, if (isSelected) colors.primary else colors.outline)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            val topText = if (isToday) todayLabel else SimpleDateFormat("EEE d", locale).format(Date(dayStart))
            Text(
                text = topText,
                fontSize = 12.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = if (isSelected) colors.onPrimary else colors.text
            )
        }
    }
}
