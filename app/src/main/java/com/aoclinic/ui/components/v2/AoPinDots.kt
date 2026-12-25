package com.aoclinic.ui.components.v2

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aoclinic.ui.theme.v2.LocalAppColors

@Composable
fun AoPinDots(
    length: Int = 4,
    filledCount: Int,
    modifier: Modifier = Modifier,
    isError: Boolean = false
) {
    val colors = LocalAppColors.current
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until length) {
            val isFilled = i < filledCount
            val dotColor = when {
                isError -> colors.danger
                isFilled -> colors.primary
                else -> Color.Transparent
            }
            val borderColor = when {
                isError -> colors.danger
                isFilled -> colors.primary
                else -> colors.outline
            }
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(dotColor)
                    .border(
                        width = 1.5.dp,
                        color = borderColor,
                        shape = CircleShape
                    )
            )
        }
    }
}
